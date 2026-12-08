package kg.orbita.service;

import kg.orbita.config.AppProperties;
import kg.orbita.core.DriverAssigner;
import kg.orbita.core.PathResult;
import kg.orbita.domain.AppUser;
import kg.orbita.domain.Driver;
import kg.orbita.domain.DriverStatus;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.Payment;
import kg.orbita.domain.PaymentMethod;
import kg.orbita.domain.PaymentStatus;
import kg.orbita.domain.PricingSettings;
import kg.orbita.domain.RideOrder;
import kg.orbita.domain.Tariff;
import kg.orbita.domain.TripRating;
import kg.orbita.domain.Vehicle;
import kg.orbita.repo.DriverRepository;
import kg.orbita.repo.OrderRepository;
import kg.orbita.repo.PaymentRepository;
import kg.orbita.repo.RatingRepository;
import kg.orbita.repo.TariffRepository;
import kg.orbita.repo.VehicleRepository;
import kg.orbita.web.ApiException;
import kg.orbita.web.Dto;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/** Жизненный цикл заказа: расчет, создание, назначение водителя, статусы, оплата, оценка. */
@Service
public class OrderService {
    private static final List<OrderStatus> ACTIVE = List.of(OrderStatus.SEARCHING, OrderStatus.ASSIGNED,
            OrderStatus.DRIVER_EN_ROUTE, OrderStatus.DRIVER_ARRIVED, OrderStatus.IN_PROGRESS);
    private static final List<OrderStatus> TRIP = List.of(OrderStatus.DRIVER_EN_ROUTE,
            OrderStatus.DRIVER_ARRIVED, OrderStatus.IN_PROGRESS);
    private static final List<OrderStatus> OPEN_FOR_PASSENGER = List.of(OrderStatus.SEARCHING, OrderStatus.ASSIGNED,
            OrderStatus.DRIVER_EN_ROUTE, OrderStatus.DRIVER_ARRIVED, OrderStatus.IN_PROGRESS, OrderStatus.COMPLETED);
    private static final List<OrderStatus> CANCELLABLE = List.of(OrderStatus.SEARCHING, OrderStatus.ASSIGNED,
            OrderStatus.DRIVER_EN_ROUTE, OrderStatus.DRIVER_ARRIVED);

    private final OrderRepository orders;
    private final DriverRepository drivers;
    private final TariffRepository tariffs;
    private final VehicleRepository vehicles;
    private final PaymentRepository payments;
    private final RatingRepository ratings;
    private final GraphService graph;
    private final PricingService pricing;
    private final AppProperties props;
    private final Random random = new Random();

    public OrderService(OrderRepository orders, DriverRepository drivers, TariffRepository tariffs,
                        VehicleRepository vehicles, PaymentRepository payments, RatingRepository ratings,
                        GraphService graph, PricingService pricing, AppProperties props) {
        this.orders = orders;
        this.drivers = drivers;
        this.tariffs = tariffs;
        this.vehicles = vehicles;
        this.payments = payments;
        this.ratings = ratings;
        this.graph = graph;
        this.pricing = pricing;
        this.props = props;
    }

    // ---------- расчет ----------

    @Transactional(readOnly = true)
    public Dto.QuoteResponse quote(Dto.QuoteRequest r) {
        PathResult route = route(r.fromLat(), r.fromLon(), r.toLat(), r.toLon());
        double k = pricing.surgeAt(r.fromLat(), r.fromLon());
        List<Dto.TariffPrice> prices = new ArrayList<>();
        for (Tariff t : tariffs.findAll()) {
            PricingService.Quote q = pricing.quote(route, k, t);
            prices.add(new Dto.TariffPrice(t.getId(), t.getName(), t.getMultiplier(), q.price()));
        }
        List<double[]> line = new ArrayList<>();
        for (int v : route.nodes()) line.add(new double[]{graph.graph().lat(v), graph.graph().lon(v)});
        return new Dto.QuoteResponse(route.distanceKm(), route.timeMin(), k, prices, line);
    }

