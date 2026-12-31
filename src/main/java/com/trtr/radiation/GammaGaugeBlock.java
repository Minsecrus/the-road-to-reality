package com.trtr.radiation;

import com.trtr.block.Looks;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.process.RadiationRules;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * 伽马料位计：铅壳里一支镭管隔着壁照进去，旁边的计数管数散射回来的有多少，里面装得越满数得越多。
 * 不开孔、不碰料，所以浮子和探杆去不了的地方它都行：沉淀、炉料、锅炉里的水。贴在哪个面上就量哪个方块。
 */
public class GammaGaugeBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty POWER = BlockStateProperties.POWER;
    private static final int INTERVAL = 20;
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Map.of(
            Direction.NORTH, box(3, 2, 0, 13, 14, 8), Direction.SOUTH, box(3, 2, 8, 13, 14, 16),
            Direction.WEST, box(0, 2, 3, 8, 14, 13), Direction.EAST, box(8, 2, 3, 16, 14, 13),
            Direction.DOWN, box(3, 0, 2, 13, 8, 14), Direction.UP, box(3, 8, 2, 13, 16, 14)));

    public GammaGaugeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN).setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }

    /** 里面装了几成；量不出来返回 -1。 */
    public static double fill(ServerLevel level, BlockPos pos) {
        var entity = level.getBlockEntity(pos);
        if (entity instanceof VesselBlockEntity vessel) {
            return Math.min(1, vessel.volumeMb() / vessel.capacityMb() + vessel.sediment().totalMoles() / VesselBlockEntity.SOLIDS_PORT_MOL);
        }
        if (entity instanceof BoilerBlockEntity boiler) return boiler.boiler().waterFraction();
        var items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (items != null && items.getSlots() > 0) {
            double filled = 0;
            for (int slot = 0; slot < items.getSlots(); slot++) {
                var stack = items.getStackInSlot(slot);
                if (!stack.isEmpty()) filled += Math.min(1, stack.getCount() / (double) Math.max(1, Math.min(items.getSlotLimit(slot), stack.getMaxStackSize())));
            }
            return filled / items.getSlots();
        }
        BlockState state = level.getBlockState(pos);
        return state.hasProperty(Looks.FILL) ? state.getValue(Looks.FILL) / 2.0 : -1;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!level.isClientSide()) level.scheduleTick(pos, this, INTERVAL);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        double fill = fill(level, pos.relative(state.getValue(FACING)));
        int power = fill <= 0 ? 0 : (int) Math.max(1, Math.min(15, Math.round(fill * 15)));
        if (state.getValue(POWER) != power) level.setBlock(pos, state.setValue(POWER, power), UPDATE_ALL);
        RadiationField.report(level, pos, RadiationRules.RADIUM_PER_MG * 0.05, 3 * INTERVAL);
        level.scheduleTick(pos, this, INTERVAL);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            double fill = fill(server, pos.relative(state.getValue(FACING)));
            player.displayClientMessage(fill < 0 ? Component.translatable("message.trtr.gamma_gauge.nothing")
                    : Component.translatable("message.trtr.gamma_gauge", Math.round(fill * 100)), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWER);
    }
}
