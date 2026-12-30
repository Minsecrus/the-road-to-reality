package com.trtr.electric;

import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.ElectricSources;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 直流发电机（docs/014 M4c 电源）：机械网络上的负载，电网上的电源，电功率 = 轴功率 × 效率（{@link MachineBuild}，标准是 85%）。
 *
 * 它只取电网用得上的那么多轴功率（需求 + 线损 + 蓄电池充电），并且不超过轴上此刻给得出的，
 * 所以一只水轮带不动满负荷的电解车间时不会把整条轴拖停，只是电网按比例降电流。
 */
public class DynamoBlockEntity extends MechanicalBlockEntity implements ElectricEndpoint {
    /** 轴上的余量留一点，免得刚好压在供需相等的线上。 */
    private static final double MARGIN = 0.97;

    private final class Node implements ElectricNode.Generator, ElectricNetwork.GridAware {
        @Override
        public double shaftWatts() {
            return shaftWatts;
        }

        @Override
        public double generationWatts() {
            return shaftWatts * build.efficiency();
        }

        @Override
        public void gridWants(double watts) {
            wantedShaft = watts / build.efficiency();
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            electric = result;
            if (shaftWatts > 0 && result.demand() > 0) {
                com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/induction");
            }
        }
    }

    private final Node node = new Node();
    private final ElectricPort port = new ElectricPort(this, node);
    private ElectricSettlement.Result electric = new ElectricSettlement.Result(0, 0, 0, 0, 0);
    private MachineBuild build = MachineBuild.STANDARD;
    private double shaftWatts;
    private double wantedShaft;
    private double availableShaft = Double.POSITIVE_INFINITY;
    private double asked;

    public DynamoBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.DYNAMO_ENTITY.get(), pos, state);
    }

    /** 上一秒从轴上得到的功率，W。 */
    public double shaftWatts() {
        return shaftWatts;
    }

    public ElectricSettlement.Result electricResult() {
        return electric;
    }

    // ---- what it is wound with

    public MachineBuild build() {
        return build;
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        build.save(tag);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        build = MachineBuild.load(tag);
    }

    @Override
    protected void applyImplicitComponents(net.minecraft.world.level.block.entity.BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        build = input.getOrDefault(ElectricModule.BUILD.get(), MachineBuild.STANDARD);
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!build.equals(MachineBuild.STANDARD)) builder.set(ElectricModule.BUILD.get(), build);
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
                watts(node.generationWatts())).append(" · ").append(ElectricBlockEntity.gridStatus(electric)), true);
    }
}
