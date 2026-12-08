package kg.orbita.service;

import kg.orbita.domain.AppUser;
import kg.orbita.domain.Driver;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.PricingSettings;
import kg.orbita.domain.Role;
import kg.orbita.domain.Tariff;
import kg.orbita.repo.DriverRepository;
import kg.orbita.repo.OrderRepository;
import kg.orbita.repo.PricingSettingsRepository;
import kg.orbita.repo.TariffRepository;
import kg.orbita.repo.UserRepository;
import kg.orbita.web.ApiException;
import kg.orbita.web.Dto;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
public class AdminService {
    private final UserRepository users;
    private final DriverRepository drivers;
    private final TariffRepository tariffs;
    private final OrderRepository orders;
    private final PricingSettingsRepository settingsRepo;
    private final OrderService orderService;

    public AdminService(UserRepository users, DriverRepository drivers, TariffRepository tariffs,
                        OrderRepository orders, PricingSettingsRepository settingsRepo, OrderService orderService) {
        this.users = users;
        this.drivers = drivers;
        this.tariffs = tariffs;
        this.orders = orders;
        this.settingsRepo = settingsRepo;
        this.orderService = orderService;
    }

    @Transactional(readOnly = true)
    public List<Dto.UserView> users() {
        return users.findAll(Sort.by("id")).stream().map(UserService::view).toList();
    }

    @Transactional
    public Dto.UserView block(Long id, boolean blocked) {
        AppUser u = users.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Пользователь не найден"));
        if (u.getRole() == Role.ADMIN) throw new ApiException(HttpStatus.FORBIDDEN, "Администратора блокировать нельзя");
        u.setBlocked(blocked);
        return UserService.view(u);
    }

    @Transactional(readOnly = true)
    public List<Dto.DriverView> drivers() {
        return drivers.findAll(Sort.by("id")).stream().map(AdminService::driverView).toList();
    }

    @Transactional
    public Dto.DriverView approve(Long driverId, boolean approved) {
        Driver d = drivers.findById(driverId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Водитель не найден"));
        d.setApproved(approved);
        return driverView(d);
    }

    private static Dto.DriverView driverView(Driver d) {
        AppUser u = d.getUser();
        return new Dto.DriverView(d.getId(), u.getId(), u.getFullName(), u.getPhone(), d.isApproved(), d.getStatus(), d.getRating(),
                d.getLat(), d.getLon());
    }

    @Transactional(readOnly = true)
    public Dto.SettingsDto settings() {
        PricingSettings s = settingsRepo.findById(1L).orElseGet(PricingSettings::defaults);
        return new Dto.SettingsDto(s.getBaseFare(), s.getPerKm(), s.getPerMin(), s.getMinFare(),
                s.getKMax(), s.getBeta(), s.getRho0(), s.getLambdaRating());
    }

    @Transactional
    public Dto.SettingsDto updateSettings(Dto.SettingsDto r) {
        PricingSettings s = settingsRepo.findById(1L).orElseGet(PricingSettings::defaults);
        s.setBaseFare(r.baseFare());
        s.setPerKm(r.perKm());
        s.setPerMin(r.perMin());
        s.setMinFare(r.minFare());
        s.setKMax(r.kMax());
        s.setBeta(r.beta());
        s.setRho0(r.rho0());
        s.setLambdaRating(r.lambdaRating());
        settingsRepo.save(s);
        return r;
    }

    @Transactional(readOnly = true)
    public List<Dto.TariffView> tariffs() {
        return tariffs.findAll(Sort.by("id")).stream()
                .map(t -> new Dto.TariffView(t.getId(), t.getName(), t.getMultiplier())).toList();
    }

    @Transactional
    public Dto.TariffView saveTariff(Long id, Dto.TariffRequest r) {
        Tariff t;
        if (id == null) {
            t = new Tariff(r.name(), r.multiplier());
        } else {
            t = tariffs.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Тариф не найден"));
            t.setName(r.name());
            t.setMultiplier(r.multiplier());
        }
        tariffs.save(t);
        return new Dto.TariffView(t.getId(), t.getName(), t.getMultiplier());
    }

    /** FR-023: сводка и динамика по часам суток (время Бишкека). */
    @Transactional(readOnly = true)
    public Dto.StatsView stats() {
        ZoneId zone = ZoneId.of("Asia/Bishkek");
        long[] cnt = new long[24];
        long[] rev = new long[24];
        double[] kSum = new double[24];
        long paid = 0;
        long cancelled = 0;
        long revenue = 0;
        double allK = 0;
        List<kg.orbita.domain.RideOrder> all = orders.findAll();
        for (kg.orbita.domain.RideOrder o : all) {
            int h = o.getCreatedAt().atZone(zone).getHour();
            cnt[h]++;
            kSum[h] += o.getSurgeK();
            allK += o.getSurgeK();
            if (o.getStatus() == OrderStatus.PAID) {
                paid++;
                revenue += o.getPrice();
                rev[h] += o.getPrice();
            } else if (o.getStatus() == OrderStatus.CANCELLED) {
                cancelled++;
            }
        }
        List<Dto.HourStat> hours = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            hours.add(new Dto.HourStat(h, cnt[h], rev[h], cnt[h] == 0 ? 0 : kSum[h] / cnt[h]));
        }
        return new Dto.StatsView(all.size(), paid, cancelled, revenue,
                paid == 0 ? 0 : (double) revenue / paid, all.isEmpty() ? 0 : allK / all.size(), hours);
    }

    @Transactional(readOnly = true)
    public List<Dto.OrderView> orders(OrderStatus status) {
        return orders.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .filter(o -> status == null || o.getStatus() == status)
                .map(orderService::view).toList();
    }
}
