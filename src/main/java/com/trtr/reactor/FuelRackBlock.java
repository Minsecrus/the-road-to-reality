package com.trtr.reactor;

import com.trtr.block.Looks;
import com.trtr.ironworks.DeviceBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 燃料架和干式罐的方块：能泡在水里；GLOW：新出堆的棒在水里发蓝光（带电粒子跑得比水里的光快）。 */
public class FuelRackBlock extends DeviceBlock implements SimpleWaterloggedBlock, Looks.Source {
    public static final BooleanProperty GLOW = BooleanProperty.create("glow");
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public FuelRackBlock(Properties properties, VoxelShape shape) {
        super(properties, shape, FuelRackBlockEntity::new, true);
        registerDefaultState(defaultBlockState().setValue(GLOW, false).setValue(WATERLOGGED, false).setValue(Looks.FILL, 0));
    }

    @Override
    protected void looks(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GLOW, WATERLOGGED, Looks.FILL);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof FuelRackBlockEntity rack ? state.setValue(Looks.FILL, Looks.fill(rack.slugs().size(), rack.capacity())) : state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(WATERLOGGED, context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER);
    }

    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.core.Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos from) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, side, other, level, pos, from);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    /** 罐连着里面的棒一起搬走。 */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        ItemStack self = new ItemStack(this);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof FuelRackBlockEntity rack && rack.cask()) self.applyComponents(rack.collectComponents());
        return List.of(self);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
