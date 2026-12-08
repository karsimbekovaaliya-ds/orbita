package kg.orbita.core;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PathfindingTest {

    /** Сетка w x h со случайными скоростями; часть улиц односторонние. */
    static RoadGraph grid(int w, int h, long seed) {
        Random rnd = new Random(seed);
        RoadGraph g = new RoadGraph();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) g.addNode(42.85 + y * 0.001, 74.55 + x * 0.0013);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = y * w + x;
                if (x + 1 < w) link(g, v, v + 1, rnd);
                if (y + 1 < h) link(g, v, v + w, rnd);
            }
        }
        return g;
    }

    private static void link(RoadGraph g, int a, int b, Random rnd) {
        double speed = 20 + rnd.nextInt(41);
        g.addEdge(a, b, speed);
        g.addEdge(b, a, speed);
    }

    @Test
    void dijkstraAndAStarGiveSameTime() {
        RoadGraph g = grid(20, 20, 7);
        Random rnd = new Random(1);
        for (int i = 0; i < 60; i++) {
            int s = rnd.nextInt(g.nodeCount());
            int t = rnd.nextInt(g.nodeCount());
            PathResult d = Dijkstra.path(g, s, t);
            PathResult a = AStar.path(g, s, t);
            assertNotNull(d);
            assertNotNull(a);
            assertEquals(d.timeSec(), a.timeSec(), 1e-6);
            assertEquals(d.distanceM(), a.distanceM(), 1e-3);
        }
    }

    @Test
    void simpleTriangleChoosesFasterWay() {
        RoadGraph g = new RoadGraph();
        int a = g.addNode(42.0, 74.0);
        int b = g.addNode(42.0, 74.01);
        int c = g.addNode(42.001, 74.005);
        g.addEdge(a, b, 10);         // прямая медленная дорога
        g.addEdge(a, c, 90);
        g.addEdge(c, b, 90);         // объезд быстрее
        PathResult p = Dijkstra.path(g, a, b);
        assertEquals(3, p.nodes().size());
        assertEquals(c, p.nodes().get(1).intValue());
        PathResult q = AStar.path(g, a, b);
        assertEquals(p.timeSec(), q.timeSec(), 1e-9);
    }

    @Test
    void unreachableGivesNull() {
        RoadGraph g = new RoadGraph();
        int a = g.addNode(42.0, 74.0);
        int b = g.addNode(42.0, 74.01);
        g.addEdge(a, b, 40);         // обратного ребра нет
        assertNull(Dijkstra.path(g, b, a));
        assertNull(AStar.path(g, b, a));
    }

    @Test
    void walkerStartMiddleEnd() {
        RoadGraph g = grid(5, 1, 3);
        PathResult p = Dijkstra.path(g, 0, 4);
        RouteWalker w = new RouteWalker(g, p);
        RouteWalker.Position s = w.positionAt(0);
        assertEquals(g.lat(0), s.lat(), 1e-12);
        assertEquals(g.lon(0), s.lon(), 1e-12);
        RouteWalker.Position e = w.positionAt(w.totalTimeSec() + 5);
        assertTrue(e.finished());
        assertEquals(g.lon(4), e.lon(), 1e-12);
        RouteWalker.Position mid = w.positionAt(w.totalTimeSec() / 2);
        assertTrue(mid.lon() > g.lon(0) && mid.lon() < g.lon(4));
        assertFalse(mid.finished());
    }
}
