package kg.orbita.core;

import java.util.List;

/** Результат поиска маршрута: вершины пути, длина в метрах и время в секундах. */
public record PathResult(List<Integer> nodes, double distanceM, double timeSec) {
    public double distanceKm() { return distanceM / 1000.0; }
    public double timeMin() { return timeSec / 60.0; }
}
