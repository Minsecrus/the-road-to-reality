package com.trtr.dressing;

import java.util.ArrayList;
import java.util.List;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.Dressing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * 溜槽（docs/019 重选：重矿物留 92%，轻矿物留 20%；连续，无人值守，定时清理横档）。
 * 一条槽由同向相接的几节组成，状态都在槽头那一节：进料、横档里攒下的精矿。
 * 槽头的上方或后方要有流水；每 2 秒过一份料，精矿留在横档里，尾矿从槽尾冲出去
 * （槽尾外面或其下方有容器就进容器）。横档攒满以后新来的料整份冲成尾矿，所以要定时来清。
 * 不足三节的槽拦不住表列那么多（{@link Dressing#sluiceEfficiency}）。
 */
public class SluiceBlockEntity extends BlockEntity implements IItemHandler {
    public static final int MAX_LENGTH = 16;
    /** 过一份料的秒数。 */
    public static final int SECONDS_PER_PORTION = 2;
    /** 每节横档装得下的精矿份数。 */
    public static final int RIFFLE_CAPACITY = 8;

    private ItemStack input = ItemStack.EMPTY;
    private final List<ItemStack> riffles = new ArrayList<>();
    private int progress;

    public SluiceBlockEntity(BlockPos pos, BlockState state) {
        super(DressingModule.SLUICE_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SluiceBlockEntity entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), 20) == 0) {
            long sample = com.trtr.integration.StepProbe.enter();
            entity.stepSecond();
            com.trtr.integration.StepProbe.exit(entity, sample);
        }
    }

    private Direction facing() {
        return getBlockState().getValue(SluiceBlock.FACING);
    }

    private SluiceBlockEntity segmentAt(BlockPos pos) {
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof SluiceBlockEntity other
                && other.getBlockState().getBlock() instanceof SluiceBlock && other.facing() == facing() ? other : null;
    }

    /** 这条槽从槽头到槽尾的各节。 */
    public List<SluiceBlockEntity> run() {
        SluiceBlockEntity head = this;
        for (int i = 0; i < MAX_LENGTH; i++) {
            SluiceBlockEntity upstream = head.segmentAt(head.worldPosition.relative(facing().getOpposite()));
            if (upstream == null) break;
            head = upstream;
        }
        List<SluiceBlockEntity> segments = new ArrayList<>();
        for (SluiceBlockEntity cursor = head; cursor != null && segments.size() < MAX_LENGTH;
                cursor = cursor.segmentAt(cursor.worldPosition.relative(facing()))) {
            segments.add(cursor);
        }
        return segments;
    }

    public SluiceBlockEntity head() {
        return run().getFirst();
    }

    public int length() {
        return run().size();
    }

    public ItemStack input() {
        return input;
    }

    /** 这一节存着的精矿（平时只有槽头有）。 */
    public List<ItemStack> riffles() {
        return riffles;
    }

    public int riffleLoad() {
        return riffles.stream().mapToInt(ItemStack::getCount).sum();
    }

    /** 一条尺把宽的槽，水深几厘米，一秒要过十升水，带得动砂、带不动重矿物。 */
    public static final double WATER_MB = com.trtr.process.WaterScale.mbPerSecond(0.01);

    /** 槽头引得到的水：上方或后方那一格，取得到至少半槽的才算。 */
    private BlockPos headWater(ServerLevel server, List<SluiceBlockEntity> run) {
        BlockPos headPos = run.getFirst().worldPosition;
        for (BlockPos at : new BlockPos[] {headPos.above(), headPos.relative(facing().getOpposite())}) {
            if (level.isLoaded(at) && level.getFluidState(at).is(FluidTags.WATER)
                    && com.trtr.water.Waters.reserve(server, at, WATER_MB, headPos) >= WATER_MB / 2) return at;
        }
        return null;
    }

    /** 槽头有水，而且水从槽尾流得出去。 */
    public boolean hasFlow() {
        if (!(level instanceof ServerLevel server)) return false;
        List<SluiceBlockEntity> run = run();
        return com.trtr.water.Waters.room(server, run.getLast().worldPosition.relative(facing())) > WATER_MB / 2 && headWater(server, run) != null;
    }

    /** 一步 = 一秒。测试直接调用它。 */
    public void stepSecond() {
        if (level == null || level.isClientSide()) return;
        List<SluiceBlockEntity> run = run();
        SluiceBlockEntity head = run.getFirst();
        if (head != this) {
            // 上游又接了一节：把存货交给新的槽头。
            if (!riffles.isEmpty()) {
                riffles.forEach(head::store);
                riffles.clear();
                setChanged();
            }
            if (!input.isEmpty()) {
                input = head.insertItem(0, input, false);
                if (!input.isEmpty()) {
                    Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 0.6, worldPosition.getZ(), input);
                    input = ItemStack.EMPTY;
                }
                setChanged();
            }
            progress = 0;
            return;
        }
        if (input.isEmpty() || !hasFlow()) {
            progress = 0;
            return;
        }
        if (level instanceof ServerLevel server && headWater(server, run) instanceof BlockPos water) {
            com.trtr.water.Waters.release(server, run.getLast().worldPosition.relative(facing()),
                    com.trtr.water.Waters.draw(server, water, WATER_MB, worldPosition), worldPosition);
        }
        if (++progress < SECONDS_PER_PORTION) {
            return;
        }
        progress = 0;
        ItemStack portion = input.split(1);
        if (input.isEmpty()) input = ItemStack.EMPTY;
        Dressing.Feed feed = Grains.feed(portion);
        BlockPos outlet = run.getLast().worldPosition.relative(facing());
        if (riffleLoad() >= RIFFLE_CAPACITY * run.size()) {
            // 横档满了：什么也拦不住。
            discharge(Grains.tailings(feed.ore(), feed.grain()), outlet);
        } else {
            Dressing.Split split = Dressing.gravity(feed, Dressing.Gravity.SLUICE, Dressing.DEFAULT_CUT,
                    Dressing.sluiceEfficiency(run.size()));
            store(Grains.concentrate(split.concentrate(), feed.grain()));
            discharge(Grains.tailings(split.tailings(), feed.grain()), outlet);
        }
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SPLASH, outlet.getX() + 0.5, outlet.getY() + 0.5, outlet.getZ() + 0.5,
                    4, 0.2, 0.05, 0.2, 0.02);
        }
        setChanged();
    }

    private void store(ItemStack stack) {
        if (stack.isEmpty()) return;
        for (ItemStack held : riffles) {
            if (ItemStack.isSameItemSameComponents(held, stack) && held.getCount() + stack.getCount() <= held.getMaxStackSize()) {
                held.grow(stack.getCount());
                setChanged();
                return;
            }
        }
        riffles.add(stack.copy());
        setChanged();
    }

    /** 尾矿的去处（尾矿池、河）：收下一些，返回没收下的。环境模块登记。 */
    public interface TailingsSink {
        ItemStack accept(Level level, BlockPos outlet, ItemStack tailings);
    }

    private static final List<TailingsSink> TAILINGS_SINKS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerTailingsSink(TailingsSink sink) {
        TAILINGS_SINKS.add(sink);
    }

    /** 尾矿出槽：槽尾外面或其下方有尾矿池、容器就进去，对着水就被冲走（记污染），否则落在槽尾外。 */
    private void discharge(ItemStack tailings, BlockPos outlet) {
        if (tailings.isEmpty()) return;
        ItemStack rest = tailings;
        for (TailingsSink sink : TAILINGS_SINKS) {
            rest = sink.accept(level, outlet, rest);
            if (rest.isEmpty()) return;
        }
        for (BlockPos target : new BlockPos[] {outlet, outlet.below()}) {
            IItemHandler container = level.getCapability(Capabilities.ItemHandler.BLOCK, target, Direction.UP);
            if (container != null) {
                rest = ItemHandlerHelper.insertItemStacked(container, rest, false);
                if (rest.isEmpty()) return;
            }
        }
        ItemEntity entity = new ItemEntity(level, outlet.getX() + 0.5, outlet.getY() + 0.25, outlet.getZ() + 0.5, rest);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    /** 右键投料：进槽头。 */
    public void feed(Player player, ItemStack held) {
        ItemStack rest = head().insertItem(0, held, false);
        if (rest.getCount() == held.getCount()) {
            player.displayClientMessage(Component.translatable("message.trtr.processor_full"), true);
        } else {
            held.setCount(rest.getCount());
        }
    }

    /** 空手清理横档：整条槽攒下的精矿都交给玩家；没有就报状态。 */
    public void cleanOut(Player player) {
        List<SluiceBlockEntity> run = run();
        int taken = 0;
        for (SluiceBlockEntity segment : run) {
            for (ItemStack stack : segment.riffles) {
                taken += stack.getCount();
                KnappingMenu.give(player, stack);
            }
            segment.riffles.clear();
            segment.setChanged();
        }
        if (taken > 0) {
            player.displayClientMessage(Component.translatable("message.trtr.sluice_cleaned", taken), true);
        } else {
            player.displayClientMessage(Component.translatable(
                    hasFlow() ? "message.trtr.sluice_running" : "message.trtr.sluice_dry",
                    run.size(), run.getFirst().input.getCount()), true);
        }
    }

    public void dropContents() {
        if (level == null) return;
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), input);
        for (ItemStack stack : riffles) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
        input = ItemStack.EMPTY;
        riffles.clear();
    }

    // —— IItemHandler：只有一个进料格，接漏斗；任何一节都转给槽头 ——

    @Override
    public int getSlots() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return head().input;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        SluiceBlockEntity head = head();
        if (head != this) return head.insertItem(slot, stack, simulate);
        if (slot != 0 || stack.isEmpty() || !Grains.isMaterial(stack)) return stack;
        if (!input.isEmpty() && !ItemStack.isSameItemSameComponents(input, stack)) return stack;
        int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - input.getCount());
        if (moved <= 0) return stack;
        if (!simulate) {
            if (input.isEmpty()) input = stack.copyWithCount(moved); else input.grow(moved);
            setChanged();
        }
        return stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == 0 && Grains.isMaterial(stack);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        ListTag list = new ListTag();
        for (ItemStack stack : riffles) {
            if (!stack.isEmpty()) list.add(stack.save(registries));
        }
        tag.put("riffles", list);
        tag.putInt("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = DressingMachineBlockEntity.read(tag, "input", registries);
        riffles.clear();
        ListTag list = tag.getList("riffles", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(registries, list.getCompound(i));
            if (!stack.isEmpty()) riffles.add(stack);
        }
        progress = tag.getInt("progress");
    }
}
