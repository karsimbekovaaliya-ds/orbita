package kg.orbita.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "tariffs")
public class Tariff {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String name;
    @Column(nullable = false)
    private double multiplier;

    protected Tariff() {}
    public Tariff(String name, double multiplier) { this.name = name; this.multiplier = multiplier; }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public double getMultiplier() { return multiplier; }
    public void setMultiplier(double v) { this.multiplier = v; }
}
