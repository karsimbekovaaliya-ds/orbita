package kg.orbita.core;

import java.util.Arrays;
import java.util.LinkedList;
import java.util.PriorityQueue;

/**
 * Алгоритм A*. Эвристика: h(v) = d(v, цель) / v_max, где d это расстояние по формуле гаверсинуса,
 * а v_max максимальная скорость в графе. Эвристика допустима и согласована,
 * поэтому результат совпадает с результатом алгоритма Дейкстры.
 */
public final class AStar {

    private AStar() {}

    private record Entry(int node, double f) {}

    /** Кратчайший по времени путь или null, если цель недостижима. */
    public static PathResult path(RoadGraph g, int source, int target) {
        int n = g.nodeCount();
        double[] time = new double[n];
        double[] dist = new double[n];
        int[] prev = new int[n];
        boolean[] closed = new boolean[n];
        Arrays.fill(time, Double.POSITIVE_INFINITY);
        Arrays.fill(prev, -1);

        double vmax = g.maxSpeedMps();
        double tLat = g.lat(target);
        double tLon = g.lon(target);

        PriorityQueue<Entry> pq = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
        time[source] = 0;
        pq.add(new Entry(source, heuristic(g, source, tLat, tLon, vmax)));
        while (!pq.isEmpty()) {
            int v = pq.poll().node;
            if (closed[v]) continue;
            closed[v] = true;
            if (v == target) break;
            for (RoadGraph.Edge e : g.edges(v)) {
                double nt = time[v] + e.timeSec;
                if (nt < time[e.to]) {
                    time[e.to] = nt;
                    dist[e.to] = dist[v] + e.lengthM;
                    prev[e.to] = v;
                    pq.add(new Entry(e.to, nt + heuristic(g, e.to, tLat, tLon, vmax)));
                }
            }
        }
        if (time[target] == Double.POSITIVE_INFINITY) return null;
        LinkedList<Integer> nodes = new LinkedList<>();
        for (int v = target; v != -1; v = prev[v]) nodes.addFirst(v);
        return new PathResult(nodes, dist[target], time[target]);
    }

    private static double heuristic(RoadGraph g, int v, double tLat, double tLon, double vmax) {
        if (vmax <= 0) return 0;
        return GeoUtils.haversine(g.lat(v), g.lon(v), tLat, tLon) / vmax;
    }
}