    private PathResult route(double fromLat, double fromLon, double toLat, double toLon) {
        int a = graph.snap(fromLat, fromLon);
        int b = graph.snap(toLat, toLon);
        if (a == b) throw new ApiException(HttpStatus.BAD_REQUEST, "Точки отправления и назначения совпадают");
        return graph.route(a, b);
    }

    // ---------- пассажир ----------

    @Transactional
    public Dto.OrderView create(AppUser passenger, Dto.CreateOrderRequest r) {
        if (orders.findFirstByPassengerAndStatusIn(passenger, ACTIVE).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "У вас уже есть активный заказ");
        }
        Tariff tariff = tariffs.findById(r.tariffId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Тариф не найден"));
        PathResult route = route(r.fromLat(), r.fromLon(), r.toLat(), r.toLon());
        double k = pricing.surgeAt(r.fromLat(), r.fromLon());
        PricingService.Quote q = pricing.quote(route, k, tariff);

        RideOrder o = new RideOrder();
        o.setPassenger(passenger);
        o.setTariff(tariff);
        o.setFromLat(r.fromLat());
        o.setFromLon(r.fromLon());
        o.setToLat(r.toLat());
        o.setToLon(r.toLon());
        o.setDistanceKm(q.distanceKm());
        o.setDurationMin(q.durationMin());
        o.setSurgeK(q.surgeK());
        o.setPrice(q.price());
        o.setPaymentMethod(r.paymentMethod() == null ? PaymentMethod.CASH : r.paymentMethod());
        orders.save(o);
        tryAssign(o);
        return view(o);
    }

    @Transactional
    public Dto.OrderView cancel(AppUser passenger, Long id) {
        RideOrder o = ownOrder(passenger, id);
        if (!CANCELLABLE.contains(o.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Заказ нельзя отменить в статусе " + o.getStatus());
        }
        releaseDriver(o);
        o.setStatus(OrderStatus.CANCELLED);
        return view(o);
    }

    @Transactional
    public Dto.PaymentView pay(AppUser passenger, Long id, PaymentMethod method) {
        RideOrder o = ownOrder(passenger, id);
        if (o.getStatus() != OrderStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "Оплатить можно только завершенную поездку");
        }
        boolean declined = method == PaymentMethod.CARD && random.nextDouble() < props.cardDeclineRate();
        Payment p = new Payment();
        p.setRide(o);
        p.setMethod(method);
        p.setAmount(o.getPrice());
        p.setStatus(declined ? PaymentStatus.DECLINED : PaymentStatus.PAID);
        payments.save(p);
        if (!declined) o.setStatus(OrderStatus.PAID);
        return new Dto.PaymentView(o.getId(), p.getStatus(), p.getAmount());
    }

    @Transactional
    public void rate(AppUser passenger, Long id, Dto.RateRequest r) {
        RideOrder o = ownOrder(passenger, id);
        if (o.getStatus() != OrderStatus.PAID) {
            throw new ApiException(HttpStatus.CONFLICT, "Оценить можно после оплаты");
        }
        if (ratings.existsByRide(o)) {
            throw new ApiException(HttpStatus.CONFLICT, "Поездка уже оценена");
        }
        TripRating tr = new TripRating();
        tr.setRide(o);
        tr.setStars(r.stars());
        tr.setComment(r.comment());
        ratings.save(tr);
        Driver d = o.getDriver();
        Double avg = ratings.averageFor(d);
        if (avg != null) d.setRating(Math.round(avg * 100.0) / 100.0);
    }

