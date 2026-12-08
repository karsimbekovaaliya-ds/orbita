package kg.orbita.web;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import kg.orbita.domain.DriverStatus;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.PaymentMethod;
import kg.orbita.domain.PaymentStatus;
import kg.orbita.domain.Role;

import java.time.Instant;
import java.util.List;

/** Запросы и ответы API. */
public final class Dto {
    private Dto() {}

    public record RegisterRequest(
            @NotBlank String fullName,
            @NotBlank @Pattern(regexp = "\\+?[0-9]{9,15}", message = "некорректный номер телефона") String phone,
            String email,
            @NotBlank @Size(min = 6, message = "пароль минимум 6 символов") String password,
            @NotNull Role role,
            String vehicleBrand, String vehicleModel, String vehiclePlate) {}

    public record UserView(Long id, String fullName, String phone, String email, Role role, boolean blocked) {}

    public record QuoteRequest(@NotNull Double fromLat, @NotNull Double fromLon,
                               @NotNull Double toLat, @NotNull Double toLon) {}

    public record TariffPrice(Long tariffId, String name, double multiplier, long price) {}

    public record QuoteResponse(double distanceKm, double durationMin, double surgeK,
                                List<TariffPrice> tariffs, List<double[]> route) {}

    public record CreateOrderRequest(@NotNull Double fromLat, @NotNull Double fromLon,
                                     @NotNull Double toLat, @NotNull Double toLon,
                                     @NotNull Long tariffId, PaymentMethod paymentMethod) {}

    public record OrderView(Long id, OrderStatus status,
                            double fromLat, double fromLon, double toLat, double toLon,
                            double distanceKm, double durationMin, double surgeK, long price,
                            String tariff, PaymentMethod paymentMethod,
                            String driverName, String driverPhone, Double driverRating, String vehicle,
                            Double driverLat, Double driverLon, Instant createdAt) {}

    public record PayRequest(@NotNull PaymentMethod method) {}

    public record PaymentView(Long orderId, PaymentStatus status, long amount) {}

    public record RateRequest(@Min(1) @Max(5) int stars, String comment) {}

    public record PositionRequest(@NotNull Double lat, @NotNull Double lon) {}

    public record DriverView(Long id, Long userId, String fullName, String phone,
                             boolean approved, DriverStatus status, double rating,
                             Double lat, Double lon) {}

    public record EarningsView(long totalSom, double rating) {}

    public record SettingsDto(@Positive double baseFare, @PositiveOrZero double perKm, @PositiveOrZero double perMin,
                              @PositiveOrZero double minFare, @DecimalMin("1.0") double kMax,
                              @Positive double beta, @PositiveOrZero double rho0, @PositiveOrZero double lambdaRating) {}

    public record HourStat(int hour, long orders, long revenue, double avgK) {}

    public record StatsView(long orders, long paid, long cancelled, long revenue,
                            double avgPrice, double avgK, List<HourStat> hours) {}

    public record TariffRequest(@NotBlank String name, @Positive double multiplier) {}

    public record TariffView(Long id, String name, double multiplier) {}
}
