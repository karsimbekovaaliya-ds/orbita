package kg.orbita.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.OptimisticLock;

@Entity
@Table(name = "drivers")
public class Driver {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(optional = false)
    @JoinColumn(name = "user_id", unique = true)
    private AppUser user;
    private double rating = 5.0;
    private boolean approved = false;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private DriverStatus status = DriverStatus.OFFLINE;
    /** Движение автомобиля не должно конфликтовать с блокировкой версии (OptimisticLock excluded). */
    @OptimisticLock(excluded = true)
    private Double lat;
    @OptimisticLock(excluded = true)
    private Double lon;
    /** Оптимистическая блокировка: один водитель не назначается на два заказа одновременно (NFR-011). */
    @Version
    private Long version;

    public Long getId() { return id; }
    public AppUser getUser() { return user; }
    public void setUser(AppUser v) { this.user = v; }
    public double getRating() { return rating; }
    public void setRating(double v) { this.rating = v; }
    public boolean isApproved() { return approved; }
    public void setApproved(boolean v) { this.approved = v; }
    public DriverStatus getStatus() { return status; }
    public void setStatus(DriverStatus v) { this.status = v; }
    public Double getLat() { return lat; }
    public void setLat(Double v) { this.lat = v; }
    public Double getLon() { return lon; }
    public void setLon(Double v) { this.lon = v; }
}
