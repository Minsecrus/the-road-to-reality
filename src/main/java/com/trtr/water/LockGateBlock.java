package com.trtr.water;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.trtr.process.WaterScale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 船闸的闸门（docs/058 船闸）。挨在一起、朝着同一边的几格是一扇门，一格动就都动。两边水面不平，水压着推不开；
 * 门上有小闸，提起来水从高的那边漏到低的那边，漏平了门就推得开。两扇门中间的那一段就是闸室：船进去，关上身后的门，
 * 放水或者灌水，再开前面的门。每过一条船，用掉一闸室的水。
 *
 * <p>水量走 {@link Waters}，闸室是一潭死水，有几格算几格。
 */
public class LockGateBlock extends Block implements EntityBlock {
    /** 门板横着的方向；船从垂直于它的方向过。 */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    /** 小闸提着，正在漏水。 */
    public static final BooleanProperty PADDLE = BooleanProperty.create("paddle");
    /** 门板这一头挨着墙：开着的时候门扇折在墙边。low 是坐标小的那一头。 */
    public static final BooleanProperty LOW = BooleanProperty.create("low"), HIGH = BooleanProperty.create("high");
    private static final VoxelShape ALONG_X = box(0, 0, 5, 16, 16, 11), ALONG_Z = box(5, 0, 0, 11, 16, 16);
    private static final VoxelShape LOW_X = box(0, 0, 0, 3, 16, 16), HIGH_X = box(13, 0, 0, 16, 16, 16), LOW_Z = box(0, 0, 0, 16, 16, 3), HIGH_Z = box(0, 0, 13, 16, 16, 16);
    private static final VoxelShape SILL_X = box(0, 0, 5, 16, 1, 11), SILL_Z = box(5, 0, 0, 11, 1, 16);

    /** 每格门宽上小闸的口子，m²：一拃见方。一闸室水现实里要放五到十分钟，这里几秒。 */
    private static final double PADDLE_AREA = 0.03;
    private static final double ORIFICE = 0.6;

