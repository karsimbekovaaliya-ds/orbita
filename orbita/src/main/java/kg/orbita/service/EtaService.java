package kg.orbita.service;

import kg.orbita.config.AppProperties;
import kg.orbita.core.AStar;
import kg.orbita.core.PathResult;
import kg.orbita.domain.Driver;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.RideOrder;
import kg.orbita.repo.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.OptionalDouble;

/** Через сколько минут водитель приедет к пассажиру (маршрут A* от машины до точки посадки). */
@Service
public class EtaService {
    private final OrderRepository orders;
    private final GraphService graph;
    private final AppProperties props;

    public EtaService(OrderRepository orders, GraphService graph, AppProperties props) {
        this.orders = orders;
        this.graph = graph;
        this.props = props;
    }

    /**
     * Время подачи в минутах. Пусто, если водителя нет, заказ уже не в стадии подачи или маршрут не найден.
     * Время делится на orbita.speed-factor, потому что в демонстрации машины едут быстрее реальных.
     */
    @Transactional(readOnly = true)
    public OptionalDouble driverToPickupMin(Long orderId) {
        RideOrder o = orders.findById(orderId).orElse(null);
        if (o == null || o.getDriver() == null) return OptionalDouble.empty();
        if (o.getStatus() != OrderStatus.ASSIGNED && o.getStatus() != OrderStatus.DRIVER_EN_ROUTE) {
            return OptionalDouble.empty();
        }
        Driver d = o.getDriver();
        if (d.getLat() == null || d.getLon() == null) return OptionalDouble.empty();

        int from = graph.graph().nearestNode(d.getLat(), d.getLon());
        int to = graph.snap(o.getFromLat(), o.getFromLon());
        if (from < 0) return OptionalDouble.empty();
        if (from == to) return OptionalDouble.of(0);
        PathResult r = AStar.path(graph.graph(), from, to);
        if (r == null) return OptionalDouble.empty();
        double factor = props.speedFactor() > 0 ? props.speedFactor() : 1;
        return OptionalDouble.of(r.timeMin() / factor);
    }
}