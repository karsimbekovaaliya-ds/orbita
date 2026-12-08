package kg.orbita.service;

import kg.orbita.config.AppProperties;
import kg.orbita.core.AStar;
import kg.orbita.core.PathResult;
import kg.orbita.core.RoadGraph;
import kg.orbita.core.RouteWalker;
import kg.orbita.domain.Driver;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.RideOrder;
import kg.orbita.repo.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Движение автомобилей по графу (FR-007): раз в секунду положение водителя пересчитывается
 * линейной интерполяцией вдоль маршрута (RouteWalker). Скорость симуляции задает orbita.speed-factor.
 */
@Service
public class TripTracker {
    private static final Logger log = LoggerFactory.getLogger(TripTracker.class);

    private record Movement(OrderStatus phase, RouteWalker walker, long startMillis) {}

    private final Map<Long, Movement> moves = new ConcurrentHashMap<>();
    private final OrderRepository orders;
    private final GraphService graph;
    private final AppProperties props;

    public TripTracker(OrderRepository orders, GraphService graph, AppProperties props) {
        this.orders = orders;
        this.graph = graph;
        this.props = props;
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void tick() {
        try {
            move();
        } catch (RuntimeException e) {
            log.debug("Пропуск шага движения: {}", e.toString());
        }
    }

    private void move() {
        List<RideOrder> active = orders.findByStatusIn(List.of(OrderStatus.DRIVER_EN_ROUTE, OrderStatus.IN_PROGRESS));
        Set<Long> ids = new HashSet<>();
        long now = System.currentTimeMillis();
        for (RideOrder o : active) {
            Driver d = o.getDriver();
            if (d == null) continue;
            ids.add(o.getId());
            Movement m = moves.get(o.getId());
            if (m == null || m.phase() != o.getStatus()) {
                m = start(o, d, now);
                moves.put(o.getId(), m);
            }
            double elapsedSec = (now - m.startMillis()) / 1000.0 * props.speedFactor();
            RouteWalker.Position p = m.walker().positionAt(elapsedSec);
            d.setLat(p.lat());
            d.setLon(p.lon());
        }
        moves.keySet().retainAll(ids);
    }

    private Movement start(RideOrder o, Driver d, long now) {
        RoadGraph g = graph.graph();
        boolean toPickup = o.getStatus() == OrderStatus.DRIVER_EN_ROUTE;
        double startLat = toPickup && d.getLat() != null ? d.getLat() : o.getFromLat();
        double startLon = toPickup && d.getLon() != null ? d.getLon() : o.getFromLon();
        double endLat = toPickup ? o.getFromLat() : o.getToLat();
        double endLon = toPickup ? o.getFromLon() : o.getToLon();
        int a = g.nearestNode(startLat, startLon);
        int b = g.nearestNode(endLat, endLon);
        PathResult route = a == b ? null : AStar.path(g, a, b);
        if (route == null) route = new PathResult(List.of(b), 0, 0);
        return new Movement(o.getStatus(), new RouteWalker(g, route), now);
    }
}
