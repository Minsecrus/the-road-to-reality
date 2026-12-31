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
 * 直流发电机（docs/014 M4c 电源）：机械网络上的负载，电网上的电源，电功率 = 轴功率 × 效率
 * （电解铜绕组 85%，见 {@link com.trtr.process.MachineLosses}）。
 *
 * 它只取电网用得上的那么多轴功率（需求 + 线损 + 蓄电池充电），并且不超过轴上此刻给得出的，
 * 所以一只水轮带不动满负荷的电解车间时不会把整条轴拖停，只是电网按比例降电流。
 */
public class DynamoBlockEntity extends WoundMachineBlockEntity implements ElectricEndpoint {
    /** 轴上的余量留一点，免得刚好压在供需相等的线上。 */
    private static final double MARGIN = 0.97;

    protected class Node implements ElectricNode.Generator, ElectricNetwork.GridAware {
        @Override
        public ElectricSupply supply() {
            return output();
        }

        @Override
        public double shaftWatts() {
            return shaftWatts;
        }

        @Override
        public double generationWatts() {
            return shaftWatts * efficiency();
        }

        @Override
        public void gridWants(double watts) {
            wantedShaft = watts / efficiency();
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            electric = result;
            if (shaftWatts > 0 && result.demand() > 0) {
                com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/induction");
            }
        }
    }

    private final Node node = createNode();
    private final ElectricPort port = new ElectricPort(this, node);
    private ElectricSettlement.Result electric = new ElectricSettlement.Result(0, 0, 0, 0, 0);
    private double shaftWatts;
    private double wantedShaft;
    private double availableShaft = Double.POSITIVE_INFINITY;
    private double asked;

    public DynamoBlockEntity(BlockPos pos, BlockState state) {
        this(ElectricModule.DYNAMO_ENTITY.get(), pos, state);
    }

    protected DynamoBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected Node createNode() {
        return new Node();
    }

    /** 发的是什么电；没转起来返回 null。直流发电机总是报直流，还没负载时也一样。 */
    protected ElectricSupply output() {
        return ElectricSupply.DC;
    }

    /** 上一秒从轴上得到的功率，W。 */
    public double shaftWatts() {
        return shaftWatts;
    }

    public ElectricSettlement.Result electricResult() {
        return electric;
    }

    // ---- mechanical side

    @Override
    public double demandWatts() {
        asked = Math.max(0, Math.min(ElectricSources.DYNAMO_SHAFT_WATTS, Math.min(wantedShaft, availableShaft)));
        return asked;
    }

    @Override
    protected void work(double ratio) {
        shaftWatts = asked * ratio;
        PowerSettlement.Result result = lastResult();
        availableShaft = Math.max(0, result.supply() - (result.grossDemand() - asked)) * MARGIN;
    }

    // ---- electric side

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
        player.displayClientMessage(Component.translatable("message.trtr.dynamo", watts(shaftWatts),
                watts(node.generationWatts()), efficiencyPercent()).append(" · ").append(ElectricBlockEntity.gridStatus(electric)), true);
    }
}
