package kg.orbita.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Граф дорог: вершины это перекрестки (широта, долгота), ориентированные ребра это участки дорог.
 * Хранится в виде списка смежности. Вес ребра по времени: t = L / v.
 */
public final class RoadGraph {

    /** Ориентированное ребро графа. */
    public static final class Edge {
        public final int to;
        public final double lengthM;
        public final double speedKmh;
        public final double timeSec;

        Edge(int to, double lengthM, double speedKmh) {
            this.to = to;
            this.lengthM = lengthM;
            this.speedKmh = speedKmh;
            this.timeSec = lengthM / (speedKmh / 3.6);
        }
    }

    private double[] lat = new double[1024];
    private double[] lon = new double[1024];
    private int n = 0;
    private int edgeCount = 0;
    private final List<List<Edge>> adj = new ArrayList<>();
    private double maxSpeedKmh = 0;

    public int addNode(double latitude, double longitude) {
        if (n == lat.length) {
            lat = Arrays.copyOf(lat, n * 2);
            lon = Arrays.copyOf(lon, n * 2);
        }
        lat[n] = latitude;
        lon[n] = longitude;
        adj.add(new ArrayList<>(2));
        return n++;
    }

    /** Добавляет ребро; длина считается по координатам вершин (гаверсинус). */
    public void addEdge(int from, int to, double speedKmh) {
        addEdge(from, to, GeoUtils.haversine(lat[from], lon[from], lat[to], lon[to]), speedKmh);
    }

    public void addEdge(int from, int to, double lengthM, double speedKmh) {
        if (speedKmh <= 0) throw new IllegalArgumentException("Скорость должна быть положительной");
        adj.get(from).add(new Edge(to, lengthM, speedKmh));
        edgeCount++;
        if (speedKmh > maxSpeedKmh) maxSpeedKmh = speedKmh;
    }

    public int nodeCount() { return n; }
    public int edgeCount() { return edgeCount; }
    public double lat(int v) { return lat[v]; }
    public double lon(int v) { return lon[v]; }
    public List<Edge> edges(int v) { return adj.get(v); }

    /** Максимальная скорость в графе, м/с (нужна для эвристики A*). */
    public double maxSpeedMps() { return maxSpeedKmh / 3.6; }

    /** Самое быстрое ребро между двумя вершинами или null. */
    public Edge bestEdge(int from, int to) {
        Edge best = null;
        for (Edge e : adj.get(from)) {
            if (e.to == to && (best == null || e.timeSec < best.timeSec)) best = e;
        }
        return best;
    }

    /** Ближайшая к точке вершина (привязка клика на карте к графу). Возвращает -1 для пустого графа. */
    public int nearestNode(double latitude, double longitude) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        double cos = Math.cos(Math.toRadians(latitude));
        for (int i = 0; i < n; i++) {
            double dy = latitude - lat[i];
            double dx = (longitude - lon[i]) * cos;
            double d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }
}
