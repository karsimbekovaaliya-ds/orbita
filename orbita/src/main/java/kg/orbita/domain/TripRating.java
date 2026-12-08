package kg.orbita.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "ratings")
public class TripRating {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(optional = false)
    @JoinColumn(name = "ride_id", unique = true)
    private RideOrder ride;
    private int stars;
    private String comment;

    public Long getId() { return id; }
    public RideOrder getRide() { return ride; }
    public void setRide(RideOrder v) { this.ride = v; }
    public int getStars() { return stars; }
    public void setStars(int v) { this.stars = v; }
    public String getComment() { return comment; }
    public void setComment(String v) { this.comment = v; }
}
