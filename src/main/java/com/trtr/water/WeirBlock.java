package com.trtr.water;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 堰口：坝头上过水的那一格，带一块提得起来的闸板。坝的别处用什么砌都行，只要从这一岸到那一岸、从河底到坝头都拦住。
 * 水涨到这里就漫过去；提起闸板，蓄着的水从底下放出去。水怎么涨由 {@link Dams} 算。
 */
public class WeirBlock extends Block {
    /** 下游的方向。 */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 闸板提着。 */
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** 水正漫过去。 */
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    private static final VoxelShape SILL = box(0, 0, 0, 16, 8, 16);

    public WeirBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(POWERED, false).setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, POWERED, WATERLOGGED);
    }

    /** 朝着下游放：底下的河往哪边流就朝哪边；看不出来就朝放的人面对的那边。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection();
        if (context.getLevel() instanceof ServerLevel level) facing = across(level, context.getClickedPos(), facing);
        boolean powered = context.getLevel().hasNeighborSignal(context.getClickedPos());
        return defaultBlockState().setValue(FACING, facing).setValue(POWERED, powered).setValue(OPEN, powered);
    }

    /** 坝横在河窄的那个方向上，堰口朝下游。looking 是放的人面对的方向，河看不出往哪流、两边一样宽的时候听他的。 */
    static Direction across(ServerLevel level, BlockPos pos, Direction looking) {
        int[] way = flow(level, pos);
        if (way == null) return looking;
        int alongX = width(level, pos, Direction.EAST) + width(level, pos, Direction.WEST);
        int alongZ = width(level, pos, Direction.NORTH) + width(level, pos, Direction.SOUTH);
        // The wall runs along the narrow way, the water over it the other way.
        boolean wallAlongX = alongX != alongZ ? alongX < alongZ : looking.getAxis() == Direction.Axis.Z;
        int step = wallAlongX ? way[1] : way[0];
        if (step == 0) step = wallAlongX ? looking.getStepZ() : looking.getStepX();
        if (step == 0) return looking;
        return wallAlongX ? step > 0 ? Direction.SOUTH : Direction.NORTH : step > 0 ? Direction.EAST : Direction.WEST;
    }

    /** 从这里往 side 去，河面还有多宽，格。 */
    private static int width(ServerLevel level, BlockPos pos, Direction side) {
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int down = 0; down < 16 && !Standing.isWater(level, cursor); down++) cursor.move(Direction.DOWN);
        int wide = 0;
        while (wide < 256 && Standing.isWater(level, cursor.move(side))) wide++;
        return wide;
    }

    /** 堰口旁边、底下的河水往哪边流；没有河返回 null。 */
    private static int[] flow(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (int down = 0; down < 16; down++) {
                int[] way = Waters.direction(level, pos.relative(side).below(down));
                if (way != null) return way;
            }
        }
        return null;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (level instanceof ServerLevel server && !old.is(this)) WaterData.get(server).dams.build(pos, state.getValue(FACING));
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (level instanceof ServerLevel server && !next.is(this) && WaterData.get(server).dams.at(pos) instanceof Dams.Dam dam) dam.gone = true;
    }

    private static void lift(Level level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.8F, 0.6F);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        boolean powered = level.hasNeighborSignal(pos);
        if (!level.isClientSide() && powered != state.getValue(POWERED)) lift(level, pos, state.setValue(POWERED, powered).setValue(OPEN, powered));
    }

    /** 右键看水涨得怎样，蹲下右键提、放闸板。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            if (player.isShiftKeyDown()) lift(level, pos, state.cycle(OPEN));
            player.displayClientMessage(status(server, pos), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static String number(double value) {
        return String.format(java.util.Locale.ROOT, value < 10 ? "%.1f" : "%.0f", value);
    }

    private static Component status(ServerLevel level, BlockPos pos) {
        Dams.Dam dam = WaterData.get(level).dams.of(pos);
        if (dam == null || dam.room == null) return Component.translatable("sense.trtr.weir.looking");
        boolean open = dam.lifted > 0 || level.getBlockState(pos).getValue(OPEN);
        String high = number(dam.high());
        return switch (dam.trouble) {
            case NO_RIVER -> Component.translatable("sense.trtr.weir.no_river");
            case GOES_ROUND, LEAKS, TOO_WIDE, CAVE -> gaps(level, dam, high);
            case NONE -> open ? Component.translatable("sense.trtr.weir.open", high)
                    : dam.full() ? Component.translatable(dam.spilling > 0 ? "sense.trtr.weir.spilling" : "sense.trtr.weir.brim", high)
                    : Double.isInfinite(dam.fillSeconds()) ? Component.translatable("sense.trtr.weir.still", high)
                    : Component.translatable("sense.trtr.weir.rising", high, number(pos.getY() - dam.river - dam.high()), number(dam.fillSeconds() / 60));
        };
    }

    /** 哪里还要堵，堵上能抬多高。问了这一句，漏的地方冒一阵蓝点。 */
    private static Component gaps(ServerLevel level, Dams.Dam dam, String high) {
        int wanted = dam.gate.getY() - dam.river;
        if (dam.feasible < 0) return Component.translatable("sense.trtr.weir.looking");
        if (dam.cave != null && dam.feasible < wanted) return Component.translatable("sense.trtr.weir.cave", high, where(dam.gate, dam.cave));
        if (dam.beyond) return Component.translatable("sense.trtr.weir.beyond");
        if (dam.feasible == 0) return Component.translatable("sense.trtr.weir.hopeless");
        dam.markUntil = level.getGameTime() + MARK_TICKS;
        int reach = Math.min(wanted, dam.feasible);
        int missing = dam.missing(reach);
        if (missing == 0) return Component.translatable("sense.trtr.weir.too_high", high, reach);
        net.minecraft.network.chat.MutableComponent text = Component.translatable(reach < wanted ? "sense.trtr.weir.lower" : "sense.trtr.weir.gaps", high, missing, where(dam.gate, dam.gaps.getFirst()), reach);
        // What each block of height costs in wall: often the last one costs more than all the rest.
        for (int blocks = 1; blocks < reach; blocks++) text.append(Component.translatable("sense.trtr.weir.cost", blocks, dam.missing(blocks)));
        return text;
    }

    /** 标多久，刻。 */
    private static final int MARK_TICKS = 600;

    /** 从堰口看，漏的地方在哪边多远。 */
    private static Component where(BlockPos from, BlockPos leak) {
        if (leak == null) return Component.empty();
        int dx = leak.getX() - from.getX();
        int dz = leak.getZ() - from.getZ();
        Direction side = dx == 0 && dz == 0 ? Direction.DOWN : Direction.getNearest(dx, 0, dz);
        return Component.translatable("sense.trtr.weir.where", Component.translatable("direction.trtr." + side.getName()),
                Math.round(Math.hypot(dx, dz)), leak.getY() - from.getY());
    }

    /** 漫不漫水，看得出来：漫着的时候这一格里就是水，自己从坝前流下去。 */
    static void show(ServerLevel level, BlockPos pos, boolean spilling) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof WeirBlock) || state.getValue(WATERLOGGED) == spilling) return;
        level.setBlock(pos, state.setValue(WATERLOGGED, spilling), Block.UPDATE_ALL);
        if (spilling) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, side, neighbour, level, pos, neighbourPos);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SILL;
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }
}
