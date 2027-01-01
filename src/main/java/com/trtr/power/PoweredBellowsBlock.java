package com.trtr.power;

import com.trtr.block.Bellows;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 架着摇梁的皮风箱：凸轮轴在侧面顶摇梁，一圈压一下。轴没转时照样能用手压，空手潜行右键照样转向。 */
public class PoweredBellowsBlock extends MachineBlock implements Bellows {
    public PoweredBellowsBlock(Properties properties, VoxelShape shape) {
        super(properties, shape, PoweredBellowsBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(BAG, Bag.FULL).setValue(JOINED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BAG, JOINED);
    }

    @Override
    public int beat(BlockState state, Bag bag) {
        return bag == Bag.FULL ? 0 : STROKE_TICKS / Bag.values().length;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placed(defaultBlockState(), context);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return side == state.getValue(MachineBlock.FACING) ? reconnected(state, level, pos) : state;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
        super.onPlace(state, level, pos, before, moved);
        Bellows.settle(state, level, pos, before);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Bellows.breathe(state, level, pos);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) {
            return super.useWithoutItem(state, level, pos, player, hit);
        }
        if (!level.isClientSide()) Bellows.turn(level, pos, state);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
