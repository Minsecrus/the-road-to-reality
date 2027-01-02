package com.trtr.circuit;

import com.trtr.electric.ElectricBlockEntity;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 示波器：阴极射线管（Braun 1897）加一个锯齿波扫描。贴着一台装了板子的机器放，看板子上任何一点的波形；
 * 自己接着的电线上是交流电的话，也看得见那条正弦波。波形在客户端照板子现算，服务器不多做一件事。
 */
public class ScopeBlockEntity extends ElectricBlockEntity implements com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

    /** 灯丝、高压和扫描一共要这么多。 */
    public static final double WATTS = 60;

    private boolean powered;

    public ScopeBlockEntity(BlockPos pos, BlockState state) {
        super(CircuitModule.SCOPE_ENTITY.get(), pos, state);
    }

    @Override
    public double demandWatts() {
        return WATTS;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        powered = ratio > 0.8;
        com.trtr.block.RunningState.show(this, powered);
    }

    private BoardMachineBlockEntity machine() {
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof BoardMachineBlockEntity machine && !machine.boardStack().isEmpty()) return machine;
        }
        return null;
    }

    @Override
    public void useEmpty(Player player) {
        if (!powered) {
            player.displayClientMessage(Component.translatable("message.trtr.circuit.scope_dark"), true);
        } else if (player instanceof ServerPlayer server) {
            CircuitPayloads.show(server, worldPosition, panel(level.registryAccess()), true);
        }
    }

    public CompoundTag panel(HolderLookup.Provider registries) {
        BoardMachineBlockEntity machine = machine();
        CompoundTag tag = machine == null ? new CompoundTag() : machine.panel(registries);
        ElectricSupply supply = lastResult().supply();
        tag.putBoolean("scope", true);
        tag.putDouble("line_volts", energised() ? supply.volts() * ratio() : 0);
        tag.putDouble("line_hertz", supply.hertz());
        return tag;
    }
}
