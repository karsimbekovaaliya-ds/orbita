package kg.orbita.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "payments")
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    private RideOrder ride;
    @Enumerated(EnumType.STRING)
    private PaymentMethod method;
    @Enumerated(EnumType.STRING)
    private PaymentStatus status;
    private long amount;
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public RideOrder getRide() { return ride; }
    public void setRide(RideOrder v) { this.ride = v; }
    public PaymentMethod getMethod() { return method; }
    public void setMethod(PaymentMethod v) { this.method = v; }
    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus v) { this.status = v; }
    public long getAmount() { return amount; }
    public void setAmount(long v) { this.amount = v; }
}
