package com.trtr.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 网络图（docs/023 网络、docs/026）：连通分量的增量维护、上限、缺席节点。 */
class NetworkGraphTest {
    private static Map<Integer, String> links(int... keys) {
        Map<Integer, String> links = new HashMap<>();
        for (int key : keys) links.put(key, "shaft");
        return links;
    }

    /** 0 - 1 - 2 - ... - (n-1) */
    private static NetworkGraph<Integer, String, String> chain(int length, int cap) {
        NetworkGraph<Integer, String, String> graph = new NetworkGraph<>(cap);
        for (int i = 0; i < length; i++) {
            assertEquals(NetworkGraph.AddResult.ADDED, graph.add(i, "node" + i, i == 0 ? links() : links(i - 1)));
        }
        return graph;
    }

    /** 随机加、删、换、断、连几千步，每一步增量维护的分量都要等于从头洪水填充的结果。 */
    @Test
    void componentsAlwaysMatchAFloodFill() {
        Random random = new Random(11);
        for (int cap : new int[] {1000, 6}) {
            NetworkGraph<Integer, String, String> graph = new NetworkGraph<>(cap);
            Map<Integer, Set<Integer>> expected = new HashMap<>();
            for (int step = 0; step < 4000; step++) {
                int key = random.nextInt(30);
                int other = random.nextInt(30);
                switch (random.nextInt(5)) {
                    case 0, 1 -> { // also names neighbours the graph does not hold (unloaded chunks)
                        int[] named = random.ints(random.nextInt(4), 0, 30).filter(n -> n != key).toArray();
                        Map<Integer, Set<Integer>> after = copyWithout(expected, key);
                        after.put(key, new HashSet<>());
                        for (int n : named) if (after.containsKey(n)) connect(after, key, n);
                        if (flood(after, key).size() <= cap) {
                            assertEquals(NetworkGraph.AddResult.ADDED, graph.add(key, "n" + step, links(named)));
                            expected = after;
                        } else {
                            assertEquals(NetworkGraph.AddResult.TOO_LARGE, graph.add(key, "n" + step, links(named)));
                            expected = copyWithout(expected, key); // a node added again is taken out first
                        }
                    }
                    case 2 -> {
                        graph.remove(key);
                        expected = copyWithout(expected, key);
                    }
                    case 3 -> {
                        graph.disconnect(key, other);
                        if (expected.containsKey(key) && expected.containsKey(other)) {
                            expected.get(key).remove(other);
                            expected.get(other).remove(key);
                        }
                    }
                    default -> {
                        if (graph.connect(key, other, "belt")) connect(expected, key, other);
                        else if (key != other && expected.containsKey(key) && expected.containsKey(other)) {
                            assertTrue(flood(expected, key).size() + flood(expected, other).size() > cap);
                        }
                    }
                }
                Set<Set<Integer>> pieces = new HashSet<>();
                for (int node : expected.keySet()) {
                    Set<Integer> piece = flood(expected, node);
                    pieces.add(piece);
                    assertEquals(piece.size(), graph.component(node).size());
                    assertEquals(expected.get(node), graph.links(node).keySet());
                    for (int member : piece) assertSame(graph.component(node), graph.component(member));
                    assertTrue(piece.size() <= cap);
                }
                assertEquals(pieces.size(), graph.components().size());
                assertEquals(expected.size(), graph.size());
            }
        }
    }

    private static void connect(Map<Integer, Set<Integer>> graph, int a, int b) {
        graph.get(a).add(b);
        graph.get(b).add(a);
    }

    private static Map<Integer, Set<Integer>> copyWithout(Map<Integer, Set<Integer>> graph, int key) {
        Map<Integer, Set<Integer>> copy = new HashMap<>();
        graph.forEach((node, links) -> {
            if (node == key) return;
            Set<Integer> kept = new HashSet<>(links);
            kept.remove(key);
            copy.put(node, kept);
        });
        return copy;
    }

    private static Set<Integer> flood(Map<Integer, Set<Integer>> graph, int start) {
        Set<Integer> seen = new HashSet<>(Set.of(start));
        ArrayDeque<Integer> open = new ArrayDeque<>(seen);
        while (!open.isEmpty()) {
            for (int next : graph.get(open.pop())) if (seen.add(next)) open.add(next);
        }
        return seen;
    }

    @Test
    void theLargerPieceKeepsItsIdentityWhenANetworkSplits() {
        NetworkGraph<Integer, String, String> graph = chain(7, 100);
        NetworkGraph.Component<Integer> before = graph.component(0);
        graph.remove(2);
        assertEquals(2, graph.components().size());
        assertNotSame(graph.component(0), graph.component(6));
        // The larger piece keeps the identity (and so its settlement phase).
        assertSame(before, graph.component(6));
    }

    @Test
    void theTopologyCacheIsDroppedWhenTheNetworkChanges() {
        NetworkGraph<Integer, String, String> graph = chain(3, 100);
        int[] computed = {0};
        NetworkGraph.Component<Integer> component = graph.component(0);
        assertEquals("v", component.cached("key", () -> { computed[0]++; return "v"; }));
        component.cached("key", () -> { computed[0]++; return "v"; });
        assertEquals(1, computed[0]);
        component.cached("other key", () -> { computed[0]++; return "v"; });
        assertEquals(2, computed[0]);
        graph.add(3, "new", links(2));
        graph.component(0).cached("other key", () -> { computed[0]++; return "v"; });
        assertEquals(3, computed[0]);
    }

    @Test
    void pathsFollowTheCheapestRouteFromTheNearestSource() {
        // 0 -(1)- 1 -(1)- 2 -(1)- 3, plus a costly shortcut 0 -(5)- 3
        NetworkGraph<Integer, Double, Double> graph = new NetworkGraph<>(100);
        graph.add(0, 0.0, Map.of());
        graph.add(1, 0.0, Map.of(0, 1.0));
        graph.add(2, 0.0, Map.of(1, 1.0));
        graph.add(3, 0.5, Map.of(2, 1.0, 0, 5.0));
        NetworkPaths<Integer> paths = NetworkPaths.from(graph, java.util.List.of(0), node -> node, link -> link);
        assertEquals(3.5, paths.cost(3), 1e-9); // three links plus node 3's own cost
        assertEquals(2, paths.parent(3));
        assertNull(paths.parent(0));
        assertEquals(java.util.List.of(0, 1, 2, 3), paths.order());
        assertEquals(Double.POSITIVE_INFINITY, paths.cost(99));
    }
}
