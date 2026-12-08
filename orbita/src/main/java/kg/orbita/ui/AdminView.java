package kg.orbita.ui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.shared.Registration;
import jakarta.annotation.security.RolesAllowed;
import kg.orbita.domain.DriverStatus;
import kg.orbita.domain.OrderStatus;
import kg.orbita.service.AdminService;
import kg.orbita.service.GraphService;
import kg.orbita.service.PricingService;
import kg.orbita.service.SimulationService;
import kg.orbita.web.ApiException;
import kg.orbita.web.Dto;

import java.util.List;

/** Панель администратора: пользователи, водители, заказы, тарифы и параметры формул, мониторинг на карте. */
@Route(value = "admin", layout = MainLayout.class)
@PageTitle("Администратор | Orbita")
@RolesAllowed("ADMIN")
public class AdminView extends VerticalLayout {
    private final AdminService admin;
    private final PricingService pricing;
    private final GraphService graph;
    private final SimulationService simulation;

    private final Grid<Dto.UserView> usersGrid = new Grid<>();
    private final Grid<Dto.DriverView> driversGrid = new Grid<>();
    private final Grid<Dto.OrderView> ordersGrid = new Grid<>();
    private final ComboBox<OrderStatus> statusFilter = new ComboBox<>("Статус");
    private final Grid<Dto.TariffView> tariffsGrid = new Grid<>();
    private final OsmMap monitorMap = new OsmMap();
    private final Span monitorInfo = new Span();
    private final Span simInfo = new Span();
    private final Span statsSummary = new Span();
    private final Grid<Dto.HourStat> hoursGrid = new Grid<>();
    private long maxHourOrders = 1;
    private Registration pollRegistration;

    public AdminView(AdminService admin, PricingService pricing, GraphService graph, SimulationService simulation) {
        this.admin = admin;
        this.pricing = pricing;
        this.graph = graph;
        this.simulation = simulation;
        setSizeFull();
        Look.apply();
        Look.page(this);

        TabSheet tabs = new TabSheet();
        tabs.setSizeFull();
        Look.card(tabs);
        tabs.getStyle().set("padding", "8px 12px");
        tabs.add("Мониторинг", monitorTab());
        tabs.add("Симуляция", simulationTab());
        tabs.add("Статистика", statsTab());
        tabs.add("Заказы", ordersTab());
        tabs.add("Водители", driversTab());
        tabs.add("Пользователи", usersTab());
        tabs.add("Тарифы и параметры", settingsTab());
        add(tabs);
        refreshAll();
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        UI ui = attachEvent.getUI();
        ui.setPollInterval(3000);
        pollRegistration = ui.addPollListener(e -> {
            refreshMonitor();
            refreshSim();
        });
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (pollRegistration != null) pollRegistration.remove();
        detachEvent.getUI().setPollInterval(-1);
        super.onDetach(detachEvent);
    }

    private void refreshAll() {
        refreshUsers();
        refreshDrivers();
        refreshOrders();
        refreshTariffs();
        refreshMonitor();
        refreshSim();
        refreshStats();
    }

    // ---------- мониторинг (FR-022) ----------

    private VerticalLayout monitorTab() {
        double[] b = graph.bounds();
        monitorMap.fitBounds(b[0], b[1], b[2], b[3]);
        VerticalLayout l = new VerticalLayout(monitorInfo, monitorMap);
        l.setPadding(false);
        l.setSizeFull();
        return l;
    }

    private void refreshMonitor() {
        try {
            monitorMap.clearMarkers("d:");
            monitorMap.clearMarkers("o:");
            int online = 0;
            int busy = 0;
            for (Dto.DriverView d : admin.drivers()) {
                if (d.lat() == null || d.lon() == null || d.status() == DriverStatus.OFFLINE) continue;
                boolean isBusy = d.status() == DriverStatus.BUSY;
                if (isBusy) busy++; else online++;
                monitorMap.setMarker("d:" + d.id(), d.lat(), d.lon(), isBusy ? "\uD83D\uDE96" : "\uD83D\uDE95",
                        d.fullName() + ", рейтинг " + d.rating());
            }
            int waiting = 0;
            for (Dto.OrderView o : admin.orders(null)) {
                if (o.status() == OrderStatus.SEARCHING || o.status() == OrderStatus.ASSIGNED) {
                    waiting++;
                    monitorMap.setMarker("o:" + o.id(), o.fromLat(), o.fromLon(), "\uD83E\uDDCD", "Заказ №" + o.id());
                }
            }
            double[] c = graph.center();
            monitorInfo.removeAll();
            monitorInfo.add(Look.statRow(
                    Look.stat("Свободных водителей", String.valueOf(online)),
                    Look.stat("Занятых", String.valueOf(busy)),
                    Look.stat("Ожидают заказа", String.valueOf(waiting)),
                    Look.stat("Спрос в центре", String.format("x%.1f", pricing.surgeAt(c[0], c[1])))));
        } catch (RuntimeException ignored) {
            // повторим на следующем опросе
        }
    }

