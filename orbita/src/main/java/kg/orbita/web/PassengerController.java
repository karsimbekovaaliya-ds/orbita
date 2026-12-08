package kg.orbita.web;

import jakarta.validation.Valid;
import kg.orbita.service.OrderService;
import kg.orbita.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/passenger")
public class PassengerController {
    private final OrderService orders;
    private final UserService users;

    public PassengerController(OrderService orders, UserService users) {
        this.orders = orders;
        this.users = users;
    }

    /** FR-002 - FR-005: маршрут, время и цена по тарифам. */
    @PostMapping("/quote")
    public Dto.QuoteResponse quote(@Valid @RequestBody Dto.QuoteRequest r) {
        return orders.quote(r);
    }

    /** FR-006: создание заказа и подбор водителя. */
    @PostMapping("/orders")
    public Dto.OrderView create(Principal p, @Valid @RequestBody Dto.CreateOrderRequest r) {
        return orders.create(users.byPhone(p.getName()), r);
    }

    /** FR-011: история поездок. */
    @GetMapping("/orders")
    public List<Dto.OrderView> history(Principal p) {
        return orders.history(users.byPhone(p.getName()));
    }

    /** FR-007: состояние заказа (опрашивается интерфейсом). */
    @GetMapping("/orders/{id}")
    public Dto.OrderView get(Principal p, @PathVariable Long id) {
        return orders.get(users.byPhone(p.getName()), id);
    }

    /** FR-008: отмена заказа. */
    @PostMapping("/orders/{id}/cancel")
    public Dto.OrderView cancel(Principal p, @PathVariable Long id) {
        return orders.cancel(users.byPhone(p.getName()), id);
    }

    /** FR-009: имитация оплаты. */
    @PostMapping("/orders/{id}/pay")
    public Dto.PaymentView pay(Principal p, @PathVariable Long id, @Valid @RequestBody Dto.PayRequest r) {
        return orders.pay(users.byPhone(p.getName()), id, r.method());
    }

    /** FR-010: оценка поездки. */
    @PostMapping("/orders/{id}/rate")
    public ResponseEntity<Void> rate(Principal p, @PathVariable Long id, @Valid @RequestBody Dto.RateRequest r) {
        orders.rate(users.byPhone(p.getName()), id, r);
        return ResponseEntity.ok().build();
    }
}
