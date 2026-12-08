package kg.orbita.core;

import java.util.Arrays;

/** Служебные операции над графом. */
public final class GraphUtils {

    private GraphUtils() {}

    /**
     * Оставляет наибольшую компоненту сильной связности (алгоритм Косарайю, без рекурсии).
     * Так в графе не остается вершин, между которыми нельзя проехать с учетом односторонних улиц.
     */
    public static RoadGraph largestStronglyConnected(RoadGraph g) {
        int n = g.nodeCount();
        if (n == 0) return g;

        // 1. Порядок завершения обхода в прямом графе
        int[] order = new int[n];
        int oc = 0;
        boolean[] vis = new boolean[n];
        int[] stack = new int[n];
        int[] it = new int[n];
        for (int s = 0; s < n; s++) {
            if (vis[s]) continue;
            int sp = 0;
            stack[sp++] = s;
            vis[s] = true;
            while (sp > 0) {
                int v = stack[sp - 1];
                var es = g.edges(v);
                if (it[v] < es.size()) {
                    int to = es.get(it[v]++).to;
                    if (!vis[to]) {
                        vis[to] = true;
                        stack[sp++] = to;
                    }
                } else {
                    order[oc++] = v;
                    sp--;
                }
            }
        }

        // 2. Обратный граф в виде CSR
        int[] start = new int[n + 1];
        for (int v = 0; v < n; v++) for (var e : g.edges(v)) start[e.to + 1]++;
        for (int i = 0; i < n; i++) start[i + 1] += start[i];
        int[] fill = Arrays.copyOf(start, n);
        int[] radj = new int[start[n]];
        for (int v = 0; v < n; v++) for (var e : g.edges(v)) radj[fill[e.to]++] = v;

        // 3. Обход обратного графа в порядке убывания времени завершения
        int[] comp = new int[n];
        Arrays.fill(comp, -1);
        int bestComp = -1, bestSize = 0, cc = 0;
        for (int idx = n - 1; idx >= 0; idx--) {
            int s = order[idx];
            if (comp[s] != -1) continue;
            int sp = 0, size = 0;
            stack[sp++] = s;
            comp[s] = cc;
            while (sp > 0) {
                int v = stack[--sp];
                size++;
                for (int k = start[v]; k < start[v + 1]; k++) {
                    int w = radj[k];
                    if (comp[w] == -1) {
                        comp[w] = cc;
                        stack[sp++] = w;
                    }
                }
            }
            if (size > bestSize) {
                bestSize = size;
                bestComp = cc;
            }
            cc++;
        }

        // 4. Подграф
        RoadGraph out = new RoadGraph();
        int[] map = new int[n];
        Arrays.fill(map, -1);
        for (int v = 0; v < n; v++) if (comp[v] == bestComp) map[v] = out.addNode(g.lat(v), g.lon(v));
        for (int v = 0; v < n; v++) {
            if (map[v] < 0) continue;
            for (var e : g.edges(v)) if (map[e.to] >= 0) out.addEdge(map[v], map[e.to], e.lengthM, e.speedKmh);
        }
        return out;
    }
}