    // ---------- симуляция (FR-024) ----------

    private VerticalLayout simulationTab() {
        IntegerField drivers = new IntegerField("Число автомобилей");
        drivers.setValue(10);
        drivers.setMin(1);
        drivers.setMax(200);
        NumberField lambda = new NumberField("Поток заказов, заказов в минуту (lambda)");
        lambda.setValue(1.0);
        Button start = new Button("Запустить симуляцию", e -> {
            if (drivers.getValue() == null || lambda.getValue() == null || lambda.getValue() <= 0) {
                Ru.error("Укажите число автомобилей и положительный поток заказов");
                return;
            }
            simulation.start(drivers.getValue(), lambda.getValue());
            refreshSim();
        });
        start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button stop = new Button("Остановить", e -> {
            simulation.stop();
            refreshSim();
        });
        VerticalLayout l = new VerticalLayout(
                new Span("Заказы приходят потоком Пуассона (интервалы между заказами экспоненциальные). "
                        + "Автоматические водители принимают заказы, едут по графу дорог, пассажиры платят и оценивают. "
                        + "Смотрите происходящее на вкладке «Мониторинг»."),
                new HorizontalLayout(drivers, lambda), new HorizontalLayout(start, stop), simInfo);
        l.setPadding(true);
        return l;
    }

    private void refreshSim() {
        SimulationService.SimStatus s = simulation.status();
        simInfo.removeAll();
        simInfo.add(Look.statRow(
                Look.stat("Состояние", s.running() ? "Работает" : "Остановлена"),
                Look.stat("Автомобилей", String.valueOf(s.drivers())),
                Look.stat("Поток, заказов/мин", String.format("%.2f", s.lambdaPerMin())),
                Look.stat("В работе", String.valueOf(s.activeOrders())),
                Look.stat("Создано", String.valueOf(s.created())),
                Look.stat("Завершено", String.valueOf(s.completed())),
                Look.stat("Отменено", String.valueOf(s.cancelled()))));
    }

    // ---------- статистика (FR-023) ----------

    private VerticalLayout statsTab() {
        hoursGrid.addColumn(h -> String.format("%02d:00", h.hour())).setHeader("Час").setWidth("90px").setFlexGrow(0);
        hoursGrid.addColumn(Dto.HourStat::orders).setHeader("Заказов").setWidth("100px").setFlexGrow(0);
        hoursGrid.addColumn(h -> h.revenue() + " сом").setHeader("Выручка").setWidth("130px").setFlexGrow(0);
        hoursGrid.addColumn(h -> h.orders() == 0 ? "" : String.format("x%.2f", h.avgK())).setHeader("Средний k").setWidth("110px").setFlexGrow(0);
        hoursGrid.addComponentColumn(h -> {
            Div bar = new Div();
            bar.getStyle().set("background", "var(--lumo-primary-color)").set("height", "14px")
                    .set("width", (100.0 * h.orders() / maxHourOrders) + "%");
            return bar;
        }).setHeader("Нагрузка");
        hoursGrid.setSizeFull();
        Button refresh = new Button("Обновить", e -> refreshStats());
        VerticalLayout l = new VerticalLayout(new HorizontalLayout(refresh), statsSummary, hoursGrid);
        l.setSizeFull();
        return l;
    }

    private void refreshStats() {
        Dto.StatsView s = admin.stats();
        maxHourOrders = Math.max(1, s.hours().stream().mapToLong(Dto.HourStat::orders).max().orElse(1));
        statsSummary.removeAll();
        statsSummary.add(Look.statRow(
                Look.stat("Заказов всего", String.valueOf(s.orders())),
                Look.stat("Оплачено", String.valueOf(s.paid())),
                Look.stat("Отменено", String.valueOf(s.cancelled())),
                Look.stat("Выручка", s.revenue() + " сом"),
                Look.stat("Средний чек", String.format("%.0f сом", s.avgPrice())),
                Look.stat("Средний k", String.format("x%.2f", s.avgK()))));
        hoursGrid.setItems(s.hours());
    }

