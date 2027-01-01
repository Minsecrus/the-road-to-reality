package com.trtr.electric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.EnergyBuffer;
import com.trtr.network.NetworkGraph;
import com.trtr.network.NetworkType;
import com.trtr.process.Conductors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 电网（docs/018 电）：相邻的电气方块连成一个网络，每秒按 network.ElectricSettlement 结算一次。
 * 结算之外这里还管三件要看整个网络才能定的事：告诉发电机各自要发多少电、过载时烧熔断器还是烧线、电报传信号。
 */
public final class ElectricNetwork {
    public static final NetworkType<ElectricNode, ElectricLink> TYPE = NetworkType.register("electric", ElectricNetwork::settle);

    /** 调得动出力的电源：结算后被告知下一秒该由它送多少电。全网要的（需求 + 线损 + 蓄电池充电）按各自拿得出多少分担。 */
    public interface GridAware {
        void gridWants(double watts);

        /** 开口要的话最多拿得出多少，W。带着重负荷的轴、烧不旺的锅炉后面那台报得小，就少分一些。 */
        double capacityWatts();

        /** 它当用电器的那张网还余得出多少，W（连它此刻取的在内）。变压器的一次侧要知道，才报得出对面的 {@link #capacityWatts}。 */
        default void gridSpares(double watts) {
        }

        /** 此刻是不是在往这张网送电；变压器的一次侧在取电，不算。 */
        default boolean generating() {
            return true;
        }

        /** 电是不是从转着的机器来的（隔着变压器、整流器也算）。 */
        default boolean fromMachine() {
            return false;
        }
    }

    /** 会过载的导体：导线、母线、熔断器。 */
    public interface Protective {
        boolean isFuse();

        boolean overCurrent();

        /** 熔断器跳开，或导线烧毁。 */
        void trip();
    }

    /** 电报机：一台按下电键，同一电网上其余的都收到。 */
    public interface Telegraph {
        boolean keyed();

        void receive(boolean signal);
    }

    private static int epoch;
    private static boolean dynamoFed;
    private static ElectricSettlement.Result lastResult;

    /** 每结算一个网络加一：电解槽用它判断槽组的缓存是不是这一次结算的。 */
    public static int epoch() {
        return epoch;
    }

    /** 正在结算的网络里有没有发电机在供电（电池供电不算，docs/014 里程碑）。 */
    public static boolean dynamoFed() {
        return dynamoFed;
    }

    /** 方块实体放进电网的节点；不是电气方块返回 null。 */
    public static ElectricNode nodeOf(BlockEntity entity) {
        if (entity instanceof ElectricEndpoint endpoint) return endpoint.electricNode();
        return entity instanceof ElectricNode node ? node : null;
    }

