package com.trtr.dressing;

import com.trtr.block.FacingShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 电磁选机（docs/019 磁选）：右键投料，空手取货。通电才转；电网落地前用红石信号代替。 */
public class MagneticSeparatorBlock extends Block implements EntityBlock {
    /** 两个出料口的一面，放下时朝着玩家。 */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final FacingShapes SHAPES = FacingShapes.of(Shapes.or(Block.box(0, 0, 2, 16, 11, 14),
            Block.box(1.4, 11, 2.6, 14.6, 16, 13.4), Block.box(2, 1.5, 0, 14, 4, 2)));

    public MagneticSeparatorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(com.trtr.block.RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, com.trtr.block.RunningState.RUNNING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        java.util.List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof MagneticSeparatorBlockEntity magnet) magnet.skin().drop(drops, this);
        return drops;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MagneticSeparatorBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != DressingModule.MAGNETIC_SEPARATOR_ENTITY.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<MagneticSeparatorBlockEntity>) MagneticSeparatorBlockEntity::serverTick;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MagneticSeparatorBlockEntity magnet && magnet.skin().rewound(level, pos, player, stack)) return ItemInteractionResult.CONSUME;
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof MagneticSeparatorBlockEntity separator)
                || !separator.accepts(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            separator.feed(player, stack);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MagneticSeparatorBlockEntity separator) {
            separator.takeOut(player);
            if (!separator.working()) player.displayClientMessage(separator.skin().needsWire(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MagneticSeparatorBlockEntity separator) {
            separator.dropContents();
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
