package kg.orbita.core;

import java.util.Arrays;
import java.util.LinkedList;
import java.util.PriorityQueue;

/** Алгоритм Дейкстры (вес ребра это время проезда). Сложность O((V + E) log V). */
public final class Dijkstra {

    private Dijkstra() {}

    public static final class Result {
        /** Время от источника, секунды (бесконечность, если вершина недостижима). */
        public final double[] timeSec;
        public final double[] distM;
        public final int[] prev;

        Result(double[] timeSec, double[] distM, int[] prev) {
            this.timeSec = timeSec;
            this.distM = distM;
            this.prev = prev;
        }

        public boolean reachable(int v) { return timeSec[v] < Double.POSITIVE_INFINITY; }

        /** Путь до вершины или null. Для досрочно остановленного запуска корректен только для целевых вершин. */
        public PathResult pathTo(int target) {
            if (!reachable(target)) return null;
            LinkedList<Integer> path = new LinkedList<>();
            for (int v = target; v != -1; v = prev[v]) path.addFirst(v);
            return new PathResult(path, distM[target], timeSec[target]);
        }
    }

    private record Entry(int node, double key) {}

    public static Result run(RoadGraph g, int source) {
        return run(g, source, null);
    }

    /**
     * Запуск от источника. Если заданы targets, поиск останавливается, когда все они обработаны
     * (значения для остальных вершин тогда предварительные).
     */
    public static Result run(RoadGraph g, int source, int[] targets) {
        int n = g.nodeCount();
        double[] time = new double[n];
        double[] dist = new double[n];
        int[] prev = new int[n];
        Arrays.fill(time, Double.POSITIVE_INFINITY);
        Arrays.fill(prev, -1);
        boolean[] done = new boolean[n];

        boolean[] isTarget = null;
        int remaining = 0;
        if (targets != null && targets.length > 0) {
            isTarget = new boolean[n];
            for (int t : targets) {
                if (!isTarget[t]) {
                    isTarget[t] = true;
                    remaining++;
                }
            }
        }

        PriorityQueue<Entry> pq = new PriorityQueue<>((a, b) -> Double.compare(a.key, b.key));
        time[source] = 0;
        pq.add(new Entry(source, 0));
        while (!pq.isEmpty()) {
            Entry cur = pq.poll();
            int v = cur.node;
            if (done[v]) continue;
            done[v] = true;
            if (isTarget != null && isTarget[v] && --remaining == 0) break;
            for (RoadGraph.Edge e : g.edges(v)) {
                double nt = time[v] + e.timeSec;
                if (nt < time[e.to]) {
                    time[e.to] = nt;
                    dist[e.to] = dist[v] + e.lengthM;
                    prev[e.to] = v;
                    pq.add(new Entry(e.to, nt));
                }
            }
        }
        return new Result(time, dist, prev);
    }

    public static PathResult path(RoadGraph g, int source, int target) {
        return run(g, source, new int[]{target}).pathTo(target);
    }
}
