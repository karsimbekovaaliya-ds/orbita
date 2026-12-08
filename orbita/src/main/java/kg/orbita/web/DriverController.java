package kg.orbita.web;

import jakarta.validation.Valid;
import kg.orbita.domain.Driver;
import kg.orbita.service.DriverService;
import kg.orbita.service.OrderService;
import kg.orbita.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/driver")
public class DriverController {
    private final DriverService driverService;
    private final OrderService orders;
    private final UserService users;

    public DriverController(DriverService driverService, OrderService orders, UserService users) {
        this.driverService = driverService;
        this.orders = orders;
        this.users = users;
    }

    private Driver me(Principal p) {
        return driverService.of(users.byPhone(p.getName()));
    }

    /** FR-012: выход на линию и уход с линии. */
    @PostMapping("/online")
    public ResponseEntity<Void> online(Principal p) {
        driverService.goOnline(users.byPhone(p.getName()));
        return ResponseEntity.ok().build();
    }

    @PostMapping("/offline")
    public ResponseEntity<Void> offline(Principal p) {
        driverService.goOffline(users.byPhone(p.getName()));
        return ResponseEntity.ok().build();
    }

    /** Текущее положение водителя (потом его будет присылать симуляция или карта). */
    @PutMapping("/position")
    public ResponseEntity<Void> position(Principal p, @Valid @RequestBody Dto.PositionRequest r) {
        driverService.setPosition(users.byPhone(p.getName()), r);
        return ResponseEntity.ok().build();
    }

    /** FR-013: предложенный заказ; 204, если предложений нет. */
    @GetMapping("/offer")
    public ResponseEntity<Dto.OrderView> offer(Principal p) {
        return orders.currentOffer(me(p)).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** FR-014: принять или отклонить заказ. */
    @PostMapping("/orders/{id}/accept")
    public Dto.OrderView accept(Principal p, @PathVariable Long id) {
        return orders.accept(me(p), id);
    }

    @PostMapping("/orders/{id}/reject")
    public Dto.OrderView reject(Principal p, @PathVariable Long id) {
        return orders.reject(me(p), id);
    }

    /** FR-016: статусы поездки. */
    @PostMapping("/orders/{id}/arrived")
    public Dto.OrderView arrived(Principal p, @PathVariable Long id) {
        return orders.arrived(me(p), id);
    }

    @PostMapping("/orders/{id}/start")
    public Dto.OrderView start(Principal p, @PathVariable Long id) {
        return orders.start(me(p), id);
    }

    @PostMapping("/orders/{id}/complete")
    public Dto.OrderView complete(Principal p, @PathVariable Long id) {
        return orders.complete(me(p), id);
    }

    @GetMapping("/orders")
    public List<Dto.OrderView> history(Principal p) {
        return orders.driverHistory(me(p));
    }

    /** FR-017: заработок и рейтинг. */
    @GetMapping("/earnings")
    public Dto.EarningsView earnings(Principal p) {
        return driverService.earnings(users.byPhone(p.getName()));
    }
}