    // ---------- заказы (FR-021) ----------

    private VerticalLayout ordersTab() {
        statusFilter.setItems(OrderStatus.values());
        statusFilter.setItemLabelGenerator(Ru::status);
        statusFilter.setClearButtonVisible(true);
        statusFilter.addValueChangeListener(e -> refreshOrders());
        Button refresh = new Button("Обновить", e -> refreshOrders());

        ordersGrid.addColumn(Dto.OrderView::id).setHeader("№").setWidth("70px").setFlexGrow(0);
        ordersGrid.addColumn(o -> Ru.date(o.createdAt())).setHeader("Дата");
        ordersGrid.addColumn(o -> Ru.status(o.status())).setHeader("Статус");
        ordersGrid.addColumn(Dto.OrderView::tariff).setHeader("Тариф");
        ordersGrid.addColumn(o -> o.price() + " сом (x" + o.surgeK() + ")").setHeader("Цена");
        ordersGrid.addColumn(o -> String.format("%.1f км", o.distanceKm())).setHeader("Расстояние");
        ordersGrid.addColumn(o -> o.driverName() == null ? "" : o.driverName()).setHeader("Водитель");
        ordersGrid.setSizeFull();

        VerticalLayout l = new VerticalLayout(new HorizontalLayout(statusFilter, refresh), ordersGrid);
        l.setSizeFull();
        return l;
    }

    private void refreshOrders() {
        ordersGrid.setItems(admin.orders(statusFilter.getValue()));
    }

    // ---------- водители (FR-019) ----------

    private VerticalLayout driversTab() {
        driversGrid.addColumn(Dto.DriverView::id).setHeader("№").setWidth("70px").setFlexGrow(0);
        driversGrid.addColumn(Dto.DriverView::fullName).setHeader("Имя");
        driversGrid.addColumn(Dto.DriverView::phone).setHeader("Телефон");
        driversGrid.addColumn(d -> d.approved() ? "Подтвержден" : "Ожидает").setHeader("Допуск");
        driversGrid.addColumn(d -> Ru.driverStatus(d.status())).setHeader("Статус");
        driversGrid.addColumn(d -> String.format("%.2f", d.rating())).setHeader("Рейтинг");
        driversGrid.setSizeFull();

        Button approve = new Button("Подтвердить", e -> driverAction(true));
        approve.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button revoke = new Button("Снять допуск", e -> driverAction(false));
        Button refresh = new Button("Обновить", e -> refreshDrivers());

        VerticalLayout l = new VerticalLayout(new HorizontalLayout(approve, revoke, refresh), driversGrid);
        l.setSizeFull();
        return l;
    }

    private void driverAction(boolean approved) {
        Dto.DriverView d = driversGrid.asSingleSelect().getValue();
        if (d == null) {
            Ru.error("Выберите водителя в таблице");
            return;
        }
        try {
            admin.approve(d.id(), approved);
            refreshDrivers();
        } catch (ApiException e) {
            Ru.error(e.getMessage());
        }
    }

    private void refreshDrivers() {
        driversGrid.setItems(admin.drivers());
    }

    // ---------- пользователи (FR-018) ----------

    private VerticalLayout usersTab() {
        usersGrid.addColumn(Dto.UserView::id).setHeader("№").setWidth("70px").setFlexGrow(0);
        usersGrid.addColumn(Dto.UserView::fullName).setHeader("Имя");
        usersGrid.addColumn(Dto.UserView::phone).setHeader("Телефон");
        usersGrid.addColumn(u -> switch (u.role()) {
            case PASSENGER -> "Пассажир";
            case DRIVER -> "Водитель";
            case ADMIN -> "Администратор";
        }).setHeader("Роль");
        usersGrid.addColumn(u -> u.blocked() ? "Заблокирован" : "Активен").setHeader("Состояние");
        usersGrid.setSizeFull();

        Button toggle = new Button("Заблокировать или разблокировать", e -> {
            Dto.UserView u = usersGrid.asSingleSelect().getValue();
            if (u == null) {
                Ru.error("Выберите пользователя в таблице");
                return;
            }
            try {
                admin.block(u.id(), !u.blocked());
                refreshUsers();
            } catch (ApiException ex) {
                Ru.error(ex.getMessage());
            }
        });
        Button refresh = new Button("Обновить", e -> refreshUsers());

        VerticalLayout l = new VerticalLayout(new HorizontalLayout(toggle, refresh), usersGrid);
        l.setSizeFull();
        return l;
    }

