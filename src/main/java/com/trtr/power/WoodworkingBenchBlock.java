package com.trtr.power;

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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 木工台（docs/013 木工与机械件；docs/008 工序台谱系的第一台）。
 * 空手右键翻样板（潜行往回翻），手里拿着任意材料右键按当前样板做一件，材料从背包里扣。
 */
public class WoodworkingBenchBlock extends Block implements EntityBlock {
    /** 装台钳的一面，放下时朝着玩家。 */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final FacingShapes SHAPES = FacingShapes.of(Shapes.or(Block.box(0, 13, 0, 16, 16, 16),
            Block.box(1, 0, 1, 4, 13, 4), Block.box(12, 0, 1, 15, 13, 4), Block.box(1, 0, 12, 4, 13, 15),
            Block.box(12, 0, 12, 15, 13, 15), Block.box(1.5, 2.5, 4, 14.5, 6.5, 12)));

    public WoodworkingBenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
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
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WoodworkingBenchBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || hand != InteractionHand.MAIN_HAND) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof WoodworkingBenchBlockEntity bench) {
            // 木工工具先挂到台子上（这一种还空着的话），否则按样板做一件
            if (!bench.hang(stack)) bench.craft(player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof WoodworkingBenchBlockEntity bench) {
            bench.cycle(player.isShiftKeyDown() ? -1 : 1);
            player.displayClientMessage(bench.describe(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 拆台子：挂着的工具掉出来。 */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof WoodworkingBenchBlockEntity bench) {
            bench.takeTools().forEach(tool -> Block.popResource(level, pos, tool));
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
