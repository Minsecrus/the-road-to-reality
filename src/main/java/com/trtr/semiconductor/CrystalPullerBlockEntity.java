package com.trtr.semiconductor;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.Heat;
import com.trtr.fluid.Atmosphere;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 单晶炉。装上石英坩埚（化硅必须；锗用炉子自带的石墨坩埚）、料、掺杂丸和籽晶，通电；化透了籽晶自己浸下去，开始往上提。
 *
 * <p>之后要人看着：侧面左半边是加热旋钮，右半边是拉速旋钮，空手点一下加一档，蹲着点减一档。
 * 状态行说直径是正好、偏粗还是偏细；规则见 {@link CrystalPull}。比较器读直径，7 是正好；
 * 红石信号叠加在加热旋钮上（7 不加不减），把比较器的线接回来，粗了自动加热、细了自动降温，就是一套自动控径。
 */
public class CrystalPullerBlockEntity extends LabBlockEntity {
    public static final double SILICON_WATTS = 10_000;
    public static final double GERMANIUM_WATTS = 4_000;
    public static final int MAX_CELLS = 2 * Crystal.LENGTH;
    public static final int MIN_CELLS = 8;
    private static final int MAX_PELLETS = 64;
    /** 化透以后静置几秒再下籽晶。 */
    private static final int SETTLE_SECONDS = 5;
    /** 比较器的读数 = 直径 × 7；信号每偏一格，加热多调这么多 K。 */
    public static final int SIGNAL_AT_ONE = 7;
    private static final double KELVIN_PER_SIGNAL = 4;
    /** 石英坩埚自己化进硅里的硼、铁，每段；锗炉的石墨埚不给。直拉硅做不到最干净，就差在这里。 */
    private static final Trace FROM_CRUCIBLE = Trace.of(Dopant.BORON, 1.5e14, Dopant.METAL, 1e14);

    private Semiconductor material;
    private int cells;
    private double[] atoms = new double[Dopant.values().length];
    private final Map<Dopant, Integer> pellets = new EnumMap<>(Dopant.class);
    private boolean crucible;
    private ItemStack seed = ItemStack.EMPTY;
    private int settled;
    private double speed = 1;
    private double heat = 3;
    private CrystalPull pull;
    private ItemStack product = ItemStack.EMPTY;
    private ItemStack scrap = ItemStack.EMPTY;