    private void refreshUsers() {
        usersGrid.setItems(admin.users());
    }

    // ---------- тарифы и параметры формул (FR-020) ----------

    private VerticalLayout settingsTab() {
        Dto.SettingsDto s = admin.settings();
        NumberField baseFare = new NumberField("Подача, сом (P0)");
        NumberField perKm = new NumberField("Цена за км, сом (a)");
        NumberField perMin = new NumberField("Цена за минуту, сом (b)");
        NumberField minFare = new NumberField("Минимальная стоимость, сом");
        NumberField kMax = new NumberField("Максимальный коэффициент k_max (не меньше 1)");
        NumberField beta = new NumberField("Резкость роста beta");
        NumberField rho0 = new NumberField("Порог спроса rho0");
        NumberField lambda = new NumberField("Вес рейтинга при назначении, мин на звезду");
        baseFare.setValue(s.baseFare());
        perKm.setValue(s.perKm());
        perMin.setValue(s.perMin());
        minFare.setValue(s.minFare());
        kMax.setValue(s.kMax());
        beta.setValue(s.beta());
        rho0.setValue(s.rho0());
        lambda.setValue(s.lambdaRating());

        Button save = new Button("Сохранить параметры", e -> {
            List<NumberField> all = List.of(baseFare, perKm, perMin, minFare, kMax, beta, rho0, lambda);
            for (NumberField f : all) {
                if (f.getValue() == null || f.getValue() < 0) {
                    Ru.error("Все параметры должны быть заполнены и неотрицательны");
                    return;
                }
            }
            if (kMax.getValue() < 1 || beta.getValue() <= 0 || baseFare.getValue() <= 0) {
                Ru.error("k_max не меньше 1, beta и подача больше нуля");
                return;
            }
            admin.updateSettings(new Dto.SettingsDto(baseFare.getValue(), perKm.getValue(), perMin.getValue(),
                    minFare.getValue(), kMax.getValue(), beta.getValue(), rho0.getValue(), lambda.getValue()));
            Ru.notify("Параметры сохранены");
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        FormLayout form = new FormLayout(baseFare, perKm, perMin, minFare, kMax, beta, rho0, lambda);
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("600px", 2));

        tariffsGrid.addColumn(Dto.TariffView::id).setHeader("№").setWidth("70px").setFlexGrow(0);
        tariffsGrid.addColumn(Dto.TariffView::name).setHeader("Тариф");
        tariffsGrid.addColumn(Dto.TariffView::multiplier).setHeader("Множитель");
        tariffsGrid.setAllRowsVisible(true);
        TextField tName = new TextField("Название тарифа");
        NumberField tMult = new NumberField("Множитель");
        tMult.setValue(1.0);
        Button add = new Button("Добавить тариф", e -> saveTariff(null, tName, tMult));
        Button update = new Button("Изменить выбранный", e -> {
            Dto.TariffView t = tariffsGrid.asSingleSelect().getValue();
            if (t == null) {
                Ru.error("Выберите тариф в таблице");
                return;
            }
            saveTariff(t.id(), tName, tMult);
        });
        tariffsGrid.asSingleSelect().addValueChangeListener(e -> {
            if (e.getValue() != null) {
                tName.setValue(e.getValue().name());
                tMult.setValue(e.getValue().multiplier());
            }
        });

        VerticalLayout l = new VerticalLayout(form, save, tariffsGrid, new HorizontalLayout(tName, tMult, add, update));
        l.setSizeFull();
        l.getStyle().set("overflow", "auto");
        return l;
    }

    private void saveTariff(Long id, TextField name, NumberField mult) {
        if (name.getValue().isBlank() || mult.getValue() == null || mult.getValue() <= 0) {
            Ru.error("Укажите название и положительный множитель");
            return;
        }
        try {
            admin.saveTariff(id, new Dto.TariffRequest(name.getValue().trim(), mult.getValue()));
            refreshTariffs();
        } catch (RuntimeException e) {
            Ru.error("Не удалось сохранить тариф (возможно, такое название уже есть)");
        }
    }

    private void refreshTariffs() {
        tariffsGrid.setItems(admin.tariffs());
    }
}
