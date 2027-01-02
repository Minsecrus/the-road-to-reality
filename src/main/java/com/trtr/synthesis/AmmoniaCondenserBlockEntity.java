package com.trtr.synthesis;

import java.util.Locale;

import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.AmmoniaLoop;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 氨冷器（docs/014 合成氨）：把合成塔回路里的氨冷凝下来，冷凝多快看冷源（{@link AmmoniaLoop#condensingMol}）。
 * 接上轴就带着冷冻机；旁边有水能带走一半多一点；什么都不接只靠空气，每秒只凝下一点，其余的氨堵在回路里。
 */
public class AmmoniaCondenserBlockEntity extends MechanicalBlockEntity {
    private double offered;
    private double condensed;
    /** 上一次结算时冷冻机的转速。 */
    private double running;

    public AmmoniaCondenserBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.CONDENSER_ENTITY.get(), pos, state);
    }

    /** 冷却水出来时的温度。 */
    private static final double COOLANT_LEAVES_K = 310;

    /** 合成塔每秒来问一次：回路里有这么多氨，这一秒凝得下多少 mol。 */
    public double condense(double ammonia) {
        ensureJoined();
        offered = ammonia;
        condensed = Math.min(ammonia, AmmoniaLoop.condensingMol(running, coolantK()));
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            // Whatever the ammonia and the refrigerator give off goes to whoever can use it, to that water, or to the air.
            com.trtr.heat.WasteHeat.shed(server, worldPosition, condensed * AmmoniaLoop.CONDENSATION_J_PER_MOL + running * AmmoniaLoop.REFRIGERATION_WATTS, COOLANT_LEAVES_K);
        }
        return condensed;
    }

    /** 挨着的、还凉得下东西的冷却塔或水；池子小，水晒热了就帮不上忙。没有返回 NaN。 */
    private double coolantK() {
        com.trtr.heat.CoolingTower tower = com.trtr.heat.CoolingTower.beside(level, worldPosition);
        if (tower != null && tower.sinkK() <= AmmoniaLoop.COOLANT_MAX_K) return tower.sinkK();
        BlockPos water = com.trtr.water.Waters.beside(level, worldPosition);
        if (water == null) return Double.NaN;
        double kelvin = level instanceof net.minecraft.server.level.ServerLevel server
                ? com.trtr.water.Waters.temperatureK(server, water) : com.trtr.chem.Heat.AMBIENT_K;
        return kelvin > AmmoniaLoop.COOLANT_MAX_K ? Double.NaN : kelvin;
    }

    private boolean watered() {
        return !Double.isNaN(coolantK());
    }

    @Override
    public double demandWatts() {
        return offered > 1e-9 ? AmmoniaLoop.REFRIGERATION_WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && offered > 1e-9;
    }

    @Override
    protected void work(double ratio) {
        running = ratio;
    }

    @Override
    public Component status() {
        String cold = running > 0 ? "power" : watered() ? "water" : "air";
        return Component.translatable("message.trtr.ammonia_condenser", Component.translatable("message.trtr.cold." + cold),
                String.format(Locale.ROOT, "%.2f", condensed), String.format(Locale.ROOT, "%.0f", AmmoniaLoop.REFRIGERATION_WATTS))
                .append(" · ").append(super.status());
    }
}
