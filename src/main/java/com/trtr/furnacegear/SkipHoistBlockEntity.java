package com.trtr.furnacegear;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.component.Compositions;
import com.trtr.fluid.ItemPort;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.FurnacePartBlock;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 上料机：把一批炉料装进料车，沿料车轨拉到炉口，倒进料钟。
 *
 * <p>配比是炼铁的人定的，不由机器算：头一车由人亲手装，机器记下矿、焦、熔剂各几件，以后就从料仓里照样装。
 * 矿的品位、用焦还是用木炭、有没有热风，配比都不同；要改就把样板抹掉重装一车。
 * 料面降下来、装得下整整一批，它才肯上：真高炉用探尺量料面，也是这么管的。
 */
public class SkipHoistBlockEntity extends MechanicalBlockEntity implements ItemPort.Device, Commanded {
    public static final double WATTS = 1000;
    /** 料仓里每类料最多存几件。 */
    public static final int BIN = 64;
    public static final int MAX_TRACK = 16;
    /** 轨顶到料钟的水平距离上限。 */
    public static final int REACH = 4;
    private static final String[] KINDS = {"ore", "fuel", "flux"};

    private enum Phase { READY, RISING, LOWERING }

    private final List<List<ItemStack>> bins = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    private final List<ItemStack> car = new ArrayList<>();
    /** 样板：矿、焦、熔剂各几件；全是 0 就是还没有样板。 */
    private int[] batch = new int[3];
    private Phase phase = Phase.READY;
    /** 料车离底多少格。 */
    private double lift;
    private int shownLevel;

    public SkipHoistBlockEntity(BlockPos pos, BlockState state) {
        super(FurnaceGearModule.SKIP_HOIST_ENTITY.get(), pos, state);
    }

    // ---- track and bell

    private int track() {
        int height = 0;
        while (height < MAX_TRACK && level.getBlockState(worldPosition.above(height + 1)).getBlock() instanceof SkipTrackBlock) height++;
        return height;
    }

    private BlastFurnaceBlockEntity furnace() {
        if (level == null) return null;
        Direction facing = getBlockState().getValue(MachineBlock.FACING);
        BlockPos top = worldPosition.above(track());
        if (top.equals(worldPosition)) return null;
        for (int reach = 1; reach <= REACH; reach++) {
            BlockPos pos = top.relative(facing, reach);
            if (!level.isLoaded(pos)) return null;
            if (level.getBlockState(pos).getBlock() instanceof FurnacePartBlock part && part.part() == FurnacePartBlock.Part.BELL) {
                return BlastFurnaceBlockEntity.owning(level, pos);
            }
        }
        return null;
    }

    /** 料面：炉身装了十五分之几（比较器）。 */
    public int stockLine() {
        BlastFurnaceBlockEntity furnace = furnace();
        return furnace == null || furnace.capacityMol() <= 0 ? 0
                : (int) Math.min(15, Math.floor(15 * furnace.columnMol() / furnace.capacityMol() + 1e-9));
    }

    // ---- stock

    public boolean hasBatch() {
        return batch[0] + batch[1] + batch[2] > 0;
    }

