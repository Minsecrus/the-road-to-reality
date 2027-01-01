package com.trtr.vacuum;

import com.trtr.power.MechanicalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** 旋片油泵（Gaede 1907）：偏心转子上的滑片在油里把气一兜一兜推出去。接轴，抽到 1 Pa，做扩散泵的前级。 */
public class RotaryPumpBlockEntity extends MechanicalBlockEntity implements VacuumPart {
    public static final double WATTS = 400;

    public RotaryPumpBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.ROTARY_PUMP_ENTITY.get(), pos, state);
    }

    @Override
    public double demandWatts() {
        return level != null && VacuumLine.at(level, worldPosition).pumping() ? WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return foreSpeed() > 0;
    }

    @Override
    public double foreSpeed() {
        return demandWatts() > 0 ? VacuumRules.ROTARY_L_PER_S * ratio() * journal().tight() : 0;
    }

    @Override
    public double forePa() {
        return VacuumRules.ROTARY_PA;
    }

    @Override
    public Component status() {
        return Component.translatable(foreSpeed() > 0 ? "message.trtr.rotary_pump.on" : "message.trtr.rotary_pump.off").append(" · ").append(super.status());
    }
}
