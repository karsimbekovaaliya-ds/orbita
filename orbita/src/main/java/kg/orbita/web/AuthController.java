package kg.orbita.web;

import jakarta.validation.Valid;
import kg.orbita.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final UserService users;

    public AuthController(UserService users) {
        this.users = users;
    }

    /** FR-025: регистрация пассажира или водителя. */
    @PostMapping("/auth/register")
    public ResponseEntity<Dto.UserView> register(@Valid @RequestBody Dto.RegisterRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(UserService.view(users.register(r)));
    }

    /** Данные текущего пользователя (проверка входа). */
    @GetMapping("/me")
    public Dto.UserView me(Principal principal) {
        return UserService.view(users.byPhone(principal.getName()));
    }
}
