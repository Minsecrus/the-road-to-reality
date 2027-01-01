package com.trtr.network;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 一个机械网络分成几根轴：咬死的连在一起算一根，轴与轴之间是皮带。只随拓扑变，缓存在分量上。
 */
final class ShaftLayout<K, N extends PowerNode> {
    /** 一条皮带连着的两个节点。 */
    record Belt(int from, int to) {}

    final List<K> keys;
    final List<N> nodes;
    /** 每个节点属于第几根轴；它自己的转速是这根轴基准转速的几倍。 */
    final int[] shaft;
    final double[] gear;
    /** 从每根轴的第一个节点走出去的树：先后次序，和每个节点是从哪个节点走到的（头一个是 −1）。扭矩沿着它一段段传过去。 */
    final int[] order;
    final int[] parent;
    final int shafts;
    /** 每根轴上最快的那段是基准的几倍。 */
    final double[] fastest;
    /** 一圈齿轮两条路算出来的转速对不上：别死了，转不动。 */
    final boolean[] jammed;
    final List<Belt> belts = new ArrayList<>();
    private final Map<K, Integer> index = new HashMap<>();
    private Set<K> routedFrom;
    private double[] efficiency;

    <E extends PowerLink> ShaftLayout(NetworkGraph<K, N, E> graph, NetworkGraph.Component<K> component,
            PowerSettlement.Faces<K, N> faces) {
        keys = List.copyOf(component.nodes());
        nodes = new ArrayList<>(keys.size());
        for (K key : keys) {
            index.put(key, nodes.size());
            nodes.add(graph.node(key));
        }
        shaft = new int[keys.size()];
        gear = new double[keys.size()];
        order = new int[keys.size()];
        parent = new int[keys.size()];
        int walked = 0;
        Arrays.fill(shaft, -1);
        Arrays.fill(parent, -1);
        List<Double> top = new ArrayList<>();
        List<Boolean> stuck = new ArrayList<>();
        for (int seed = 0; seed < shaft.length; seed++) {
            if (shaft[seed] >= 0) continue;
            int id = top.size();
            double highest = 1;
            boolean clash = false;
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            shaft[seed] = id;
            gear[seed] = 1;
            queue.add(seed);
            while (!queue.isEmpty()) {
                int at = queue.poll();
                order[walked++] = at;
                K key = keys.get(at);
                for (Map.Entry<K, E> link : graph.links(key).entrySet()) {
                    int next = index.get(link.getKey());
                    if (link.getValue().belt()) {
                        if (at < next) belts.add(new Belt(at, next));
                        continue;
                    }
                    double turns = gear[at] * faces.ratio(key, nodes.get(at), link.getKey())
                            / faces.ratio(link.getKey(), nodes.get(next), key);
                    if (shaft[next] < 0) {
                        shaft[next] = id;
                        gear[next] = turns;
                        parent[next] = at;
                        highest = Math.max(highest, turns);
                        queue.add(next);
                    } else if (Math.abs(turns / gear[next] - 1) > 1e-6) {
                        clash = true;
                    }
                }
            }
            top.add(highest);
            stuck.add(clash);
        }
        shafts = top.size();
        fastest = top.stream().mapToDouble(Double::doubleValue).toArray();
        jammed = new boolean[shafts];
        for (int i = 0; i < shafts; i++) jammed[i] = stuck.get(i);
    }

    /**
     * 力从最近的动力源（或者把力带进这根轴的那只皮带轮）走到每个节点，还剩几成。取损失最小的路；
     * 只在出力的动力源换了的时候重算。皮带自己的丢速不在这里算。
     */
    <E extends PowerLink> double[] efficiency(NetworkGraph<K, N, E> graph, Set<K> sources) {
        if (sources.equals(routedFrom)) return efficiency;
        NetworkPaths<K> paths = NetworkPaths.from(graph, sources, node -> -Math.log1p(-node.loss()), link -> 0);
        double[] entered = new double[shaft.length];
        efficiency = new double[shaft.length];
        Arrays.fill(efficiency, 1);
        for (K key : paths.order()) {
            int at = index.get(key);
            K before = paths.parent(key);
            if (before != null) {
                int from = index.get(before);
                entered[at] = shaft[from] == shaft[at] ? entered[from] : paths.cost(before);
            }
            efficiency[at] = Math.exp(entered[at] - paths.cost(key));
        }
        routedFrom = sources;
        return efficiency;
    }
}
