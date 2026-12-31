package com.trtr.electric;

import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.network.PowerSettlement;
import com.trtr.process.ElectricSources;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 电动机（docs/018 电）：电网上的用电器，机械网络上的动力源，轴功率 = 电功率 × 效率
 * （电解铜绕组 85%，见 {@link com.trtr.process.MachineLosses}），电解铜绕的最多 10 kW。绕组只散得掉那么多热，所以吃进的电有上限，铜差轴功率就小。
 * 轴上的负载要多少它就向电网要多少；电网吃紧时按比例降速。
 */
public class MotorBlockEntity extends WoundMachineBlockEntity implements ElectricEndpoint {
    protected class Node implements ElectricNode.Motor {
        @Override
        public double demandWatts() {
            return wantedElectric;
        }

        /** 有换向器的直流电动机：接到交流上不转。 */
        @Override
        public boolean accepts(ElectricSupply supply) {
            return !supply.alternating() && supply.near(ElectricSupply.LOW_VOLTS);
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            electric = result;
            electricWatts = wantedElectric * ratio;
        }
    }

    private final Node node = createNode();
    private final ElectricPort port = new ElectricPort(this, node);
    private ElectricSettlement.Result electric = new ElectricSettlement.Result(0, 0, 0, 0, 0);
    protected double wantedElectric;
    private double electricWatts;
    private double output;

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
    public double supplyWatts() {
        output = electricWatts * efficiency();
        return output;
    }

    @Override
    protected void work(double ratio) {
        // What the shaft still lacks without this motor is what to ask the grid for next second.
        PowerSettlement.Result result = lastResult();
        double lacking = Math.max(0, result.grossDemand() - (result.supply() - output));
        wantedElectric = Math.min(ElectricSources.MOTOR_SHAFT_WATTS / ElectricSettlement.MOTOR_EFFICIENCY, lacking / efficiency());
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
        player.displayClientMessage(Component.translatable("message.trtr.motor", watts(electricWatts), watts(output), efficiencyPercent())
                .append(" · ").append(status()), true);
    }
}