    @Transactional(readOnly = true)
    public List<Dto.OrderView> history(AppUser passenger) {
        return orders.findByPassengerOrderByCreatedAtDesc(passenger).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public Dto.OrderView get(AppUser passenger, Long id) {
        return view(ownOrder(passenger, id));
    }

    // ---------- водитель ----------

    @Transactional(readOnly = true)
    public Optional<Dto.OrderView> currentOffer(Driver driver) {
        return orders.findFirstByDriverAndStatus(driver, OrderStatus.ASSIGNED).map(this::view);
    }

    /** Текущая поездка водителя (едет к пассажиру, ждет, в пути). */
    @Transactional(readOnly = true)
    public Optional<Dto.OrderView> currentTrip(Driver driver) {
        return orders.findFirstByDriverAndStatusIn(driver, TRIP).map(this::view);
    }

    /** Незавершенный заказ пассажира (в том числе завершенный, но еще не оплаченный). */
    @Transactional(readOnly = true)
    public Optional<Dto.OrderView> currentForPassenger(AppUser passenger) {
        return orders.findFirstByPassengerAndStatusIn(passenger, OPEN_FOR_PASSENGER).map(this::view);
    }

    @Transactional(readOnly = true)
    public List<Dto.OrderView> driverHistory(Driver driver) {
        return orders.findByDriverOrderByCreatedAtDesc(driver).stream().map(this::view).toList();
    }

    @Transactional
    public Dto.OrderView accept(Driver driver, Long id) {
        RideOrder o = driverOrder(driver, id);
        transition(o, OrderStatus.ASSIGNED, OrderStatus.DRIVER_EN_ROUTE);
        return view(o);
    }

    @Transactional
    public Dto.OrderView reject(Driver driver, Long id) {
        RideOrder o = driverOrder(driver, id);
        if (o.getStatus() != OrderStatus.ASSIGNED) {
            throw new ApiException(HttpStatus.CONFLICT, "Отказаться можно только от предложенного заказа");
        }
        rejectInternal(o);
        return view(o);
    }

    @Transactional
    public Dto.OrderView arrived(Driver driver, Long id) {
        RideOrder o = driverOrder(driver, id);
        transition(o, OrderStatus.DRIVER_EN_ROUTE, OrderStatus.DRIVER_ARRIVED);
        Driver managed = o.getDriver();
        managed.setLat(o.getFromLat());
        managed.setLon(o.getFromLon());
        return view(o);
    }

    @Transactional
    public Dto.OrderView start(Driver driver, Long id) {
        RideOrder o = driverOrder(driver, id);
        transition(o, OrderStatus.DRIVER_ARRIVED, OrderStatus.IN_PROGRESS);
        return view(o);
    }

    @Transactional
    public Dto.OrderView complete(Driver driver, Long id) {
        RideOrder o = driverOrder(driver, id);
        transition(o, OrderStatus.IN_PROGRESS, OrderStatus.COMPLETED);
        o.setCompletedAt(Instant.now());
        Driver managed = o.getDriver();   // сущность внутри текущей транзакции
        managed.setStatus(DriverStatus.ONLINE);
        managed.setLat(o.getToLat());
        managed.setLon(o.getToLon());
        return view(o);
    }

    // ---------- назначение водителей ----------

    /** Подбирает водителя венгерским алгоритмом; если свободных нет, заказ остается в поиске. */
    void tryAssign(RideOrder o) {
        List<Driver> candidates = drivers.findByStatusAndApprovedTrue(DriverStatus.ONLINE).stream()
                .filter(d -> d.getLat() != null && d.getLon() != null)
                .filter(d -> !o.getRejectedDrivers().contains(d.getId()))
                .toList();
        o.setDriver(null);
        o.setStatus(OrderStatus.SEARCHING);
        if (candidates.isEmpty()) return;

        int pickup = graph.snap(o.getFromLat(), o.getFromLon());
        List<DriverAssigner.Driver> list = new ArrayList<>();
        for (Driver d : candidates) {
            int node = graph.graph().nearestNode(d.getLat(), d.getLon());
            list.add(new DriverAssigner.Driver(d.getId().intValue(), node, d.getRating()));
        }
        PricingSettings settings = pricing.settings();
        DriverAssigner.Result res = DriverAssigner.assign(graph.graph(), list,
                List.of(new DriverAssigner.Order(1, pickup)), settings.getLambdaRating());
        Integer chosenId = res.orderToDriver().get(1);
        if (chosenId == null) return;

        Driver chosen = candidates.stream().filter(d -> d.getId().intValue() == chosenId).findFirst().orElse(null);
        if (chosen == null) return;
        o.setDriver(chosen);
        o.setStatus(OrderStatus.ASSIGNED);
        o.setAssignedAt(Instant.now());
        chosen.setStatus(DriverStatus.BUSY);
    }

    /** Повторный подбор для всех заказов в поиске (например, когда водитель вышел на линию). */
    @Transactional
    public void retrySearching() {
        for (RideOrder o : orders.findByStatus(OrderStatus.SEARCHING)) tryAssign(o);
    }

    /** Фоновая задача: предложения без ответа дольше заданного времени считаются отказом. */
    @Scheduled(fixedDelay = 3000)
    @Transactional
    public void housekeeping() {
        Instant limit = Instant.now().minusSeconds(props.offerTimeoutSec());
        for (RideOrder o : orders.findByStatus(OrderStatus.ASSIGNED)) {
            if (o.getAssignedAt() != null && o.getAssignedAt().isBefore(limit)) rejectInternal(o);
        }
        retrySearching();
    }

    private void rejectInternal(RideOrder o) {
        Driver d = o.getDriver();
        if (d != null) {
            o.getRejectedDrivers().add(d.getId());
            d.setStatus(DriverStatus.ONLINE);
        }
        tryAssign(o);
    }

    private void releaseDriver(RideOrder o) {
        Driver d = o.getDriver();
        if (d != null && d.getStatus() == DriverStatus.BUSY) d.setStatus(DriverStatus.ONLINE);
    }

    // ---------- вспомогательные ----------

    private void transition(RideOrder o, OrderStatus from, OrderStatus to) {
        if (o.getStatus() != from) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Недопустимый переход: заказ в статусе " + o.getStatus() + ", ожидался " + from);
        }
        o.setStatus(to);
    }

