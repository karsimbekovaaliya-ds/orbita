package kg.orbita.ui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.shared.Registration;
import jakarta.annotation.security.RolesAllowed;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.PaymentMethod;
import kg.orbita.domain.PaymentStatus;
import kg.orbita.service.EtaService;
import kg.orbita.service.GeocodingService;
import kg.orbita.service.GraphService;
import kg.orbita.service.OrderService;
import kg.orbita.web.ApiException;
import kg.orbita.web.Dto;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.stream.Stream;

/**
 * Экран пассажира: карта сверху (её можно двигать), снизу панель с «окошками»:
 * маршрут, тарифы, оплата, кнопка «Заказать». Во время заказа в панели статус, цена и водитель.
 * Написан целиком на Java: размер карты узнаём средствами Vaadin.
 */
@Route(value = "passenger", layout = MainLayout.class)
@PageTitle("Поездка | Orbita")
@RolesAllowed("PASSENGER")
public class PassengerView extends Div {
    private final OrderService orders;
    private final CurrentUser current;
    private final EtaService eta;
    private final GraphService graph;

    private final Div mapHolder = new Div();
    private final Div sheet = new Div();
    private final Div panel = new Div();
    private OsmMap map;   // создаётся, когда станет известен размер окна

    private final ComboBox<GeocodingService.Place> fromSearch;
    private final ComboBox<GeocodingService.Place> toSearch;
    private final Span etaLabel = new Span();
    private final Map<Long, Div> tariffCards = new LinkedHashMap<>();
    private Button orderBtn;

    private final String firstName;
    private Double fromLat, fromLon, toLat, toLon;
    private Dto.QuoteResponse quote;
    private Dto.TariffPrice selected;
    private PaymentMethod payMethod = PaymentMethod.CASH;
    private Long orderId;
    private Dto.OrderView lastView;
    private Registration pollRegistration;

