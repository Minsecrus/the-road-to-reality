package com.trtr.network;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 网络图（docs/023 网络、docs/026）：机械、电、流体、气体四种网络共用。
 * 节点按键（游戏里是 BlockPos）存放，连接带类型；放置、移除时增量维护连通分量，
 * 重建只在受影响的分量内进行。纯 Java，不依赖 Minecraft。
 *
 * 图里只有"在场"的节点：区块卸载时节点退出，重新加载时再加入，所以未加载的部分自然视为不存在。
 *
 * @param <K> 节点键
 * @param <N> 节点负载
 * @param <E> 连接类型
 */
public final class NetworkGraph<K, N, E> {
    /** 单个网络的节点上限（docs/023）。 */
    public static final int MAX_NODES = 4096;

    public enum AddResult {
        ADDED,
        /** 合并后的网络会超过上限，节点没有加入，图保持原样。 */
        TOO_LARGE
    }

    /** 一个连通分量，即一个网络。 */
    public static final class Component<K> {
        private final int id;
        private Set<K> members = new LinkedHashSet<>();
        private Object cacheKey;
        private Object cacheValue;
        private final Map<String, Object> kept = new HashMap<>();

        private Component(int id) {
            this.id = id;
        }

        /** 稳定的编号，用来把各网络的结算错开到不同的刻。 */
        public int id() {
            return id;
        }

        public Set<K> nodes() {
            return Collections.unmodifiableSet(members);
        }

        public int size() {
            return members.size();
        }

        /** 依附于拓扑的缓存：成员或连接一变就作废。只留一条。 */
        @SuppressWarnings("unchecked")
        public <T> T cached(Object key, Supplier<T> compute) {
            if (cacheKey == null || !cacheKey.equals(key)) {
                cacheValue = compute.get();
                cacheKey = key;
            }
            return (T) cacheValue;
        }

        /** 同样依附于拓扑，按名字各留一条，互不挤掉：分组、有没有某种部件。 */
        @SuppressWarnings("unchecked")
        public <T> T kept(String name, Supplier<T> compute) {
            if (!kept.containsKey(name)) kept.put(name, compute.get());
            return (T) kept.get(name);
        }

        private void invalidate() {
            cacheKey = null;
            cacheValue = null;
            kept.clear();
        }
    }

    private final int maxNodes;
    private final Map<K, N> nodes = new HashMap<>();
    private final Map<K, Map<K, E>> edges = new HashMap<>();
    private final Map<K, Component<K>> componentOf = new HashMap<>();
    private final Set<Component<K>> components = new LinkedHashSet<>();
    private int nextId;

    public NetworkGraph() {
        this(MAX_NODES);
    }

    public NetworkGraph(int maxNodes) {
        this.maxNodes = maxNodes;
    }

    public int maxNodes() {
        return maxNodes;
    }

    public boolean contains(K key) {
        return nodes.containsKey(key);
    }

    public N node(K key) {
        return nodes.get(key);
    }

    public int size() {
        return nodes.size();
    }

    /** 这个节点的连接：对端 → 类型。不在图里返回空表。 */
    public Map<K, E> links(K key) {
        Map<K, E> links = edges.get(key);
        return links == null ? Map.of() : Collections.unmodifiableMap(links);
    }

    public Component<K> component(K key) {
        return componentOf.get(key);
    }

    public Collection<Component<K>> components() {
        return Collections.unmodifiableSet(components);
    }

    /**
     * 加入节点。links 里不在图中的对端被忽略（对端以后加入时由它带上这条连接）。
     * 已在图中的键先移除再加入。合并后超过上限则拒绝。
     */
    public AddResult add(K key, N node, Map<K, E> links) {
        if (nodes.containsKey(key)) {
            remove(key);
        }
        Map<K, E> present = new HashMap<>();
        Set<Component<K>> touched = new LinkedHashSet<>();
        int merged = 1;
        for (Map.Entry<K, E> link : links.entrySet()) {
            Component<K> other = componentOf.get(link.getKey());
            if (other == null || link.getKey().equals(key)) continue;
            present.put(link.getKey(), link.getValue());
            if (touched.add(other)) merged += other.size();
        }
        if (merged > maxNodes) {
            return AddResult.TOO_LARGE;
        }
        Component<K> target = merge(touched);
        nodes.put(key, node);
        edges.put(key, present);
        for (Map.Entry<K, E> link : present.entrySet()) {
            edges.get(link.getKey()).put(key, link.getValue());
        }
        target.members.add(key);
        target.invalidate();
        componentOf.put(key, target);
        return AddResult.ADDED;
    }

