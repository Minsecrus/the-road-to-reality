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
 * 直流发电机（docs/014 M4c 电源）：机械网络上的负载，电网上的电源，电功率 = 轴功率 × 效率
 * （电解铜绕组 85%，见 {@link com.trtr.process.MachineLosses}）。
 *
 * 它只取电网用得上的那么多轴功率（需求 + 线损 + 蓄电池充电）。磁场靠自己发的电撑着，转得慢了就撑不住：
 * 一只水轮带不动满负荷的电解车间时，轴慢下来两三成，磁场弱了，发电机自己就卸掉一部分负荷，不会把轴拖停。
 */
public class DynamoBlockEntity extends WoundMachineBlockEntity implements ElectricEndpoint {
    /** 转到额定转速的这个比例以下，自己撑不起磁场，不发电（自励发电机的临界转速，大多在额定的六到八成）。 */
    public static final double BUILDS_UP = 0.7;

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
        return Math.max(0, Math.min(ElectricSources.DYNAMO_SHAFT_WATTS, wantedShaft));
    }

    /** 额定转速以上，调压器压着磁场，要多少发多少；以下磁场越来越弱，到临界转速全没了。 */
    @Override
    public TorqueCurve resistance() {
        double torque = demandWatts() / ratedSpeed(), rated = ratedSpeed();
        return torque <= 0 ? null : speed -> {
            double s = speed / rated;
            return torque * (s >= 1 ? 1 / s : Math.max(0, (s - BUILDS_UP) / (1 - BUILDS_UP)));
        };
    }

    /** 满载的转子转起来很重；这一块从几百瓦用到一百多千瓦，取十分之一秒的额定功。 */
    @Override
    public double inertia() {
        return Shafting.rotor(ElectricSources.DYNAMO_SHAFT_WATTS, ratedSpeed(), 0.1);
    }

    @Override
    protected void work(double ratio) {
        shaftWatts = lastResult().watts();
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
