package kg.orbita.service;

import kg.orbita.core.GeoUtils;
import kg.orbita.core.PoissonDemand;
import kg.orbita.core.RoadGraph;
import kg.orbita.domain.AppUser;
import kg.orbita.domain.Driver;
import kg.orbita.domain.DriverStatus;
import kg.orbita.domain.PaymentMethod;
import kg.orbita.domain.Role;
import kg.orbita.domain.Tariff;
import kg.orbita.repo.DriverRepository;
import kg.orbita.repo.TariffRepository;
import kg.orbita.repo.UserRepository;
import kg.orbita.web.Dto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Симуляция города (FR-024): заказы приходят потоком Пуассона (интервалы экспоненциальные, MR-009),
 * автоматические водители принимают заказы, едут по графу, проводят поездки; пассажиры платят и оценивают.
 * Служебные пользователи имеют телефоны sim-d-N (водители) и sim-p-N (пассажиры).
 */
@Service
public class SimulationService {
    private static final Logger log = LoggerFactory.getLogger(SimulationService.class);
    private static final int PASSENGER_POOL = 60;
    private static final double NEAR_M = 40;

    public record SimStatus(boolean running, int drivers, double lambdaPerMin, int activeOrders,
                            long created, long completed, long cancelled) {}

    private final GraphService graph;
    private final OrderService orders;
    private final UserRepository users;
    private final DriverRepository drivers;
    private final TariffRepository tariffs;
    private final PasswordEncoder encoder;
    private final Random random = new Random();

    private volatile boolean running;
    private boolean cleaned = true;
    private int driverCount = 10;
    private double lambda = 1.0;
    private long nextOrderAt;
    private final List<Long> simDriverIds = new ArrayList<>();
    private final Map<Long, AppUser> simPassengers = new LinkedHashMap<>();
    private final Map<Long, Long> activeOrders = new LinkedHashMap<>();   // пассажир -> заказ
    private final Map<Long, Long> arrivedAt = new HashMap<>();
    private final AtomicLong created = new AtomicLong();
    private final AtomicLong completed = new AtomicLong();
    private final AtomicLong cancelled = new AtomicLong();

    public SimulationService(GraphService graph, OrderService orders, UserRepository users,
                             DriverRepository drivers, TariffRepository tariffs, PasswordEncoder encoder) {
        this.graph = graph;
        this.orders = orders;
        this.users = users;
        this.drivers = drivers;
        this.tariffs = tariffs;
        this.encoder = encoder;
    }

    public synchronized void start(int driverCount, double lambdaPerMin) {
        this.driverCount = Math.max(1, Math.min(driverCount, 200));
        this.lambda = Math.max(0.05, lambdaPerMin);
        ensurePassengers();
        ensureDrivers();
        running = true;
        cleaned = false;
        nextOrderAt = System.currentTimeMillis() + intervalMillis();
        log.info("Симуляция запущена: водителей {}, поток {} заказов/мин", this.driverCount, this.lambda);
    }

    /** Останавливает приход новых заказов; текущие поездки доигрываются до конца. */
    public synchronized void stop() {
        running = false;
        log.info("Симуляция останавливается (текущие поездки будут завершены)");
    }

    public synchronized SimStatus status() {
        return new SimStatus(running, driverCount, lambda, activeOrders.size(),
                created.get(), completed.get(), cancelled.get());
    }

    @Scheduled(fixedDelay = 1000)
    public synchronized void tick() {
        try {
            step();
        } catch (RuntimeException e) {
            log.debug("Шаг симуляции пропущен: {}", e.toString());
        }
    }

    private void step() {
        if (!running && activeOrders.isEmpty()) {
            if (!cleaned) cleanup();
            return;
        }
        long now = System.currentTimeMillis();
        if (running) {
            int guard = 0;
            while (now >= nextOrderAt && guard++ < 5) {
                createRandomOrder();
                nextOrderAt += intervalMillis();
            }
            if (now >= nextOrderAt) nextOrderAt = now;
        }
        driveDrivers(now);
        handlePassengers();
    }

    private long intervalMillis() {
        return (long) (PoissonDemand.nextIntervalMinutes(lambda, random) * 60_000);
    }

    // ---------- подготовка пользователей ----------

    private void ensurePassengers() {
        simPassengers.clear();
        for (int i = 1; i <= PASSENGER_POOL; i++) {
            String phone = "sim-p-" + i;
            AppUser u = users.findByPhone(phone).orElseGet(() -> {
                AppUser n = new AppUser();
                n.setFullName("Симуляция: пассажир");
                n.setPhone(phone);
                n.setPasswordHash(encoder.encode(UUID.randomUUID().toString()));
                n.setRole(Role.PASSENGER);
                return users.save(n);
            });
            simPassengers.put(u.getId(), u);
            // незавершенный заказ с прошлого запуска подхватываем и доигрываем
            orders.currentForPassenger(u).ifPresent(v -> activeOrders.put(u.getId(), v.id()));
        }
    }

