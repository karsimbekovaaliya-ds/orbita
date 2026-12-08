package kg.orbita.service;

import kg.orbita.domain.AppUser;
import kg.orbita.domain.Driver;
import kg.orbita.domain.DriverStatus;
import kg.orbita.domain.OrderStatus;
import kg.orbita.repo.DriverRepository;
import kg.orbita.repo.OrderRepository;
import kg.orbita.web.ApiException;
import kg.orbita.web.Dto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DriverService {
    private final DriverRepository drivers;
    private final OrderRepository orders;
    private final OrderService orderService;

    public DriverService(DriverRepository drivers, OrderRepository orders, OrderService orderService) {
        this.drivers = drivers;
        this.orders = orders;
        this.orderService = orderService;
    }

    @Transactional(readOnly = true)
    public Driver of(AppUser user) {
        return drivers.findByUser(user)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Профиль водителя не найден"));
    }

    @Transactional
    public void goOnline(AppUser user) {
        Driver d = of(user);
        if (!d.isApproved()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Водитель еще не подтвержден администратором");
        }
        if (d.getStatus() == DriverStatus.OFFLINE) d.setStatus(DriverStatus.ONLINE);
        drivers.save(d);
        orderService.retrySearching();
    }

    @Transactional
    public void goOffline(AppUser user) {
        Driver d = of(user);
        if (d.getStatus() == DriverStatus.BUSY) {
            throw new ApiException(HttpStatus.CONFLICT, "Нельзя уйти с линии во время заказа");
        }
        d.setStatus(DriverStatus.OFFLINE);
        drivers.save(d);
    }

    @Transactional
    public void setPosition(AppUser user, Dto.PositionRequest p) {
        Driver d = of(user);
        d.setLat(p.lat());
        d.setLon(p.lon());
        drivers.save(d);
        if (d.getStatus() == DriverStatus.ONLINE) orderService.retrySearching();
    }

    @Transactional(readOnly = true)
    public Dto.EarningsView earnings(AppUser user) {
        Driver d = of(user);
        return new Dto.EarningsView(orders.sumPrice(d, OrderStatus.PAID), d.getRating());
    }
}
