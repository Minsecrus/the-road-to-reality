package com.trtr.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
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

    @Test
    void adjacentNodesFormOneNetwork() {
        NetworkGraph<Integer, String, String> graph = chain(5, 100);
        assertEquals(1, graph.components().size());
        assertEquals(5, graph.component(0).size());
        assertSame(graph.component(0), graph.component(4));
        assertEquals("node3", graph.node(3));
        assertEquals("shaft", graph.links(2).get(3));
        assertEquals(2, graph.links(2).size());
    }

    @Test
    void removingAMiddleNodeSplitsTheNetwork() {
        NetworkGraph<Integer, String, String> graph = chain(7, 100);
        NetworkGraph.Component<Integer> before = graph.component(0);
        graph.remove(2);
        assertEquals(2, graph.components().size());
        assertEquals(2, graph.component(0).size());
        assertEquals(4, graph.component(6).size());
        assertNotSame(graph.component(0), graph.component(6));
        assertNull(graph.component(2));
        assertFalse(graph.contains(2));
        // The larger piece keeps the identity (and so its settlement phase).
        assertSame(before, graph.component(6));
        assertTrue(graph.links(1).keySet().equals(java.util.Set.of(0)));
    }

    @Test
    void removingAnEndOrALoopMemberDoesNotSplit() {
        NetworkGraph<Integer, String, String> graph = chain(4, 100);
        graph.add(4, "closing", links(3, 0)); // ring 0-1-2-3-4-0
        NetworkGraph.Component<Integer> ring = graph.component(0);
        graph.remove(2);
        assertEquals(1, graph.components().size());
        assertSame(ring, graph.component(1));
        assertEquals(4, ring.size());
        graph.remove(0);
        graph.remove(1);
        assertEquals(1, graph.components().size());
        assertEquals(2, graph.component(3).size());
    }

    @Test
    void aNewNodeMergesTheNetworksItTouches() {
        NetworkGraph<Integer, String, String> graph = new NetworkGraph<>(100);
        graph.add(1, "a", links());
        graph.add(3, "b", links());
        graph.add(5, "c", links());
        assertEquals(3, graph.components().size());
        graph.add(2, "bridge", links(1, 3));
        assertEquals(2, graph.components().size());
        assertSame(graph.component(1), graph.component(3));
        assertEquals(3, graph.component(2).size());
        assertEquals(1, graph.component(5).size());
    }

    @Test
    void absentNeighboursAreIgnoredUntilTheyJoin() {
        NetworkGraph<Integer, String, String> graph = new NetworkGraph<>(100);
        // 2 is in an unloaded chunk: 1 names it, the graph does not know it.
        graph.add(1, "loaded", links(2));
        assertEquals(1, graph.component(1).size());
        assertTrue(graph.links(1).isEmpty());
        // The chunk loads; the newcomer brings the link with it.
        graph.add(2, "arrives", links(1));
        assertEquals(2, graph.component(1).size());
        assertEquals("shaft", graph.links(1).get(2));
        // And unloads again.
        graph.remove(2);
        assertEquals(1, graph.component(1).size());
    }

    @Test
    void theCapRefusesTheNodeThatWouldExceedIt() {
        assertEquals(4096, NetworkGraph.MAX_NODES);
        NetworkGraph<Integer, String, String> graph = new NetworkGraph<>();
        for (int i = 0; i < NetworkGraph.MAX_NODES; i++) {
            assertEquals(NetworkGraph.AddResult.ADDED, graph.add(i, "n", i == 0 ? links() : links(i - 1)));
        }
        assertEquals(NetworkGraph.AddResult.TOO_LARGE, graph.add(NetworkGraph.MAX_NODES, "n", links(NetworkGraph.MAX_NODES - 1)));
        assertFalse(graph.contains(NetworkGraph.MAX_NODES));
        assertEquals(NetworkGraph.MAX_NODES, graph.component(0).size());
        assertEquals(1, graph.components().size());
        // Unconnected it is welcome: the cap is per network.
        assertEquals(NetworkGraph.AddResult.ADDED, graph.add(NetworkGraph.MAX_NODES, "n", links()));
    }

    @Test
    void aBridgeBetweenTwoNetworksIsRefusedWhenTheSumIsTooLarge() {
        NetworkGraph<Integer, String, String> graph = new NetworkGraph<>(5);
        for (int i = 0; i < 3; i++) graph.add(i, "left", i == 0 ? links() : links(i - 1));
        for (int i = 10; i < 13; i++) graph.add(i, "right", i == 10 ? links() : links(i - 1));
        assertEquals(NetworkGraph.AddResult.TOO_LARGE, graph.add(5, "bridge", links(2, 10)));
        assertEquals(2, graph.components().size());
        assertEquals(3, graph.component(0).size());
        assertFalse(graph.connect(2, 10, "belt"));
        graph.remove(12);
        assertTrue(graph.connect(2, 10, "belt"));
        assertEquals(1, graph.components().size());
        assertEquals("belt", graph.links(2).get(10));
    }

    @Test
    void disconnectingALinkSplitsAndReplacingANodeRelinksIt() {
        NetworkGraph<Integer, String, String> graph = chain(4, 100);
        graph.disconnect(1, 2);
        assertEquals(2, graph.components().size());
        assertEquals(2, graph.component(0).size());
        // A clutch re-engaging: the same key is added again with its links.
        graph.add(2, "clutch", links(1, 3));
        assertEquals(1, graph.components().size());
        assertEquals("clutch", graph.node(2));
        // ... and opening: same key, no links.
        graph.add(2, "clutch", links());
        assertEquals(3, graph.components().size());
        assertEquals(4, graph.size());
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
