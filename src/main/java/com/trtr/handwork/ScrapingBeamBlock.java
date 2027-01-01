package com.trtr.handwork;

import java.util.EnumMap;
import java.util.Map;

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
 * 刮皮桩（docs/055 第 36 条）：斜架着的半爿去皮圆木，真实的生皮作坊从古用到今。皮搭在上面，肉面朝外，拿刮刀刮；
 * 刮哪里哪里露出干净皮面。没刮的皮叠在高的一头底下，刮好的叠在低的一头底下。
 */
public class ScrapingBeamBlock extends HandworkBlock implements Looks.Source {
    public static final MapCodec<ScrapingBeamBlock> CODEC = simpleCodec(ScrapingBeamBlock::new);
    /** 矮的一头朝哪边，人站在这边。 */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 桩上的皮：0 没有，否则减一是已经刮净的各条，从矮的一头数起一位一条。全刮净就取下来了，不会有 8。 */
    public static final IntegerProperty HIDE = IntegerProperty.create("hide", 0, (1 << HandWork.PARTS) - 1);
    /** 还有没有等着刮的；有没有刮好的。 */
    public static final BooleanProperty WAITING = BooleanProperty.create("waiting");
    public static final BooleanProperty SCRAPED = BooleanProperty.create("scraped");

    private static final FacingShapes SHAPE = FacingShapes.of(Shapes.or(Block.box(3, 0, 0, 13, 9, 8), Block.box(3, 0, 8, 13, 13, 16)));
    private static final FacingShapes DRAPED = FacingShapes.of(Shapes.or(Block.box(3, 4, 1, 13, 10, 8), Block.box(3, 6, 8, 13, 13, 15)));
    private static final FacingShapes FINISHED = FacingShapes.of(Block.box(4, 0, 0, 12, 2, 6));
    private static final Map<Direction, VoxelShape[]> STRIPS = new EnumMap<>(Direction.class);

    static {
        for (Direction facing : Direction.Plane.HORIZONTAL) STRIPS.put(facing, new VoxelShape[HandWork.PARTS]);
        for (int strip = 0; strip < HandWork.PARTS; strip++) {
            double near = 1.5 + 13.0 * strip / HandWork.PARTS, far = near + 13.0 / HandWork.PARTS;
            FacingShapes turned = FacingShapes.of(Block.box(3, near * 0.4 + 2.5, near, 13, far * 0.4 + 7, far));
            for (Direction facing : Direction.Plane.HORIZONTAL) STRIPS.get(facing)[strip] = turned.get(facing);
        }
    }

    public ScrapingBeamBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HIDE, 0).setValue(WAITING, false)
                .setValue(SCRAPED, false));
    }

    @Override
    protected MapCodec<ScrapingBeamBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HIDE, WAITING, SCRAPED);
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
        return HandWork.SCRAPE;
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        HandworkBlockEntity bench = (HandworkBlockEntity) entity;
        int hides = bench.raw().stream().mapToInt(ItemStack::getCount).sum();
        return state.setValue(HIDE, hides == 0 ? 0 : bench.worked() + 1).setValue(WAITING, hides > 1)
                .setValue(SCRAPED, !bench.done().isEmpty());
    }

    /** 准星落在哪一条就刮哪一条；那条刮过了就刮最近的。 */
    @Override
    int nextPart(BlockState state, int worked, Vec3 at) {
        double along = switch (state.getValue(FACING)) {
            case SOUTH -> 1 - at.z;
            case EAST -> 1 - at.x;
            case WEST -> at.x;
            default -> at.z;
        };
        int best = 0;
        double nearest = Double.MAX_VALUE;
        for (int strip = 0; strip < HandWork.PARTS; strip++) {
            double off = Math.abs(along * HandWork.PARTS - strip - 0.5);
            if ((worked >> strip & 1) == 0 && off < nearest) {
                nearest = off;
                best = strip;
            }
        }
        return best;
    }

    @Override
    VoxelShape spot(BlockState state, HandworkBlockEntity bench, HandworkBlockEntity.Act act, @Nullable Vec3 aim) {
        Direction facing = state.getValue(FACING);
        return switch (act) {
            case WORK -> STRIPS.get(facing)[nextPart(state, bench.worked(), aim == null ? Vec3.ZERO : aim)];
            case TAKE -> FINISHED.get(facing);
            default -> DRAPED.get(facing);
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE.get(state.getValue(FACING));
    }
}
