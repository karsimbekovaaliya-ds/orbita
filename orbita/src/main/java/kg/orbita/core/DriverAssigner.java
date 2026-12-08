package kg.orbita.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Назначение водителей на заказы венгерским алгоритмом.
 * Элемент матрицы стоимости: c(i, j) = ETA(i, j) в минутах + lambda * (5 - рейтинг водителя i).
 */
public final class DriverAssigner {

    private DriverAssigner() {}

    /** Стоимость недостижимой пары (водитель не может доехать до заказа). */
    public static final double UNREACHABLE = 1_000_000;

    public record Driver(int id, int node, double rating) {}
    public record Order(int id, int pickupNode) {}
    public record Result(Map<Integer, Integer> orderToDriver, double totalCost, double[][] cost) {}

    public static Result assign(RoadGraph g, List<Driver> drivers, List<Order> orders, double lambda) {
        int n = drivers.size();
        int m = orders.size();
        double[][] cost = new double[n][m];
        int[] targets = new int[m];
        for (int j = 0; j < m; j++) targets[j] = orders.get(j).pickupNode();

        for (int i = 0; i < n; i++) {
            Driver d = drivers.get(i);
            Dijkstra.Result r = m == 0 ? null : Dijkstra.run(g, d.node(), targets);
            for (int j = 0; j < m; j++) {
                double t = r.timeSec[targets[j]];
                cost[i][j] = Double.isInfinite(t) ? UNREACHABLE : t / 60.0 + lambda * (5.0 - d.rating());
            }
        }
        Hungarian.Assignment a = Hungarian.solve(cost);
        Map<Integer, Integer> map = new HashMap<>();
        for (int i = 0; i < n; i++) {
            int j = a.rowToCol()[i];
            if (j >= 0 && cost[i][j] < UNREACHABLE) map.put(orders.get(j).id(), drivers.get(i).id());
        }
        return new Result(map, a.totalCost(), cost);
    }
}
