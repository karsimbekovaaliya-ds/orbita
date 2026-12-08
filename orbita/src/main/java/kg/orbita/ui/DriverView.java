package kg.orbita.ui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.shared.Registration;
import jakarta.annotation.security.RolesAllowed;
import kg.orbita.domain.AppUser;
import kg.orbita.domain.Driver;
import kg.orbita.domain.DriverStatus;
import kg.orbita.service.DriverService;
import kg.orbita.service.GraphService;
import kg.orbita.service.OrderService;
import kg.orbita.web.ApiException;
import kg.orbita.web.Dto;

import java.util.Objects;
import java.util.Optional;

/**
 * Экран водителя: карта сверху (её можно двигать), снизу панель с «окошками»:
 * рейтинг и заработок, GPS («Где я»), кнопка линии и текущий заказ.
 */
@Route(value = "driver", layout = MainLayout.class)
@PageTitle("Работа водителя | Orbita")
@RolesAllowed("DRIVER")
public class DriverView extends Div {
    private static final String GREEN = "#16A34A";
    private static final String RED = "#DC2626";

    private final DriverService drivers;
    private final OrderService orders;
    private final CurrentUser current;
    private final GraphService graph;

    private final Div mapHolder = new Div();
    private final Div sheet = new Div();
    private final Div headerBox = new Div();
    private final Div gpsBox = new Div();
    private final Div lineBox = new Div();
    private final Div orderBox = new Div();
    private OsmMap map;   // создаётся, когда браузер сообщит размер области карты

    private final Span gpsText = new Span("Нажмите, чтобы определить положение");

    private String headerKey;
    private Long shownOrderId;
    private Object shownState;
    private Long routeOrderId;
    private Registration pollRegistration;

    public DriverView(DriverService drivers, OrderService orders, CurrentUser current, GraphService graph) {
        this.drivers = drivers;
        this.orders = orders;
        this.current = current;
        this.graph = graph;

        setSizeFull();
        Look.page(this);
        getStyle().set("display", "flex").set("flex-direction", "column").set("overflow", "hidden")
                .set("box-sizing", "border-box");

        // карта сверху
        mapHolder.getStyle().set("flex", "1").set("min-height", "0").set("position", "relative")
                .set("overflow", "hidden").set("background", "#e5e3df");
        mapHolder.add(locateFab());

        // нижняя панель
        sheet.getStyle().set("position", "relative").set("flex", "none").set("height", "44%")
                .set("min-height", "300px").set("margin-top", "-24px").set("z-index", "10")
                .set("overflow", "auto").set("background", "#fff").set("border-radius", "28px 28px 0 0")
                .set("box-shadow", "0 -10px 40px rgba(15,23,42,0.20)").set("padding", "0 22px 22px 22px")
                .set("box-sizing", "border-box");

        Div pill = new Div();
        pill.getStyle().set("width", "48px").set("height", "5px").set("border-radius", "999px")
                .set("background", "#CBD5E1");
        Div handle = new Div(pill);
        handle.getStyle().set("display", "flex").set("justify-content", "center").set("padding", "12px 0 10px 0");

        buildGpsBox();
        lineBox.getStyle().set("flex", "1").set("min-width", "220px");
        Div controls = new Div(gpsBox, lineBox);
        controls.getStyle().set("display", "flex").set("flex-wrap", "wrap").set("gap", "12px")
                .set("margin-top", "12px").set("align-items", "stretch");

        sheet.add(handle, headerBox, controls, orderBox);
        add(mapHolder, sheet);
        refresh();
    }

    /** Круглая кнопка «Где я» прямо на карте, слева сверху. */
    private Button locateFab() {
        Button b = new Button("\uD83D\uDCCD", e -> locateOnce());
        b.getElement().setAttribute("title", "Где я (GPS)");
        b.getStyle().set("position", "absolute").set("left", "16px").set("top", "16px").set("z-index", "6")
                .set("width", "44px").set("height", "44px").set("min-width", "0").set("padding", "0")
                .set("border-radius", "14px").set("background", "#fff").set("font-size", "20px")
                .set("box-shadow", "0 4px 14px rgba(15,23,42,0.18)");
        return b;
    }

