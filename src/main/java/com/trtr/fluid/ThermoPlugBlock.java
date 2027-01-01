package com.trtr.fluid;

import com.trtr.measure.Gauge;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 测温塞（docs/018 自动化）：贴在炉窑、釜、罐上，温度过了设定档输出红石 15。
 * 潜行空手右键换档：600、800、1000、1200、1400、1600、1800 K。空手右键看设定和读数。
 */
public class ThermoPlugBlock extends SensorBlock {
    public static final IntegerProperty STEP = IntegerProperty.create("step", 0, 6);
    public static final double[] STEPS_K = {600, 800, 1000, 1200, 1400, 1600, 1800};

    public ThermoPlugBlock(Properties properties) {
        super(properties, Kind.THERMO);
        registerDefaultState(defaultBlockState().setValue(STEP, 2));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(STEP);
    }

    /** 读不到（NaN）不会大于任何设定：不输出。 */
    @Override
    public int read(Level level, BlockPos pos, BlockState state) {
        return dial(level, pos, state).value() >= STEPS_K[state.getValue(STEP)] ? 15 : 0;
    }

    /** 塞子里一对光着的热电偶丝，细，跟得上；刻度粗，十度一格。 */
    @Override
    protected Gauge gauge(BlockState state) {
        return PLUG;
    }

    private static final Gauge PLUG = new Gauge(273, 2000, 10, 3, 0);

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            state = state.setValue(STEP, (state.getValue(STEP) + 1) % STEPS_K.length);
            level.setBlockAndUpdate(pos, state);
        }
        player.displayClientMessage(Component.translatable("message.trtr.thermo_plug",
                Math.round(STEPS_K[state.getValue(STEP)]), face(level, pos, state)), true);
        return InteractionResult.CONSUME;
    }
}
