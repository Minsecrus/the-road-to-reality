package com.trtr.electric;

import java.util.ArrayList;
import java.util.List;
import com.trtr.network.Carried;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.network.NetworkType;
import com.trtr.network.PowerSettlement;
import com.trtr.process.ElectricSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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
 *
 * 没人用的电从来没有发出来过：线上用得少，转子就少受力，轴上少取功。一秒里收下没送完的留在转子里（{@link Carried}），下一秒先用。
 */
public class DynamoBlockEntity extends WoundMachineBlockEntity implements ElectricEndpoint, com.trtr.measure.Wired {
    /** 轴上的余量留一点，免得刚好压在供需相等的线上。 */
    private static final double MARGIN = 0.97;
    /** 空载也转着、有电压：转子里留着这一点，J。 */
    private static final double IDLE_JOULES = 100;

    protected class Node implements ElectricNode.Generator, ElectricNetwork.GridAware {
        @Override
        public ElectricSupply supply() {
            return output();
        }

        @Override
        public double shaftWatts() {
            return shaftWatts;
        }

        /** 一步一秒，转子里有多少焦耳就送得出多少瓦。 */
        @Override
        public double generationWatts() {
            return rotor.joules();
        }

        @Override
        public void supplied(double watts) {
            sending = watts;
            rotor.give(watts);
        }

        @Override
        public void gridWants(double watts) {
            wanted = watts;
        }

        @Override
        public double capacityWatts() {
            return DynamoBlockEntity.this.capacityWatts();
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            electric = result;
            sent = sending;
            sending = 0;
            if (shaftWatts > 0 && result.demand() > 0) {
                com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/induction");
            }
        }
    }

    private final Node node = createNode();
    private final ElectricPort port = new ElectricPort(this, node);
    private ElectricSettlement.Result electric = new ElectricSettlement.Result(0, 0, 0, 0, 0);
    private final Carried rotor = new Carried();
    private double shaftWatts;
    private double sending, sent;
    private double wanted;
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

    /** 上一秒真正送上线的电，W。 */
    public double sentWatts() {
        return sent;
    }

    public ElectricSettlement.Result electricResult() {
        return electric;
    }

    // ---- mechanical side

    @Override
    public double demandWatts() {
        asked = uncoupled() ? 0 : Math.max(0, Math.min(ElectricSources.DYNAMO_SHAFT_WATTS, Math.min(rotor.lacking(wanted, IDLE_JOULES) / efficiency(), availableShaft)));
        return asked;
    }

    /** 被甩出来、还没重新并上的时候不从轴上取力。 */
    protected boolean uncoupled() {
        return false;
    }

    @Override
    protected void work(double ratio) {
        shaftWatts = asked * ratio;
        rotor.take(shaftWatts * efficiency());
        if (ratio <= 0) rotor.stop(); // the shaft stands still, and the rotor with it
        PowerSettlement.Result result = lastResult();
        // Several dynamos on one shaft share what the other loads leave: none of them may count the whole of it as its own.
        double theirs = 0;
        int machines = 0;
        for (DynamoBlockEntity machine : onThisShaft()) {
            theirs += machine.asked;
            machines++;
        }
        double left = Math.max(0, result.supply() - Math.max(0, result.grossDemand() - theirs)) * MARGIN;
        availableShaft = left >= theirs ? asked + (left - theirs) / Math.max(1, machines) : asked * left / theirs;
    }

    private List<DynamoBlockEntity> onThisShaft() {
        var component = networkComponent();
        if (component == null) return List.of(this);
        List<BlockPos> places = component.cached("trtr:dynamos", () -> component.nodes().stream()
                .filter(pos -> level.isLoaded(pos) && level.getBlockEntity(pos) instanceof DynamoBlockEntity).toList());
        List<DynamoBlockEntity> machines = new ArrayList<>();
        for (BlockPos pos : places) {
            if (NetworkType.awake(level, pos) && level.getBlockEntity(pos) instanceof DynamoBlockEntity machine) machines.add(machine);
        }
        return machines.isEmpty() ? List.of(this) : machines;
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
        player.displayClientMessage(Component.empty().append(labour()).append(" · ").append(ElectricBlockEntity.gridStatus(this, electric)), true);
    }

    /** 机器出多大力听得出来：空转嗡嗡响，带重了声音发沉。带着两只电表的人还知道送出多少。 */
    protected Component labour() {
        double most = Math.max(capacityWatts(), sent);
        String key = ratio() <= 0 ? "still" : sent < 1 ? "idle" : sent < 0.5 * most ? "easy" : sent < 0.95 * most ? "working" : "straining";
        var text = Component.translatable("sense.trtr.machine." + key);
        Component current = com.trtr.knowledge.Senses.current(this, measuredAmperes(), measuredVolts());
        return current.getString().isEmpty() ? text : text.append(" · ").append(current);
    }

    private double capacityWatts() {
        return Math.min(ElectricSources.DYNAMO_SHAFT_WATTS, availableShaft) * efficiency();
    }

    // ---- 测点：出线的端子

    @Override
    public double measuredVolts() {
        return ratio() <= 0 ? 0 : ElectricBlockEntity.volts(electric);
    }

    @Override
    public double measuredAmperes() {
        return ElectricSettlement.amperes(sent, 0, electric.supply().volts());
    }

    @Override
    public double measuredHertz() {
        return 0;
    }

    @Override
    public double measuredWatts() {
        return sent;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (rotor.joules() > 0) tag.putDouble("rotor", rotor.joules());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        rotor.restore(tag.getDouble("rotor"));
    }
}