    /** 在两个已有节点之间加一条连接。合并后超限返回 false，图不变。 */
    public boolean connect(K a, K b, E link) {
        Component<K> first = componentOf.get(a);
        Component<K> second = componentOf.get(b);
        if (first == null || second == null || a.equals(b)) return false;
        if (first != second) {
            if (first.size() + second.size() > maxNodes) return false;
            Set<Component<K>> both = new LinkedHashSet<>(List.of(first, second));
            merge(both);
        }
        edges.get(a).put(b, link);
        edges.get(b).put(a, link);
        componentOf.get(a).invalidate();
        return true;
    }

    /** 断开一条连接；网络可能因此分裂。 */
    public void disconnect(K a, K b) {
        Map<K, E> links = edges.get(a);
        if (links == null || links.remove(b) == null) return;
        edges.get(b).remove(a);
        split(componentOf.get(a), List.of(a, b));
    }

    /** 移除节点及其全部连接；网络可能因此分裂。 */
    public void remove(K key) {
        if (nodes.remove(key) == null) return;
        Component<K> component = componentOf.remove(key);
        Map<K, E> links = edges.remove(key);
        for (K other : links.keySet()) {
            edges.get(other).remove(key);
        }
        component.members.remove(key);
        if (component.members.isEmpty()) {
            components.remove(component);
            return;
        }
        split(component, new ArrayList<>(links.keySet()));
    }

    public void clear() {
        nodes.clear();
        edges.clear();
        componentOf.clear();
        components.clear();
    }

    /** Merge everything into the largest of the given components (or a new one) and return it. */
    private Component<K> merge(Set<Component<K>> parts) {
        Component<K> target = null;
        for (Component<K> part : parts) {
            if (target == null || part.size() > target.size()) target = part;
        }
        if (target == null) {
            target = new Component<>(nextId++);
            components.add(target);
            return target;
        }
        for (Component<K> part : parts) {
            if (part == target) continue;
            for (K member : part.members) {
                componentOf.put(member, target);
            }
            target.members.addAll(part.members);
            components.remove(part);
        }
        target.invalidate();
        return target;
    }

    /**
     * After an edge or node was removed: flood from the former neighbours. Only this component is visited.
     * The largest piece keeps the component's identity, the others become new components.
     */
    private void split(Component<K> component, List<K> seeds) {
        component.invalidate();
        if (seeds.size() < 2) return;
        Set<K> seen = new HashSet<>();
        List<Set<K>> pieces = new ArrayList<>();
        for (K seed : seeds) {
            if (seen.contains(seed)) continue;
            Set<K> piece = new LinkedHashSet<>();
            ArrayDeque<K> queue = new ArrayDeque<>();
            queue.add(seed);
            seen.add(seed);
            while (!queue.isEmpty()) {
                K current = queue.poll();
                piece.add(current);
                for (K next : edges.get(current).keySet()) {
                    if (seen.add(next)) queue.add(next);
                }
            }
            pieces.add(piece);
            if (pieces.size() == 1 && piece.size() == component.size()) return; // still in one piece
        }
        Set<K> largest = pieces.getFirst();
        for (Set<K> piece : pieces) {
            if (piece.size() > largest.size()) largest = piece;
        }
        for (Set<K> piece : pieces) {
            if (piece == largest) continue;
            Component<K> fresh = new Component<>(nextId++);
            fresh.members = piece;
            components.add(fresh);
            for (K member : piece) {
                componentOf.put(member, fresh);
            }
        }
        component.members = largest;
    }
}
