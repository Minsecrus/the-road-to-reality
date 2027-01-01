package com.trtr.electric;

import java.util.Set;

import com.trtr.chem.Solution;
import com.trtr.compat.api.Climate;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Measured;
import com.trtr.measure.Quantity;
import com.trtr.network.TorqueCurve;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.EngineGoverning;
import com.trtr.process.Shafting;
import com.trtr.process.WaterScale;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 水轮机（docs/058）：机械动力源，接轴带发电机。正上方连着一根水柱（压力钢管），用过的水从底下或侧面出去。
 * 出力 = 流量 × 落差。落差是水柱顶上那片水面到尾水面：蓄在高处的水按格数算；引的是河水，
 * 还要加上这条河从取水口到尾水口一路降下来的那一份，所以把河湾的两头接起来就有落差。
 * 水头越高过的水越多（{@link WaterScale#turbineIntakeMb}）。
 *
 * <p>导叶由机座里的调速器开关，轴上用多少就开多大，转速稳在额定上：十九世纪八十年代起，带发电机的水轮机都配着调速器，
 * 因为电灯受不了转速忽快忽慢。
 */
public class TurbineBlockEntity extends MechanicalBlockEntity implements Measured {
    private double head;
    private double flow;
    private BlockPos intake;
    private BlockPos tail;
    private double output;
    private boolean frozen;
    /** 上一秒真正过了多少水、给了轴多少功率：闸门跟着负荷开。 */
    private double passed;
    private double delivered;

    public TurbineBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.TURBINE_ENTITY.get(), pos, state);
    }

    /** 上一次看到的落差，格。 */
    public double head() {
        return head;
    }

    /** 上一秒给它留下的水，mB。 */
    public double flow() {
        return flow;
    }

    public double output() {
        return output;
    }

    private BlockPos topOfPenstock() {
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        BlockPos top = null;
        while (level.isLoaded(cursor.move(Direction.UP)) && level.getFluidState(cursor).is(FluidTags.WATER)) top = cursor.immutable();
        return top;
    }

    /** 尾水口：底下或侧面放得出水的地方，挑尾水面最低的。 */
    private void survey(ServerLevel server) {
        head = 0;
        intake = topOfPenstock();
        tail = null;
        if (intake == null) return;
        double above = Waters.surface(server, intake);
        for (Direction side : Direction.values()) {
            BlockPos beside = worldPosition.relative(side);
            if (side == Direction.UP || !(side == Direction.DOWN ? Waters.room(server, beside) > 1 : Waters.drains(server, beside))) continue;
            // Running out into the air it leaves at the level of the runner; into water, it has to push against that.
            double below = level.getFluidState(beside).is(FluidTags.WATER) ? Waters.surface(server, beside)
                    : worldPosition.getY() + Waters.datum(server, worldPosition);
            if (tail == null || above - below > head) {
                head = above - below;
                tail = beside;
            }
        }
        head = Math.max(0, head);
    }

    /** 水轮机的劲停着时最大，约额定的两倍。 */
    private static final double STALL = 2;
    /** 转轮和轴的惯量按这么大的机器算，W：一格机座里的转轮就这么大，不随水头变。 */
    private static final double FRAME_WATTS = 100_000;

    @Override
    public TorqueCurve drive() {
        double rated = ratedSpeed(), torque = supplyWatts() / rated;
        return torque <= 0 ? null : speed -> torque * EngineGoverning.torque(true, 1, speed / rated, STALL);
    }

    @Override
    public double inertia() {
        return Shafting.rotor(FRAME_WATTS, ratedSpeed(), 0.5);
    }

    /** 导叶开了几成：上一秒真正用掉的水占水头、流量给得出的比例。 */
    public double gate() {
        return output <= 0 ? 0 : drawn(output);
    }

    /** 导叶全开、额定转速下出得了多少，W。 */
    public double supplyWatts() {
        flow = 0;
        output = 0;
        if (!(level instanceof ServerLevel server)) return 0;
        survey(server);
        frozen = false;
        if (head <= 0 || tail == null) return 0;
        if (Climate.isFreezing(level, intake)) {
            frozen = true;
            server.sendParticles(ParticleTypes.SNOWFLAKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1, worldPosition.getZ() + 0.5,
                    3, 0.4, 0.1, 0.4, 0.01);
            return 0;
        }
        flow = Waters.reserve(server, intake, Math.min(WaterScale.turbineIntakeMb(head), Waters.room(server, tail)), worldPosition);
        output = WaterScale.turbineWatts(flow, head);
        return output;
    }

    @Override
    protected void work(double ratio) {
        passed = 0;
        delivered = 0;
        if (ratio <= 0 || flow <= 0 || !(level instanceof ServerLevel server)) return;
        Solution used = Waters.draw(server, intake, flow * drawn(output), worldPosition);
        passed = used.waterMb();
        delivered = WaterScale.turbineWatts(passed, head);
        if (used.isEmpty()) return;
        Waters.release(server, tail, used, worldPosition);
        server.sendParticles(ParticleTypes.SPLASH, tail.getX() + 0.5, tail.getY() + 0.5, tail.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0.05);
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && output > 0;
    }

    @Override
    public void useEmpty(Player player) {
        Waters.recheck(level);
        supplyWatts();
        player.displayClientMessage(Component.empty().append(look()).append(" · ").append(status()), true);
    }

    /** 先是看得见、听得见的；壳子封着看不到水，所以带着自己的压力表和流量表。表压约十千帕就是一格落差。 */
    private Component look() {
        if (intake == null) return Component.translatable("message.trtr.turbine_no_penstock");
        if (tail == null) return Component.translatable("message.trtr.turbine_no_tail");
        if (head <= 0) return Component.translatable("message.trtr.turbine_no_head");
        if (frozen) return Component.translatable("message.trtr.wheel_frozen");
        double wanted = WaterScale.turbineIntakeMb(head);
        String gate = flow < 0.9 * wanted ? "starved" : passed <= 0 ? "shut" : passed < 0.6 * wanted ? "part" : "open";
        return Component.translatable("message.trtr.turbine", Component.translatable("sense.trtr.turbine." + gate),
                Senses.dial(this, Quantity.PRESSURE, measure(Quantity.PRESSURE, null), 200),
                Senses.dial(this, Quantity.FLOW, measure(Quantity.FLOW, null), litres(wanted)));
    }

    private static double litres(double milliBuckets) {
        return WaterScale.cubicMetresPerSecond(milliBuckets) * 1000;
    }

    // ---- 测点

    @Override
    public Set<Quantity> quantities(Direction side) {
        return Set.of(Quantity.FLOW, Quantity.PRESSURE, Quantity.POWER);
    }

    @Override
    public double measure(Quantity quantity, Direction side) {
        return switch (quantity) {
            case FLOW -> litres(passed);
            case PRESSURE -> intake == null ? 0 : WaterScale.WEIGHT * head / 1000;
            case POWER -> delivered;
            default -> Double.NaN;
        };
    }
}
