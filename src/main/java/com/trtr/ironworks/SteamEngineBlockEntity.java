package com.trtr.ironworks;

import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.knowledge.Milestones;
import com.trtr.electric.DynamoBlockEntity;
import com.trtr.network.PowerSettlement;
import com.trtr.power.FlywheelBlockEntity;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.SteamRules;
import com.trtr.process.SteamRules.Engine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 蒸汽机（docs/014 蒸汽、018 动力源）：机械网络的动力源。挨着一口够档次、有汽的锅炉就出额定功率，
 * 每秒按实际负荷从锅炉取 功率 ÷ 效率 的汽。瓦特机及以上要网络里有飞轮；汽轮机只带发电机。
 */
public class SteamEngineBlockEntity extends MechanicalBlockEntity {
    private double output;
    private boolean milestone;
    private String stopped = "no_boiler";

    public SteamEngineBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.STEAM_ENGINE_ENTITY.get(), pos, state);
    }

    public Engine engine() {
        return IronworksModule.engineOf(getBlockState().getBlock());
    }

    public BoilerBlockEntity boiler() {
        if (level == null) return null;
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof BoilerBlockEntity boiler) return boiler;
        }
        return null;
    }

    /** 上次结算时的输出功率，W。 */
    public double output() {
        return output;
    }

    /** 不转的原因（语言键后缀）；在转时为 running。 */
    public String stopped() {
        return stopped;
    }

    private boolean networkHas(Class<?> type, String key) {
        var component = networkComponent();
        if (component == null || level == null) return false;
        return component.cached(key, () -> {
            for (BlockPos pos : component.nodes()) {
                if (level.isLoaded(pos) && type.isInstance(level.getBlockEntity(pos))) return true;
            }
            return false;
        });
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    @Override
    public double supplyWatts() {
        Engine engine = engine();
        BoilerBlockEntity boiler = boiler();
        if (boiler == null) {
            stopped = "no_boiler";
        } else if (!SteamRules.boilerServes(boiler.boiler().tier(), engine)) {
            stopped = "weak_boiler";
        } else if (!boiler.boiler().canDrive(engine)) {
            stopped = boiler.boiler().waterMb() <= 1e-6 ? "no_water" : "no_steam";
        } else if (engine.needsFlywheel() && !networkHas(FlywheelBlockEntity.class, "trtr:flywheel")) {
            stopped = "no_flywheel";
        } else if (engine.generatorOnly() && !networkHas(DynamoBlockEntity.class, "trtr:generator")) {
            stopped = "no_generator";
        } else {
            stopped = "running";
        }
        output = stopped.equals("running") ? engine.watts() : 0;
        return output;
    }

    @Override
    protected void work(double ratio) {
        if (output <= 0) return;
        BoilerBlockEntity boiler = boiler();
        if (boiler == null) return;
        PowerSettlement.Result result = lastResult();
        double load = result.supply() <= 0 ? 0
                : Math.min(1, (result.grossDemand() * result.ratio() + Math.max(0, result.bufferWatts())) / result.supply());
        boiler.boiler().draw(engine(), load);
        boiler.setChanged();
        if (load > 0 && result.ratedDemand() > 0 && ratio > 0 && !milestone && level instanceof ServerLevel server) {
            milestone = true;
            Civilization.reach(server, Milestone.STEAM);
            Milestones.awardNear(server, worldPosition, 16, "steam/boiling_water");
            if (engine().ordinal() >= Engine.WATT.ordinal()) {
                Milestones.awardNear(server, worldPosition, 16, "steam/separate_condenser");
            }
        }
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(Component.translatable("message.trtr.steam_engine.status",
                Component.translatable("message.trtr.steam_engine." + stopped), watts(output), status()), true);
    }
}
