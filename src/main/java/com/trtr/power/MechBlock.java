package com.trtr.power;

import java.util.List;
import java.util.function.BiFunction;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 机械部件方块的基类。方块决定几何（哪几面能接）和损耗，方块实体决定行为。
 * 机械件不逐刻运行：由所在网络每秒结算时驱动。
 */
public abstract class MechBlock extends Block implements EntityBlock {
    private final BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory;

    protected MechBlock(Properties properties, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties);
        this.factory = factory;
        registerDefaultState(defaultBlockState().setValue(com.trtr.block.RunningState.RUNNING, false));
    }

    /** 每个机械件都有“在转”这个外观属性：所在网络每秒结算时由方块实体对上，只在变化时写。 */
    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(com.trtr.block.RunningState.RUNNING);
    }

    /** 这一面有没有传动接口。 */
    public abstract boolean connects(BlockState state, Direction side);

    /** 功率经过这个部件损失的比例：齿轮、皮带轮。 */
    public double loss() {
        return 0;
    }

    /** 轴承的摩擦扭矩，N·m。 */
    public double drag() {
        return Shafting.MACHINE_DRAG;
    }

    /** 转动惯量，kg·m²。 */
    public double inertia() {
        return Shafting.MACHINE_INERTIA;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return factory.apply(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MechanicalBlockEntity entity
                && !entity.ensureJoined() && entity.networkRefused() && placer instanceof Player player) {
            player.displayClientMessage(entity.status(), true);
        }
        Journal.Worn worn = stack.get(PowerModule.WORN.get());
        if (worn != null && !level.isClientSide() && level.getBlockEntity(pos) instanceof MechanicalBlockEntity entity) {
            entity.journal().restore(worn);
        }
    }

    /** 拆下来的机器带着自己那副轴承：磨了多少、油还有多少、换过什么瓦。 */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MechanicalBlockEntity entity) {
            Journal.Worn worn = entity.journal().worn();
            for (ItemStack drop : drops) {
                if (worn != null && drop.is(asItem())) drop.set(PowerModule.WORN.get(), worn);
            }
        }
        return drops;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof MechanicalBlockEntity entity)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // A file or a bushing in hand is for the machine's own bearing; what the bearing has no use for may still be its work.
        boolean bearings = com.trtr.fit.FitModule.isFile(stack) || com.trtr.fit.Parts.feature(stack) == com.trtr.fit.Parts.Feature.SEAT;
        if (bearings && !level.isClientSide()) {
            net.minecraft.network.chat.Component done = com.trtr.fit.FitModule.mend(entity, player, hand, stack);
            if (done != null) {
                player.displayClientMessage(done, true);
                return ItemInteractionResult.CONSUME;
            }
        }
        if (!entity.wants(stack)) {
            if (entity.packs(stack)) {
                if (!level.isClientSide()) player.displayClientMessage(entity.repack(player, stack), true);
                return ItemInteractionResult.sidedSuccess(level.isClientSide());
            }
            if (!entity.journal().serves(stack)) {
                return bearings ? ItemInteractionResult.sidedSuccess(level.isClientSide()) : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide()) player.displayClientMessage(entity.journal().service(player, stack, hit.getDirection()), true);
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (!level.isClientSide()) {
            entity.use(player, hand, stack);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS; // holding something else: let it be placed against the machine
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof MechanicalBlockEntity entity) {
            entity.ensureJoined();
            entity.useEmpty(player);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MechanicalBlockEntity entity) {
            entity.dropContents();
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（见 {@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
