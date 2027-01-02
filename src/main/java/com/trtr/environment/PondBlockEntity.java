package com.trtr.environment;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.fluid.InlineDevice;
import com.trtr.fluid.ItemPort;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.process.PipeFlow;
import com.trtr.process.PollutionRules;
import com.trtr.process.WaterTreatment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 石灰中和池与尾矿（沉淀）池（docs/018 污染治理）。
 * 中和池：投石灰，每秒从所在区块的水里中和掉 1 个废水当量；废液直接倒进来时先在池里中和，石灰不够的部分才溢出去。
 * 尾矿池：尾矿放进来不进水体，沉实两分钟后原样取回（成分不变，可以再选）；不加药，每秒也能沉下 0.2 个当量。
 *
 * <p>两种池子前后都接得上水管（{@link InlineDevice}），水穿过去：中和池里酸成了石膏、重金属和钙沉下来（{@link WaterTreatment#lime}），
 * 尾矿池里泥自己沉。沉下来的攒在池底，空手或者用漏斗取：石膏是水泥的料，白垩还能下田、回窑，金属渣回炉。
 */
public class PondBlockEntity extends BlockEntity implements InlineDevice, ItemPort.Device {
    /** 中和池最多存 8 份石灰。 */
    public static final double MAX_LIME = 8 * PollutionRules.LIME_UNITS;

    /** 中和池最多存 8 件硫磺，mol。 */
    public static final double MAX_SULFUR = 8 * com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL;

    /** 一个废水当量（一份酸）要半摩尔熟石灰。一份石灰有 18 mol，照实际只用得上七成，所以当 {@link PollutionRules#LIME_UNITS} 份算。 */
    private static final double SLAKED_PER_UNIT = 0.5;
    /** 敞口的池子，水在里面慢下来再流走，不怎么费水头。 */
    private static final PipeFlow.Bore BORE = new PipeFlow.Bore(0.15, 100);
    private static final double METRES = 30;

    private double lime;
    /** 沉在池底的渣。 */
    private Mixture sludge = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
    private Solution last = Solution.EMPTY;
    private long at = Long.MIN_VALUE / 2;
    private double sulfur;
    private double treated;
    private final List<ItemStack> tailings = new ArrayList<>();
    private int settleLeft;

    public PondBlockEntity(BlockPos pos, BlockState state) {
        super(EnvironmentModule.POND_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PondBlockEntity entity) {
        if (level.getGameTime() % 20 == 0) {
            long sample = com.trtr.integration.StepProbe.enter();
            entity.stepSecond();
            com.trtr.integration.StepProbe.exit(entity, sample);
        }
    }

    public boolean neutralizing() {
        return getBlockState().is(EnvironmentModule.NEUTRALIZATION_POND.get());
    }

    /** 池子坐在三合土上，水不往地里渗。 */
    public boolean lined() {
        return level != null && level.getBlockState(worldPosition.below()).is(com.trtr.lime.LimeModule.TABBY.get());
    }

    /** 池里还剩的石灰（废水当量）。 */
    public double lime() {
        return lime;
    }

    /** 这个池子累计处理掉的废水当量。 */
    public double treated() {
        return treated;
    }

    public int tailingsCount() {
        return tailings.stream().mapToInt(ItemStack::getCount).sum();
    }

    public boolean settled() {
        return !tailings.isEmpty() && settleLeft <= 0;
    }

    public int settleSecondsLeft() {
        return settleLeft;
    }

    /** 投一份石灰。池满返回 false。 */
    public boolean addLime() {
        if (!neutralizing() || lime + PollutionRules.LIME_UNITS > MAX_LIME + 1e-9) {
            return false;
        }
        lime += PollutionRules.LIME_UNITS;
        setChanged();
        return true;
    }

    /** 投一件硫磺，收水里的汞。满了返回 false。 */
    public boolean addSulfur() {
        if (!neutralizing() || sulfur + com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL > MAX_SULFUR + 1e-9) {
            return false;
        }
        sulfur += com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL;
        setChanged();
        return true;
    }

    /** 把一份废液倒进中和池。返回溢出去的废水当量（已经记到区块上）。 */
    public double pour(Solution solution) {
        Solution cleared = through(solution);
        passed(solution, cleared);
        sludge = sludge.plusAll(cleared.suspended()); // a jarful stays in the basin till it is clear
        cleared = cleared.withSuspended(Mixture.empty(cleared.temperatureK()));
        double over = Pollution.wasteUnits(cleared);
        if (over > 0 && level instanceof ServerLevel server) Pollution.spill(server, worldPosition.above(), cleared);
        return over;
    }

    // ---- 接着管子，水从里面过

    @Override
    public PipeFlow.Bore bore() {
        return BORE;
    }

    @Override
    public double metres() {
        return METRES;
    }

    @Override
    public Solution through(Solution liquid) {
        return neutralizing() ? WaterTreatment.lime(liquid, lime * SLAKED_PER_UNIT).water() : WaterTreatment.settle(liquid).water();
    }

    @Override
    public void passed(Solution before, Solution after) {
        if (neutralizing()) {
            WaterTreatment.Limed limed = WaterTreatment.lime(before, lime * SLAKED_PER_UNIT);
            double used = Math.min(lime, limed.lime() / SLAKED_PER_UNIT);
            lime = lime - used < 1e-9 ? 0 : lime - used;
            treated += used;
            sludge = sludge.plusAll(limed.caught());
        } else {
            sludge = sludge.plusAll(WaterTreatment.settle(before).caught());
        }
        last = after;
        at = level == null ? 0 : level.getGameTime();
        setChanged();
    }

    /** 沉在池底的渣。 */
    public Mixture sludge() {
        return sludge;
    }

    /** 漏斗往中和池里添石灰、硫磺。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        boolean sulphur = one.is(com.trtr.leadsilver.LeadSilverModule.SULFUR.get());
        if (!neutralizing() || !sulphur && !one.is(EnvironmentModule.NEUTRALIZING_LIME)) return false;
        if (simulate) return sulphur ? sulfur + com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL <= MAX_SULFUR + 1e-9 : lime + PollutionRules.LIME_UNITS <= MAX_LIME + 1e-9;
        return sulphur ? addSulfur() : addLime();
    }

    /** 池底的渣够一件就取一件。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        VesselBlockEntity.Portions dug = VesselBlockEntity.portions(sludge, max);
        if (!simulate && !dug.stack().isEmpty()) {
            sludge = dug.left();
            setChanged();
        }
        return dug.stack();
    }

    /** 空手把池底掏一遍：够一件的成件，攒得多了零头也成一包。 */
    List<ItemStack> dig(boolean everything) {
        List<ItemStack> dug = new ArrayList<>();
        for (ItemStack stack = extractItem(64, false); !stack.isEmpty(); stack = extractItem(64, false)) dug.add(stack);
        if (sludge.totalMoles() > (everything ? 0.01 : 1)) {
            dug.add(com.trtr.fluid.FluidItems.crystals(sludge));
            sludge = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
            setChanged();
        }
        return dug;
    }

    /** 放尾矿。返回收下的件数；每次放入都重新开始沉。 */
    public int addTailings(ItemStack stack) {
        if (neutralizing() || stack.isEmpty()) {
            return 0;
        }
        int accepted = Math.min(stack.getCount(), PollutionRules.TAILINGS_POND_CAPACITY - tailingsCount());
        if (accepted > 0) {
            tailings.add(stack.copyWithCount(accepted));
            settleLeft = PollutionRules.TAILINGS_SETTLE_SECONDS;
            setChanged();
        }
        return accepted;
    }

    /** 取出沉实的尾矿；还没沉实返回空表。拆池子时 force 取出全部。 */
    public List<ItemStack> takeTailings(boolean force) {
        if (!force && !settled()) {
            return List.of();
        }
        List<ItemStack> taken = new ArrayList<>(tailings);
        tailings.clear();
        settleLeft = 0;
        setChanged();
        return taken;
    }

    /** 一步 = 一秒。测试直接调用它。 */
    public void stepSecond() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (settleLeft > 0) {
            settleLeft--;
            setChanged();
        }
        if (!Pollution.enabled(server)) {
            return;
        }
        if (neutralizing() && sulfur > 1e-9) {
            double fixed = Pollution.removeMercury(server, worldPosition, Math.min(PollutionRules.MERCURY_POND_RATE, sulfur));
            if (fixed > 0) {
                sulfur -= fixed; // Hg + S, mole for mole; the sulfide stays in the pond's mud
                com.trtr.integration.ReactionWatch.near(server, worldPosition, com.trtr.chem.EnvironmentSubstances.MERCURY_FIXATION);
                setChanged();
            }
        }
        double present = Pollution.stored(server, new net.minecraft.world.level.ChunkPos(worldPosition)).wastewater();
        double want = neutralizing() ? PollutionRules.neutralized(lime, present, lined()) : PollutionRules.settled(present, lined());
        if (want > 1e-9) {
            double removed = Pollution.removeWastewater(server, worldPosition, want);
            if (neutralizing()) {
                lime -= removed;
            }
            treated += removed;
            setChanged();
        }
    }

    public Component status() {
        net.minecraft.network.chat.MutableComponent text = contents();
        if (level != null && level.getGameTime() - at < 40) text.append(Component.translatable("message.trtr.pond_running", com.trtr.knowledge.Senses.acidity(this, last.pH())));
        return lined() ? text.append(Component.translatable("message.trtr.pond_lined")) : text;
    }

    private net.minecraft.network.chat.MutableComponent contents() {
        if (neutralizing()) {
            double mercury = level instanceof ServerLevel server ? Pollution.at(server, worldPosition).mercury() : 0;
            net.minecraft.network.chat.MutableComponent text = Component.translatable("message.trtr.neutralization_pond", (int) Math.round(lime / PollutionRules.LIME_UNITS * 100) / 100.0,
                    com.trtr.knowledge.Senses.acidity(this, level == null ? 7.0 : Pollution.waterPh(level, worldPosition)));
            if (mercury >= 0.001 || sulfur > 0) {
                text.append(Component.translatable("message.trtr.pond_mercury", String.format(java.util.Locale.ROOT, "%.2f", mercury),
                        String.format(java.util.Locale.ROOT, "%.1f", sulfur / com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL)));
            }
            return text;
        }
        return tailings.isEmpty() ? Component.translatable("message.trtr.tailings_pond_empty")
                : Component.translatable("message.trtr.tailings_pond", tailingsCount(), settleLeft);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("lime", lime);
        tag.put("sludge", com.trtr.component.MixtureNbt.write(sludge));
        tag.putDouble("sulfur", sulfur);
        tag.putDouble("treated", treated);
        tag.putInt("settle", settleLeft);
        ListTag list = new ListTag();
        for (ItemStack stack : tailings) {
            list.add(stack.save(registries));
        }
        tag.put("tailings", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        lime = tag.getDouble("lime");
        sludge = com.trtr.component.MixtureNbt.read(tag.getCompound("sludge"));
        sulfur = tag.getDouble("sulfur");
        treated = tag.getDouble("treated");
        settleLeft = tag.getInt("settle");
        tailings.clear();
        for (Tag entry : tag.getList("tailings", Tag.TAG_COMPOUND)) {
            ItemStack.parse(registries, entry).ifPresent(tailings::add);
        }
    }

    /** 状态变了就把外观属性对上；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