    public CrystalPullerBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.CRYSTAL_PULLER_ENTITY.get(), pos, state);
    }

    public CrystalPull pull() { return pull; }
    public ItemStack product() { return product; }
    public int cells() { return cells; }
    public double speed() { return speed; }
    public double heat() { return heat; }
    public boolean needsCrucible() { return !crucible && material != Semiconductor.GERMANIUM; }
    public boolean needsSeed() { return seed.isEmpty() && pull == null; }
    public Semiconductor material() { return material; }
    public boolean idle() { return pull == null && product.isEmpty(); }
    public int pelletCount() { return pellets.values().stream().mapToInt(Integer::intValue).sum(); }

    public void trimHeat(double by) {
        heat = Math.max(CrystalPull.HEAT_MIN, Math.min(CrystalPull.HEAT_MAX, heat + by));
        setChanged();
    }

    public void trimSpeed(double by) {
        speed = Math.max(CrystalPull.SPEED_MIN, Math.min(CrystalPull.SPEED_MAX, speed + by));
        setChanged();
    }

    private boolean charged() {
        return cells >= MIN_CELLS && !needsCrucible();
    }

    @Override
    protected double watts() {
        if (pull == null && (!charged() || !product.isEmpty())) return 0;
        return (pull != null ? pull.material : material) == Semiconductor.SILICON ? SILICON_WATTS : GERMANIUM_WATTS;
    }

    @Override
    protected boolean fitted() {
        return pull != null && pull.cells() > 0 || !product.isEmpty();
    }

    @Override
    public void stepSecond() {
        if (pull != null) {
            growSecond();
            return;
        }
        if (material == null) {
            heat(Atmosphere.ambientK(level, worldPosition));
            return;
        }
        heat(material.meltK + 10);
        settled = temperature >= material.meltK + 1 && !seed.isEmpty() && charged() ? settled + 1 : 0;
        if (settled < SETTLE_SECONDS) return;
        settled = 0;
        double[] solute = atoms.clone();
        double volume = Crystal.cellVolume(material);
        pellets.forEach((dopant, count) -> solute[dopant.ordinal()] += count * Lab.PELLET_ATOMS / volume);
        if (material == Semiconductor.SILICON) for (Dopant dopant : Dopant.values()) solute[dopant.ordinal()] += FROM_CRUCIBLE.of(dopant) * cells;
        pull = new CrystalPull(material, cells, solute, true, seed.getOrDefault(SemiconductorModule.SEED.get(), Crystal.COARSE), heat);
        // The crucible cracks as it cools: a new one for the next charge.
        crucible = false;
        seed = ItemStack.EMPTY;
        cells = 0;
        atoms = new double[atoms.length];
        pellets.clear();
        sound(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F);
        setChanged();
    }

    private void growSecond() {
        int signal = level == null ? 0 : level.getBestNeighborSignal(worldPosition);
        double trimmed = heat + (signal > 0 ? (signal - SIGNAL_AT_ONE) * KELVIN_PER_SIGNAL : 0);
        // Short of current the melt goes cold and the crystal spreads.
        pull.step(speed, trimmed - (1 - Math.min(1, ratio)) * 60);
        temperature = pull.material.meltK + pull.offset();
        if (pull.state() == CrystalPull.State.GROWING) return;
        Crystal crystal = pull.crystal();
        product = crystal == null ? ItemStack.EMPTY : SemiconductorModule.stack(crystal);
        Crystal rest = pull.scrap();
        scrap = rest == null ? ItemStack.EMPTY : SemiconductorModule.stack(rest);
        if (crystal != null && crystal.single() && crystal.length() >= Crystal.LENGTH / 2) {
            SemiconductorModule.milestone(this, "semiconductor/single_crystal");
            if (level instanceof net.minecraft.server.level.ServerLevel server) com.trtr.settler.Mastery.grantNear(server, worldPosition, 16, "crystal_grower");
        }
        pull = null;
        material = null;
        sound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F);
        setChanged();
    }

    @Override
    protected boolean takes(ItemStack held) {
        return Samples.crystal(held) != null || held.is(SemiconductorModule.QUARTZ_CRUCIBLE.get()) || held.has(SemiconductorModule.SEED.get())
                || held.is(SemiconductorModule.DOPING_PELLET.get());
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (pull != null || !product.isEmpty()) return false;
        if (one.is(SemiconductorModule.QUARTZ_CRUCIBLE.get())) {
            if (crucible) return false;
            if (!simulate) crucible = true;
        } else if (one.has(SemiconductorModule.SEED.get())) {
            Semiconductor kind = one.is(SemiconductorModule.SILICON_SEED.get()) ? Semiconductor.SILICON : Semiconductor.GERMANIUM;
            if (!seed.isEmpty() || material != null && material != kind) return false;
            if (!simulate) seed = one.copyWithCount(1);
        } else if (one.is(SemiconductorModule.DOPING_PELLET.get())) {
            Dopant dopant = one.get(SemiconductorModule.DOPANT.get());
            if (dopant == null || pelletCount() >= MAX_PELLETS) return false;
            if (!simulate) pellets.merge(dopant, 1, Integer::sum);
        } else {
            Crystal crystal = Samples.crystal(one);
            if (crystal == null || material != null && material != crystal.material() || cells + crystal.length() > MAX_CELLS
                    || !seed.isEmpty() && seed.is(SemiconductorModule.SILICON_SEED.get()) != (crystal.material() == Semiconductor.SILICON)) return false;
            if (!simulate) {
                material = crystal.material();
                cells += crystal.length();
                for (Trace cell : crystal.cells()) for (Dopant dopant : Dopant.values()) atoms[dopant.ordinal()] += cell.of(dopant);
            }
        }
        if (!simulate) setChanged();
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (max <= 0) return ItemStack.EMPTY;
        ItemStack ready = product.isEmpty() && pull == null ? scrap : product;
        if (simulate || ready.isEmpty()) return ready.copy();
        if (ready == product) product = ItemStack.EMPTY;
        else scrap = ItemStack.EMPTY;
        setChanged();
        return ready;
    }

    @Override
    public void useEmpty(Player player) {
        if (pull == null) {
            for (ItemStack taken = extractItem(1, false); !taken.isEmpty(); taken = extractItem(1, false)) give(player, taken);
        }
        super.useEmpty(player);
    }

    @Override
    protected boolean touch(Player player, BlockHitResult hit) {
        if (hit.getDirection().getAxis() == Direction.Axis.Y || pull == null && !player.isShiftKeyDown() && (!product.isEmpty() || !scrap.isEmpty())) return false;
        double sign = player.isShiftKeyDown() ? -1 : 1;
        if (rightHalf(hit)) trimSpeed(sign * CrystalPull.SPEED_STEP);
        else trimHeat(sign * CrystalPull.HEAT_STEP);
        sound(net.minecraft.sounds.SoundEvents.COMPARATOR_CLICK, 1.2F);
        player.displayClientMessage(status(), true);
        return true;
    }

    @Override
    public int analogSignal() {
        return pull == null ? 0 : (int) Math.max(1, Math.min(15, Math.round(pull.diameter() * SIGNAL_AT_ONE)));
    }

    /** 眼前这截有多粗（译文键的末段）。 */
    public String girth() {
        double d = pull.diameter();
        return d < CrystalPull.NECK ? "neck" : d < CrystalPull.THIN ? "thin" : d <= CrystalPull.THICK ? "right" : d < CrystalPull.SPREAD ? "thick" : "spread";
    }

    @Override
    public Component status() {
        var knobs = Component.translatable("message.trtr.crystal_puller.knobs", String.format(java.util.Locale.ROOT, "%.0f", heat),
                String.format(java.util.Locale.ROOT, "%.2f", speed));
        if (pull != null) {
            var text = Component.translatable("message.trtr.crystal_puller.growing", Math.round(100 * pull.progress()),
                    Component.translatable("message.trtr.crystal_puller." + girth()), String.format(java.util.Locale.ROOT, "%.2f", pull.diameter()));
            if (!pull.single()) text.append(" · ").append(Component.translatable("message.trtr.crystal_puller.poly"));
            return text.append(" · ").append(knobs);
        }
        Crystal made = Samples.crystal(product);
        if (made != null) return Component.translatable("message.trtr.crystal_puller.done", made.length(),
                Component.translatable(made.single() ? "message.trtr.crystal_puller.single" : "message.trtr.crystal_puller.poly"));
        String lacking = cells < MIN_CELLS ? "charge" : needsCrucible() ? "crucible" : seed.isEmpty() ? "seed" : "melting";
        return Component.translatable("message.trtr.crystal_puller.loading", cells, MAX_CELLS, pelletCount(), kelvin(temperature))
                .append(" · ").append(Component.translatable("message.trtr.crystal_puller.needs_" + lacking)).append(" · ").append(knobs);
    }

    @Override
    public void dropContents() {
        drop(product);
        drop(scrap);
        drop(seed);
        if (crucible) drop(new ItemStack(SemiconductorModule.QUARTZ_CRUCIBLE.get()));
        pellets.forEach((dopant, count) -> drop(SemiconductorModule.pellets(dopant, count)));
        if (cells > 0) {
            double[] mean = new double[atoms.length];
            for (int i = 0; i < mean.length; i++) mean[i] = atoms[i] / cells;
            for (int left = cells; left > 0; left -= Crystal.LENGTH) {
                drop(SemiconductorModule.stack(Crystal.even(material, Trace.of(mean), Math.min(left, Crystal.LENGTH))));
            }
        }
        if (pull != null) {
            if (pull.crystal() != null) drop(SemiconductorModule.stack(pull.crystal()));
            if (pull.scrap() != null) drop(SemiconductorModule.stack(pull.scrap()));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (material != null) tag.putString("material", material.id());
        tag.putInt("cells", cells);
        CompoundTag dirt = new CompoundTag();
        CompoundTag dope = new CompoundTag();
        for (Dopant dopant : Dopant.values()) {
            dirt.putDouble(dopant.id(), atoms[dopant.ordinal()]);
            dope.putInt(dopant.id(), pellets.getOrDefault(dopant, 0));
        }
        tag.put("atoms", dirt);
        tag.put("pellets", dope);
        tag.putBoolean("crucible", crucible);
        tag.putInt("settled", settled);
        tag.putDouble("speed", speed);
        tag.putDouble("heat", heat);
        writeStack(tag, "seed", seed, registries);
        writeStack(tag, "product", product, registries);
        writeStack(tag, "scrap", scrap, registries);
        if (pull != null) {
            net.minecraft.nbt.ListTag saved = new net.minecraft.nbt.ListTag();
            for (double value : pull.snapshot()) saved.add(net.minecraft.nbt.DoubleTag.valueOf(value));
            tag.put("pull", saved);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        material = !tag.contains("material") ? null : tag.getString("material").equals("silicon") ? Semiconductor.SILICON : Semiconductor.GERMANIUM;
        cells = tag.getInt("cells");
        pellets.clear();
        for (Dopant dopant : Dopant.values()) {
            atoms[dopant.ordinal()] = tag.getCompound("atoms").getDouble(dopant.id());
            int count = tag.getCompound("pellets").getInt(dopant.id());
            if (count > 0) pellets.put(dopant, count);
        }
        crucible = tag.getBoolean("crucible");
        settled = tag.getInt("settled");
        speed = tag.contains("speed") ? tag.getDouble("speed") : 1;
        heat = tag.contains("heat") ? tag.getDouble("heat") : 3;
        seed = readStack(tag, "seed", registries);
        product = readStack(tag, "product", registries);
        scrap = readStack(tag, "scrap", registries);
        net.minecraft.nbt.ListTag saved = tag.getList("pull", net.minecraft.nbt.Tag.TAG_DOUBLE);
        pull = saved.isEmpty() ? null : CrystalPull.restore(java.util.stream.IntStream.range(0, saved.size()).mapToDouble(saved::getDouble).toArray());
    }
}
