package com.trtr.fluid;

import com.trtr.block.entity.ThermalBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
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
 * 测温塞（docs/018 自动化）：贴在炉窑上，炉温过了设定档输出红石 15。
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

    /** 被测方块的炉温；读不到返回 0。 */
    public static double temperatureAt(Level level, BlockPos pos) {
        var entity = level.getBlockEntity(pos);
        if (entity instanceof ThermalBlockEntity thermal) return thermal.temperature();
        if (entity instanceof FurnaceBlockEntity furnace) return furnace.temperature();
        return 0;
    }

    @Override
    public int read(Level level, BlockPos pos, BlockState state) {
        double temperature = temperatureAt(level, pos.relative(state.getValue(FACING)));
        return temperature >= STEPS_K[state.getValue(STEP)] ? 15 : 0;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            state = state.setValue(STEP, (state.getValue(STEP) + 1) % STEPS_K.length);
            level.setBlockAndUpdate(pos, state);
        }
        double reading = temperatureAt(level, pos.relative(state.getValue(FACING)));
        player.displayClientMessage(Component.translatable("message.trtr.thermo_plug",
                Math.round(STEPS_K[state.getValue(STEP)]), Math.round(reading)), true);
        return InteractionResult.CONSUME;
    }
}