    private RideOrder ownOrder(AppUser passenger, Long id) {
        RideOrder o = orders.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Заказ не найден"));
        if (!o.getPassenger().getId().equals(passenger.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Это чужой заказ");
        }
        return o;
    }

    private RideOrder driverOrder(Driver driver, Long id) {
        RideOrder o = orders.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Заказ не найден"));
        if (o.getDriver() == null || !o.getDriver().getId().equals(driver.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Заказ назначен другому водителю");
        }
        return o;
    }

    public Dto.OrderView view(RideOrder o) {
        Driver d = o.getDriver();
        String vehicle = null;
        if (d != null) {
            vehicle = vehicles.findByDriver(d).stream().findFirst().map(this::vehicleText).orElse(null);
        }
        return new Dto.OrderView(o.getId(), o.getStatus(), o.getFromLat(), o.getFromLon(), o.getToLat(), o.getToLon(),
                o.getDistanceKm(), o.getDurationMin(), o.getSurgeK(), o.getPrice(),
                o.getTariff().getName(), o.getPaymentMethod(),
                d == null ? null : d.getUser().getFullName(),
                d == null ? null : d.getUser().getPhone(),
                d == null ? null : d.getRating(),
                vehicle, d == null ? null : d.getLat(), d == null ? null : d.getLon(), o.getCreatedAt());
    }

    private String vehicleText(Vehicle v) {
        StringBuilder sb = new StringBuilder();
        if (v.getBrand() != null) sb.append(v.getBrand()).append(' ');
        if (v.getModel() != null) sb.append(v.getModel()).append(' ');
        if (v.getPlate() != null) sb.append('(').append(v.getPlate()).append(')');
        return sb.toString().trim();
    }
}
