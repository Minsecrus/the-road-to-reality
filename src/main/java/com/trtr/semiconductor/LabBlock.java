package com.trtr.semiconductor;

import java.util.function.BiFunction;

import com.trtr.block.Looks;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricNetwork;
import com.trtr.synthesis.RunningSynthesisBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 半导体工段的设备：接电，FACING 是背着玩家的那一面（出气口）。{@code fitted} 是里面有没有东西：料瓶、晶体、晶圆。
 */
public class LabBlock extends RunningSynthesisBlock {
    private final VoxelShape shape;

    public LabBlock(Properties properties, VoxelShape shape, int light, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, factory, light);
        this.shape = shape;
        registerDefaultState(defaultBlockState().setValue(Looks.FITTED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Looks.FITTED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ElectricEndpoint endpoint) endpoint.ensureElectricJoined();
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, neighbour, from, moved);
        if (level.isClientSide()) return;
        ElectricNetwork.forget(level, from);
        if (level.getBlockEntity(pos) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player.getMainHandItem().isEmpty() && level.getBlockEntity(pos) instanceof LabBlockEntity entity
                && entity.touch(player, hit)) {
            entity.setChanged();
            entity.showState();
            return InteractionResult.CONSUME;
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LabBlockEntity entity ? entity.analogSignal() : 0;
    }
}
