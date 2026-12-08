package kg.orbita.web;

import jakarta.validation.Valid;
import kg.orbita.domain.OrderStatus;
import kg.orbita.service.AdminService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    /** FR-018: пользователи. */
    @GetMapping("/users")
    public List<Dto.UserView> users() {
        return admin.users();
    }

    @PostMapping("/users/{id}/block")
    public Dto.UserView block(@PathVariable Long id, @RequestParam(defaultValue = "true") boolean blocked) {
        return admin.block(id, blocked);
    }

    /** FR-019: водители. */
    @GetMapping("/drivers")
    public List<Dto.DriverView> drivers() {
        return admin.drivers();
    }

    @PostMapping("/drivers/{id}/approve")
    public Dto.DriverView approve(@PathVariable Long id, @RequestParam(defaultValue = "true") boolean approved) {
        return admin.approve(id, approved);
    }

    /** FR-020: параметры формул и тарифы. */
    @GetMapping("/settings")
    public Dto.SettingsDto settings() {
        return admin.settings();
    }

    @PutMapping("/settings")
    public Dto.SettingsDto updateSettings(@Valid @RequestBody Dto.SettingsDto r) {
        return admin.updateSettings(r);
    }

    @GetMapping("/tariffs")
    public List<Dto.TariffView> tariffs() {
        return admin.tariffs();
    }

    @PostMapping("/tariffs")
    public Dto.TariffView createTariff(@Valid @RequestBody Dto.TariffRequest r) {
        return admin.saveTariff(null, r);
    }

    @PutMapping("/tariffs/{id}")
    public Dto.TariffView updateTariff(@PathVariable Long id, @Valid @RequestBody Dto.TariffRequest r) {
        return admin.saveTariff(id, r);
    }

    /** FR-021: все заказы с фильтром по статусу. */
    @GetMapping("/orders")
    public List<Dto.OrderView> orders(@RequestParam(required = false) OrderStatus status) {
        return admin.orders(status);
    }
}
