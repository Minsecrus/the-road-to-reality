package com.trtr.water;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.InlineDevice;
import com.trtr.fluid.ItemPort;
import com.trtr.fluid.LiquidPort;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.measure.Measured;
import com.trtr.measure.Quantity;
import com.trtr.process.PipeFlow;
import com.trtr.process.WaterQuality;
import com.trtr.process.WaterScale;
import com.trtr.process.WaterTreatment;
import com.trtr.water.TreatmentBlock.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 砂滤器、软水器、生物滤池里面的样子（docs/058 治水，算法在 {@link WaterTreatment}）。水是一秒一股地穿过去的，所以不用自己每秒跑：
 * 管子问它出来什么样，真过去了再记账。
 */
public class TreatmentBlockEntity extends BlockEntity implements InlineDevice, ItemPort.Device, Measured {
    /** 床里的通道：一拃半粗，砂和石子糙。床有多难过，折成这么多米长的直管。 */
    private static final PipeFlow.Bore BORE = new PipeFlow.Bore(0.15, 100);
    /** 干净的砂床、沸石床，每小时每平方米过十吨水掉三四十厘米水头；大块的石头空隙多。 */
    private static final double SAND_METRES = 300, STONE_METRES = 40;
    /** 冲一次停这么多秒。反洗用的水占产水的百分之二三，不另算。 */
    private static final int WASH_SECONDS = 10;
    /** 装得下这么多份盐。 */
    private static final int SALT = 64;

    /** 填在缝里的泥，和冲下来、等着掏走的泥。 */
    private Mixture bed = Mixture.empty(Heat.AMBIENT_K), sludge = Mixture.empty(Heat.AMBIENT_K);
    /** 沸石已经换上了多少钙，mol。 */
    private double calcium;
    private int salt;
    /** 膜长满了几成；攒下的菌泥，g；上一次有水过、最近一次中毒是什么时候。 */
    private double film = WaterTreatment.SEED, slime;
    private long fedAt, poisonedAt = Long.MIN_VALUE / 2, washedAt = Long.MIN_VALUE / 2;
    private Solution last = Solution.EMPTY;
    private long at = Long.MIN_VALUE / 2;

    public TreatmentBlockEntity(BlockPos pos, BlockState state) {
        super(WaterModule.TREATMENT_ENTITY.get(), pos, state);
    }

    private Kind kind() {
        return ((TreatmentBlock) getBlockState().getBlock()).kind;
    }

    private long now() {
        return level == null ? 0 : level.getGameTime();
    }

    // ---- 水从里面过

    @Override
    public PipeFlow.Bore bore() {
        return BORE;
    }

    /** 缝填了几成。 */
    public double clogged() {
        return bed.totalMass() / WaterTreatment.BED_GRAMS;
    }

    @Override
    public double metres() {
        if (now() - washedAt < 20 * WASH_SECONDS) return Double.POSITIVE_INFINITY;
        return WaterTreatment.bedMetres(kind() == Kind.STONES ? STONE_METRES : SAND_METRES, clogged());
    }

    private double film() {
        long idle = Math.max(0, now() - fedAt - 20) / 20;
        return Math.max(WaterTreatment.SEED, film * Math.exp(-WaterTreatment.STARVES * idle));
    }

    @Override
    public Solution through(Solution liquid) {
        return switch (kind()) {
            case SAND -> WaterTreatment.strain(liquid).water();
            case ZEOLITE -> WaterTreatment.soften(WaterTreatment.strain(liquid).water(), WaterTreatment.EXCHANGE_MOL - calcium).water();
            case STONES -> WaterTreatment.digest(liquid, film()).water();
        };
    }

