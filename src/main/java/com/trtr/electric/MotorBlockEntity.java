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
 * 电动机（docs/018 电）：电网上的用电器，机械网络上的动力源，轴功率 = 电功率 × 效率（{@link MachineBuild}，标准是 85%），最多 10 kW。
 * 轴上的负载要多少它就向电网要多少；电网吃紧时按比例降速。
 */
public class MotorBlockEntity extends MechanicalBlockEntity implements ElectricEndpoint {
    private final class Node implements ElectricNode.Motor {
        @Override
        public double demandWatts() {
            return wantedElectric;
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            electric = result;
            electricWatts = wantedElectric * ratio;
        }
    }

    private final Node node = new Node();
    private final ElectricPort port = new ElectricPort(this, node);
    private ElectricSettlement.Result electric = new ElectricSettlement.Result(0, 0, 0, 0, 0);
    private MachineBuild build = MachineBuild.STANDARD;
    private double wantedElectric;
    private double electricWatts;
    private double output;

    public MotorBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.MOTOR_ENTITY.get(), pos, state);
    }

    /** 上一秒得到的电功率，W。 */
    public double electricWatts() {
        return electricWatts;
    }

    @Override
    public double supplyWatts() {
        output = electricWatts * build.efficiency();
        return output;
    }

    @Override
    protected void work(double ratio) {
        // What the shaft still lacks without this motor is what to ask the grid for next second.
        PowerSettlement.Result result = lastResult();
        double lacking = Math.max(0, result.grossDemand() - (result.supply() - output));
        wantedElectric = Math.min(ElectricSources.MOTOR_SHAFT_WATTS, lacking) / build.efficiency();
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
        player.displayClientMessage(Component.translatable("message.trtr.motor", watts(electricWatts), watts(output))
                .append(" · ").append(status()), true);
    }
}
