package com.trtr.fluid;

import com.trtr.measure.Gauge;
import com.trtr.measure.Gauges;
import com.trtr.measure.Quantity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 压力开关：一根弹簧管（波登，1849）。管子厚薄不同，满刻度就不同：储气柜用最软的那根，锅炉要厚的。
 * 蹲下空手右键换一根。量程选小了，指针顶到头，再高也分不出来。
 */
public class PressureSwitchBlock extends SensorBlock {
    /** 0 是储气柜那一档，满刻度一百千帕；往上接调节器表盘的几档。 */
    public static final IntegerProperty RANGE = IntegerProperty.create("range", 0, 3);
    private static final Gauge[] TUBES = {Kind.PRESSURE.gauge(), Gauges.dials(Quantity.PRESSURE).get(1), Gauges.dials(Quantity.PRESSURE).get(2),
            Gauges.dials(Quantity.PRESSURE).get(3)};

    public PressureSwitchBlock(Properties properties) {
        super(properties, Kind.PRESSURE);
        registerDefaultState(defaultBlockState().setValue(RANGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RANGE);
    }

    @Override
    protected Gauge gauge(BlockState state) {
        return TUBES[state.getValue(RANGE)];
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return super.useWithoutItem(state, level, pos, player, hit);
        if (!level.isClientSide()) {
            state = state.cycle(RANGE);
            level.setBlockAndUpdate(pos, state);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.trtr.sensor.range",
                    Gauge.write(gauge(state).high(), 1) + " " + Quantity.PRESSURE.unit), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
