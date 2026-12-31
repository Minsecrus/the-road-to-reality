package com.trtr.reactor;

import com.trtr.civ.Milestone;
import com.trtr.radiation.Contamination;
import com.trtr.radiation.Exposure;
import com.trtr.radiation.RadiationModule;
import com.trtr.settler.Profession;
import com.trtr.settler.Settlement;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 剂量员。工位是一台辐射监测仪。每天一早给全聚落发胶片徽章：戴着徽章的人这一天受够了限值就下工，第二天再来。
 * 白天拿计数器在工位周围 {@value #ROUND} 格里巡，哪里地上沾了脏东西就提水冲掉；水池里凉透了的燃料，他用长钩挪进旁边的干罐。
 */
public final class HealthPhysicistJob extends Profession {
    public static final int ROUND = 16;
    /** 地上多过这么多 MBq 就要冲。 */
    private static final double DIRTY = 0.05;

    HealthPhysicistJob() {
        super("health_physicist", Milestone.ELECTROLYSIS.level());
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(RadiationModule.MONITOR.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(RadiationModule.GEIGER_COUNTER.get());
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement != null && Settlements.residents(level, settlement).stream().anyMatch(resident -> !Exposure.badged(resident))) {
            return new Task(station, 60, () -> Settlements.residents(level, settlement).forEach(Exposure::badge));
        }
        BlockPos dirty = Contamination.dirtiest(level, station, ROUND, DIRTY);
        if (dirty != null) return new Task(dirty.above(), 40, () -> com.trtr.bronze.JarItem.pourWater(level, dirty, 1000));
        for (BlockPos at : BlockPos.betweenClosed(station.offset(-ROUND, -6, -ROUND), station.offset(ROUND, 4, ROUND))) {
            if (level.isLoaded(at) && level.getBlockState(at).is(ReactorModule.FUEL_RACK.get()) && level.getBlockEntity(at) instanceof FuelRackBlockEntity rack && rack.canUnload()) {
                return new Task(at.immutable(), 60, rack::moveToCasks);
            }
        }
        return null;
    }
}
