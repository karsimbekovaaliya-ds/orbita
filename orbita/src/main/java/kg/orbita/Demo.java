package kg.orbita;

import kg.orbita.core.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

/**
 * Консольная демонстрация ядра Orbita.
 * Запуск: mvn compile exec:java -Dexec.args="data/bishkek.osm"  (без аргумента берется data/sample.osm).
 */
public class Demo {
    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(System.out, true, java.nio.charset.StandardCharsets.UTF_8));
        Path file = Path.of(args.length > 0 ? args[0] : "data/sample.osm");
        if (!Files.exists(file)) {
            System.out.println("Файл не найден: " + file);
            return;
        }
        long t0 = System.currentTimeMillis();
        RoadGraph g = OsmImporter.load(file);
        System.out.printf("Граф загружен за %d мс: вершин %d, ребер %d%n",
                System.currentTimeMillis() - t0, g.nodeCount(), g.edgeCount());
        if (g.nodeCount() < 2) {
            System.out.println("В графе слишком мало вершин.");
            return;
        }

        // 1. Маршрут: самая западная и самая восточная вершины графа
        int a = 0, b = 0;
        for (int v = 0; v < g.nodeCount(); v++) {
            if (g.lon(v) < g.lon(a)) a = v;
            if (g.lon(v) > g.lon(b)) b = v;
        }
        PathResult dij = Dijkstra.path(g, a, b);
        PathResult ast = AStar.path(g, a, b);
        System.out.printf("%nМаршрут A -> B:%n  Дейкстра: %.2f км, %.1f мин%n  A*:       %.2f км, %.1f мин%n",
                dij.distanceKm(), dij.timeMin(), ast.distanceKm(), ast.timeMin());

        // 2. Стоимость при разном спросе
        Pricing.Params p = Pricing.Params.defaults();
        System.out.println("\nЦена по маршруту при разном спросе (тариф 1.0):");
        System.out.println("  rho    k     цена, сом");
        for (double rho : new double[]{0.5, 1, 2, 3, 4}) {
            double k = Pricing.roundK(Pricing.surge(rho, p));
            System.out.printf("  %.1f   %.1f   %d%n", rho, k, Pricing.price(ast.distanceKm(), ast.timeMin(), k, 1.0, p));
        }

        // 3. Назначение водителей: 3 водителя, 2 заказа
        Random rnd = new Random(1);
        int n = g.nodeCount();
        var drivers = List.of(
                new DriverAssigner.Driver(1, rnd.nextInt(n), 4.9),
                new DriverAssigner.Driver(2, rnd.nextInt(n), 4.2),
                new DriverAssigner.Driver(3, rnd.nextInt(n), 4.7));
        var orders = List.of(new DriverAssigner.Order(10, rnd.nextInt(n)), new DriverAssigner.Order(11, rnd.nextInt(n)));
        DriverAssigner.Result r = DriverAssigner.assign(g, drivers, orders, 2.0);
        System.out.println("\nНазначение водителей (венгерский алгоритм), суммарная стоимость " + String.format("%.2f", r.totalCost()) + ":");
        r.orderToDriver().forEach((order, driver) -> System.out.println("  заказ " + order + " -> водитель " + driver));

        // 4. Поток заказов
        System.out.println("\nИнтервалы между заказами при lambda = 2 заказа/мин (мин):");
        StringBuilder sb = new StringBuilder("  ");
        for (int i = 0; i < 6; i++) sb.append(String.format("%.2f  ", PoissonDemand.nextIntervalMinutes(2.0, rnd)));
        System.out.println(sb);

        // 5. Движение автомобиля
        RouteWalker w = new RouteWalker(g, ast);
        System.out.printf("%nДвижение по маршруту (всего %.0f с):%n", w.totalTimeSec());
        for (double f : new double[]{0, 0.25, 0.5, 0.75, 1.0}) {
            RouteWalker.Position pos = w.positionAt(w.totalTimeSec() * f);
            System.out.printf("  %3.0f%%: %.5f, %.5f%s%n", f * 100, pos.lat(), pos.lon(), pos.finished() ? "  (прибыл)" : "");
        }
    }
}