    /** Карту создаём по размеру области, которую сообщил браузер: так она занимает всё место сверху. */
    private void initMap(String size) {
        if (map != null) return;
        int w = 1000;
        int h = 520;
        try {
            String[] a = size.split(",");
            w = (int) Double.parseDouble(a[0]);
            h = (int) Double.parseDouble(a[1]);
        } catch (Exception ignored) {
            // оставляем размер по умолчанию
        }
        if (w < 400) w = 1000;
        if (h < 250) h = 520;

        map = new OsmMap(w, h);
        mapHolder.addComponentAsFirst(map);
        // кнопки управления картой (если они отдельным блоком) переносим поверх карты, вправо вверх
        map.getChildren().skip(1).findFirst().ifPresent(c ->
                c.getElement().getStyle().set("position", "absolute").set("top", "12px").set("right", "12px")
                        .set("z-index", "5").set("margin", "0").set("padding", "4px")
                        .set("background", "rgba(255,255,255,0.92)").set("border-radius", "12px")
                        .set("box-shadow", "0 2px 8px rgba(15,23,42,0.15)").set("width", "auto"));
        map.getStyle().set("position", "relative");

        double[] b = graph.bounds();
        map.fitBounds(b[0], b[1], b[2], b[3]);
        map.addMapClickListener(e -> setPosition(e.getLat(), e.getLon()));

        // перерисовываем маркеры и маршрут уже на готовой карте
        headerKey = null;
        shownState = null;
        routeOrderId = null;
        refresh();
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        UI ui = attachEvent.getUI();
        ui.setPollInterval(2000);
        pollRegistration = ui.addPollListener(e -> refresh());
        if (map == null) {
            // небольшая задержка: даём странице выстроиться, иначе карта получится меньше области
            mapHolder.getElement().executeJs("var el=this; return new Promise(function(r){setTimeout(function(){r(el.clientWidth+','+el.clientHeight);},400);});")
                    .then(String.class, this::initMap);
        }
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (pollRegistration != null) pollRegistration.remove();
        detachEvent.getUI().setPollInterval(-1);
        super.onDetach(detachEvent);
    }

    // ---------- GPS ----------

    private void buildGpsBox() {
        gpsBox.getStyle().set("flex", "1.4").set("min-width", "260px").set("padding", "14px")
                .set("border-radius", "20px").set("border", "1px solid #E2E8F0").set("background", "#fff")
                .set("box-sizing", "border-box");

        Span title = new Span("\uD83D\uDCE1 GPS");
        title.getStyle().set("font-weight", "800").set("color", Look.DARK);
        gpsText.getStyle().set("font-size", "13px").set("color", Look.MUTED);
        Div status = new Div(gpsText);
        status.getStyle().set("margin", "6px 0 12px 0");

        Button once = new Button("\uD83D\uDCCD Где я", e -> locateOnce());
        once.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        once.setWidthFull();
        once.getStyle().set("height", "44px").set("border-radius", "14px");

        gpsBox.add(title, status, once);
    }

    /** Определение положения по GPS браузера: ставит машину на карту и приближает вид. */
    private void locateOnce() {
        Gps.locate(pos -> applyFix(pos.lat(), pos.lon()),
                () -> {
                    gpsText.setText("Не удалось определить положение");
                    Ru.error("Не удалось определить местоположение. Разрешите доступ к геолокации в браузере.");
                });
    }