    private void ensureDrivers() {
        simDriverIds.clear();
        RoadGraph g = graph.graph();
        for (int i = 1; i <= driverCount; i++) {
            String phone = "sim-d-" + i;
            AppUser u = users.findByPhone(phone).orElseGet(() -> {
                AppUser n = new AppUser();
                n.setFullName("Симуляция: водитель " + phone.substring(6));
                n.setPhone(phone);
                n.setPasswordHash(encoder.encode(UUID.randomUUID().toString()));
                n.setRole(Role.DRIVER);
                return users.save(n);
            });
            Driver d = drivers.findByUser(u).orElseGet(() -> {
                Driver nd = new Driver();
                nd.setUser(u);
                return nd;
            });
            d.setApproved(true);
            if (d.getStatus() != DriverStatus.BUSY) {
                d.setStatus(DriverStatus.ONLINE);
                int node = random.nextInt(g.nodeCount());
                d.setLat(g.lat(node));
                d.setLon(g.lon(node));
            }
            simDriverIds.add(drivers.save(d).getId());
        }
    }

    private void cleanup() {
        for (Long id : simDriverIds) {
            drivers.findById(id).ifPresent(d -> {
                if (d.getStatus() != DriverStatus.BUSY) {
                    d.setStatus(DriverStatus.OFFLINE);
                    drivers.save(d);
                }
            });
        }
        cleaned = true;
    }

    // ---------- заказы ----------

    private void createRandomOrder() {
        RoadGraph g = graph.graph();
        if (simPassengers.isEmpty() || g.nodeCount() < 2) return;
        List<AppUser> idle = new ArrayList<>();
        for (AppUser p : simPassengers.values()) if (!activeOrders.containsKey(p.getId())) idle.add(p);
        if (idle.isEmpty()) return;
        AppUser p = idle.get(random.nextInt(idle.size()));

        int a = random.nextInt(g.nodeCount());
        int b = random.nextInt(g.nodeCount());
        for (int tries = 0; tries < 20; tries++) {
            if (GeoUtils.haversine(g.lat(a), g.lon(a), g.lat(b), g.lon(b)) > 800) break;
            b = random.nextInt(g.nodeCount());
        }
        List<Tariff> all = tariffs.findAll();
        if (all.isEmpty()) return;
        Tariff t = all.get(random.nextInt(all.size()));
        try {
            Dto.OrderView v = orders.create(p, new Dto.CreateOrderRequest(
                    g.lat(a), g.lon(a), g.lat(b), g.lon(b), t.getId(), PaymentMethod.CASH));
            activeOrders.put(p.getId(), v.id());
            created.incrementAndGet();
        } catch (RuntimeException ignored) {
            // нет маршрута или другая ошибка: пропускаем этот заказ
        }
    }

    // ---------- поведение автоматических водителей ----------

    private void driveDrivers(long now) {
        for (Long did : simDriverIds) {
            Driver d = drivers.findById(did).orElse(null);
            if (d == null) continue;
            try {
                Optional<Dto.OrderView> offer = orders.currentOffer(d);
                if (offer.isPresent()) {
                    if (random.nextDouble() < 0.9) orders.accept(d, offer.get().id());
                    else orders.reject(d, offer.get().id());
                    continue;
                }
                Optional<Dto.OrderView> trip = orders.currentTrip(d);
                if (trip.isEmpty()) continue;
                Dto.OrderView v = trip.get();
                switch (v.status()) {
                    case DRIVER_EN_ROUTE -> {
                        if (near(v.driverLat(), v.driverLon(), v.fromLat(), v.fromLon())) orders.arrived(d, v.id());
                    }
                    case DRIVER_ARRIVED -> {
                        long t = arrivedAt.computeIfAbsent(v.id(), k -> now);
                        if (now - t >= 3000) {
                            orders.start(d, v.id());
                            arrivedAt.remove(v.id());
                        }
                    }
                    case IN_PROGRESS -> {
                        if (near(v.driverLat(), v.driverLon(), v.toLat(), v.toLon())) orders.complete(d, v.id());
                    }
                    default -> { }
                }
            } catch (RuntimeException ignored) {
                // конфликт данных: повторим на следующем шаге
            }
        }
    }

    private static boolean near(Double lat, Double lon, double lat2, double lon2) {
        return lat != null && lon != null && GeoUtils.haversine(lat, lon, lat2, lon2) < NEAR_M;
    }

    // ---------- поведение пассажиров ----------

    private void handlePassengers() {
        Iterator<Map.Entry<Long, Long>> it = activeOrders.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Long> e = it.next();
            AppUser p = simPassengers.get(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            Dto.OrderView v;
            try {
                v = orders.get(p, e.getValue());
            } catch (RuntimeException ex) {
                it.remove();
                continue;
            }
            switch (v.status()) {
                case COMPLETED -> {
                    try {
                        orders.pay(p, v.id(), PaymentMethod.CASH);
                        orders.rate(p, v.id(), new Dto.RateRequest(3 + random.nextInt(3), null));
                        completed.incrementAndGet();
                    } catch (RuntimeException ignored) {
                        // оплата не прошла: заказ останется завершенным, закроем при следующем запуске
                    }
                    it.remove();
                }
                case PAID -> it.remove();
                case CANCELLED -> {
                    cancelled.incrementAndGet();
                    it.remove();
                }
                case SEARCHING -> {
                    if (Duration.between(v.createdAt(), Instant.now()).toSeconds() > 90) {
                        try {
                            orders.cancel(p, v.id());
                        } catch (RuntimeException ignored) {
                            // заказ уже изменился
                        }
                    }
                }
                default -> { }
            }
        }
    }
}
