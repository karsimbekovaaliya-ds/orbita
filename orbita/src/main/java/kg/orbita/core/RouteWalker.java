package kg.orbita.core;

import java.util.Arrays;
import java.util.List;

/** Движение автомобиля по маршруту: линейная интерполяция P = A + (B - A) * s / L внутри каждого ребра. */
public final class RouteWalker {

    public record Position(double lat, double lon, boolean finished) {}

    private final RoadGraph g;
    private final int[] nodes;
    private final double[] cumTime;

    public RouteWalker(RoadGraph g, PathResult path) {
        this.g = g;
        List<Integer> list = path.nodes();
        this.nodes = new int[list.size()];
        for (int i = 0; i < nodes.length; i++) nodes[i] = list.get(i);
        this.cumTime = new double[nodes.length];
        for (int i = 1; i < nodes.length; i++) {
            RoadGraph.Edge e = g.bestEdge(nodes[i - 1], nodes[i]);
            if (e == null) throw new IllegalArgumentException("В маршруте нет ребра " + nodes[i - 1] + " -> " + nodes[i]);
            cumTime[i] = cumTime[i - 1] + e.timeSec;
        }
    }

    public double totalTimeSec() { return cumTime[cumTime.length - 1]; }

    /** Положение через t секунд после старта. */
    public Position positionAt(double t) {
        int last = nodes.length - 1;
        if (last == 0 || t >= cumTime[last]) {
            return new Position(g.lat(nodes[last]), g.lon(nodes[last]), true);
        }
        if (t <= 0) return new Position(g.lat(nodes[0]), g.lon(nodes[0]), false);
        int idx = Arrays.binarySearch(cumTime, t);
        if (idx < 0) idx = -idx - 2;
        idx = Math.max(0, Math.min(idx, last - 1));
        double segTime = cumTime[idx + 1] - cumTime[idx];
        double frac = segTime <= 0 ? 0 : (t - cumTime[idx]) / segTime;
        int a = nodes[idx];
        int b = nodes[idx + 1];
        double lat = g.lat(a) + (g.lat(b) - g.lat(a)) * frac;
        double lon = g.lon(a) + (g.lon(b) - g.lon(a)) * frac;
        return new Position(lat, lon, false);
    }
}
