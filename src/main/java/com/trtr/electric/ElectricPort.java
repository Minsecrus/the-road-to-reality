package com.trtr.electric;

import java.util.Map;
import com.trtr.network.ElectricNode;
import com.trtr.network.NetworkGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 不能继承 {@link ElectricBlockEntity} 的方块实体接入电网用的接口件：
 * 在 onLoad 里 join，在 setRemoved 和 onChunkUnloaded 里 leave。
 */
public final class ElectricPort {
    private final BlockEntity owner;
    private final ElectricNode node;
    private boolean joined;

    public ElectricPort(BlockEntity owner, ElectricNode node) {
        this.owner = owner;
        this.node = node;
    }

    private boolean serverSide() {
        Level level = owner.getLevel();
        return level != null && !level.isClientSide();
    }

    public boolean join() {
        if (joined || !serverSide() || owner.isRemoved()) return joined;
        Level level = owner.getLevel();
        BlockPos pos = owner.getBlockPos();
        joined = ElectricNetwork.TYPE.graph(level).add(pos, node, ElectricNetwork.links(level, pos, true))
                == NetworkGraph.AddResult.ADDED;
        return joined;
    }

    public void leave() {
        if (joined && serverSide()) {
            ElectricNetwork.TYPE.graph(owner.getLevel()).remove(owner.getBlockPos());
        }
        joined = false;
    }

    public void refresh() {
        if (!serverSide() || owner.isRemoved()) return;
        Level level = owner.getLevel();
        Map<BlockPos, ElectricLink> now = ElectricNetwork.links(level, owner.getBlockPos(), true);
        if (!joined || !ElectricNetwork.sameLinks(level, owner.getBlockPos(), now)) {
            leave();
            join();
        }
    }

    public NetworkGraph.Component<BlockPos> component() {
        return join() ? ElectricNetwork.TYPE.graph(owner.getLevel()).component(owner.getBlockPos()) : null;
    }
}
