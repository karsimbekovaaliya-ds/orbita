package kg.orbita.core;

/** Проекция Web Mercator и плитки OpenStreetMap: перевод координат в пиксели мира и обратно. */
public final class WebMercator {
    public static final int TILE = 256;

    private WebMercator() {}

    public static double worldSize(int zoom) {
        return TILE * Math.pow(2, zoom);
    }

    /** Пиксель мира по долготе. */
    public static double x(double lon, int zoom) {
        return (lon + 180.0) / 360.0 * worldSize(zoom);
    }

    /** Пиксель мира по широте. */
    public static double y(double lat, int zoom) {
        double r = Math.toRadians(lat);
        return (1.0 - Math.log(Math.tan(r) + 1.0 / Math.cos(r)) / Math.PI) / 2.0 * worldSize(zoom);
    }

    public static double lon(double x, int zoom) {
        return x / worldSize(zoom) * 360.0 - 180.0;
    }

    public static double lat(double y, int zoom) {
        double n = Math.PI - 2.0 * Math.PI * y / worldSize(zoom);
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    /** Наибольший масштаб (не выше 17), при котором прямоугольник помещается в окно w x h с отступом. */
    public static int fitZoom(double minLat, double minLon, double maxLat, double maxLon, int w, int h, int padding) {
        for (int z = 17; z > 2; z--) {
            double dx = x(maxLon, z) - x(minLon, z);
            double dy = y(minLat, z) - y(maxLat, z);
            if (dx <= w - 2 * padding && dy <= h - 2 * padding) return z;
        }
        return 2;
    }
}
