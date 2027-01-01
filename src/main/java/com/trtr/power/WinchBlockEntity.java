package com.trtr.power;

import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * 提升机（docs/018 负载、固体物流）：每 10 格 300 W，满速每 2 秒提 1 件。
 * 架在竖井口：从正下方井底的容器（箱、桶、筐）里取物，提上来放进卸料口（FACING 一侧）的容器，
 * 那里没有容器就抛在地上。井筒中间不能有东西挡着。
 */
public class WinchBlockEntity extends MechanicalBlockEntity {
    public static final int MAX_DEPTH = 64;

    private double progress;
    private int lifted;

    public WinchBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.WINCH_ENTITY.get(), pos, state);
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    /** 提上来的件数。 */
    public int lifted() {
        return lifted;
    }

    /** 井底容器的位置；没有返回 null。 */
    public BlockPos bottom() {
        if (level == null) return null;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        for (int depth = 1; depth <= MAX_DEPTH; depth++) {
            cursor.move(0, -1, 0);
            if (!level.isLoaded(cursor)) return null;
            if (level.getCapability(Capabilities.ItemHandler.BLOCK, cursor, Direction.UP) != null) return cursor.immutable();
            if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) return null;
        }
        return null;
    }

    public int height() {
        BlockPos bottom = bottom();
        return bottom == null ? 0 : worldPosition.getY() - bottom.getY();
    }

    private Direction facing() {
        return getBlockState().getValue(MachineBlock.FACING);
    }

    private IItemHandler destination() {
        BlockPos out = worldPosition.relative(facing());
        return level.isLoaded(out) ? level.getCapability(Capabilities.ItemHandler.BLOCK, out, facing().getOpposite()) : null;
    }

    /** 提一件上来；simulate 为真时只看下一件提的是什么。没有可提的返回空。 */
    private ItemStack lift(boolean simulate) {
        BlockPos bottom = bottom();
        if (bottom == null) return ItemStack.EMPTY;
        IItemHandler source = level.getCapability(Capabilities.ItemHandler.BLOCK, bottom, Direction.UP);
        if (source == null) return ItemStack.EMPTY;
        IItemHandler destination = destination();
        for (int slot = 0; slot < source.getSlots(); slot++) {
            ItemStack one = source.extractItem(slot, 1, true);
            if (one.isEmpty()) continue;
            if (destination != null && !ItemHandlerHelper.insertItemStacked(destination, one, true).isEmpty()) continue;
            if (simulate) return one;
            one = source.extractItem(slot, 1, false);
            if (destination != null) {
                ItemHandlerHelper.insertItemStacked(destination, one, false);
            } else {
                BlockPos out = worldPosition.relative(facing());
                ItemEntity entity = new ItemEntity(level, out.getX() + 0.5, out.getY() + 0.25, out.getZ() + 0.5, one);
                entity.setDeltaMovement(Vec3.ZERO);
                level.addFreshEntity(entity);
            }
            return one;
        }
        return ItemStack.EMPTY;
    }

    /** 把 one 提到井口要多少功率。 */
    private double watts(ItemStack one) {
        return MechanicalPower.hoist(height(), com.trtr.component.Weights.kgEach(one));
    }

    /** 绳鼓慢慢卷。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        ItemStack next = level == null ? ItemStack.EMPTY : lift(true);
        return next.isEmpty() ? 0 : watts(next);
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || lift(true).isEmpty()) {
            progress = 0;
            return;
        }
        double[] step = MechanicalPower.advance(progress, ratio, MechanicalPower.HOIST_SECONDS);
        progress = step[0];
        for (int i = 0; i < (int) step[1]; i++) {
            if (!lift(false).isEmpty()) {
                lifted++;
                level.playSound(null, worldPosition, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.4F, 0.8F);
            }
        }
        setChanged();
    }

    @Override
    public void useEmpty(Player player) {
        int height = height();
        player.displayClientMessage(height == 0 ? Component.translatable("message.trtr.winch_no_container")
                : Component.translatable("message.trtr.winch_status", height, watts(watts(lift(true))), status()), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        progress = tag.getDouble("progress");
    }
}
