package com.trtr.ironworks;

import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;

import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 带式输送机（docs/018 负载、固体物流）：驱动头接轴，皮带沿 FACING 方向铺过去（同向的输送机方块连成一条线，
 * 最长 64 格）；每 16 格 100 W，满速每秒 1 件。从背面的容器取料（或吃掉落在驱动头上的物品），
 * 送到线末端前方的容器，没有容器就抛出。中间的皮带段不吃功率，由驱动头统一结算。
 */
public class ConveyorBlockEntity extends MechanicalBlockEntity {
    public static final int MAX_LENGTH = 64;

    private final ItemStackHandler buffer = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private double progress;
    private int carried;

    public ConveyorBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.CONVEYOR_ENTITY.get(), pos, state);
    }

    public ItemStackHandler held() {
        return buffer;
    }

    public int carried() {
        return carried;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    private Direction facing() {
        return getBlockState().getValue(MachineBlock.FACING);
    }

    /** 这条线的长度：沿朝向数同向的输送机，自己算一格。 */
    public int length() {
        if (level == null) return 1;
        int length = 1;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        while (length < MAX_LENGTH) {
            cursor.move(facing());
            if (!level.isLoaded(cursor) || !(level.getBlockEntity(cursor) instanceof ConveyorBlockEntity next)
                    || next.facing() != facing()) {
                break;
            }
            length++;
        }
        return length;
    }

    /** 这一格是不是一条线的驱动头（背后没有同向的输送机）。 */
    public boolean isHead() {
        if (level == null) return true;
        BlockPos back = worldPosition.relative(facing().getOpposite());
        return !(level.isLoaded(back) && level.getBlockEntity(back) instanceof ConveyorBlockEntity other
                && other.facing() == facing());
    }

    private IItemHandler handlerAt(BlockPos pos, Direction side) {
        return level.isLoaded(pos) ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side) : null;
    }

    /** 从背面的容器取一件进缓冲。 */
    private boolean pull() {
        if (!buffer.getStackInSlot(0).isEmpty()) return true;
        IItemHandler source = handlerAt(worldPosition.relative(facing().getOpposite()), facing());
        if (source == null) return false;
        for (int slot = 0; slot < source.getSlots(); slot++) {
            ItemStack one = source.extractItem(slot, 1, true);
            if (one.isEmpty()) continue;
            source.extractItem(slot, 1, false);
            buffer.insertItem(0, one, false);
            return true;
        }
        return false;
    }

    /** 把缓冲里的一件送到线末端。 */
    private void deliver() {
        ItemStack moving = buffer.extractItem(0, 1, true);
        if (moving.isEmpty()) return;
        BlockPos end = worldPosition.relative(facing(), length());
        IItemHandler target = handlerAt(end, facing().getOpposite());
        if (target == null) target = handlerAt(end.below(), Direction.UP);
        if (target != null) {
            ItemStack rest = ItemHandlerHelper.insertItemStacked(target, moving, false);
            if (!rest.isEmpty()) return;
            buffer.extractItem(0, 1, false);
        } else if (level instanceof net.minecraft.server.level.ServerLevel server && com.trtr.stockpile.Piles.tip(server, end, moving)) {
            buffer.extractItem(0, 1, false); // 散料倒在地上成堆
        } else if (level.getBlockState(end).getCollisionShape(level, end).isEmpty()) {
            buffer.extractItem(0, 1, false);
            ItemEntity entity = new ItemEntity(level, end.getX() + 0.5, end.getY() + 0.25, end.getZ() + 0.5, moving);
            entity.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(entity);
        } else {
            return;
        }
        carried++;
    }

    /** 带鼓慢慢转。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        if (level == null || !isHead()) return 0;
        return pull() || !buffer.getStackInSlot(0).isEmpty() ? MechanicalPower.conveyor(length()) : 0;
    }

    @Override
    protected void work(double ratio) {
        if (!isHead() || ratio <= 0) {
            progress = 0;
            return;
        }
        pull();
        if (buffer.getStackInSlot(0).isEmpty()) {
            progress = 0;
            return;
        }
        double[] step = MechanicalPower.advance(progress, ratio, MechanicalPower.CONVEYOR_SECONDS);
        progress = step[0];
        for (int i = 0; i < (int) step[1]; i++) {
            deliver();
            pull();
        }
        setChanged();
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(Component.translatable("message.trtr.conveyor_status",
                length(), Math.round(MechanicalPower.conveyor(length())), carried), true);
    }

    public void dropContents() {
        ItemStack held = buffer.extractItem(0, 64, false);
        if (level != null && !held.isEmpty()) {
            net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                    worldPosition.getZ(), held);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("buffer", buffer.serializeNBT(registries));
        tag.putInt("carried", carried);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("buffer", Tag.TAG_COMPOUND)) buffer.deserializeNBT(registries, tag.getCompound("buffer"));
        carried = tag.getInt("carried");
    }
}
