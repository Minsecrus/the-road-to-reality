package com.trtr.synthesis;

import java.util.Locale;

import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.AmmoniaLoop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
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
        condensed = Math.min(ammonia, AmmoniaLoop.condensingMol(running, watered()));
        // Every mole that turns to liquid gives up its heat of vaporisation: to the water running past, or to the air.
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            com.trtr.heat.WasteHeat.shed(server, worldPosition, condensed * com.trtr.chem.FluidSubstances.AMMONIA.vaporisationJoules(), COOLANT_LEAVES_K);
        }
        return condensed;
    }

    private boolean watered() {
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level != null && level.isLoaded(next) && level.getFluidState(next).is(FluidTags.WATER)) return true;
        }
        return false;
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
        running = lastResult().supply() > 0 ? ratio : 0; // an idle network without a source counts as satisfied
    }

    @Override
    public Component status() {
        String cold = running > 0 ? "power" : watered() ? "water" : "air";
        return Component.translatable("message.trtr.ammonia_condenser", Component.translatable("message.trtr.cold." + cold),
                String.format(Locale.ROOT, "%.2f", condensed), String.format(Locale.ROOT, "%.0f", AmmoniaLoop.REFRIGERATION_WATTS))
                .append(" · ").append(super.status());
    }
}
