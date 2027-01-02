package com.trtr.handwork;

import com.mojang.serialization.MapCodec;
import com.trtr.block.FacingShapes;
import com.trtr.block.Looks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 劈柴墩（docs/055 第 41 条）：一段粗木墩，把一摞原木放上去拿斧头连续劈，劈好的湿木柴堆在一旁，
 * 收工空手一次抱走一捆柴；斧头照常磨损、照常费力气。
 */
public class ChoppingBlockBlock extends HandworkBlock implements Looks.Source {
    public static final MapCodec<ChoppingBlockBlock> CODEC = simpleCodec(ChoppingBlockBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 墩顶的原木：0 空着，1 整段竖着，2 劈开一缝，3 劈开大半。 */
    public static final IntegerProperty LOG = IntegerProperty.create("log", 0, HandWork.PARTS);
    /** 旁边还有等劈的原木；另一侧有劈好的柴捆。 */
    public static final BooleanProperty WAITING = BooleanProperty.create("waiting");
    public static final BooleanProperty SPLIT = BooleanProperty.create("split");

    private static final FacingShapes[] SHAPES = new FacingShapes[8];
    private static final FacingShapes TOP_SPOT = FacingShapes.of(Block.box(4, 10, 4, 12, 16, 12));
    private static final FacingShapes BUNDLE_SPOT = FacingShapes.of(Block.box(0, 0, 2, 3.5, 4.2, 14));

    static {
        VoxelShape base = Block.box(3.5, 0, 3.5, 12.5, 10, 12.5);
        VoxelShape log = Block.box(4.5, 10, 4.5, 11.5, 16, 11.5);
        VoxelShape waitPile = Block.box(12.8, 0, 2, 15.8, 3.2, 14);
        VoxelShape splitPile = Block.box(0.2, 0, 2.5, 3.2, 3.8, 13.5);
        for (int mask = 0; mask < 8; mask++) {
            VoxelShape shape = base;
            if ((mask & 1) != 0) shape = Shapes.or(shape, log);
            if ((mask & 2) != 0) shape = Shapes.or(shape, waitPile);
            if ((mask & 4) != 0) shape = Shapes.or(shape, splitPile);
            SHAPES[mask] = FacingShapes.of(shape);
        }
    }

    public ChoppingBlockBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LOG, 0)
                .setValue(WAITING, false).setValue(SPLIT, false));
    }

    @Override
    protected MapCodec<ChoppingBlockBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LOG, WAITING, SPLIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public HandWork work() {
        return HandWork.CHOP;
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        HandworkBlockEntity bench = (HandworkBlockEntity) entity;
        int logs = bench.raw().stream().mapToInt(ItemStack::getCount).sum();
        int stage = logs == 0 ? 0 : Math.min(HandWork.PARTS, Integer.bitCount(bench.worked()) + 1);
        return state.setValue(LOG, stage).setValue(WAITING, logs > 1).setValue(SPLIT, !bench.done().isEmpty());
    }

    @Override
    VoxelShape spot(BlockState state, HandworkBlockEntity bench, HandworkBlockEntity.Act act, @Nullable Vec3 aim) {
        Direction facing = state.getValue(FACING);
        return act == HandworkBlockEntity.Act.TAKE ? BUNDLE_SPOT.get(facing) : TOP_SPOT.get(facing);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = (state.getValue(LOG) > 0 ? 1 : 0) | (state.getValue(WAITING) ? 2 : 0) | (state.getValue(SPLIT) ? 4 : 0);
        return SHAPES[mask].get(state.getValue(FACING));
    }
}
