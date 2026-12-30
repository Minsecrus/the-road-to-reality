package com.trtr.fluid;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.GasMixture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 传感器（docs/018「自动化」）：贴在容器或储气柜上，每秒读一次，输出 0～15 的红石信号。
 * 液位浮子：液位占容量的比例。比重计开关：密度从 1.0 到 2.0 g/mL。压力开关：储气柜压力从 0 到 1 atm。
 */
public class SensorBlock extends Block {
    public enum Kind { FLOAT, HYDROMETER, PRESSURE, THERMO, STOCK }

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

    /** 液位 → 信号：有液体至少为 1，满为 15。 */
    public static int levelSignal(double volumeMb, double capacityMb) {
        if (volumeMb <= 1e-6 || capacityMb <= 0) {
            return 0;
        }
        return Math.max(1, Math.min(15, (int) Math.round(15 * volumeMb / capacityMb)));
    }

    /** 密度 → 信号：1.0 g/mL 为 0，每 1/15 g/mL 加 1。 */
    public static int densitySignal(double density) {
        return Math.max(0, Math.min(15, (int) Math.round((density - 1.0) * 15)));
    }

    /** 压力 → 信号：1 atm 为 15。 */
    public static int pressureSignal(double pressureAtm) {
        return Math.max(0, Math.min(15, (int) Math.round(15 * pressureAtm)));
    }

    public int read(Level level, BlockPos pos, BlockState state) {
        BlockPos at = pos.relative(state.getValue(FACING));
        BlockEntity target = level.getBlockEntity(at);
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
        if (target instanceof VesselBlockEntity vessel) {
            return switch (kind) {
                case FLOAT -> levelSignal(vessel.volumeMb(), vessel.capacityMb());
                case HYDROMETER -> vessel.solution().isEmpty() ? 0 : densitySignal(vessel.solution().density());
                default -> 0;
            };
        }
        if (target instanceof GasHolderBlockEntity holder && kind == Kind.PRESSURE) {
            return pressureSignal(new GasMixture(holder.gas(), 1, com.trtr.chem.Heat.AMBIENT_K).pressureAtm());
        }
        return 0;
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
