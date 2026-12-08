package kg.orbita.service;

import kg.orbita.core.Pricing;
import kg.orbita.domain.Driver;
import kg.orbita.domain.DriverStatus;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.RideOrder;
import kg.orbita.repo.DriverRepository;
import kg.orbita.repo.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Спрос по зонам города (квадраты примерно 1 км) и коэффициент k. */
@Service
public class DemandService {
    private static final double LAT_STEP = 0.009;
    private static final double LON_STEP = 0.012;

    private final OrderRepository orders;
    private final DriverRepository drivers;

    public DemandService(OrderRepository orders, DriverRepository drivers) {
        this.orders = orders;
        this.drivers = drivers;
    }

    public static String zoneOf(double lat, double lon) {
        return (long) Math.floor(lat / LAT_STEP) + ":" + (long) Math.floor(lon / LON_STEP);
    }

    /** k для зоны точки: rho = активные заказы / свободные водители (ожидаемый поток добавится в симуляции). */
    @Transactional(readOnly = true)
    public double surgeK(double lat, double lon, Pricing.Params params) {
        String zone = zoneOf(lat, lon);
        int active = 0;
        for (RideOrder o : orders.findByStatusIn(List.of(OrderStatus.SEARCHING, OrderStatus.ASSIGNED))) {
            if (zone.equals(zoneOf(o.getFromLat(), o.getFromLon()))) active++;
        }
        int free = 0;
        for (Driver d : drivers.findByStatusAndApprovedTrue(DriverStatus.ONLINE)) {
            if (d.getLat() != null && d.getLon() != null && zone.equals(zoneOf(d.getLat(), d.getLon()))) free++;
        }
        double rho = Pricing.demandIndex(active, 0.0, free);
        return Pricing.roundK(Pricing.surge(rho, params));
    }
}
