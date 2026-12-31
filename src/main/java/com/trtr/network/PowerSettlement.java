package com.trtr.network;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 机械网络的每秒结算（docs/018 机械动力 模型）。只算功率，不算转速和扭矩。
 *
 * <pre>
 * 供给 = Σ 动力源功率（+ 飞轮放出的）
 * 需求 = Σ 负载额定功率 ÷ 该负载到最近动力源的传动效率
 * 供给 ≥ 需求：全部负载额定速度，富余的存进飞轮
 * 否则：全部负载速度 = 供给 ÷ 需求；低于 30% 停转
 * </pre>
 *
 * 传动效率 = 路径上每个部件和每条连接的 (1 − 损耗) 连乘，取效率最高的那条路径。
 */
public final class PowerSettlement {
    /** 低于这个比例整个网络停转。 */
    public static final double STOP_RATIO = 0.3;
    public static final double WOODEN_SHAFT_LOSS = 0.01;
    public static final double IRON_SHAFT_LOSS = 0.003;
    public static final double GEARBOX_LOSS = 0.03;
    public static final double BELT_LOSS = 0.05;
    /** 一条皮带最多跨的格数。 */
    public static final int BELT_SPAN = 8;
    /** 飞轮储能，焦耳。 */
    public static final double FLYWHEEL_JOULES = 20_000;

    /**
     * @param supply       动力源功率之和，W
     * @param ratedDemand  负载额定功率之和，W
     * @param grossDemand  计入传动损耗后要从源头取的功率，W
     * @param bufferWatts  飞轮本秒放出（正）或吸收（负）的功率，W
     * @param ratio        可用比例：0，或 0.3～1
     */
    public record Result(double supply, double ratedDemand, double grossDemand, double bufferWatts, double ratio) {
        public static final Result IDLE = new Result(0, 0, 0, 0, 0);

        /** 本秒耗在传动上的功率，W。 */
        public double lossWatts() {
            return (grossDemand - ratedDemand) * ratio;
        }

        public boolean overloaded() {
            return ratio < 1 && ratedDemand > 0;
        }
    }

    /** 供需比：够用为 1，不够按比例，低于 30% 为 0。没有负载时源空转，比例取 1。 */
    public static double ratio(double supply, double demand) {
        if (supply <= 0) return 0;
        if (demand <= 0 || supply >= demand) return 1;
        double ratio = supply / demand;
        return ratio < STOP_RATIO ? 0 : ratio;
    }

    /** 一串传动件的总效率。 */
    public static double efficiency(double... losses) {
        double efficiency = 1;
        for (double loss : losses) efficiency *= 1 - loss;
        return efficiency;
    }

    private record Load<K>(K key, double watts) {}

    /** 结算一个网络并把结果写回它的每个节点。 */
    public static <K, N extends PowerNode, E extends PowerLink> Result settle(NetworkGraph<K, N, E> graph,
            NetworkGraph.Component<K> component) {
        return settle(graph, component, key -> true);
    }

    /** @param awake 这个节点能不能干活；不能的只传动，不出力、不耗功，也不知道结果 */
    public static <K, N extends PowerNode, E extends PowerLink> Result settle(NetworkGraph<K, N, E> graph,
            NetworkGraph.Component<K> component, Predicate<K> awake) {
        double supply = 0;
        double rated = 0;
        Set<K> sources = new HashSet<>();
        List<Load<K>> loads = new ArrayList<>();
        List<EnergyBuffer> buffers = new ArrayList<>();
        // Endpoints may change the world (and so the graph) while they work: iterate over a copy.
        List<K> keys = component.nodes().stream().filter(awake).toList();
        if (keys.isEmpty()) return Result.IDLE;
        for (K key : keys) {
            N node = graph.node(key);
            double provides = node.supplyWatts();
            if (provides > 0) {
                supply += provides;
                sources.add(key);
            }
            double wants = node.demandWatts();
            if (wants > 0) {
                rated += wants;
                loads.add(new Load<>(key, wants));
            }
            EnergyBuffer buffer = node.buffer();
            if (buffer != null) {
                buffers.add(buffer);
                if (buffer.storedJoules() > 0) sources.add(key);
            }
        }
        double gross = 0;
        if (!loads.isEmpty() && !sources.isEmpty()) {
            // Path efficiencies only change with the topology or the set of running sources.
            NetworkPaths<K> paths = component.cached(sources, () -> NetworkPaths.from(graph, sources,
                    node -> -Math.log1p(-node.loss()), link -> -Math.log1p(-link.loss())));
            for (Load<K> load : loads) {
                gross += load.watts() / Math.exp(-paths.cost(load.key()));
            }
        } else {
            gross = rated;
        }
        double stored = 0;
        double room = 0;
        for (EnergyBuffer buffer : buffers) {
            stored += buffer.storedJoules();
            room += buffer.capacityJoules() - buffer.storedJoules();
        }
        // One step is one second, so joules and watts trade one for one.
        double buffered = 0;
        if (supply >= gross) {
            buffered = -Math.min(room, supply - gross);
        } else if (ratio(supply + stored, gross) > 0) {
            buffered = Math.min(stored, gross - supply);
        }
        double ratio = loads.isEmpty() ? ratio(supply, 0) : ratio(supply + Math.max(0, buffered), gross);
        if (buffered != 0) {
            double total = buffered > 0 ? stored : room;
            for (EnergyBuffer buffer : buffers) {
                double share = buffered > 0 ? buffer.storedJoules() : buffer.capacityJoules() - buffer.storedJoules();
                buffer.setStoredJoules(buffer.storedJoules() - buffered * share / total);
            }
        }
        Result result = new Result(supply, rated, gross, buffered, ratio);
        for (K key : keys) {
            N node = graph.node(key);
            if (node != null) node.settled(result);
        }
        return result;
    }

    private PowerSettlement() {}
}