    public PassengerView(OrderService orders, CurrentUser current, GraphService graph,
                         GeocodingService geo, EtaService eta) {
        this.orders = orders;
        this.current = current;
        this.eta = eta;
        this.graph = graph;

        String full = current.user().getFullName();
        this.firstName = full == null || full.isBlank() ? "" : full.trim().split("\\s+")[0];

        setSizeFull();
        Look.page(this);
        getStyle().set("display", "flex").set("flex-direction", "column").set("overflow", "hidden")
                .set("box-sizing", "border-box");

        // карта сверху
        mapHolder.getStyle().set("flex", "1").set("min-height", "0").set("position", "relative")
                .set("overflow", "hidden").set("background", "#e5e3df");

        // нижняя панель
        sheet.getStyle().set("position", "relative").set("flex", "none").set("height", "46%")
                .set("min-height", "320px").set("margin-top", "-24px").set("z-index", "10")
                .set("overflow", "auto").set("background", "#fff").set("border-radius", "28px 28px 0 0")
                .set("box-shadow", "0 -10px 40px rgba(15,23,42,0.20)").set("padding", "0 22px 22px 22px")
                .set("box-sizing", "border-box");

        Div pill = new Div();
        pill.getStyle().set("width", "48px").set("height", "5px").set("border-radius", "999px")
                .set("background", "#CBD5E1");
        Div handle = new Div(pill);
        handle.getStyle().set("display", "flex").set("justify-content", "center").set("padding", "12px 0 10px 0");
        sheet.add(handle, panel);

        add(mapHolder, sheet);

        fromSearch = searchBox("Откуда вас забрать?", geo);
        toSearch = searchBox("Куда едем?", geo);
        fromSearch.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) placePoint(true, e.getValue().lat(), e.getValue().lon(), false);
        });
        toSearch.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) placePoint(false, e.getValue().lat(), e.getValue().lon(), false);
        });

        // незавершённый заказ восстанавливаем (рисуем его на карте, когда карта будет готова)
        orders.currentForPassenger(current.user()).ifPresent(v -> {
            orderId = v.id();
            lastView = v;
        });
        render();
    }

    /** Карту создаём по размеру окна браузера: так она занимает всё место сверху. */
    private void initMap(int windowWidth, int windowHeight) {
        if (map != null) return;
        int w = windowWidth;
        int h = (int) ((windowHeight - 64) * 0.60);   // 64 px занимает шапка
        if (w < 400) w = 1000;
        if (h < 250) h = 520;

        map = new OsmMap(w, h);
        mapHolder.add(map);
        // кнопки управления картой (если они отдельным блоком) переносим поверх карты, вправо вверх
        map.getChildren().skip(1).findFirst().ifPresent(c ->
                c.getElement().getStyle().set("position", "absolute").set("top", "12px").set("right", "12px")
                        .set("z-index", "5").set("margin", "0").set("padding", "4px")
                        .set("background", "rgba(255,255,255,0.92)").set("border-radius", "12px")
                        .set("box-shadow", "0 2px 8px rgba(15,23,42,0.15)").set("width", "auto"));
        map.getStyle().set("position", "relative");

        double[] b = graph.bounds();
        map.fitBounds(b[0], b[1], b[2], b[3]);
        map.addMapClickListener(e -> onMapClick(e.getLat(), e.getLon()));

        if (lastView != null) {
            drawEndpoints(lastView.fromLat(), lastView.fromLon(), lastView.toLat(), lastView.toLon());
            updateDriverMarker(lastView);
        }
    }

    /** Поле поиска адреса: после 3 символов подсказывает места Бишкека. */
    private static ComboBox<GeocodingService.Place> searchBox(String placeholder, GeocodingService geo) {
        ComboBox<GeocodingService.Place> box = new ComboBox<>();
        box.setPlaceholder(placeholder);
        box.setClearButtonVisible(true);
        box.setItemLabelGenerator(GeocodingService.Place::label);
        box.getStyle().set("--lumo-contrast-10pct", "transparent").set("flex", "1").set("min-width", "0")
                .set("font-weight", "600");
        box.setItems(query -> {
            int limit = query.getLimit();
            if (query.getOffset() > 0) return Stream.<GeocodingService.Place>empty();
            return geo.search(query.getFilter().orElse("")).stream().limit(limit);
        });
        return box;
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        UI ui = attachEvent.getUI();
        ui.setPollInterval(2000);
        pollRegistration = ui.addPollListener(e -> refresh());
        if (map == null) {
            // размер окна запрашиваем средствами Vaadin, без JavaScript
            ui.getPage().retrieveExtendedClientDetails(details ->
                    initMap(details.getWindowInnerWidth(), details.getWindowInnerHeight()));
        }
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (pollRegistration != null) pollRegistration.remove();
        detachEvent.getUI().setPollInterval(-1);
        super.onDetach(detachEvent);
    }

    // ---------- выбор точек ----------

    private void onMapClick(double lat, double lon) {
        if (orderId != null) return;   // во время заказа точки менять нельзя
        if (fromLat != null && toLat != null) resetPoints();
        placePoint(fromLat == null, lat, lon, true);
    }

    /** Определение местоположения по GPS браузера: ставит точку «Откуда». */
    private void locate() {
        if (orderId != null || map == null) return;
        Gps.locate(pos -> {
            if (!Gps.inside(graph.bounds(), pos)) {
                Ru.error("Вы за пределами карты Бишкека");
                return;
            }
            fromSearch.setValue(new GeocodingService.Place("Моё местоположение", pos.lat(), pos.lon()));
            placePoint(true, pos.lat(), pos.lon(), false);
        }, () -> Ru.error("Не удалось определить местоположение. Разрешите доступ в браузере."));
    }

    /** Ставит точку отправления (from = true) или назначения; fromMap = true, если выбрана кликом по карте. */
    private void placePoint(boolean from, double lat, double lon, boolean fromMap) {
        if (orderId != null || map == null) return;
        if (from) {
            fromLat = lat;
            fromLon = lon;
            map.setMarker("A", lat, lon, "\uD83D\uDFE2", "Откуда");
            if (fromMap) fromSearch.clear();
        } else {
            toLat = lat;
            toLon = lon;
            map.setMarker("B", lat, lon, "\uD83D\uDD34", "Куда");
            if (fromMap) toSearch.clear();
        }
        quote = null;
        selected = null;
        map.clearRoute();
        if (fromLat != null && toLat != null) {
            calcQuote(from);
        } else if (!fromMap) {
            map.setView(lat, lon, 15);
        }
        render();
    }

    /** Считает маршрут и цены; при ошибке убирает ту точку, которую только что поставили. */
    private void calcQuote(boolean lastWasFrom) {
        try {
            quote = orders.quote(new Dto.QuoteRequest(fromLat, fromLon, toLat, toLon));
            map.setRoute(quote.route(), true);
            selected = quote.tariffs().isEmpty() ? null : quote.tariffs().get(0);
        } catch (ApiException e) {
            Ru.error(e.getMessage());
            quote = null;
            selected = null;
            map.clearRoute();
            if (lastWasFrom) {
                fromLat = null;
                fromLon = null;
                map.removeMarker("A");
                fromSearch.clear();
            } else {
                toLat = null;
                toLon = null;
                map.removeMarker("B");
                toSearch.clear();
            }
        }
    }

    private void resetPoints() {
        fromLat = null;
        fromLon = null;
        toLat = null;
        toLon = null;
        quote = null;
        selected = null;
        if (map != null) {
            map.removeMarker("A");
            map.removeMarker("B");
            map.clearRoute();
        }
        fromSearch.clear();
        toSearch.clear();
    }

    private void drawEndpoints(double aLat, double aLon, double bLat, double bLon) {
        map.setMarker("A", aLat, aLon, "\uD83D\uDFE2", "Откуда");
        map.setMarker("B", bLat, bLon, "\uD83D\uDD34", "Куда");
        try {
            map.setRoute(orders.quote(new Dto.QuoteRequest(aLat, aLon, bLat, bLon)).route(), true);
        } catch (ApiException ignored) {
            // маршрут не обязателен для отображения заказа
        }
    }

    // ---------- заказ ----------

    private void createOrder() {
        if (quote == null || selected == null) return;
        try {
            Dto.OrderView v = orders.create(current.user(), new Dto.CreateOrderRequest(
                    fromLat, fromLon, toLat, toLon, selected.tariffId(), payMethod));
            orderId = v.id();
            lastView = v;
            updateDriverMarker(v);
            render();
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
    }

    private void refresh() {
        if (orderId == null || map == null) return;
        try {
            Dto.OrderView v = orders.get(current.user(), orderId);
            boolean changed = lastView == null || lastView.status() != v.status();
            lastView = v;
            updateDriverMarker(v);
            updateEta(v);
            if (changed) render();
        } catch (ApiException ignored) {
            // заказ временно недоступен, повторим на следующем опросе
        }
    }

    /** Подсказка «водитель приедет через N мин»; обновляется при каждом опросе. */
    private void updateEta(Dto.OrderView v) {
        if (v.status() != OrderStatus.ASSIGNED && v.status() != OrderStatus.DRIVER_EN_ROUTE) {
            etaLabel.setText("");
            return;
        }
        try {
            OptionalDouble m = eta.driverToPickupMin(v.id());
            if (m.isEmpty()) {
                etaLabel.setText("");
            } else if (m.getAsDouble() < 1) {
                etaLabel.setText("\u23F1 Водитель приедет меньше чем через минуту");
            } else {
                etaLabel.setText("\u23F1 Водитель приедет примерно через " + Math.round(m.getAsDouble()) + " мин");
            }
        } catch (ApiException e) {
            etaLabel.setText("");
        }
    }

    private void updateDriverMarker(Dto.OrderView v) {
        if (map == null) return;
        boolean visible = v.driverLat() != null && v.driverLon() != null
                && (v.status() == OrderStatus.ASSIGNED || v.status() == OrderStatus.DRIVER_EN_ROUTE
                || v.status() == OrderStatus.DRIVER_ARRIVED || v.status() == OrderStatus.IN_PROGRESS);
        if (visible) {
            map.setMarker("D", v.driverLat(), v.driverLon(), "\uD83D\uDE95", v.driverName());
        } else {
            map.removeMarker("D");
        }
    }

    private void finishOrder() {
        orderId = null;
        lastView = null;
        etaLabel.setText("");
        if (map != null) map.removeMarker("D");
        resetPoints();
        render();
    }

    // ---------- нижняя панель ----------

    private void render() {
        panel.removeAll();
        orderBtn = null;
        if (lastView == null) {
            renderPlanning();
        } else {
            renderOrder(lastView);
        }
    }

    private static Div dot(String color, boolean square) {
        Div d = new Div();
        d.getStyle().set("width", "12px").set("height", "12px").set("border-radius", square ? "3px" : "50%")
                .set("background", color).set("flex", "none").set("margin", "0 8px 0 6px");
        return d;
    }

    /** Строка адреса: цветная точка, поле поиска и (необязательно) кнопка справа. */
    private static Div pointRow(Div dot, ComboBox<GeocodingService.Place> box, Button extra, boolean last) {
        Div row = new Div(dot, box);
        if (extra != null) row.add(extra);
        row.getStyle().set("display", "flex").set("align-items", "center").set("gap", "4px")
                .set("padding", "2px 4px");
        if (!last) row.getStyle().set("border-bottom", "1px solid #E2E8F0");
        return row;
    }

    private void renderPlanning() {
        // заголовок и история
        Span hello = Look.muted(firstName.isEmpty() ? "Добро пожаловать" : "Здравствуйте, " + firstName + " \uD83D\uDC4B");
        Div head = new Div(hello, Look.title("Куда поедем?"));
        head.getStyle().set("display", "flex").set("flex-direction", "column").set("gap", "2px");
        Button history = new Button("\uD83D\uDD58 История", e -> showHistory());
        history.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div top = new Div(head, history);
        top.getStyle().set("display", "flex").set("justify-content", "space-between").set("align-items", "center");
        panel.add(top);

        // окошко маршрута
        Button gps = new Button("\uD83D\uDCCD", e -> locate());
        gps.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        gps.getStyle().set("background", Look.TINT).set("border-radius", "50%").set("min-width", "40px")
                .set("height", "40px").set("padding", "0");
        gps.getElement().setAttribute("title", "Определить моё местоположение");

        Div route = new Div(
                pointRow(dot("#22C55E", false), fromSearch, gps, false),
                pointRow(dot("#EF4444", true), toSearch, null, true));
        route.getStyle().set("background", "#F8FAFC").set("border", "1px solid #E2E8F0")
                .set("border-radius", "20px").set("padding", "6px 8px").set("margin-top", "14px");
        panel.add(route);

        if (fromLat == null && toLat == null) {
            panel.add(hint("Введите адрес, нажмите \uD83D\uDCCD или отметьте точки на карте: сначала откуда, потом куда."));
        } else if (fromLat == null) {
            panel.add(hint("Укажите, откуда вас забрать."));
        } else if (toLat == null) {
            panel.add(hint("Отлично! Теперь укажите, куда поедем."));
        } else if (quote != null) {
            renderQuote();
        }
    }

    private static Div hint(String text) {
        Div d = new Div("\uD83D\uDCA1 " + text);
        d.getStyle().set("color", Look.TINT_TEXT).set("background", Look.TINT).set("font-size", "14px")
                .set("padding", "12px 16px").set("border-radius", "16px").set("margin-top", "12px")
                .set("line-height", "1.4");
        return d;
    }

    private void renderQuote() {
        // чипы: расстояние, время, спрос
        Div chips = new Div(
                Look.badge(String.format("\uD83D\uDCCF %.1f км", quote.distanceKm()), Look.TINT, Look.TINT_TEXT),
                Look.badge(String.format("\u23F1 около %.0f мин", quote.durationMin()), Look.TINT, Look.TINT_TEXT));
        if (quote.surgeK() > 1.05) {
            chips.add(Look.badge(String.format("\u26A1 спрос x%.1f", quote.surgeK()), Look.TINT2, Look.TINT_TEXT));
        }
        chips.getStyle().set("display", "flex").set("flex-wrap", "wrap").set("gap", "8px").set("margin-top", "14px");
        panel.add(chips);

        // лента тарифов: горизонтальные «окошки»
        Div strip = new Div();
        strip.getStyle().set("display", "flex").set("gap", "10px").set("overflow-x", "auto")
                .set("padding", "12px 2px 6px 2px");
        tariffCards.clear();
        for (Dto.TariffPrice t : quote.tariffs()) {
            Div card = tariffCard(t);
            tariffCards.put(t.tariffId(), card);
            strip.add(card);
        }
        panel.add(strip);

        // оплата и кнопка «Заказать» в одну строку
        orderBtn = new Button("Заказать", e -> createOrder());
        orderBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        orderBtn.getStyle().set("flex", "1.4").set("min-width", "220px").set("height", "56px")
                .set("border-radius", "18px").set("font-size", "18px").set("font-weight", "800");

        Div actions = new Div(paymentSwitch(), orderBtn);
        actions.getStyle().set("display", "flex").set("flex-wrap", "wrap").set("gap", "12px")
                .set("align-items", "center").set("margin-top", "10px");
        panel.add(actions);
        paintCards();

        Button reset = new Button("Сбросить маршрут", e -> {
            resetPoints();
            render();
        });
        reset.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        reset.getStyle().set("margin-top", "6px");
        panel.add(reset);
    }

    /** Переключатель «Наличные / Карта». */
    private Div paymentSwitch() {
        Div wrap = new Div(payOption("\uD83D\uDCB5 Наличные", PaymentMethod.CASH),
                payOption("\uD83D\uDCB3 Карта", PaymentMethod.CARD));
        wrap.getStyle().set("display", "flex").set("gap", "6px").set("background", "#F1F5F9")
                .set("padding", "5px").set("border-radius", "16px").set("flex", "1").set("min-width", "240px");
        return wrap;
    }

    private Div payOption(String text, PaymentMethod method) {
        boolean on = payMethod == method;
        Div d = new Div(text);
        d.getStyle().set("flex", "1").set("text-align", "center").set("padding", "12px 0")
                .set("border-radius", "12px").set("cursor", "pointer").set("font-weight", "700")
                .set("font-size", "14px").set("user-select", "none")
                .set("background", on ? "#fff" : "transparent")
                .set("color", on ? Look.DARK : Look.MUTED)
                .set("box-shadow", on ? "0 2px 8px rgba(15,23,42,0.12)" : "none");
        d.addClickListener(e -> {
            payMethod = method;
            render();
        });
        return d;
    }

    private Div tariffCard(Dto.TariffPrice t) {
        String emoji = t.name().toLowerCase().contains("комфорт") ? "\uD83D\uDE99" : "\uD83D\uDE95";
        Span icon = new Span(emoji);
        icon.getStyle().set("font-size", "38px").set("line-height", "42px");
        Span name = new Span(t.name());
        name.getStyle().set("font-size", "14px").set("font-weight", "700").set("color", Look.DARK);
        Span price = new Span(t.price() + " сом");
        price.getStyle().set("font-size", "19px").set("font-weight", "800").set("color", Look.DARK);
        Div card = new Div(icon, name, price);
        card.getStyle().set("display", "flex").set("flex-direction", "column").set("gap", "2px")
                .set("flex", "none").set("min-width", "150px").set("padding", "14px 16px")
                .set("border-radius", "20px").set("cursor", "pointer").set("box-sizing", "border-box")
                .set("transition", "background .15s ease, border-color .15s ease");
        card.addClickListener(e -> {
            selected = t;
            paintCards();
        });
        return card;
    }

    /** Выделяет выбранный тариф цветом палитры и обновляет цену на кнопке. */
    private void paintCards() {
        tariffCards.forEach((id, card) -> {
            boolean on = selected != null && id.equals(selected.tariffId());
            card.getStyle().set("background", on ? Look.TINT : "#F8FAFC")
                    .set("border", on ? "2px solid " + Look.ACCENT : "2px solid transparent");
        });
        if (orderBtn != null) {
            orderBtn.setText(selected == null ? "Заказать" : "Заказать \u00B7 " + selected.price() + " сом");
        }
    }

    // ---------- панель заказа ----------

    /** Полоса прогресса из четырёх этапов: поиск, водитель едет, в пути, оплата. */
    private static Div progress(OrderStatus s) {
        int idx = switch (s) {
            case SEARCHING, ASSIGNED -> 0;
            case DRIVER_EN_ROUTE, DRIVER_ARRIVED -> 1;
            case IN_PROGRESS -> 2;
            case COMPLETED, PAID -> 3;
            case CANCELLED -> -1;
        };
        Div bar = new Div();
        bar.getStyle().set("display", "flex").set("gap", "6px").set("margin", "12px 0 4px 0");
        for (int i = 0; i < 4; i++) {
            Div seg = new Div();
            seg.getStyle().set("flex", "1").set("height", "6px").set("border-radius", "999px")
                    .set("background", i <= idx ? Look.ACCENT : "#E2E8F0");
            bar.add(seg);
        }
        return bar;
    }

    private void renderOrder(Dto.OrderView v) {
        panel.add(Look.title(Ru.status(v.status())));
        if (v.status() != OrderStatus.CANCELLED) panel.add(progress(v.status()));

        // окошки: цена и водитель в одну строку
        Span price = new Span(v.price() + " сом");
        price.getStyle().set("font-size", "34px").set("font-weight", "800").set("color", Look.DARK)
                .set("letter-spacing", "-0.02em").set("display", "block");
        Span meta = Look.muted(String.format("x%.1f \u00B7 %.1f км \u00B7 %s", v.surgeK(), v.distanceKm(), Ru.payment(v.paymentMethod())));
        Div priceCard = new Div(price, meta);
        priceCard.getStyle().set("background", Look.TINT).set("border-radius", "20px").set("padding", "16px 18px")
                .set("flex", "1").set("min-width", "220px").set("box-sizing", "border-box");

        Div windows = new Div(priceCard);
        windows.getStyle().set("display", "flex").set("flex-wrap", "wrap").set("gap", "12px").set("margin-top", "12px");

        if (v.driverName() != null && v.status() != OrderStatus.CANCELLED) {
            String initial = v.driverName().isBlank() ? "?" : v.driverName().substring(0, 1).toUpperCase();
            Span letter = new Span(initial);
            letter.getStyle().set("font-weight", "800").set("font-size", "20px").set("color", Look.TINT_TEXT);
            Div avatar = new Div(letter);
            avatar.getStyle().set("width", "52px").set("height", "52px").set("border-radius", "50%")
                    .set("background", Look.TINT2).set("display", "flex").set("align-items", "center")
                    .set("justify-content", "center").set("flex", "none");
            Div text = new Div(Look.line(v.driverName() + "  \u2605 " + v.driverRating(), true));
            if (v.vehicle() != null && !v.vehicle().isBlank()) text.add(Look.line(v.vehicle(), false));
            if (v.driverPhone() != null) text.add(Look.line("\uD83D\uDCDE " + v.driverPhone(), false));
            Div driver = new Div(avatar, text);
            driver.getStyle().set("display", "flex").set("gap", "14px").set("align-items", "center")
                    .set("border", "1px solid #E2E8F0").set("border-radius", "20px").set("padding", "14px 16px")
                    .set("flex", "1.4").set("min-width", "260px").set("box-sizing", "border-box");
            windows.add(driver);
        }
        panel.add(windows);

        if (v.status() == OrderStatus.SEARCHING) {
            panel.add(hint("Подбираем ближайшего водителя, это займёт немного времени."));
        }
        if (v.status() == OrderStatus.ASSIGNED || v.status() == OrderStatus.DRIVER_EN_ROUTE) {
            updateEta(v);
            etaLabel.getStyle().set("font-weight", "700").set("color", Look.TINT_TEXT).set("display", "block")
                    .set("background", Look.TINT).set("padding", "12px 16px").set("border-radius", "16px")
                    .set("margin-top", "12px");
            panel.add(etaLabel);
        }

        switch (v.status()) {
            case SEARCHING, ASSIGNED, DRIVER_EN_ROUTE, DRIVER_ARRIVED -> {
                Button cancel = new Button("Отменить заказ", e -> cancel());
                cancel.addThemeVariants(ButtonVariant.LUMO_ERROR);
                bigButton(cancel);
                panel.add(cancel);
            }
            case COMPLETED -> {
                Select<PaymentMethod> method = new Select<>();
                method.setLabel("Способ оплаты");
                method.setItems(PaymentMethod.CASH, PaymentMethod.CARD);
                method.setItemLabelGenerator(Ru::payment);
                method.setValue(v.paymentMethod() == null ? PaymentMethod.CASH : v.paymentMethod());
                method.setWidthFull();
                method.getStyle().set("margin-top", "12px");
                Button pay = new Button("Оплатить " + v.price() + " сом", e -> pay(method.getValue()));
                pay.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                bigButton(pay);
                panel.add(method, pay);
            }
            case PAID -> {
                Span rateTitle = new Span("Как прошла поездка?");
                rateTitle.getStyle().set("font-weight", "800").set("font-size", "18px").set("color", Look.DARK)
                        .set("display", "block").set("margin-top", "16px");
                Select<Integer> stars = new Select<>();
                stars.setLabel("Оценка");
                stars.setItems(5, 4, 3, 2, 1);
                stars.setItemLabelGenerator(i -> "\u2605".repeat(i));
                stars.setValue(5);
                stars.setWidthFull();
                TextField comment = new TextField("Комментарий (необязательно)");
                comment.setWidthFull();
                Button rate = new Button("Оценить", e -> rate(stars.getValue(), comment.getValue()));
                rate.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                bigButton(rate);
                Button skip = new Button("Пропустить", e -> finishOrder());
                skip.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
                skip.setWidthFull();
                panel.add(rateTitle, stars, comment, rate, skip);
            }
            case CANCELLED -> {
                Button again = new Button("Новая поездка", e -> finishOrder());
                again.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                bigButton(again);
                panel.add(again);
            }
            default -> { }
        }
    }

    private static void bigButton(Button b) {
        b.setWidthFull();
        b.getStyle().set("height", "54px").set("border-radius", "18px").set("font-size", "17px")
                .set("font-weight", "800").set("margin-top", "14px");
    }

    private void cancel() {
        try {
            lastView = orders.cancel(current.user(), orderId);
            updateDriverMarker(lastView);
            render();
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
    }

    private void pay(PaymentMethod method) {
        try {
            Dto.PaymentView pv = orders.pay(current.user(), orderId, method);
            if (pv.status() == PaymentStatus.DECLINED) {
                Ru.error("Оплата картой отклонена. Попробуйте еще раз или выберите наличные.");
            } else {
                lastView = orders.get(current.user(), orderId);
                render();
            }
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
    }

    private void rate(Integer stars, String comment) {
        try {
            orders.rate(current.user(), orderId, new Dto.RateRequest(stars == null ? 5 : stars, comment));
            Ru.notify("Спасибо за оценку!");
            finishOrder();
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
    }

    private void showHistory() {
        Grid<Dto.OrderView> grid = new Grid<>();
        grid.addColumn(Dto.OrderView::id).setHeader("№").setWidth("70px").setFlexGrow(0);
        grid.addColumn(v -> Ru.date(v.createdAt())).setHeader("Дата");
        grid.addColumn(v -> Ru.status(v.status())).setHeader("Статус");
        grid.addColumn(v -> v.price() + " сом").setHeader("Цена");
        grid.addColumn(v -> String.format("%.1f км", v.distanceKm())).setHeader("Расстояние");
        List<Dto.OrderView> items = orders.history(current.user());
        grid.setItems(items);
        Dialog dialog = new Dialog(grid);
        dialog.setHeaderTitle("История поездок");
        dialog.setWidth("800px");
        dialog.getFooter().add(new Button("Закрыть", e -> dialog.close()));
        dialog.open();
    }
}