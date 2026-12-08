package kg.orbita.core;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PricingTest {

    private final Pricing.Params p = Pricing.Params.defaults();

    @Test
    void surgeIsMonotoneAndBounded() {
        double prev = 0;
        for (double rho = 0; rho <= 10; rho += 0.1) {
            double k = Pricing.surge(rho, p);
            assertTrue(k >= 1.0 - 1e-12);
            assertTrue(k <= p.kMax() + 1e-12);
            assertTrue(k >= prev - 1e-12);
            prev = k;
        }
    }

    @Test
    void surgeAtRho0IsMidpoint() {
        assertEquals(1 + (p.kMax() - 1) / 2, Pricing.surge(p.rho0(), p), 1e-12);
    }

    @Test
    void tableValuesFromDocument() {
        assertEquals(1.1, Pricing.roundK(Pricing.surge(0.5, p)), 1e-9);
        assertEquals(1.2, Pricing.roundK(Pricing.surge(1.0, p)), 1e-9);
        assertEquals(1.8, Pricing.roundK(Pricing.surge(2.0, p)), 1e-9);
        assertEquals(2.3, Pricing.roundK(Pricing.surge(3.0, p)), 1e-9);
    }

    @Test
    void derivativeMatchesNumericAndPeaksAtRho0() {
        double h = 1e-6;
        for (double rho = 0.5; rho < 5; rho += 0.5) {
            double num = (Pricing.surge(rho + h, p) - Pricing.surge(rho - h, p)) / (2 * h);
            assertEquals(num, Pricing.surgeDerivative(rho, p), 1e-6);
        }
        assertTrue(Pricing.surgeDerivative(p.rho0(), p) > Pricing.surgeDerivative(p.rho0() + 1, p));
        assertTrue(Pricing.surgeDerivative(p.rho0(), p) > Pricing.surgeDerivative(p.rho0() - 1, p));
    }

    @Test
    void priceRespectsMinimumAndMultiplier() {
        assertEquals(100, Pricing.price(0.2, 1, 1.0, 1.0, p));
        long base = Pricing.price(10, 20, 1.0, 1.0, p);   // (60 + 150 + 60) = 270
        assertEquals(270, base);
        assertEquals(Math.round(270 * 1.5), Pricing.price(10, 20, 1.5, 1.0, p));
        assertEquals(Math.round(270 * 1.3), Pricing.price(10, 20, 1.0, 1.3, p));
    }

    @Test
    void demandIndexAvoidsDivisionByZero() {
        assertEquals(5.0, Pricing.demandIndex(3, 2.0, 0), 1e-12);
        assertEquals(2.5, Pricing.demandIndex(3, 2.0, 2), 1e-12);
    }

    @Test
    void smootherAveragesLastValues() {
        Pricing.SurgeSmoother s = new Pricing.SurgeSmoother(3);
        assertEquals(2.0, s.add(2.0), 1e-12);
        assertEquals(3.0, s.add(4.0), 1e-12);
        assertEquals(4.0, s.add(6.0), 1e-12);
        assertEquals(6.0, s.add(8.0), 1e-12);   // окно: 4, 6, 8
    }

    @Test
    void poissonMeanAndPmf() {
        Random rnd = new Random(11);
        double lambda = 2.0, sum = 0;
        int n = 20000;
        for (int i = 0; i < n; i++) sum += PoissonDemand.nextIntervalMinutes(lambda, rnd);
        assertEquals(1.0 / lambda, sum / n, 0.5 / lambda * 0.1);
        double total = 0;
        for (int k = 0; k < 60; k++) total += PoissonDemand.pmf(k, 3.5);
        assertEquals(1.0, total, 1e-9);
        assertEquals(Math.exp(-2) * 2, PoissonDemand.pmf(1, 2.0), 1e-12);
    }
}
