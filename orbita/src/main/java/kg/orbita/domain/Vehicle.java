package kg.orbita.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    private Driver driver;
    private String brand;
    private String model;
    private String plate;
    @ManyToOne
    private Tariff tariff;

    public Long getId() { return id; }
    public Driver getDriver() { return driver; }
    public void setDriver(Driver v) { this.driver = v; }
    public String getBrand() { return brand; }
    public void setBrand(String v) { this.brand = v; }
    public String getModel() { return model; }
    public void setModel(String v) { this.model = v; }
    public String getPlate() { return plate; }
    public void setPlate(String v) { this.plate = v; }
    public Tariff getTariff() { return tariff; }
    public void setTariff(Tariff v) { this.tariff = v; }
}
