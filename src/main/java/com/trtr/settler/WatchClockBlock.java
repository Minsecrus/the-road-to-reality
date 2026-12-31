package com.trtr.settler;

import com.trtr.block.FacingShapes;
import com.trtr.block.Looks;
import com.trtr.block.RunningState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** 值班钟：值班工的工位。放下和空手右键都说出它管哪一片；右键还说谁在值，顶上的灯亮着就是有人。 */
public class WatchClockBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final FacingShapes SHAPE = FacingShapes.of(Shapes.or(Block.box(3, 0, 8, 13, 14, 16), Block.box(6, 14, 10, 10, 16, 14)));

    public WatchClockBlock(Properties properties) {
        super(properties.lightLevel(state -> RunningState.light(state, 7)));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(Looks.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, Looks.RUNNING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE.get(state.getValue(FACING));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel server && placer instanceof Player player) describe(server, pos, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) describe(server, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static void describe(ServerLevel level, BlockPos pos, Player player) {
        Watch watch = null;
        for (Settlement settlement : SettlementData.get(level).all()) if (watch == null) watch = settlement.watch(pos);
        if (watch != null || Watches.radius(level) == 0) {
            player.sendSystemMessage(watch != null ? Watches.line(level, watch) : Component.translatable("message.trtr.watch_rule"));
        } else {
            player.sendSystemMessage(Component.translatable("message.trtr.watch_empty"));
        }
        if (Watches.radius(level) > 0) player.sendSystemMessage(Watches.square(level, pos));
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (level instanceof ServerLevel server && !newState.is(this)) {
            for (Settlement settlement : SettlementData.get(server).all()) {
                Watch watch = settlement.watch(pos);
                if (watch != null) settlement.removeWatch(watch);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