    @Override
    public void passed(Solution before, Solution after) {
        switch (kind()) {
            case SAND -> bed = bed.plusAll(WaterTreatment.strain(before).caught());
            case ZEOLITE -> {
                var strained = WaterTreatment.strain(before);
                bed = bed.plusAll(strained.caught());
                calcium += WaterTreatment.soften(strained.water(), WaterTreatment.EXCHANGE_MOL - calcium).exchanged();
            }
            case STONES -> {
                film = film();
                fedAt = now();
                if (WaterTreatment.poisonous(before)) {
                    film = Math.max(WaterTreatment.SEED, film * (1 - WaterTreatment.POISONED));
                    poisonedAt = now();
                } else {
                    double eaten = WaterTreatment.digest(before, film).eaten();
                    slime += eaten * WaterTreatment.SLUDGE_PER_GRAM;
                    if (eaten > 0) film = Math.min(1, film * (1 + WaterTreatment.GROWS));
                }
            }
        }
        last = after;
        at = now();
        setChanged();
    }

    // ---- 冲洗、加盐、掏泥

    /** 冲洗：泥冲到底下的槽里，等着掏；软水器有盐就顺便还原，废盐水往底下淌。 */
    public void wash() {
        if (!(level instanceof ServerLevel server) || now() - washedAt < 20 * WASH_SECONDS) return;
        washedAt = now();
        sludge = sludge.plusAll(bed);
        bed = Mixture.empty(Heat.AMBIENT_K);
        int used = Math.min(salt, (int) Math.floor(calcium / WaterTreatment.CALCIUM_PER_SALT + 1e-6));
        if (kind() == Kind.ZEOLITE && used > 0) {
            salt -= used;
            double released = used * WaterTreatment.CALCIUM_PER_SALT;
            calcium -= released;
            drain(server, Solution.of(BRINE_MB * used, WaterTreatment.spentBrine(released, Heat.AMBIENT_K), Heat.AMBIENT_K));
        }
        server.playSound(null, worldPosition, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8F, 0.7F);
        server.sendParticles(ParticleTypes.SPLASH, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 12, 0.3, 0.1, 0.3, 0.05);
        setChanged();
    }

    /** 一份盐化成一成的盐水。 */
    private static final double BRINE_MB = 530;

    private void drain(ServerLevel server, Solution brine) {
        if (server.getBlockEntity(worldPosition.below()) instanceof LiquidPort port) {
            double volume = brine.volumeMb(), taken = port.fill(brine);
            if (taken >= volume - 1e-6) return;
            brine = brine.scaled(1 - taken / volume);
        }
        Waters.discharge(server, worldPosition.below(), brine);
    }

    public boolean takes(ItemStack stack) {
        return kind() == Kind.ZEOLITE && stack.is(com.trtr.life.LifeModule.SALT.get());
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!takes(one) || salt >= SALT) return false;
        if (!simulate) {
            salt++;
            setChanged();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        int compost = (int) Math.min(max, Math.floor(slime / WaterTreatment.COMPOST_GRAMS));
        if (compost > 0) {
            if (!simulate) {
                slime -= compost * WaterTreatment.COMPOST_GRAMS;
                setChanged();
            }
            return new ItemStack(com.trtr.life.LifeFinal.COMPOST.get(), compost);
        }
        var scraped = VesselBlockEntity.portions(sludge, max);
        if (!simulate && !scraped.stack().isEmpty()) {
            sludge = scraped.left();
            setChanged();
        }
        return scraped.stack();
    }

    /** 拆的时候全掏出来：够一件的成件，零头成一包。 */
    List<ItemStack> empty() {
        sludge = sludge.plusAll(bed);
        bed = Mixture.empty(Heat.AMBIENT_K);
        List<ItemStack> all = new ArrayList<>();
        for (ItemStack stack = extractItem(64, false); !stack.isEmpty(); stack = extractItem(64, false)) all.add(stack);
        if (sludge.totalMoles() > 0.01) all.add(FluidItems.crystals(sludge));
        if (salt > 0) all.add(new ItemStack(com.trtr.life.LifeModule.SALT.get(), salt));
        sludge = Mixture.empty(Heat.AMBIENT_K);
        salt = 0;
        return all;
    }

