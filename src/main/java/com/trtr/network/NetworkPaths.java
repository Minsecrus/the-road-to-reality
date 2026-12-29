package com.trtr.network;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.ToDoubleFunction;

/**
 * 从一组源出发的最小代价路径（Dijkstra）。机械网络用它算传动效率，电网用它算线路电阻。
 * 路径代价 = 途经节点的代价之和（含两端）+ 途经连接的代价之和。
 */
public final class NetworkPaths<K> {
    private final Map<K, Double> cost = new HashMap<>();
    private final Map<K, K> parent = new HashMap<>();
    private final List<K> order = new ArrayList<>();

    private record Visit<K>(K key, double cost) {}

    public static <K, N, E> NetworkPaths<K> from(NetworkGraph<K, N, E> graph, Collection<K> sources,
            ToDoubleFunction<? super N> nodeCost, ToDoubleFunction<? super E> linkCost) {
        NetworkPaths<K> paths = new NetworkPaths<>();
        PriorityQueue<Visit<K>> queue = new PriorityQueue<>((a, b) -> Double.compare(a.cost(), b.cost()));
        Map<K, Double> best = new HashMap<>();
        for (K source : sources) {
            if (!graph.contains(source)) continue;
            double start = nodeCost.applyAsDouble(graph.node(source));
            best.put(source, start);
            queue.add(new Visit<>(source, start));
        }
        while (!queue.isEmpty()) {
            Visit<K> visit = queue.poll();
            if (paths.cost.containsKey(visit.key()) || visit.cost() > best.get(visit.key())) continue;
            paths.cost.put(visit.key(), visit.cost());
            paths.order.add(visit.key());
            for (Map.Entry<K, E> link : graph.links(visit.key()).entrySet()) {
                K next = link.getKey();
                if (paths.cost.containsKey(next)) continue;
                double total = visit.cost() + linkCost.applyAsDouble(link.getValue())
                        + nodeCost.applyAsDouble(graph.node(next));
                Double known = best.get(next);
                if (known == null || total < known) {
                    best.put(next, total);
                    paths.parent.put(next, visit.key());
                    queue.add(new Visit<>(next, total));
                }
            }
        }
        return paths;
    }

    public boolean reaches(K key) {
        return cost.containsKey(key);
    }

    /** 到最近的源的路径代价；到不了返回正无穷。 */
    public double cost(K key) {
        Double value = cost.get(key);
        return value == null ? Double.POSITIVE_INFINITY : value;
    }

    /** 路径上朝源方向的上一个节点；源本身返回 null。 */
    public K parent(K key) {
        return parent.get(key);
    }

    /** 按代价从小到大排列的可达节点（源在前）。倒序遍历即从叶到根。 */
    public List<K> order() {
        return order;
    }
}
