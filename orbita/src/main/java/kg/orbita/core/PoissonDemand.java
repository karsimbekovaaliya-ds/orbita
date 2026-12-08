package kg.orbita.core;

import java.util.Random;

/** Поток заказов: число заказов за интервал это распределение Пуассона, интервалы между заказами экспоненциальные. */
public final class PoissonDemand {

    private PoissonDemand() {}

    /** Интервал до следующего заказа в минутах: dt = -ln(U) / lambda, U из (0; 1]. */
    public static double nextIntervalMinutes(double lambdaPerMin, Random rnd) {
        if (lambdaPerMin <= 0) return Double.POSITIVE_INFINITY;
        double u = 1.0 - rnd.nextDouble();
        return -Math.log(u) / lambdaPerMin;
    }

    /** P(N = n) = lambda^n * e^(-lambda) / n!. */
    public static double pmf(int n, double lambda) {
        if (n < 0) return 0;
        if (lambda <= 0) return n == 0 ? 1 : 0;
        double lnFact = 0;
        for (int i = 2; i <= n; i++) lnFact += Math.log(i);
        return Math.exp(-lambda + n * Math.log(lambda) - lnFact);
    }
}
