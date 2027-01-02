package com.trtr.reactor;

import com.trtr.electric.ElectricBlockEntity;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.block.Looks;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.PileRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 冷却风机：一面贴着堆，一面贴着锅炉，让气体在两边转，把堆里的热送进锅炉烧出汽来。
 * 不贴锅炉的把热气直接吹到外面（X-10、BEPO 就是这样冷的），停堆以后散衰变热也用得上，只是包壳一破，脏东西也跟着吹出去。
 */
public class CirculatorBlockEntity extends ElectricBlockEntity implements com.trtr.electric.Insulated {
    public enum Kind { CIRCULATOR }

    /** 风机功率约是带走热量的百分之一多：科尔德霍尔一座堆送 180 MW 的热，风机要 5 MW。 */
    public static final double WATTS = 12_000;

    private double speed;
    /** 锅炉上一秒收下了几成。 */
    private double taken = 1;
    private double delivered;

    public CirculatorBlockEntity(BlockPos pos, BlockState state) {
        super(ReactorModule.CIRCULATOR_ENTITY.get(), pos, state);
    }

    @Override
    public double demandWatts() {
        return level != null && level.hasNeighborSignal(worldPosition) ? 0 : WATTS;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        speed = demandWatts() > 0 && result.demand() > 0 ? ratio : 0;
        Looks.show(this, Looks.RUNNING, speed > 0.1);
    }

    /** 转到全速的几成。 */
    public double speed() {
        return speed;
    }

    public double taken() {
        return taken;
    }

    public BoilerBlockEntity boiler() {
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof BoilerBlockEntity boiler) return boiler;
        }
        return null;
    }

    /** 此刻每 K 温差带走多少 W；风机停了，气就不走。 */
    double wattsPerK() {
        return PileRules.BLOWER_WATTS_PER_K * speed * taken;
    }

    double coldK() {
        BoilerBlockEntity boiler = boiler();
        return boiler == null ? com.trtr.fluid.Atmosphere.ambientK(level, worldPosition) : boiler.boiler().waterK();
    }

    /** 送一秒的热过去。返回锅炉收下的，J。 */
    double deliver(double joules) {
        delivered = joules;
        BoilerBlockEntity boiler = boiler();
        if (boiler == null || joules <= 0) {
            taken = 1;
            return 0;
        }
        double accepted = boiler.boiler().heat(joules);
        boiler.setChanged();
        taken = PileRules.taken(taken, joules, accepted);
        return accepted;
    }

    @Override
    public Component status() {
        return Component.translatable(boiler() == null ? "message.trtr.circulator.open" : "message.trtr.circulator", Math.round(speed * 100), Math.round(delivered / 1000));
    }
}
