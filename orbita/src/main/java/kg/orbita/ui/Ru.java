package kg.orbita.ui;

import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import kg.orbita.domain.DriverStatus;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.PaymentMethod;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Русские подписи и мелкие помощники интерфейса. */
public final class Ru {
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Asia/Bishkek"));

    private Ru() {}

    public static String status(OrderStatus s) {
        if (s == null) return "";
        return switch (s) {
            case SEARCHING -> "Ищем водителя";
            case ASSIGNED -> "Водитель найден, ждем подтверждения";
            case DRIVER_EN_ROUTE -> "Водитель едет к вам";
            case DRIVER_ARRIVED -> "Водитель на месте";
            case IN_PROGRESS -> "Вы в пути";
            case COMPLETED -> "Поездка завершена";
            case PAID -> "Оплачено";
            case CANCELLED -> "Заказ отменен";
        };
    }

    public static String driverStatus(DriverStatus s) {
        return switch (s) {
            case OFFLINE -> "Не на линии";
            case ONLINE -> "На линии, свободен";
            case BUSY -> "Занят заказом";
        };
    }

    public static String payment(PaymentMethod m) {
        return m == PaymentMethod.CARD ? "Картой" : "Наличными";
    }

    public static String date(Instant t) {
        return t == null ? "" : DATE.format(t);
    }

    public static void notify(String text) {
        Notification.show(text, 4000, Notification.Position.TOP_CENTER);
    }

    public static void error(String text) {
        Notification n = Notification.show(text, 5000, Notification.Position.TOP_CENTER);
        n.addThemeVariants(NotificationVariant.LUMO_ERROR);
    }
}
