package com.trtr.vacuum;

import java.util.function.BiFunction;

import com.trtr.block.Looks;
import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 电真空车间的设备：朝向和交互照 {@link ElectricBlock}，多一个看得见的状态 {@link #SHOW}，每台自己说明各档是什么。 */
public class VacuumDeviceBlock extends ElectricBlock {
    /** 0 是空着、停着。 */
    public static final IntegerProperty SHOW = IntegerProperty.create("show", 0, 3);

    public enum Kind { SINTERING, BENCH, EXHAUST, DIFFUSION, GAUGE, XRAY, SCREEN, LAMP }

    /** 每秒走一步的方块实体；接在电网上的不用，电网结算时会叫它。 */
    public interface Stepper {
        void stepSecond();
    }

    public VacuumDeviceBlock(Properties properties, Kind kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory, int... light) {
        super(properties.lightLevel(state -> state.getValue(SHOW) < light.length ? light[state.getValue(SHOW)] : 0), kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(SHOW, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SHOW);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (world, pos, at, entity) -> {
            if (entity instanceof Stepper stepper && Math.floorMod(world.getGameTime() + pos.hashCode(), 20) == 0) {
                long sample = com.trtr.integration.StepProbe.enter(); // docs/053
                stepper.stepSecond();
                com.trtr.integration.StepProbe.exit(entity, sample);
            }
        };
    }

    static void show(BlockEntity entity, int value) {
        Looks.show(entity, SHOW, value);
    }
}
