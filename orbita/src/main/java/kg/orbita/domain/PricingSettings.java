package kg.orbita.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kg.orbita.core.Pricing;

/** Единственная строка с параметрами формул (FR-020). */
@Entity
@Table(name = "pricing_settings")
public class PricingSettings {
    @Id
    private Long id = 1L;
    private double baseFare;
    private double perKm;
    private double perMin;
    private double minFare;
    private double kMax;
    private double beta;
    private double rho0;
    /** Вес рейтинга в стоимости назначения водителя (минут на единицу рейтинга). */
    private double lambdaRating;

    public static PricingSettings defaults() {
        PricingSettings s = new PricingSettings();
        Pricing.Params p = Pricing.Params.defaults();
        s.baseFare = p.baseFare();
        s.perKm = p.perKm();
        s.perMin = p.perMin();
        s.minFare = p.minFare();
        s.kMax = p.kMax();
        s.beta = p.beta();
        s.rho0 = p.rho0();
        s.lambdaRating = 2.0;
        return s;
    }

    public Pricing.Params toParams() {
        return new Pricing.Params(baseFare, perKm, perMin, minFare, kMax, beta, rho0);
    }

    public Long getId() { return id; }
    public double getBaseFare() { return baseFare; }
    public void setBaseFare(double v) { this.baseFare = v; }
    public double getPerKm() { return perKm; }
    public void setPerKm(double v) { this.perKm = v; }
    public double getPerMin() { return perMin; }
    public void setPerMin(double v) { this.perMin = v; }
    public double getMinFare() { return minFare; }
    public void setMinFare(double v) { this.minFare = v; }
    public double getKMax() { return kMax; }
    public void setKMax(double v) { this.kMax = v; }
    public double getBeta() { return beta; }
    public void setBeta(double v) { this.beta = v; }
    public double getRho0() { return rho0; }
    public void setRho0(double v) { this.rho0 = v; }
    public double getLambdaRating() { return lambdaRating; }
    public void setLambdaRating(double v) { this.lambdaRating = v; }
}
