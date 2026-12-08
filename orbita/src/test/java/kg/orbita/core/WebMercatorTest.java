package kg.orbita.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebMercatorTest {

    @Test
    void equatorAndMeridianAreWorldCenter() {
        assertEquals(128.0, WebMercator.x(0, 0), 1e-9);
        assertEquals(128.0, WebMercator.y(0, 0), 1e-9);
        assertEquals(256.0 * 1024, WebMercator.worldSize(10), 1e-9);
    }

    @Test
    void roundTripLatLon() {
        double[][] pts = {{42.8746, 74.5698}, {0, 0}, {-33.9, 151.2}, {60.0, -120.5}};
        for (double[] p : pts) {
            for (int z : new int[]{3, 12, 17}) {
                double lat = WebMercator.lat(WebMercator.y(p[0], z), z);
                double lon = WebMercator.lon(WebMercator.x(p[1], z), z);
                assertEquals(p[0], lat, 1e-9);
                assertEquals(p[1], lon, 1e-9);
            }
        }
    }

    @Test
    void northIsUp() {
        assertTrue(WebMercator.y(43.0, 10) < WebMercator.y(42.0, 10));
        assertTrue(WebMercator.x(75.0, 10) > WebMercator.x(74.0, 10));
    }

    @Test
    void fitZoomShrinksForBigAreas() {
        int city = WebMercator.fitZoom(42.78, 74.45, 42.95, 74.75, 820, 540, 20);
        int block = WebMercator.fitZoom(42.870, 74.580, 42.872, 74.582, 820, 540, 20);
        assertTrue(city < block);
        assertTrue(city >= 10 && city <= 13);
        assertEquals(17, block);
    }
}
