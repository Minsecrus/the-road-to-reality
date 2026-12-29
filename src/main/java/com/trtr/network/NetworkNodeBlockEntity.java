package com.trtr.network;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 网络节点方块实体的基类（docs/023 方块实体基类）：加载时加入所属网络，移除或区块卸载时退出。
 * 子类说明自己属于哪种网络、节点对象是什么、此刻连着哪些位置。
 * 连接状况改变（离合器通断、挂上皮带）后调用 {@link #rejoinNetwork()}。
 */
public abstract class NetworkNodeBlockEntity<N, E> extends BlockEntity {
    private boolean joined;
    private boolean refused;

    protected NetworkNodeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected abstract NetworkType<N, E> networkType();

    /** 放进图里的节点对象，通常就是 this。 */
    protected abstract N networkNode();

    /**
     * 此刻的连接：对端位置 → 连接类型。可以包含尚未加入网络的位置，图会忽略它们，
     * 等对端加入时由对端带上这条连接。实现里访问邻居前先用 level.isLoaded 判断，不要触发区块加载。
     */
    protected abstract Map<BlockPos, E> networkLinks();

    private boolean serverSide() {
        return level != null && !level.isClientSide() && !isRemoved();
    }

    /** 确保已在网络中。方块实体的 onLoad 晚一刻才来，需要立刻用网络的地方先调用它。 */
    public final boolean ensureJoined() {
        if (joined || !serverSide()) return joined;
        NetworkGraph.AddResult result = networkType().graph(level).add(worldPosition, networkNode(), networkLinks());
        joined = result == NetworkGraph.AddResult.ADDED;
        refused = !joined;
        return joined;
    }

    public final void leaveNetwork() {
        if (joined && level != null && !level.isClientSide()) {
            networkType().graph(level).remove(worldPosition);
        }
        joined = false;
    }

    /** 连接变了：退出再加入，分量随之合并或分裂。 */
    public final void rejoinNetwork() {
        leaveNetwork();
        refused = false;
        ensureJoined();
    }

    /** 上次加入被拒绝：合并后的网络会超过 {@link NetworkGraph#MAX_NODES} 个节点。 */
    public final boolean networkRefused() {
        return refused;
    }

    /** 所在的网络；不在任何网络中返回 null。 */
    public final NetworkGraph.Component<BlockPos> networkComponent() {
        return ensureJoined() ? networkType().graph(level).component(worldPosition) : null;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!refused) ensureJoined();
    }

    @Override
    public void setRemoved() {
        leaveNetwork();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        leaveNetwork();
        super.onChunkUnloaded();
    }
}
