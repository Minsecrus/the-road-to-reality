package com.trtr.electric;

import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.network.TorqueCurve;
import com.trtr.process.ElectricSources;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 电动机（docs/018 电）：电网上的用电器，机械网络上的动力源，轴功率 = 电功率 × 效率
 * （电解铜绕组 85%，见 {@link com.trtr.process.MachineLosses}），电解铜绕的最多 10 kW。绕组只散得掉那么多热，所以吃进的电有上限，铜差轴功率就小。
 * 空载时转得比额定快一点，负载越重转得越慢、劲越大，向电网要的电也越多；电不够就没那么大的劲，轴跟着慢下来。
 * 通着电就转，轴上没活也要一点电顶着摩擦，不用时拉闸。
 */
public class MotorBlockEntity extends WoundMachineBlockEntity implements ElectricEndpoint, com.trtr.measure.Wired {
    protected class Node implements ElectricNode.Motor, Insulated {
        @Override
        public double demandWatts() {
            return skin.sound() ? wantedElectric : 0;
        }

        @Override
        public DeviceInsulation skin() {
            return skin;
        }

        /** 有换向器的直流电动机：接到交流上不转。 */
        @Override
        public boolean accepts(ElectricSupply supply) {
            return !supply.alternating() && supply.near(ElectricSupply.LOW_VOLTS);
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            electric = result;
            electricWatts = skin.sound() ? wantedElectric * ratio : 0;
            // Standing still it has no fan of its own: the same copper loss warms it two and a half times as much.
            double turning = Math.clamp(MotorBlockEntity.this.ratio(), 0, 1);
            skin.settled(level, worldPosition, result, electricWatts <= 0 ? 0 : strain * ratio / Math.sqrt(0.4 + 0.6 * turning));
        }
    }

    private final Node node = createNode();
    private final ElectricPort port = new ElectricPort(this, node);
    private ElectricSettlement.Result electric = new ElectricSettlement.Result(0, 0, 0, 0, 0);
    protected double wantedElectric;
    /** 绕组里的电流是额定的几倍：扭矩多大，电流就多大。 */
    private double strain;
    private double electricWatts;

    /** 空载比额定快这么多：并励直流电动机和感应电动机都差 5% 上下。 */
    private static final double SLIP = 0.05;
    /** 起步、堵转时最多使得出额定扭矩的几倍；再大电流就烧绕组了。 */
    private static final double STALL = 1.5;
    /** 停着、刚起步时，电流在绕组和起动电阻上发热，电变不成功：按额定转速的这个比例折算。 */
    private static final double CRAWL = 0.2;

    public MotorBlockEntity(BlockPos pos, BlockState state) {
        this(ElectricModule.MOTOR_ENTITY.get(), pos, state);
    }

    protected MotorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected Node createNode() {
        return new Node();
    }

    /** 上一秒得到的电功率，W。 */
    public double electricWatts() {
        return electricWatts;
    }

    @Override
    protected double handled() {
        return electricWatts;
    }

    /** 满载时吃多少电，W。 */
    private double ratedElectric() {
        return ElectricSources.MOTOR_SHAFT_WATTS / efficiency(ElectricSources.MOTOR_SHAFT_WATTS);
    }

    /** 上一秒的电换得出多少轴功率，W。 */
    public double output() {
        return electricWatts * efficiency();
    }

    /** 转速是额定的 s 倍时，它想使额定扭矩的几倍。 */
    private static double pull(double s) {
        return Math.max(0, Math.min(STALL, (1 + SLIP - s) / SLIP));
    }

    @Override
    public TorqueCurve drive() {
        double rated = ratedSpeed(), full = ElectricSources.MOTOR_SHAFT_WATTS / rated, watts = output();
        return watts <= 0 || brushesSpent() ? null : speed -> Math.min(full * pull(speed / rated), watts / Math.max(speed, CRAWL * rated));
    }

    @Override
    public double inertia() {
        return Shafting.rotor(ElectricSources.MOTOR_SHAFT_WATTS, ratedSpeed(), 0.2);
    }

    @Override
    protected boolean commutated() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        wearBrushes();
        if (brushesSpent()) {
            wantedElectric = 0;
            return;
        }
        // The torque the windings would give at this speed, or as much as brings the shaft up to speed within the second if that is less: a
        // light shaft is there before the second is over and draws only its load from then on. The grid answers next second.
        double rated = ratedSpeed(), s = ratio();
        double wanted = lastResult().against() + lastResult().inertia() * Math.max(0, (1 + SLIP - s) * rated);
        double torque = Math.min(ElectricSources.MOTOR_SHAFT_WATTS / rated * pull(s), wanted);
        strain = torque * rated / ElectricSources.MOTOR_SHAFT_WATTS;
        double power = torque * Math.max(s, CRAWL) * rated;
        wantedElectric = Math.min(ratedElectric(), power / efficiency(power));
    }

    @Override
    public ElectricNode electricNode() {
        return node;
    }

    @Override
    public boolean ensureElectricJoined() {
        return port.join();
    }

    @Override
    public void refreshElectricLinks() {
        port.refresh();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        port.join();
    }

    @Override
    public void setRemoved() {
        port.leave();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        port.leave();
        super.onChunkUnloaded();
    }

    @Override
    public void useEmpty(Player player) {
        port.refresh();
        double rated = ratedElectric();
        String key = electricWatts <= 0 ? "still" : electricWatts < 0.02 * rated ? "idle" : electricWatts < 0.5 * rated ? "easy" : electricWatts < 0.95 * rated ? "working" : "straining";
        var text = Component.empty().append(Component.translatable("sense.trtr.machine." + key));
        Component current = com.trtr.knowledge.Senses.current(this, measuredAmperes(), measuredVolts());
        if (!current.getString().isEmpty()) text.append(" · ").append(current);
        if (!current.getString().isEmpty() && electricWatts > 0) text.append(" · ").append(efficiencyNote());
        player.displayClientMessage(skin.before(text).append(" · ").append(ElectricBlockEntity.gridStatus(this, electric)).append(" · ").append(status()), true);
    }

    // ---- 测点：进线的端子

    @Override
    public double measuredVolts() {
        return ElectricBlockEntity.volts(electric);
    }

    @Override
    public double measuredAmperes() {
        return ElectricSettlement.amperes(electricWatts, electric.supply().alternating() ? node.reactiveVars() * electric.ratio() : 0, electric.supply().volts());
    }

    @Override
    public double measuredHertz() {
        return electric.live() ? electric.supply().hertz() : 0;
    }

    @Override
    public double measuredWatts() {
        return electricWatts;
    }
}
