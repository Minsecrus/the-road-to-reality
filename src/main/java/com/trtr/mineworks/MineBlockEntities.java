package com.trtr.mineworks;

import java.util.List;

import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MineAir;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** 井巷模块的方块实体。 */
public final class MineBlockEntities {
    /** 风机：500 W 的机械负载，转着的时候给相邻的井下空间换气（满速每分钟 90%）。 */
    public static final class FanBlockEntity extends MechanicalBlockEntity {
        private double ratio;
        private long workedAt = Long.MIN_VALUE / 2;

        public FanBlockEntity(BlockPos pos, BlockState state) {
            super(MineWorksModule.MINE_FAN_ENTITY.get(), pos, state);
        }

        @Override
        public boolean connects(Direction side, MechanicalBlockEntity other) {
            return super.connects(side, other) && !other.isReciprocating();
        }

        /** 木叶风扇，水轮和牲口带的。 */
        @Override
        public double ratedSpeed() {
            return com.trtr.process.Shafting.MILL;
        }

        @Override
        public double demandWatts() {
            return MineAir.FAN_WATTS;
        }

        /** 风的阻力随转速平方涨，慢转几乎不吃力。 */
        @Override
        public com.trtr.network.TorqueCurve resistance() {
            return com.trtr.network.TorqueCurve.fan(MineAir.FAN_WATTS / ratedSpeed(), ratedSpeed());
        }

        @Override
        protected void work(double ratio) {
            this.ratio = ratio;
            this.workedAt = level.getGameTime();
        }

        /** 此刻的出力比例：上次结算在两秒以内才算。 */
        public double blowing() {
            return level != null && level.getGameTime() - workedAt <= 40 ? ratio : 0;
        }

        @Override
        public void useEmpty(Player player) {
            player.displayClientMessage(Component.translatable("message.trtr.mine_fan_status",
                    watts(MineAir.FAN_WATTS), watts(blowing() * MineAir.FAN_EXCHANGE * 100), status()), true);
        }
    }

    /** 溜槽：一格缓冲，每半秒往下送至多 8 件。 */
    public static final class ChuteBlockEntity extends BlockEntity {
        public static final int INTERVAL = 10;
        public static final int ITEMS_PER_STEP = 8;

        private final ItemStackHandler buffer = new ItemStackHandler(1) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };

        public ChuteBlockEntity(BlockPos pos, BlockState state) {
            super(MineWorksModule.ORE_CHUTE_ENTITY.get(), pos, state);
        }

        public ItemStackHandler buffer() {
            return buffer;
        }

        private IItemHandler handlerAt(BlockPos pos, Direction side) {
            return level.isLoaded(pos) ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side) : null;
        }

        /** 接住落在槽里的东西，再把缓冲里的料往下送一步。 */
        public void serverStep() {
            if (level == null || level.isClientSide()) return;
            List<ItemEntity> fallen = level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(worldPosition).expandTowards(0, 0.5, 0), ItemEntity::isAlive);
            for (ItemEntity entity : fallen) {
                ItemStack rest = buffer.insertItem(0, entity.getItem().copy(), false);
                if (rest.isEmpty()) {
                    entity.discard();
                } else {
                    entity.setItem(rest);
                }
            }
            ItemStack moving = buffer.extractItem(0, ITEMS_PER_STEP, true);
            if (moving.isEmpty()) return;
            Direction facing = getBlockState().getValue(MineBlocks.ChuteBlock.FACING);
            BlockPos forward = worldPosition.relative(facing);
            IItemHandler target = handlerAt(forward.below(), Direction.UP);
            if (target == null && !(level.getBlockState(forward).getBlock() instanceof MineBlocks.ChuteBlock)) {
                target = handlerAt(forward, facing.getOpposite());
            }
            if (target == null) target = handlerAt(worldPosition.below(), Direction.UP);
            if (target != null) {
                ItemStack rest = ItemHandlerHelper.insertItemStacked(target, moving, false);
                buffer.extractItem(0, moving.getCount() - rest.getCount(), false);
            } else if (level instanceof net.minecraft.server.level.ServerLevel server
                    && !(level.getBlockState(forward).getBlock() instanceof MineBlocks.ChuteBlock)
                    && com.trtr.stockpile.Piles.tip(server, forward, moving)) {
                buffer.extractItem(0, moving.getCount(), false); // 散料倒在槽口下面成堆
            } else if (level.getBlockState(forward).getCollisionShape(level, forward).isEmpty()) {
                buffer.extractItem(0, moving.getCount(), false);
                ItemEntity entity = new ItemEntity(level, forward.getX() + 0.5, forward.getY() + 0.25, forward.getZ() + 0.5, moving);
                entity.setDeltaMovement(Vec3.ZERO);
                level.addFreshEntity(entity);
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("buffer", buffer.serializeNBT(registries));
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            if (tag.contains("buffer", Tag.TAG_COMPOUND)) buffer.deserializeNBT(registries, tag.getCompound("buffer"));
        }
    }

    /** 手推车：18 格。拆下来时货跟着物品走（容器组件），放下时装回来。 */
    public static final class WheelbarrowBlockEntity extends BlockEntity {
        public static final int SLOTS = 18;

        private final SimpleContainer container = new SimpleContainer(SLOTS);
        private final IItemHandler handler = new InvWrapper(container);

        public WheelbarrowBlockEntity(BlockPos pos, BlockState state) {
            super(MineWorksModule.WHEELBARROW_ENTITY.get(), pos, state);
            container.addListener(changed -> setChanged());
        }

        public SimpleContainer container() {
            return container;
        }

        public IItemHandler handler() {
            return handler;
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            net.minecraft.world.ContainerHelper.saveAllItems(tag, container.getItems(), registries);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            container.getItems().clear();
            net.minecraft.world.ContainerHelper.loadAllItems(tag, container.getItems(), registries);
        }

        @Override
        protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
            super.applyImplicitComponents(input);
            input.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(container.getItems());
        }

        @Override
        protected void collectImplicitComponents(DataComponentMap.Builder builder) {
            super.collectImplicitComponents(builder);
            builder.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(container.getItems()));
        }

        @Override
        @SuppressWarnings("deprecation")
        public void removeComponentsFromTag(CompoundTag tag) {
            tag.remove("Items");
        }
    }

    private MineBlockEntities() {}
}
