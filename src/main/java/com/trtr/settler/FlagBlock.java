package com.trtr.settler;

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

/**
 * 旗（docs/021 五）：一根杆子一块布。仓库旗把周围的容器划作仓库（{@link Store}）：插在聚落里归那个聚落，
 * 插在外面归插旗的人管得了的最近一个聚落。空手右键说出它归谁，还没记下的顺便记下；
 * 采集旗、田旗、林旗、柴堆场旗是工位，朝向是放下时玩家面对的方向（柴堆场旗用它决定柴堆的位置）。
 */
public class FlagBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = Block.box(6, 0, 6, 10, 16, 10);

    public FlagBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (level instanceof ServerLevel server && state.is(SettlerModule.STORAGE_FLAG.get()) && !oldState.is(this)) {
            SettlementData data = SettlementData.get(server);
            if (data.at(pos) != null) data.claimStorage(pos, data.at(pos));
        }
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel server && placer instanceof Player player && state.is(SettlerModule.STORAGE_FLAG.get())) {
            player.displayClientMessage(storage(server, pos, player), true);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!state.is(SettlerModule.STORAGE_FLAG.get()) || !player.getMainHandItem().isEmpty()) return super.useWithoutItem(state, level, pos, player, hit);
        if (level instanceof ServerLevel server) player.displayClientMessage(storage(server, pos, player), true);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 这面仓库旗是什么仓库。还没归谁的，归它所在的聚落，在外面就归 player 管得了的最近一个。 */
    private static Component storage(ServerLevel level, BlockPos pos, Player player) {
        SettlementData data = SettlementData.get(level);
        Settlement owner = data.ofStorage(pos);
        if (owner == null) {
            owner = data.at(pos) != null ? data.at(pos) : data.nearestManaged(pos, player);
            if (owner == null) return Component.translatable("message.trtr.storage_nobody");
            data.claimStorage(pos, owner);
        }
        return Component.translatable(owner.contains(pos) ? "message.trtr.storage_home" : "message.trtr.storage_site", owner.center().getX(), owner.center().getZ());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (level instanceof ServerLevel server && state.is(SettlerModule.STORAGE_FLAG.get()) && !newState.is(this)) {
            for (Settlement settlement : SettlementData.get(server).all()) {
                settlement.removeStorage(pos);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
