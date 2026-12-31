package com.trtr.electric;

import java.util.Map;
import java.util.function.BiFunction;

import com.trtr.block.Reconnecting;
import com.trtr.network.ElectricNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 导线、母线：每一面一个布尔属性，只朝真正连着的邻居（{@link ElectricNetwork#links} 认的那些）伸出一段。
 * 只管外观：电网怎么连仍由方块实体决定。FACING 保留给旧存档，不再影响模型。
 */
public class ConductorBlock extends ElectricBlock implements Reconnecting {
    public static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;

    public ConductorBlock(Properties properties, Enum<?> kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, kind, shape, factory);
        BlockState bare = defaultBlockState();
        for (BooleanProperty side : SIDES.values()) {
            bare = bare.setValue(side, false);
        }
        registerDefaultState(bare);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        SIDES.values().forEach(builder::add);
    }

    /** 这一面的邻居是不是电网会连上的东西；同步灯不连网，但两根引线搭在左右的线上，也画出来。 */
    static boolean links(LevelAccessor level, BlockPos neighbourPos, Direction side) {
        BlockEntity entity = level.getBlockEntity(neighbourPos);
        if (entity instanceof SynchroscopeBlockEntity lamps) return lamps.leadsTo(side.getOpposite());
        return entity instanceof ElectricEndpoint endpoint ? endpoint.conducts() && endpoint.connects(side.getOpposite()) : entity instanceof ElectricNode;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return reconnected(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return state.setValue(SIDES.get(side), links(level, neighbourPos, side));
    }

    @Override
    public boolean unconnected(BlockState state) {
        return SIDES.values().stream().noneMatch(state::getValue);
    }

    @Override
    public BlockState reconnected(BlockState state, LevelAccessor level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            state = state.setValue(SIDES.get(side), links(level, pos.relative(side), side));
        }
        return state;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Reconnecting.repair(state, level, pos);
    }
}