    // ---- 看得见的

    /** 模型上画出来的那一层：砂面上的泥、石头上的膜。 */
    double shown() {
        return kind() == Kind.STONES ? film : kind() == Kind.SAND ? clogged() : 0;
    }

    public Component status() {
        MutableComponent line;
        boolean washing = now() - washedAt < 20 * WASH_SECONDS, running = now() - at < 40;
        if (kind() == Kind.STONES) {
            double film = film();
            String look = now() - poisonedAt < 400 ? "poisoned" : film < 0.1 ? "bare" : film < 0.6 ? "thin" : "slimy";
            line = Component.translatable("sense.trtr.treatment." + look);
            if (running) line.append(Component.translatable("sense.trtr.treatment." + (WaterTreatment.oxygenDemand(last) > 0.02 * last.waterMb() / 1000 ? "smells" : "sweet")));
        } else {
            double clogged = clogged();
            line = Component.translatable("sense.trtr.treatment." + (washing ? "washing" : clogged < 0.3 ? "clean" : clogged < 0.7 ? "muddy" : "choked"));
            // Clark's soap test: soft water lathers at once, hard water only curdles it.
            if (kind() == Kind.ZEOLITE) {
                if (running) line.append(Component.translatable("sense.trtr.treatment." + (WaterQuality.hardness(last) > 2e-4 ? "curdles" : "lathers")));
                line.append(Component.translatable("sense.trtr.treatment.salt", salt));
            }
        }
        return running || washing ? line : line.append(Component.translatable("sense.trtr.treatment.idle"));
    }

    /** 展览和测试用：膜已经养好。 */
    public void ripen() {
        film = 1;
        fedAt = now();
        setChanged();
    }

    /** 膜长满了几成。 */
    public double grown() {
        return film();
    }

    public double exchanged() {
        return calcium;
    }

    /** 截下来的泥，床里的和冲下来的。 */
    public Mixture caught() {
        return bed.plusAll(sludge);
    }

    // ---- 测点

    @Override
    public Set<Quantity> quantities(Direction side) {
        return Set.of(Quantity.FLOW, Quantity.TURBIDITY);
    }

    @Override
    public double measure(Quantity quantity, Direction side) {
        boolean running = now() - at < 40;
        return switch (quantity) {
            case FLOW -> running ? WaterScale.litresPerSecond(last.volumeMb()) : 0;
            case TURBIDITY -> running ? 1000 * WaterQuality.turbidity(last) : Double.NaN;
            default -> Double.NaN;
        };
    }

    // ---- 存取

    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("bed", MixtureNbt.write(bed));
        tag.put("sludge", MixtureNbt.write(sludge));
        tag.putInt("salt", salt);
        tag.putDouble("slime", slime);
        tag.putLong("fed", fedAt);
        keep(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        bed = MixtureNbt.read(tag.getCompound("bed"));
        sludge = MixtureNbt.read(tag.getCompound("sludge"));
        salt = tag.getInt("salt");
        slime = tag.getDouble("slime");
        fedAt = tag.getLong("fed");
        recall(tag);
    }

    private void keep(CompoundTag tag) {
        tag.putDouble("calcium", calcium);
        tag.putDouble("film", film);
    }

    private void recall(CompoundTag tag) {
        calcium = tag.getDouble("calcium");
        film = Math.max(WaterTreatment.SEED, tag.getDouble("film"));
    }

    /** 用乏了的沸石拆下来还是乏的。石头上的膜离了水就干死，不带走。 */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (calcium < 0.01) return;
        CompoundTag tag = new CompoundTag();
        tag.putDouble("calcium", calcium);
        builder.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        CustomData kept = input.get(DataComponents.CUSTOM_DATA);
        if (kept != null) recall(kept.copyTag());
    }
}
