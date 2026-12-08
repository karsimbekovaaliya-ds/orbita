package kg.orbita.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "orders")
public class RideOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    private AppUser passenger;
    @ManyToOne
    private Driver driver;
    @ManyToOne(optional = false)
    private Tariff tariff;
    private double fromLat;
    private double fromLon;
    private double toLat;
    private double toLon;
    private double distanceKm;
    private double durationMin;
    private double surgeK;
    private long price;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private OrderStatus status = OrderStatus.SEARCHING;
    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod = PaymentMethod.CASH;
    private Instant createdAt = Instant.now();
    private Instant assignedAt;
    private Instant completedAt;
    @ElementCollection
    @CollectionTable(name = "order_rejected_drivers", joinColumns = @JoinColumn(name = "order_id"))
    @Column(name = "driver_id")
    private Set<Long> rejectedDrivers = new HashSet<>();

    public Long getId() { return id; }
    public AppUser getPassenger() { return passenger; }
    public void setPassenger(AppUser v) { this.passenger = v; }
    public Driver getDriver() { return driver; }
    public void setDriver(Driver v) { this.driver = v; }
    public Tariff getTariff() { return tariff; }
    public void setTariff(Tariff v) { this.tariff = v; }
    public double getFromLat() { return fromLat; }
    public void setFromLat(double v) { this.fromLat = v; }
    public double getFromLon() { return fromLon; }
    public void setFromLon(double v) { this.fromLon = v; }
    public double getToLat() { return toLat; }
    public void setToLat(double v) { this.toLat = v; }
    public double getToLon() { return toLon; }
    public void setToLon(double v) { this.toLon = v; }
    public double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(double v) { this.distanceKm = v; }
    public double getDurationMin() { return durationMin; }
    public void setDurationMin(double v) { this.durationMin = v; }
    public double getSurgeK() { return surgeK; }
    public void setSurgeK(double v) { this.surgeK = v; }
    public long getPrice() { return price; }
    public void setPrice(long v) { this.price = v; }
    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus v) { this.status = v; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(PaymentMethod v) { this.paymentMethod = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Instant v) { this.assignedAt = v; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant v) { this.completedAt = v; }
    public Set<Long> getRejectedDrivers() { return rejectedDrivers; }
}