    public LockGateBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(OPEN, false).setValue(POWERED, false)
                .setValue(WATERLOGGED, false).setValue(PADDLE, false).setValue(LOW, false).setValue(HIGH, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, OPEN, POWERED, WATERLOGGED, PADDLE, LOW, HIGH);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction.Axis axis = context.getHorizontalDirection().getClockWise().getAxis();
        for (Direction side : Direction.values()) { // beside a gate it goes on with that gate
            BlockState beside = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            if (beside.is(this) && (side.getAxis() == Direction.Axis.Y || side.getAxis() == beside.getValue(AXIS))) axis = beside.getValue(AXIS);
        }
        return edges(defaultBlockState().setValue(AXIS, axis), context.getLevel(), context.getClickedPos());
    }

    private BlockState edges(BlockState state, LevelAccessor level, BlockPos pos) {
        Direction.Axis axis = state.getValue(AXIS);
        BlockState low = level.getBlockState(pos.relative(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE)));
        BlockState high = level.getBlockState(pos.relative(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE)));
        return state.setValue(LOW, !low.is(this)).setValue(HIGH, !high.is(this));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return edges(state, level, pos);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean alongX = state.getValue(AXIS) == Direction.Axis.X;
        if (!state.getValue(OPEN)) return alongX ? ALONG_X : ALONG_Z;
        VoxelShape shape = alongX ? SILL_X : SILL_Z;
        if (state.getValue(LOW)) shape = Shapes.or(shape, alongX ? LOW_X : LOW_Z);
        if (state.getValue(HIGH)) shape = Shapes.or(shape, alongX ? HIGH_X : HIGH_Z);
        return shape;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? Shapes.empty() : getShape(state, level, pos, context);
    }

    // ---- 一扇门

    /** 挨在一起的这一扇门，从最低的一格起。 */
    static List<BlockPos> gate(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof LockGateBlock)) return List.of();
        Direction.Axis axis = state.getValue(AXIS);
        List<BlockPos> cells = new ArrayList<>();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(pos.immutable());
        seen.add(pos.immutable());
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            cells.add(cell);
            for (Direction side : Direction.values()) {
                if (side.getAxis() != Direction.Axis.Y && side.getAxis() != axis) continue;
                BlockPos next = cell.relative(side);
                if (seen.contains(next) || !level.isLoaded(next)) continue;
                BlockState beside = level.getBlockState(next);
                if (!(beside.getBlock() instanceof LockGateBlock) || beside.getValue(AXIS) != axis) continue;
                seen.add(next);
                queue.add(next);
            }
        }
        cells.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        return cells;
    }

    private static Direction across(BlockState state) {
        return state.getValue(AXIS) == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
    }

    /** 开门、关门。两边水面不平的时候推不开，返回差几格；成了返回 0。 */
    static double swing(ServerLevel level, BlockPos pos, boolean open) {
        List<BlockPos> gate = gate(level, pos);
        if (gate.isEmpty() || level.getBlockState(pos).getValue(OPEN) == open) return 0;
        Direction across = across(level.getBlockState(pos));
        Stand here = stand(level, gate, across), there = stand(level, gate, across.getOpposite());
        if (open && uneven(here, there) >= WaterScale.BLOCK_MB) return Math.max(1, Math.round(Math.abs(here.level - there.level)));
        LockGateBlockEntity keeper = level.getBlockEntity(gate.getFirst()) instanceof LockGateBlockEntity entity ? entity : null;
        int wet = 0;
        for (BlockPos cell : gate) {
            BlockState state = level.getBlockState(cell);
            boolean flooded = open && source(level, cell.relative(across)) && source(level, cell.relative(across.getOpposite()));
            if (flooded || state.getValue(WATERLOGGED)) wet++;
            level.setBlock(cell, state.setValue(OPEN, open).setValue(PADDLE, false).setValue(WATERLOGGED, flooded), Block.UPDATE_ALL);
        }
        if (keeper != null && wet > 0) keeper.displace(level, open, wet * WaterScale.BLOCK_MB, gate.getFirst().relative(across));
        level.playSound(null, pos, open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 1, 0.5F);
        Waters.recheck(level);
        return 0;
    }

    /** 门的一边：水面在哪（不满一层的按那一层满了几成算），水面有几格大（河、海是无穷大），从哪一格取。 */
    record Stand(Direction side, double level, double columns, BlockPos at) {}

    /** 还要漏过去多少才平，mB。两边都不落的水（两段河），差一层就是漏不平。 */
    static double uneven(Stand a, Stand b) {
        double gap = Math.abs(a.level - b.level);
        return gap < 1e-9 ? 0 : gap * WaterScale.BLOCK_MB / (1 / a.columns + 1 / b.columns);
    }

    static Stand stand(ServerLevel level, List<BlockPos> gate, Direction side) {
        for (BlockPos cell : gate) {
            BlockPos beside = cell.relative(side);
            if (!source(level, beside)) continue;
            double[] gauge = Waters.gauge(level, beside);
            return new Stand(side, gauge[0], gauge[1], beside);
        }
        // Dry on this side: the water will find out for itself how wide it is.
        return new Stand(side, gate.getFirst().getY(), Double.POSITIVE_INFINITY, null);
    }

    private static boolean source(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos).isSource();
    }

    private static void paddle(ServerLevel level, BlockPos pos, boolean lifted) {
        for (BlockPos cell : gate(level, pos)) level.setBlock(cell, level.getBlockState(cell).setValue(PADDLE, lifted), Block.UPDATE_CLIENTS);
        level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8F, lifted ? 0.8F : 0.6F);
    }

    /** 小闸提着的一秒：水从高的一边漏到低的一边。漏平了返回真。 */
    static boolean leak(ServerLevel level, BlockPos lowest, double seconds) {
        List<BlockPos> gate = gate(level, lowest);
        Direction across = across(level.getBlockState(lowest));
        Stand here = stand(level, gate, across), there = stand(level, gate, across.getOpposite());
        Stand high = here.level > there.level ? here : there, low = high == here ? there : here;
        // So much has to pass before the two stand alike; less than a block is as good as level.
        double between = uneven(high, low);
        if (high.at == null || between < WaterScale.BLOCK_MB) return true;
        long columns = gate.stream().map(cell -> BlockPos.asLong(cell.getX(), 0, cell.getZ())).distinct().count();
        BlockPos from = high.at, to = null;
        for (BlockPos cell : gate) { // the height it may rise to on the low side
            BlockPos beside = cell.relative(low.side);
            if (cell.getY() <= Math.ceil(high.level) - 1 && Waters.open(level, beside)) to = beside;
        }
        if (to == null) return true;
        double wanted = Math.min(between, seconds * WaterScale.mbPerSecond(ORIFICE * PADDLE_AREA * columns * Math.sqrt(2 * 9.81 * (high.level - low.level))));
        wanted = Math.min(wanted, Waters.room(level, to));
        if (wanted <= 1e-6) return true;
        var water = Waters.draw(level, from, wanted, lowest);
        Waters.release(level, to, water, lowest);
        for (BlockPos cell : gate) if (cell.getY() == lowest.getY()) Waters.jet(level, cell.relative(low.side), high.level - low.level, water.waterMb() / seconds / columns);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH, to.getX() + 0.5, low.level + 0.2, to.getZ() + 0.5, 12, 0.4, 0.1, 0.4, 0.1);
        if (level.getGameTime() % 40 < 20) level.playSound(null, to, SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, 0.8F, 0.8F);
        Waters.recheck(level);
        return false;
    }

    // ---- 人和红石

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            if (player.isShiftKeyDown()) {
                if (!state.getValue(OPEN)) paddle(server, pos, !state.getValue(PADDLE));
                player.displayClientMessage(Component.translatable(state.getValue(OPEN) ? "message.trtr.lock_gate.already" : state.getValue(PADDLE)
                        ? "message.trtr.lock_gate.paddle_down" : "message.trtr.lock_gate.paddle_up"), true);
            } else {
                double difference = swing(server, pos, !state.getValue(OPEN));
                if (difference != 0) player.displayClientMessage(Component.translatable("message.trtr.lock_gate.pressed", String.valueOf((int) Math.abs(difference))), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 来了信号：先放平，再开门；信号断了关门。 */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        boolean powered = level.hasNeighborSignal(pos);
        if (!(level instanceof ServerLevel server) || powered == state.getValue(POWERED)) return;
        level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_CLIENTS);
        List<BlockPos> gate = gate(level, pos);
        if (gate.stream().noneMatch(cell -> level.getBlockState(cell).getValue(POWERED))) {
            if (state.getValue(OPEN)) swing(server, pos, false); else if (state.getValue(PADDLE)) paddle(server, pos, false);
        } else if (powered && !state.getValue(OPEN) && swing(server, pos, true) != 0) {
            paddle(server, pos, true);
        }
    }

    /** 一秒一回，只有最低的那一格管：漏水，漏平了收起小闸，有信号就开门。 */
    static void second(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.getValue(PADDLE)) return;
        List<BlockPos> gate = gate(level, pos);
        if (!gate.getFirst().equals(pos) || !leak(level, pos, 1)) return;
        paddle(level, pos, false);
        if (gate.stream().anyMatch(cell -> level.getBlockState(cell).getValue(POWERED))) swing(level, pos, true);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!next.is(this) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof LockGateBlockEntity entity) entity.spill(server);
        super.onRemove(state, level, pos, next, moved);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LockGateBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || !state.getValue(PADDLE) ? null : (at, pos, now, entity) -> {
            if (at.getGameTime() % 20 == 0) second((ServerLevel) at, pos, now);
        };
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        boolean turned = rotation == net.minecraft.world.level.block.Rotation.CLOCKWISE_90 || rotation == net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90;
        return !turned ? state : state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
    }
}