    /** Сохраняет положение водителя, найденное по GPS. */
    private void applyFix(double lat, double lon) {
        try {
            AppUser u = current.user();
            Driver d = drivers.of(u);
            if (d.getStatus() == DriverStatus.BUSY) {
                gpsText.setText("На заказе положение нельзя менять");
                return;
            }
            if (!Gps.inside(graph.bounds(), new Gps.Position(lat, lon))) {
                gpsText.setText("Вы за пределами карты Бишкека");
                Ru.error("Вы за пределами карты Бишкека");
                return;
            }
            drivers.setPosition(u, new Dto.PositionRequest(lat, lon));
            gpsText.setText("Положение определено");
            if (map != null) {
                map.setMarker("me", lat, lon, "\uD83D\uDE95", "Вы");
                map.setView(lat, lon, 16);
            }
            headerKey = null;
            refresh();
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
    }

    // ---------- действия ----------

    private void toggleOnline() {
        AppUser u = current.user();
        try {
            Driver d = drivers.of(u);
            if (d.getStatus() == DriverStatus.OFFLINE) {
                if (d.getLat() == null) {
                    Ru.error("Сначала нажмите «Где я» или укажите положение кликом по карте.");
                    return;
                }
                drivers.goOnline(u);
            } else {
                drivers.goOffline(u);
            }
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
        headerKey = null;
        refresh();
    }

    private void setPosition(double lat, double lon) {
        try {
            Driver d = drivers.of(current.user());
            if (d.getStatus() == DriverStatus.BUSY) {
                Ru.error("Положение нельзя менять во время заказа.");
                return;
            }
            drivers.setPosition(current.user(), new Dto.PositionRequest(lat, lon));
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
        headerKey = null;
        refresh();
    }

    private void act(Runnable action) {
        try {
            action.run();
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
        shownState = null;
        headerKey = null;
        refresh();
    }

    // ---------- обновление экрана ----------

    private void refresh() {
        try {
            AppUser u = current.user();
            Driver d = drivers.of(u);
            Dto.EarningsView earnings = drivers.earnings(u);
            renderHeader(d, earnings);
            if (map != null && d.getLat() != null && d.getLon() != null) {
                map.setMarker("me", d.getLat(), d.getLon(), "\uD83D\uDE95", "Вы");
            }

            Optional<Dto.OrderView> trip = orders.currentTrip(d);
            if (trip.isPresent()) {
                showTrip(trip.get());
            } else {
                Optional<Dto.OrderView> offer = orders.currentOffer(d);
                if (offer.isPresent()) {
                    showOffer(offer.get());
                } else {
                    showIdle(d);
                }
            }
        } catch (ApiException ignored) {
            // повторим на следующем опросе
        }
    }

    /** Заголовок, плитки и кнопка линии. Перерисовываются только при изменении, чтобы клик не терялся. */
    private void renderHeader(Driver d, Dto.EarningsView earnings) {
        String key = d.isApproved() + "|" + d.getStatus() + "|" + (d.getLat() != null) + "|"
                + String.format("%.2f", d.getRating()) + "|" + earnings.totalSom();
        if (key.equals(headerKey)) return;
        headerKey = key;
        headerBox.removeAll();
        lineBox.removeAll();

        String text;
        String bg;
        String fg;
        if (!d.isApproved()) {
            text = "Ожидает подтверждения";
            bg = "#FEF3C7";
            fg = "#92400E";
        } else if (d.getStatus() == DriverStatus.ONLINE) {
            text = "На линии";
            bg = "#DCFCE7";
            fg = "#166534";
        } else if (d.getStatus() == DriverStatus.BUSY) {
            text = "Занят";
            bg = "#FEF3C7";
            fg = "#92400E";
        } else {
            text = "Не на линии";
            bg = "#F1F5F9";
            fg = "#475569";
        }

        Div top = new Div(Look.title("Работа водителя"), Look.badge("\u25CF " + text, bg, fg));
        top.getStyle().set("display", "flex").set("justify-content", "space-between").set("align-items", "center")
                .set("gap", "10px");

        Div tiles = new Div(
                Look.tile("\u2B50", "Рейтинг", String.format("%.2f", d.getRating())),
                Look.tile("\uD83D\uDCB0", "Заработано", earnings.totalSom() + " сом"));
        tiles.getStyle().set("display", "flex").set("gap", "10px").set("margin-top", "12px");
        headerBox.add(top, tiles);

        if (d.isApproved() && d.getLat() == null) {
            Div hint = new Div("\uD83D\uDCA1 Нажмите «Где я» (GPS) или кликните по карте, чтобы указать, где вы находитесь, затем выйдите на линию.");
            hint.getStyle().set("color", Look.TINT_TEXT).set("background", Look.TINT).set("font-size", "14px")
                    .set("padding", "12px 16px").set("border-radius", "16px").set("margin-top", "12px")
                    .set("line-height", "1.4");
            headerBox.add(hint);
        }

        Button toggle = new Button();
        toggle.setWidthFull();
        toggle.getStyle().set("height", "100%").set("min-height", "56px").set("border-radius", "20px")
                .set("font-size", "17px").set("font-weight", "800");
        if (!d.isApproved()) {
            toggle.setText("Ожидается подтверждение администратором");
            toggle.setEnabled(false);
        } else if (d.getStatus() == DriverStatus.BUSY) {
            toggle.setText("Вы на заказе");
            toggle.setEnabled(false);
        } else {
            boolean offline = d.getStatus() == DriverStatus.OFFLINE;
            toggle.setText(offline ? "Выйти на линию" : "Уйти с линии");
            toggle.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            toggle.getStyle().set("background", offline ? GREEN : RED).set("color", "#fff");
            toggle.addClickListener(e -> toggleOnline());
        }
        lineBox.add(toggle);
    }

    // ---------- блоки заказа ----------

    private boolean sameState(Long id, Object state) {
        boolean same = Objects.equals(id, shownOrderId) && state.equals(shownState);
        shownOrderId = id;
        shownState = state;
        return same;
    }

    private void drawOrderOnMap(Dto.OrderView v) {
        if (map == null || v.id().equals(routeOrderId)) return;
        routeOrderId = v.id();
        map.setMarker("A", v.fromLat(), v.fromLon(), "\uD83D\uDFE2", "Пассажир");
        map.setMarker("B", v.toLat(), v.toLon(), "\uD83D\uDD34", "Назначение");
        try {
            map.setRoute(orders.quote(new Dto.QuoteRequest(v.fromLat(), v.fromLon(), v.toLat(), v.toLon())).route(), true);
        } catch (ApiException ignored) {
            // маршрут для показа не обязателен
        }
    }

    private void clearOrderOnMap() {
        if (map == null || routeOrderId == null) return;
        routeOrderId = null;
        map.removeMarker("A");
        map.removeMarker("B");
        map.clearRoute();
    }

    private static Div card() {
        Div c = new Div();
        c.getStyle().set("background", Look.TINT).set("border-radius", "22px").set("padding", "18px")
                .set("margin-top", "12px");
        return c;
    }

    private static Span bigPrice(long price) {
        Span s = new Span(price + " сом");
        s.getStyle().set("font-size", "36px").set("font-weight", "800").set("color", Look.DARK)
                .set("letter-spacing", "-0.02em").set("display", "block").set("margin", "6px 0");
        return s;
    }

    private void showIdle(Driver d) {
        if (sameState(null, d.getStatus())) return;
        clearOrderOnMap();
        orderBox.removeAll();
        Div hint = new Div(d.getStatus() == DriverStatus.ONLINE
                ? "Вы на линии. Заказы придут автоматически."
                : "Выйдите на линию, чтобы получать заказы.");
        hint.getStyle().set("color", Look.MUTED).set("font-size", "14px").set("padding", "14px 2px 0 2px");
        orderBox.add(hint);
    }

    private void showOffer(Dto.OrderView v) {
        if (sameState(v.id(), v.status())) return;
        drawOrderOnMap(v);
        orderBox.removeAll();

        Div c = card();
        c.add(Look.badge("\uD83D\uDD14 Новый заказ", "#fff", Look.TINT_TEXT), bigPrice(v.price()),
                Look.muted(String.format("%s \u00B7 %.1f км \u00B7 около %.0f мин \u00B7 x%.1f",
                        v.tariff(), v.distanceKm(), v.durationMin(), v.surgeK())));
        Div note = new Div("Время на ответ ограничено, иначе заказ уйдёт другому водителю.");
        note.getStyle().set("color", Look.MUTED).set("font-size", "13px").set("padding", "10px 0 0 0");
        c.add(note);

        Button accept = new Button("Принять", e -> act(() -> orders.accept(drivers.of(current.user()), v.id())));
        accept.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        accept.getStyle().set("flex", "1").set("height", "54px").set("border-radius", "16px")
                .set("font-size", "17px").set("font-weight", "800").set("background", GREEN).set("color", "#fff");
        Button reject = new Button("Отклонить", e -> act(() -> orders.reject(drivers.of(current.user()), v.id())));
        reject.getStyle().set("height", "54px").set("border-radius", "16px").set("font-weight", "700")
                .set("background", "#FEE2E2").set("color", "#B91C1C");
        Div buttons = new Div(accept, reject);
        buttons.getStyle().set("display", "flex").set("gap", "10px").set("margin-top", "14px");
        c.add(buttons);
        orderBox.add(c);
    }

    private void showTrip(Dto.OrderView v) {
        if (sameState(v.id(), v.status())) return;
        drawOrderOnMap(v);
        orderBox.removeAll();

        String title = switch (v.status()) {
            case DRIVER_EN_ROUTE -> "\uD83D\uDE97 Едете к пассажиру";
            case DRIVER_ARRIVED -> "\uD83D\uDCCD Вы на месте, ждёте пассажира";
            default -> "\uD83D\uDEE3 Поездка идёт";
        };
        Div c = card();
        c.add(Look.badge(title, "#fff", Look.TINT_TEXT), bigPrice(v.price()),
                Look.muted(String.format("%.1f км \u00B7 %s", v.distanceKm(), Ru.payment(v.paymentMethod()))));

        Button next;
        switch (v.status()) {
            case DRIVER_EN_ROUTE -> next = new Button("Я на месте", e -> act(() -> orders.arrived(drivers.of(current.user()), v.id())));
            case DRIVER_ARRIVED -> next = new Button("Начать поездку", e -> act(() -> orders.start(drivers.of(current.user()), v.id())));
            default -> next = new Button("Завершить поездку", e -> {
                act(() -> orders.complete(drivers.of(current.user()), v.id()));
                Ru.notify("Поездка завершена. Ожидайте оплаты пассажиром.");
            });
        }
        next.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        next.setWidthFull();
        next.getStyle().set("height", "56px").set("border-radius", "18px").set("font-size", "17px")
                .set("font-weight", "800").set("margin-top", "14px");
        c.add(next);
        orderBox.add(c);
    }
}