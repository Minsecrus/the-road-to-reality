package com.trtr.fluid;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.measure.Gauge;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.measure.Stamps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 传感器（docs/018「自动化」）：贴在设备上，每秒读一次，按自己的量程输出 0～15 的红石信号。空手右键看表盘。
 * 液位浮子、比重计开关、压力开关（{@link PressureSwitchBlock}）、测温塞（{@link ThermoPlugBlock}）各认一种量，
 * 设备报得出这种量就读得到（{@link Measures}）；料位探杆量的是箱子里的东西有多满。
 */
public class SensorBlock extends Block {
    public enum Kind {
        FLOAT(Quantity.LEVEL, new Gauge(0, 100, 2, 0, 0)),
        HYDROMETER(Quantity.DENSITY, new Gauge(1, 2, 0.02, 0, 0)),
        PRESSURE(Quantity.PRESSURE, new Gauge(0, 100, 2, 0, 0)),
        THERMO(Quantity.TEMPERATURE, new Gauge(273, 2000, 10, 0, 0)),
        STOCK(null, null);

        private final Quantity quantity;
        private final Gauge gauge;

        Kind(Quantity quantity, Gauge gauge) {
            this.quantity = quantity;
            this.gauge = gauge;
        }

        Gauge gauge() {
            return gauge;
        }
    }

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty POWER = BlockStateProperties.POWER;
    private static final int INTERVAL = 20;
    /** 贴在 FACING 那一面上的底板和表壳。 */
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Map.of(
            Direction.NORTH, box(3, 3, 0, 13, 13, 6), Direction.SOUTH, box(3, 3, 10, 13, 13, 16),
            Direction.WEST, box(0, 3, 3, 6, 13, 13), Direction.EAST, box(10, 3, 3, 16, 13, 13),
            Direction.DOWN, box(3, 0, 3, 13, 6, 13), Direction.UP, box(3, 10, 3, 13, 16, 13)));

    private final Kind kind;

    public SensorBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN).setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWER);
    }

    /** FACING 指向被测的方块：贴在哪个面上，就测那个方块。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
    }

    /** 这只表的量程和刻度。 */
    protected Gauge gauge(BlockState state) {
        return kind.gauge;
    }

    /** 此刻指着几。机械浮子和弹簧管不抖，所以不带每次的偏差；读不到和读到 0 分得开。 */
    public Gauge.Reading dial(Level level, BlockPos pos, BlockState state) {
        Direction toward = state.getValue(FACING);
        return gauge(state).read(Measures.truth(level, pos.relative(toward), kind.quantity, toward.getOpposite()), 0, 0);
    }

    /** 表盘上的字。 */
    protected Component face(Level level, BlockPos pos, BlockState state) {
        Gauge.Reading reading = dial(level, pos, state);
        if (reading.missing()) return Component.translatable("message.trtr.sensor.nothing");
        String value = Gauge.write(reading.value(), reading.step()) + " " + kind.quantity.unit;
        return switch (reading.state()) {
            case BELOW -> Component.literal("< " + value);
            case ABOVE -> Component.literal("> " + value);
            default -> Component.literal(value);
        };
    }

    /** 空手右键看表，顺手记进笔记本。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (kind.quantity == null) return super.useWithoutItem(state, level, pos, player, hit);
        if (player instanceof ServerPlayer server) {
            Component face = face(level, pos, state);
            server.displayClientMessage(face, true);
            if (!dial(level, pos, state).missing()) {
                com.trtr.knowledge.Notebook.reading(server, Stamps.at(level, pos.relative(state.getValue(FACING))),
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(this).getPath(), "message.trtr.sensor.reads", face.getString());
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    public int read(Level level, BlockPos pos, BlockState state) {
        BlockPos at = pos.relative(state.getValue(FACING));
        if (kind == Kind.STOCK) {
            var handler = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                    at, state.getValue(FACING).getOpposite());
            if (handler == null) return 0;
            int slots = handler.getSlots();
            if (slots == 0) return 0;
            double filled = 0;
            for (int slot = 0; slot < slots; slot++) {
                var stack = handler.getStackInSlot(slot);
                if (!stack.isEmpty()) filled += (double) stack.getCount() / Math.min(stack.getMaxStackSize(), handler.getSlotLimit(slot));
            }
            return filled <= 0 ? 0 : Math.max(1, Math.min(15, (int) Math.round(15 * filled / slots)));
        }
        double truth = Measures.truth(level, at, kind.quantity, state.getValue(FACING).getOpposite());
        if (Double.isNaN(truth)) return 0;
        Gauge gauge = gauge(state);
        int signal = (int) Math.round(15 * Math.clamp((truth - gauge.low()) / gauge.span(), 0, 1));
        // A float that lifts at all closes the first contact: a trace of liquid is not the same as none.
        return kind == Kind.FLOAT && truth > 0 ? Math.max(1, signal) : signal;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        if (!level.isClientSide() && !state.is(oldState.getBlock())) {
            level.scheduleTick(pos, this, INTERVAL);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int power = read(level, pos, state);
        if (power != state.getValue(POWER)) {
            level.setBlock(pos, state.setValue(POWER, power), 3);
        }
        level.scheduleTick(pos, this, INTERVAL);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        // 不给被测的方块自己信号：否则压力开关一贴上，储气柜有气就一直放气，永远装不满。
        return direction == state.getValue(FACING).getOpposite() ? 0 : state.getValue(POWER);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }
}
