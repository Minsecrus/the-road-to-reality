package com.trtr.electric;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import com.trtr.network.TorqueCurve;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.ElectricSources;
import com.trtr.process.EngineGoverning;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 水轮机（docs/014 M4c 电源：20～100 kW，随水头流量）。机械动力源，接轴带发电机。导叶由机座里的调速器开关，转速稳在额定上：
 * 十九世纪八十年代起，带发电机的水轮机都配着调速器，因为电灯受不了转速忽快忽慢。
 * 水头 = 正上方连续的水柱格数（压力钢管，最多 16）；流量 = 水柱顶上那片水（坝后）里的水源格数（最多 8）。
 */
public class TurbineBlockEntity extends MechanicalBlockEntity {
    private static final int CACHE_TICKS = 100;
    private static final int SEARCH = 16;

    private int head;
    private int flow;
    private boolean known;
    private long checkedAt;
    private double output;

    public TurbineBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.TURBINE_ENTITY.get(), pos, state);
    }

    public int head() {
        return head;
    }

    public int flow() {
        return flow;
    }

    public double output() {
        return output;
    }

    private boolean isWater(BlockPos pos) {
        return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER);
    }

    private void survey() {
        head = 0;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        while (head < ElectricSources.TURBINE_MAX_HEAD && isWater(cursor.move(Direction.UP))) head++;
        flow = 0;
        if (head == 0) return;
        BlockPos top = worldPosition.above(head);
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(top);
        seen.add(top);
        while (!queue.isEmpty() && flow < ElectricSources.TURBINE_MAX_FLOW) {
            BlockPos current = queue.poll();
            if (level.getFluidState(current).isSource()) flow++;
            for (Direction side : Direction.values()) {
                BlockPos next = current.relative(side);
                if (next.getY() < top.getY() || next.distManhattan(top) > SEARCH) continue;
                if (isWater(next) && seen.add(next)) queue.add(next);
            }
        }
    }

    /** 让水头和流量的缓存作废（改了坝之后）。 */
    public void recheckWater() {
        known = false;
    }

    /** 水轮机的劲停着时最大，约额定的两倍。 */
    private static final double STALL = 2;

    @Override
    public TorqueCurve drive() {
        double rated = ratedSpeed(), torque = supplyWatts() / rated;
        return torque <= 0 ? null : speed -> torque * EngineGoverning.torque(true, 1, speed / rated, STALL);
    }

    @Override
    public double inertia() {
        return Shafting.rotor(ElectricSources.TURBINE_MAX_WATTS, ratedSpeed(), 0.5);
    }

    /** 导叶开了几成：上一秒真正用掉的水占水头、流量给得出的比例。 */
    public double gate() {
        return output <= 0 ? 0 : Math.min(1, lastResult().watts() / output);
    }

    /** 导叶全开、额定转速下出得了多少，W。 */
    public double supplyWatts() {
        if (level == null) return 0;
        long now = level.getGameTime();
        if (!known || now - checkedAt >= CACHE_TICKS || now < checkedAt) {
            survey();
            known = true;
            checkedAt = now;
        }
        output = ElectricSources.turbineWatts(head, flow, com.trtr.compat.api.Climate.isFreezing(level, worldPosition));
        return output;
    }

    @Override
    public void useEmpty(Player player) {
        recheckWater();
        player.displayClientMessage(Component.translatable("message.trtr.turbine", head, flow, watts(supplyWatts()))
                .append(" · ").append(status()), true);
    }
}