    private static int count(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::getCount).sum();
    }

    private static void put(List<ItemStack> stacks, ItemStack added) {
        for (ItemStack stack : stacks) {
            if (ItemStack.isSameItemSameComponents(stack, added) && stack.getCount() + added.getCount() <= stack.getMaxStackSize()) {
                stack.grow(added.getCount());
                return;
            }
        }
        stacks.add(added.copy());
    }

    private static double moles(List<ItemStack> stacks) {
        double total = 0;
        for (ItemStack stack : stacks) total += Compositions.of(stack).totalMoles() * stack.getCount();
        return total;
    }

    /** 漏斗往料仓里添料。还没有样板时不收：不知道该照什么装。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        int kind = BlastFurnaceBlockEntity.chargeKind(one);
        if (kind < 0 || !hasBatch() || count(bins.get(kind)) >= BIN) return false;
        BlastFurnaceBlockEntity furnace = furnace();
        if (furnace != null && furnace.refusedFuel(one) != null) return false;
        if (!simulate) {
            put(bins.get(kind), one);
            setChanged();
        }
        return true;
    }

    /** 从料仓照样板装车；缺哪类料返回它的下标，装好了返回 -1。 */
    private int load() {
        for (int kind = 0; kind < 3; kind++) {
            if (count(bins.get(kind)) < batch[kind]) return kind;
        }
        for (int kind = 0; kind < 3; kind++) {
            int left = batch[kind];
            while (left > 0) {
                ItemStack first = bins.get(kind).getFirst();
                ItemStack taken = first.split(left);
                left -= taken.getCount();
                car.add(taken);
                if (first.isEmpty()) bins.get(kind).removeFirst();
            }
        }
        setChanged();
        return -1;
    }

    // ---- orders

    @Override
    public Component command() {
        BlastFurnaceBlockEntity furnace = furnace();
        if (furnace == null) return Component.translatable("message.trtr.skip_hoist.no_bell");
        if (phase != Phase.READY) return status();
        if (ratio() <= 0) return Component.translatable("message.trtr.clay_gun.no_power");
        if (car.isEmpty()) {
            if (!hasBatch()) return Component.translatable("message.trtr.skip_hoist.no_batch");
            int missing = load();
            if (missing >= 0) {
                return Component.translatable("message.trtr.skip_hoist.short", Component.translatable("message.trtr.skip_hoist." + KINDS[missing]));
            }
        }
        if (furnace.columnMol() + moles(car) > furnace.capacityMol() + 1e-6) return Component.translatable("message.trtr.skip_hoist.full");
        if (!hasBatch()) {
            for (ItemStack stack : car) batch[BlastFurnaceBlockEntity.chargeKind(stack)] += stack.getCount();
        }
        phase = Phase.RISING;
        sound(SoundEvents.CHAIN_PLACE, 0.8F);
        setChanged();
        return null;
    }

    // ---- running

    @Override
    public double demandWatts() {
        return phase == Phase.READY ? 0 : WATTS;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return phase != Phase.READY && ratio > 0;
    }

    @Override
    protected void work(double ratio) {
        if (phase != Phase.READY) {
            int top = track();
            showCar(false);
            if (phase == Phase.RISING) {
                lift = Math.min(top, lift + ratio);
                if (lift >= top) {
                    tip();
                    phase = Phase.LOWERING;
                }
            } else {
                lift = Math.max(0, Math.min(top, lift) - ratio);
                if (lift <= 0) phase = Phase.READY;
            }
            showCar(phase != Phase.READY);
            if (ratio > 0) sound(SoundEvents.CHAIN_STEP, 0.8F);
            setChanged();
        }
        int shown = stockLine();
        if (shown != shownLevel) {
            shownLevel = shown;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** 在炉口翻倒：先矿，再焦，再熔剂。炉子装不下的留在车里。 */
    private void tip() {
        BlastFurnaceBlockEntity furnace = furnace();
        if (furnace == null) return;
        for (int kind = 0; kind < 3; kind++) {
            for (ItemStack stack : car) {
                if (BlastFurnaceBlockEntity.chargeKind(stack) == kind) furnace.charge(stack, null);
            }
        }
        car.removeIf(ItemStack::isEmpty);
        sound(SoundEvents.GRAVEL_FALL, 0.7F);
    }

    private void showCar(boolean here) {
        BlockPos pos = worldPosition.above((int) Math.floor(lift));
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof SkipTrackBlock && state.getValue(SkipTrackBlock.CAR) != here) {
            level.setBlock(pos, state.setValue(SkipTrackBlock.CAR, here), Block.UPDATE_CLIENTS);
        }
    }

    private void sound(SoundEvent sound, float pitch) {
        level.playSound(null, worldPosition.above((int) lift), sound, SoundSource.BLOCKS, 0.6F, pitch);
    }

    // ---- hands

    @Override
    public boolean wants(ItemStack held) {
        return BlastFurnaceBlockEntity.chargeKind(held) >= 0;
    }

    /** 没有样板时手里的料进料车，一摞全放；有了样板进料仓。 */
    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        BlastFurnaceBlockEntity furnace = furnace();
        String refused = furnace == null ? null : furnace.refusedFuel(held);
        if (refused != null) {
            player.displayClientMessage(Component.translatable("message.trtr.blast_furnace." + refused), true);
            return;
        }
        if (hasBatch()) {
            while (!held.isEmpty() && insertItem(held.copyWithCount(1), false)) held.consume(1, player);
        } else if (phase == Phase.READY) {
            double room = 2 * BlastFurnaceBlockEntity.LAYER_MOL - moles(car);
            int fits = (int) Math.floor(room / Math.max(1e-9, Compositions.of(held).totalMoles()) + 1e-9);
            int moved = Math.min(held.getCount(), fits);
            if (moved > 0) {
                put(car, held.copyWithCount(moved));
                held.consume(moved, player);
                setChanged();
            }
        }
        player.displayClientMessage(status(), true);
    }

    /** 空手右键：上一批料。蹲下：抹掉样板，把车里的料倒回来，重新配。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && phase == Phase.READY) {
            batch = new int[3];
            car.forEach(this::drop);
            car.clear();
            setChanged();
            player.displayClientMessage(Component.translatable("message.trtr.skip_hoist.cleared"), true);
            return;
        }
        Component refusal = command();
        player.displayClientMessage(refusal == null ? status() : refusal, true);
    }

    @Override
    public Component status() {
        if (networkRefused()) return super.status();
        if (!hasBatch()) {
            int[] loaded = new int[3];
            for (ItemStack stack : car) loaded[BlastFurnaceBlockEntity.chargeKind(stack)] += stack.getCount();
            return Component.translatable("message.trtr.skip_hoist.sample", loaded[0], loaded[1], loaded[2]);
        }
        return Component.translatable("message.trtr.skip_hoist.status",
                Component.translatable("message.trtr.skip_hoist.phase." + phase.name().toLowerCase(Locale.ROOT)),
                batch[0], batch[1], batch[2], count(bins.get(0)), count(bins.get(1)), count(bins.get(2)));
    }

    @Override
    public void dropContents() {
        car.forEach(this::drop);
        bins.forEach(bin -> bin.forEach(this::drop));
        showCar(false);
    }

    // ---- persistence

    private static ListTag write(List<ItemStack> stacks, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ItemStack stack : stacks) if (!stack.isEmpty()) list.add(stack.save(registries));
        return list;
    }

    private static void read(List<ItemStack> stacks, ListTag list, HolderLookup.Provider registries) {
        stacks.clear();
        for (Tag entry : list) ItemStack.parse(registries, entry).ifPresent(stacks::add);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        for (int kind = 0; kind < 3; kind++) tag.put(KINDS[kind], write(bins.get(kind), registries));
        tag.put("car", write(car, registries));
        tag.putIntArray("batch", batch);
        tag.putInt("phase", phase.ordinal());
        tag.putDouble("lift", lift);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (int kind = 0; kind < 3; kind++) read(bins.get(kind), tag.getList(KINDS[kind], Tag.TAG_COMPOUND), registries);
        read(car, tag.getList("car", Tag.TAG_COMPOUND), registries);
        int[] saved = tag.getIntArray("batch");
        batch = saved.length == 3 ? saved : new int[3];
        phase = Phase.values()[Math.floorMod(tag.getInt("phase"), Phase.values().length)];
        lift = tag.getDouble("lift");
    }
}
