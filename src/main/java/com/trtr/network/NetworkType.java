package com.trtr.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * 一种网络（机械、电、流体、气体）在游戏里的接线：每个世界一张图，每个网络每秒结算一次。
 * 图不存档：方块实体加载时加入、卸载时退出（见 {@link NetworkNodeBlockEntity}）。
 *
 * @param <N> 节点类型
 * @param <E> 连接类型
 */
public final class NetworkType<N, E> {
    public static final int STEP_TICKS = 20;

    /** 结算一个网络一秒。 */
    @FunctionalInterface
    public interface Settler<N, E> {
        void settle(Level level, NetworkGraph<BlockPos, N, E> graph, NetworkGraph.Component<BlockPos> component);
    }

    /**
     * pos 处的设备此刻能不能干活：和原版的方块实体同一条线，区块在运转才算。
     * <p>
     * 区块离开运转范围以后还会在内存里留一阵，里面的设备也还在图上。这时去看它的方块，会把区块重新拉进来，过后又卸，下一秒再来一遍，
     * 于是永远卸不掉。所以停着的节点只当一段轴、一段导线，不问它要什么、给什么，也不告诉它结果。
     */
    public static boolean awake(Level level, BlockPos pos) {
        return !(level instanceof ServerLevel server) || server.shouldTickBlocksAt(ChunkPos.asLong(pos));
    }

    private static final List<NetworkType<?, ?>> ALL = new CopyOnWriteArrayList<>();

    private final String name;
    private final Settler<N, E> settler;
    private final Map<Level, NetworkGraph<BlockPos, N, E>> graphs = new WeakHashMap<>();

    private NetworkType(String name, Settler<N, E> settler) {
        this.name = name;
        this.settler = settler;
    }

    /** 登记一种网络。在模块的静态初始化里调用一次。 */
    public static <N, E> NetworkType<N, E> register(String name, Settler<N, E> settler) {
        NetworkType<N, E> type = new NetworkType<>(name, settler);
        ALL.add(type);
        return type;
    }

    public static List<NetworkType<?, ?>> all() {
        return ALL;
    }

    public String name() {
        return name;
    }

    /** 这个世界的图。只在服务端使用。 */
    public NetworkGraph<BlockPos, N, E> graph(Level level) {
        return graphs.computeIfAbsent(level, key -> new NetworkGraph<>());
    }

    /** 立即结算 pos 所在的网络一秒。游戏测试用它推进，不必等真实时间。 */
    public boolean settle(Level level, BlockPos pos) {
        NetworkGraph<BlockPos, N, E> graph = graph(level);
        NetworkGraph.Component<BlockPos> component = graph.component(pos);
        if (component == null) return false;
        settler.settle(level, graph, component);
        return true;
    }

    /** 每刻调用：把各网络按编号错开，每个网络每 20 刻结算一次。 */
    void tick(Level level) {
        NetworkGraph<BlockPos, N, E> graph = graphs.get(level);
        if (graph == null || graph.size() == 0) return;
        long time = level.getGameTime();
        List<NetworkGraph.Component<BlockPos>> due = null;
        for (NetworkGraph.Component<BlockPos> component : graph.components()) {
            if (Math.floorMod(time + component.id(), STEP_TICKS) == 0) {
                if (due == null) due = new ArrayList<>();
                due.add(component);
            }
        }
        if (due == null) return;
        for (NetworkGraph.Component<BlockPos> component : due) {
            if (component.size() == 0) continue;
            long sample = com.trtr.integration.StepProbe.enter(); // docs/053: 结算整网一次要多久
            settler.settle(level, graph, component);
            com.trtr.integration.StepProbe.exit(name, component.size(), sample);
        }
    }

    void forget(Level level) {
        graphs.remove(level);
    }
}