    /**
     * pos 处的电气方块此刻连着谁：六面相邻、导通的电气方块。
     * 邻居若是别的模块里只实现了 ElectricNode、自己不会入网的方块实体（电磁选机），adopt 为真时顺手把它接进来。
     */
    public static Map<BlockPos, ElectricLink> links(Level level, BlockPos pos, boolean adopt) {
        Map<BlockPos, ElectricLink> links = new HashMap<>();
        ElectricEndpoint self = level.getBlockEntity(pos) instanceof ElectricEndpoint endpoint ? endpoint : null;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (!level.isLoaded(next) || self != null && !self.connects(side)) continue;
            BlockEntity entity = level.getBlockEntity(next);
            if (entity instanceof ElectricEndpoint endpoint) {
                if (endpoint.conducts() && endpoint.connects(side.getOpposite())) links.put(next, ElectricLink.DIRECT);
            } else if (adopt && entity instanceof ElectricNode foreign) {
                NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = TYPE.graph(level);
                if (graph.node(next) != foreign) graph.add(next, foreign, links(level, next, false));
                links.put(next, ElectricLink.DIRECT);
            }
        }
        return links;
    }

    /** pos 处的节点若已不是那里的方块实体（被 adopt 进来的方块拆掉了），把它从图里去掉。 */
    public static void forget(Level level, BlockPos pos) {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = TYPE.graph(level);
        if (graph.contains(pos) && level.isLoaded(pos) && nodeOf(level.getBlockEntity(pos)) != graph.node(pos)) graph.remove(pos);
    }

    /** 图里记的连接是否就是 now（只比已经在图里的对端）。 */
    public static boolean sameLinks(Level level, BlockPos pos, Map<BlockPos, ElectricLink> now) {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = TYPE.graph(level);
        if (!graph.contains(pos)) return false;
        Set<BlockPos> wanted = new HashSet<>();
        for (BlockPos other : now.keySet()) if (graph.contains(other)) wanted.add(other);
        return wanted.equals(graph.links(pos).keySet());
    }

    /** 立即结算 pos 所在的电网一秒并返回结果；pos 不在电网里返回 null。游戏测试用。 */
    public static ElectricSettlement.Result settle(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof ElectricEndpoint endpoint) endpoint.ensureElectricJoined();
        lastResult = null;
        return TYPE.settle(level, pos) ? lastResult : null;
    }

    private static void settle(Level level, NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph,
            NetworkGraph.Component<BlockPos> component) {
        List<BlockPos> keys = new ArrayList<>(component.nodes());
        // Adopted nodes do not leave by themselves: drop the ones whose block entity is gone.
        boolean pruned = false;
        for (BlockPos key : keys) {
            if (level.isLoaded(key) && nodeOf(level.getBlockEntity(key)) != graph.node(key)) {
                graph.remove(key);
                pruned = true;
            }
        }
        if (pruned) return;
        keys.removeIf(key -> !graph.node(key).alwaysAwake() && !NetworkType.awake(level, key));
        if (keys.isEmpty()) return;
        epoch++;
        dynamoFed = false;
        List<GridAware> generators = new ArrayList<>();
        List<GridAware> passing = new ArrayList<>();
        double chargeWanted = 0;
        double unasked = 0;
        for (BlockPos key : keys) {
            ElectricNode node = graph.node(key);
            if (node instanceof ElectricNode.Generator generator && generator.shaftWatts() > 0) dynamoFed = true;
            if (node instanceof GridAware aware) {
                (aware.generating() ? generators : passing).add(aware);
                if (aware.generating()) dynamoFed |= aware.fromMachine();
            } else {
                unasked += node.generationWatts();
            }
            EnergyBuffer battery = node.battery();
            if (battery != null) {
                chargeWanted += ElectricSettlement.chargeRoom(battery);
            }
        }
        ElectricSettlement.Result result = ElectricSettlement.settle(graph, component, keys);
        lastResult = result;
        dynamoFed = false;
        if (!generators.isEmpty() || !passing.isEmpty()) share(result, generators, passing, chargeWanted, unasked);
        boolean clash = result.fault() | Synchronism.check(level, graph, keys);
        // Overload: a fuse acts before any wire burns. Two supplies that do not go together blow every fuse between them.
        List<Protective> fuses = new ArrayList<>();
        List<Protective> wires = new ArrayList<>();
        List<Telegraph> telegraphs = new ArrayList<>();
        for (BlockPos key : keys) {
            ElectricNode node = graph.node(key);
            if (node instanceof Protective protective && (protective.overCurrent() || clash && protective.isFuse())) {
                (protective.isFuse() ? fuses : wires).add(protective);
            }
            if (node instanceof Telegraph telegraph) telegraphs.add(telegraph);
        }
        switch (Conductors.trip(!fuses.isEmpty(), !wires.isEmpty())) {
            case FUSE -> fuses.forEach(Protective::trip);
            case WIRE -> wires.forEach(Protective::trip);
            default -> { }
        }
        relay(telegraphs);
    }

    /**
     * 下一秒各台该送多少：全网要的减去太阳电池板、原电池自己会给的，剩下的按各台拿得出多少分。弱的分得少，也就不会先到顶；
     * 加起来还不够时，每台都按自己的全部去拿。
     */
    private static void share(ElectricSettlement.Result result, List<GridAware> generators, List<GridAware> passing, double chargeWanted, double unasked) {
        double lossAtFull = result.ratio() > 0 ? result.lineLoss() / (result.ratio() * result.ratio()) : result.demand() * 0.1;
        double wanted = Math.max(0, result.demand() + lossAtFull + chargeWanted - unasked);
        double capacity = 0;
        // A single source takes it all; only a net of several, or one that feeds another net, needs to know what each can do.
        double[] each = new double[generators.size()];
        if (generators.size() > 1 || !passing.isEmpty()) {
            for (int k = 0; k < each.length; k++) capacity += each[k] = Math.max(0, generators.get(k).capacityWatts());
        }
        for (int k = 0; k < each.length; k++) {
            generators.get(k).gridWants(capacity <= 0 ? wanted / each.length : wanted * each[k] / capacity);
        }
        double spare = Math.max(0, capacity + unasked - result.demand() - lossAtFull);
        for (GridAware coil : passing) coil.gridSpares(spare);
    }

    private static void relay(List<Telegraph> telegraphs) {
        int keyed = 0;
        for (Telegraph telegraph : telegraphs) if (telegraph.keyed()) keyed++;
        for (Telegraph telegraph : telegraphs) telegraph.receive(keyed - (telegraph.keyed() ? 1 : 0) > 0);
    }

    /** 电键动了：不等下一次结算，立刻把信号传给同一电网上的其他电报机。 */
    public static void relayTelegraphs(Level level, BlockPos pos) {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = TYPE.graph(level);
        NetworkGraph.Component<BlockPos> component = graph.component(pos);
        if (component == null) return;
        List<Telegraph> telegraphs = new ArrayList<>();
        for (BlockPos key : new ArrayList<>(component.nodes())) {
            // One that has stopped sends and hears nothing, as in settle; asking it would pull its chunk in again.
            if (graph.node(key) instanceof Telegraph telegraph && NetworkType.awake(level, key)) telegraphs.add(telegraph);
        }
        relay(telegraphs);
    }

    private ElectricNetwork() {}
}
