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
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** 值班工的工位：值班钟和更鼓。放下和空手右键都说出它管哪一片；右键还说谁在值。有人在值就亮着，比较器读出 15。 */
public abstract class WatchBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private final Watch.Kind kind;
    private final FacingShapes shape;

    protected WatchBlock(Watch.Kind kind, FacingShapes shape, int light, Properties properties) {
        super(properties.lightLevel(state -> RunningState.light(state, light)));
        this.kind = kind;
        this.shape = shape;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(Looks.RUNNING, false));
    }

    Watch.Kind kind() {
        return kind;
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
        return shape.get(state.getValue(FACING));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return state.getValue(Looks.RUNNING) ? 15 : 0;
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

    private void describe(ServerLevel level, BlockPos pos, Player player) {
        if (Watches.forbidden(level)) {
            player.sendSystemMessage(Component.translatable("message.trtr.watch_rule"));
            return;
        }
        Watch watch = null;
        for (Settlement settlement : SettlementData.get(level).all()) if (watch == null) watch = settlement.watch(pos);
        player.sendSystemMessage(watch != null ? Watches.line(level, watch) : Component.translatable("message.trtr.watch_empty"));
        player.sendSystemMessage(Watches.square(level, pos, kind));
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
