package kg.orbita.service;

import kg.orbita.domain.AppUser;
import kg.orbita.domain.Driver;
import kg.orbita.domain.Role;
import kg.orbita.domain.Vehicle;
import kg.orbita.repo.DriverRepository;
import kg.orbita.repo.TariffRepository;
import kg.orbita.repo.UserRepository;
import kg.orbita.repo.VehicleRepository;
import kg.orbita.web.ApiException;
import kg.orbita.web.Dto;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository users;
    private final DriverRepository drivers;
    private final VehicleRepository vehicles;
    private final TariffRepository tariffs;
    private final PasswordEncoder encoder;

    public UserService(UserRepository users, DriverRepository drivers, VehicleRepository vehicles,
                       TariffRepository tariffs, PasswordEncoder encoder) {
        this.users = users;
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.tariffs = tariffs;
        this.encoder = encoder;
    }

    @Transactional
    public AppUser register(Dto.RegisterRequest r) {
        if (r.role() == Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Регистрация администратора запрещена");
        }
        if (users.existsByPhone(r.phone())) {
            throw new ApiException(HttpStatus.CONFLICT, "Пользователь с таким телефоном уже существует");
        }
        AppUser u = new AppUser();
        u.setFullName(r.fullName());
        u.setPhone(r.phone());
        u.setEmail(r.email());
        u.setPasswordHash(encoder.encode(r.password()));
        u.setRole(r.role());
        users.save(u);
        if (r.role() == Role.DRIVER) {
            Driver d = new Driver();
            d.setUser(u);
            drivers.save(d);
            Vehicle v = new Vehicle();
            v.setDriver(d);
            v.setBrand(r.vehicleBrand());
            v.setModel(r.vehicleModel());
            v.setPlate(r.vehiclePlate());
            v.setTariff(tariffs.findByName("Эконом").orElse(null));
            vehicles.save(v);
        }
        return u;
    }

    @Transactional(readOnly = true)
    public AppUser byPhone(String phone) {
        return users.findByPhone(phone)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Пользователь не найден"));
    }

    public static Dto.UserView view(AppUser u) {
        return new Dto.UserView(u.getId(), u.getFullName(), u.getPhone(), u.getEmail(), u.getRole(), u.isBlocked());
    }
}
