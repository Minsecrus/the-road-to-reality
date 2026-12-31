package com.trtr.semiconductor;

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
 * 区熔炉。锗条躺在石墨舟里，外面一圈加热环沿丝杠慢慢走，走完一遍跳回头上再来，直到走满设定的遍数，或者有人取走。
 * 硅的熔体什么舟都咬，装不进舟：换上高频线圈，硅棒竖着夹住两头，熔区靠表面张力自己挂在当中（浮区法，1953）。
 * 头上放一粒籽晶，走过的地方就长成一整个单晶；头上放掺杂丸，熔区把它们匀匀地摊到整根棒里。
 *
 * <p>空手点侧面取棒；蹲着点侧面换速度，点顶面改遍数。接了红石就停在原地。比较器读走完了几成。
 */
public class ZoneRefinerBlockEntity extends LabBlockEntity {
    /** 加热环化锗；高频线圈化硅。 */
    public static final double RING_WATTS = 1200;
    public static final double COIL_WATTS = 6000;
    public static final int[] PASSES = {1, 3, 6, 10, 15};
    private static final int MAX_PELLETS = 16;

    private ItemStack bar = ItemStack.EMPTY;
    private ItemStack seed = ItemStack.EMPTY;
    private ItemStack pellets = ItemStack.EMPTY;
    private boolean coil;
    private int speed = 1;
    private int target = 3;
    private int passes;
    private double travelled;

    public ZoneRefinerBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.ZONE_REFINER_ENTITY.get(), pos, state);
    }

    public int passes() { return passes; }
    public int wanted() { return PASSES[target]; }
    public boolean done() { return !bar.isEmpty() && passes >= wanted(); }
    public boolean empty() { return bar.isEmpty(); }

    /** 直接设定（工人、展览、测试）。 */
    public void setProgram(int speed, int target) {
        this.speed = Math.floorMod(speed, ZoneRefining.SPEEDS.length);
        this.target = Math.floorMod(target, PASSES.length);
        setChanged();
    }

    private Crystal crystal() {
        return Samples.crystal(bar);
    }

    private boolean silicon() {
        Crystal crystal = crystal();
        return crystal != null && crystal.material() == Semiconductor.SILICON;
    }

    private boolean held() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    @Override
    protected double watts() {
        if (bar.isEmpty() || done() || held() || silicon() && !coil) return 0;
        return silicon() ? COIL_WATTS : RING_WATTS;
    }

    @Override
    protected boolean fitted() {
        return !bar.isEmpty();
    }

    @Override
    public void stepSecond() {
        Crystal crystal = crystal();
        // A zone starved of power freezes where it stands; the pass goes on when the current comes back.
        if (crystal == null || !powered() || ratio < 0.7) return;
        travelled += 1 / ZoneRefining.secondsPerCell(speed);
        if (travelled < crystal.length() + ZoneRefining.ZONE) return;
        travelled = 0;
        passes++;
        double[] added = new double[Dopant.values().length];
        Dopant dopant = pellets.get(SemiconductorModule.DOPANT.get());
        if (dopant != null) added[dopant.ordinal()] = pellets.getCount() * Lab.PELLET_ATOMS / Crystal.cellVolume(crystal.material());
        pellets = ItemStack.EMPTY;
        Crystal after = ZoneRefining.pass(crystal, speed, added);
        Double seedling = seed.get(SemiconductorModule.SEED.get());
        if (seedling != null) {
            after = new Crystal(after.material(), after.cells(), true, seedling, false);
            seed = ItemStack.EMPTY;
        }
        bar = SemiconductorModule.stack(after);
        if (passes >= 3) SemiconductorModule.milestone(this, "semiconductor/zone_refined");
        setChanged();
    }

    @Override
    protected boolean takes(ItemStack held) {
        return held.has(Samples.CRYSTAL.get()) || held.has(SemiconductorModule.SEED.get()) || held.is(SemiconductorModule.RF_COIL.get())
                || held.is(SemiconductorModule.DOPING_PELLET.get());
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (one.is(SemiconductorModule.RF_COIL.get())) {
            if (coil) return false;
            if (!simulate) coil = true;
        } else if (one.has(SemiconductorModule.SEED.get())) {
            if (!seed.isEmpty() || passes > 0 || one.is(SemiconductorModule.SILICON_SEED.get()) != silicon() && !bar.isEmpty()) return false;
            if (!simulate) seed = one.copyWithCount(1);
        } else if (one.is(SemiconductorModule.DOPING_PELLET.get())) {
            if (pellets.getCount() >= MAX_PELLETS || !pellets.isEmpty() && !ItemStack.isSameItemSameComponents(pellets, one)) return false;
            if (!simulate) {
                if (pellets.isEmpty()) pellets = one.copyWithCount(1);
                else pellets.grow(1);
            }
        } else {
            Crystal crystal = one.get(Samples.CRYSTAL.get());
            if (crystal == null || !bar.isEmpty() || crystal.length() > Crystal.LENGTH || crystal.length() < 2) return false;
            if (!simulate) {
                bar = one.copyWithCount(1);
                passes = 0;
                travelled = 0;
            }
        }
        if (!simulate) setChanged();
        return true;
    }

    /** 走满了才让漏斗取。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (!done() || max <= 0) return ItemStack.EMPTY;
        return simulate ? bar.copy() : takeBar();
    }

    public ItemStack takeBar() {
        ItemStack taken = bar;
        bar = ItemStack.EMPTY;
        passes = 0;
        travelled = 0;
        setChanged();
        return taken;
    }

    @Override
    public void useEmpty(Player player) {
        if (!bar.isEmpty()) {
            give(player, takeBar());
            sound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP, 1.0F);
        }
        super.useEmpty(player);
    }

    @Override
    protected boolean touch(Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return false;
        if (hit.getDirection() == Direction.UP) target = (target + 1) % PASSES.length;
        else speed = (speed + 1) % ZoneRefining.SPEEDS.length;
        player.displayClientMessage(status(), true);
        return true;
    }

    @Override
    public int analogSignal() {
        return bar.isEmpty() ? 0 : Math.min(15, 15 * passes / wanted());
    }

    @Override
    public Component status() {
        var text = Component.translatable("message.trtr.zone_refiner", passes, wanted(), kelvin(ZoneRefining.SPEEDS[speed]));
        if (bar.isEmpty()) return text.append(" · ").append(Component.translatable("message.trtr.zone_empty"));
        if (silicon() && !coil) return text.append(" · ").append(Component.translatable("message.trtr.zone_no_coil"));
        if (!seed.isEmpty()) text.append(" · ").append(Component.translatable("message.trtr.zone_seeded"));
        return text;
    }

    @Override
    public void dropContents() {
        drop(bar);
        drop(seed);
        drop(pellets);
        if (coil) drop(new ItemStack(SemiconductorModule.RF_COIL.get()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeStack(tag, "bar", bar, registries);
        writeStack(tag, "seed", seed, registries);
        writeStack(tag, "pellets", pellets, registries);
        tag.putBoolean("coil", coil);
        tag.putInt("speed", speed);
        tag.putInt("target", target);
        tag.putInt("passes", passes);
        tag.putDouble("travelled", travelled);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        bar = readStack(tag, "bar", registries);
        seed = readStack(tag, "seed", registries);
        pellets = readStack(tag, "pellets", registries);
        coil = tag.getBoolean("coil");
        speed = Math.floorMod(tag.getInt("speed"), ZoneRefining.SPEEDS.length);
        target = Math.floorMod(tag.getInt("target"), PASSES.length);
        passes = tag.getInt("passes");
        travelled = tag.getDouble("travelled");
    }
}
