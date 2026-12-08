package kg.orbita.core;

/**
 * Стоимость поездки и динамический коэффициент спроса.
 * P = max(P_min, (P0 + a*d + b*t) * k * m);  k(rho) = 1 + (k_max - 1) / (1 + e^(-beta*(rho - rho0))).
 */
public final class Pricing {

    private Pricing() {}

    /** Параметры модели. Значения по умолчанию начальные, администратор может их менять. */
    public record Params(double baseFare, double perKm, double perMin, double minFare,
                         double kMax, double beta, double rho0) {
        public static Params defaults() {
            return new Params(60, 15, 3, 100, 2.5, 2.0, 2.0);
        }
    }

    /** Показатель спроса зоны: rho = (активные заказы + ожидаемые новые) / max(свободные водители, 1). */
    public static double demandIndex(int activeOrders, double expectedNewOrders, int freeDrivers) {
        return (activeOrders + expectedNewOrders) / Math.max(freeDrivers, 1);
    }

    private static double sigmoid(double rho, Params p) {
        return 1.0 / (1.0 + Math.exp(-p.beta() * (rho - p.rho0())));
    }

    /** Коэффициент спроса k(rho), значения от 1 до k_max. */
    public static double surge(double rho, Params p) {
        return 1.0 + (p.kMax() - 1.0) * sigmoid(rho, p);
    }

    /** Производная k'(rho) = (k_max - 1) * beta * s * (1 - s); максимум при rho = rho0. */
    public static double surgeDerivative(double rho, Params p) {
        double s = sigmoid(rho, p);
        return (p.kMax() - 1.0) * p.beta() * s * (1.0 - s);
    }

    /** Округление коэффициента до 0,1. */
    public static double roundK(double k) {
        return Math.round(k * 10.0) / 10.0;
    }

    /** Итоговая цена, целое число сомов. */
    public static long price(double distanceKm, double minutes, double k, double tariffMultiplier, Params p) {
        double raw = (p.baseFare() + p.perKm() * distanceKm + p.perMin() * minutes) * k * tariffMultiplier;
        return Math.round(Math.max(p.minFare(), raw));
    }

    /** Скользящее среднее показателя спроса за последние N замеров (например, 5 минут). */
    public static final class SurgeSmoother {
        private final double[] window;
        private int count = 0;
        private int pos = 0;
        private double sum = 0;

        public SurgeSmoother(int size) { this.window = new double[size]; }

        public double add(double rho) {
            if (count == window.length) sum -= window[pos]; else count++;
            window[pos] = rho;
            sum += rho;
            pos = (pos + 1) % window.length;
            return sum / count;
        }
    }
}
