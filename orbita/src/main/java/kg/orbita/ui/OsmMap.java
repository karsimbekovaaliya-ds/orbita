package kg.orbita.ui;

import com.vaadin.flow.component.ComponentEvent;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.DomEvent;
import com.vaadin.flow.component.EventData;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.shared.Registration;
import kg.orbita.core.WebMercator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Карта OpenStreetMap, целиком на Java (без JavaScript и сторонних библиотек).
 * Плитки карты это обычные изображения с серверов OSM, которые Java раскладывает по формулам Web Mercator
 * (kg.orbita.core.WebMercator); маршрут рисуется SVG-линией, маркеры это смайлики поверх карты.
 * Управление: кнопки со стрелками и +/-, клик по карте возвращает координаты точки.
 * Данные карты: © участники OpenStreetMap (лицензия ODbL).
 */
public class OsmMap extends Div {

    /** Клик по карте: координаты точки. */
    public static class MapClick {
        private final double lat;
        private final double lon;

        MapClick(double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
        }

        public double getLat() { return lat; }
        public double getLon() { return lon; }
    }

    /** Клик в пикселях внутри слоя карты (offsetX и offsetY относительно слоя). */
    @DomEvent("click")
    public static class PixelClick extends ComponentEvent<Div> {
        private final double x;
        private final double y;

        public PixelClick(Div source, boolean fromClient,
                          @EventData("event.offsetX") double x,
                          @EventData("event.offsetY") double y) {
            super(source, fromClient);
            this.x = x;
            this.y = y;
        }

        public double getX() { return x; }
        public double getY() { return y; }
    }

    private record Marker(double lat, double lon, String emoji, String tooltip) {}

    private static final String TILE_URL = "https://tile.openstreetmap.org/";
    private static final int MIN_ZOOM = 3;
    private static final int MAX_ZOOM = 18;

    private final int width;
    private final int height;
    private final Div viewport = new Div();
    private final Div tiles = new Div();
    private final Div overlay = new Div();
    private final Div clickLayer = new Div();
    private final Map<String, Marker> markers = new LinkedHashMap<>();
    private final List<Consumer<MapClick>> listeners = new CopyOnWriteArrayList<>();
    private List<double[]> route;
    private double[] home;
    private double centerLat = 42.8746;
    private double centerLon = 74.5698;
    private int zoom = 12;

    public OsmMap() {
        this(820, 540);
    }

    public OsmMap(int width, int height) {
        this.width = width;
        this.height = height;
        getStyle().set("width", width + "px");

        viewport.getStyle().set("position", "relative").set("width", width + "px").set("height", height + "px")
                .set("overflow", "hidden").set("background", "#e5e3df")
                .set("border", "1px solid var(--lumo-contrast-20pct)").set("cursor", "crosshair");
        fill(tiles, 0);
        fill(overlay, 1);
        overlay.getStyle().set("pointer-events", "none");
        fill(clickLayer, 2);

        Span attribution = new Span("\u00A9 \u0443\u0447\u0430\u0441\u0442\u043D\u0438\u043A\u0438 OpenStreetMap");
        attribution.getStyle().set("position", "absolute").set("right", "0").set("bottom", "0")
                .set("font-size", "11px").set("background", "rgba(255,255,255,0.8)").set("padding", "2px 6px")
                .set("z-index", "3").set("pointer-events", "none");
        viewport.add(tiles, overlay, clickLayer, attribution);

        HorizontalLayout controls = new HorizontalLayout(
                button("+", () -> zoomBy(1)), button("\u2212", () -> zoomBy(-1)),
                button("\u2190", () -> pan(-0.33, 0)), button("\u2191", () -> pan(0, -0.33)),
                button("\u2193", () -> pan(0, 0.33)), button("\u2192", () -> pan(0.33, 0)),
                button("\u0412\u0435\u0441\u044C \u0433\u043E\u0440\u043E\u0434", this::goHome));
        controls.setSpacing(false);
        controls.getStyle().set("gap", "4px").set("margin-top", "4px");
        add(viewport, controls);

        ComponentUtil.addListener(clickLayer, PixelClick.class, this::onClick);
        render();
    }

    private static void fill(Div d, int z) {
        d.getStyle().set("position", "absolute").set("left", "0").set("top", "0")
                .set("width", "100%").set("height", "100%").set("z-index", String.valueOf(z));
    }

    private static Button button(String text, Runnable action) {
        Button b = new Button(text, e -> action.run());
        b.addThemeVariants(ButtonVariant.LUMO_SMALL);
        return b;
    }

    // ---------- публичный интерфейс ----------

    public Registration addMapClickListener(Consumer<MapClick> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    public void setView(double lat, double lon, int zoomLevel) {
        centerLat = lat;
        centerLon = lon;
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoomLevel));
        render();
    }

    /** Показывает прямоугольник целиком; первый вызов запоминается для кнопки «Весь город». */
    public void fitBounds(double minLat, double minLon, double maxLat, double maxLon) {
        if (home == null) home = new double[]{minLat, minLon, maxLat, maxLon};
        fit(minLat, minLon, maxLat, maxLon);
        render();
    }

    public void setMarker(String key, double lat, double lon, String emoji, String tooltip) {
        markers.put(key, new Marker(lat, lon, emoji, tooltip));
        renderOverlay();
    }

    public void removeMarker(String key) {
        if (markers.remove(key) != null) renderOverlay();
    }

    /** Удаляет все маркеры, ключ которых начинается с prefix. */
    public void clearMarkers(String prefix) {
        if (markers.keySet().removeIf(k -> k.startsWith(prefix))) renderOverlay();
    }

    /** Рисует маршрут линией; points это пары {широта, долгота}. */
    public void setRoute(List<double[]> points, boolean fit) {
        route = new ArrayList<>(points);
        if (fit && !route.isEmpty()) {
            double minLat = 90, minLon = 180, maxLat = -90, maxLon = -180;
            for (double[] p : route) {
                minLat = Math.min(minLat, p[0]);
                maxLat = Math.max(maxLat, p[0]);
                minLon = Math.min(minLon, p[1]);
                maxLon = Math.max(maxLon, p[1]);
            }
            fit(minLat, minLon, maxLat, maxLon);
            render();
        } else {
            renderOverlay();
        }
    }

    public void clearRoute() {
        if (route != null) {
            route = null;
            renderOverlay();
        }
    }

    // ---------- управление видом ----------

    private void fit(double minLat, double minLon, double maxLat, double maxLon) {
        double wx0 = WebMercator.x(minLon, 10);
        double wx1 = WebMercator.x(maxLon, 10);
        double wy0 = WebMercator.y(minLat, 10);
        double wy1 = WebMercator.y(maxLat, 10);
        centerLon = WebMercator.lon((wx0 + wx1) / 2, 10);
        centerLat = WebMercator.lat((wy0 + wy1) / 2, 10);
        boolean degenerate = minLat == maxLat && minLon == maxLon;
        zoom = degenerate ? 15 : WebMercator.fitZoom(minLat, minLon, maxLat, maxLon, width, height, 20);
    }

    private void zoomBy(int delta) {
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom + delta));
        render();
    }

    private void pan(double fx, double fy) {
        double cx = WebMercator.x(centerLon, zoom) + fx * width;
        double cy = WebMercator.y(centerLat, zoom) + fy * height;
        centerLon = WebMercator.lon(cx, zoom);
        centerLat = WebMercator.lat(cy, zoom);
        render();
    }

    private void goHome() {
        if (home != null) {
            fit(home[0], home[1], home[2], home[3]);
            render();
        }
    }

    private void onClick(PixelClick e) {
        double x0 = WebMercator.x(centerLon, zoom) - width / 2.0;
        double y0 = WebMercator.y(centerLat, zoom) - height / 2.0;
        MapClick c = new MapClick(WebMercator.lat(y0 + e.getY(), zoom), WebMercator.lon(x0 + e.getX(), zoom));
        for (Consumer<MapClick> l : listeners) l.accept(c);
    }

    // ---------- отрисовка ----------

    private void render() {
        renderTiles();
        renderOverlay();
    }

    private void renderTiles() {
        double x0 = WebMercator.x(centerLon, zoom) - width / 2.0;
        double y0 = WebMercator.y(centerLat, zoom) - height / 2.0;
        int n = 1 << zoom;
        tiles.removeAll();
        int tx0 = (int) Math.floor(x0 / WebMercator.TILE);
        int tx1 = (int) Math.floor((x0 + width) / WebMercator.TILE);
        int ty0 = (int) Math.floor(y0 / WebMercator.TILE);
        int ty1 = (int) Math.floor((y0 + height) / WebMercator.TILE);
        for (int tx = tx0; tx <= tx1; tx++) {
            for (int ty = ty0; ty <= ty1; ty++) {
                if (ty < 0 || ty >= n) continue;
                int wrapX = ((tx % n) + n) % n;
                Image img = new Image(TILE_URL + zoom + "/" + wrapX + "/" + ty + ".png", "");
                img.getElement().setAttribute("draggable", "false");
                img.getStyle().set("position", "absolute")
                        .set("left", Math.round(tx * WebMercator.TILE - x0) + "px")
                        .set("top", Math.round(ty * WebMercator.TILE - y0) + "px")
                        .set("width", WebMercator.TILE + "px").set("height", WebMercator.TILE + "px")
                        .set("user-select", "none");
                tiles.add(img);
            }
        }
    }

    private void renderOverlay() {
        double x0 = WebMercator.x(centerLon, zoom) - width / 2.0;
        double y0 = WebMercator.y(centerLat, zoom) - height / 2.0;
        overlay.removeAll();

        if (route != null && route.size() > 1) {
            StringBuilder pts = new StringBuilder();
            for (double[] p : route) {
                pts.append(String.format(Locale.ROOT, "%.1f,%.1f ",
                        WebMercator.x(p[1], zoom) - x0, WebMercator.y(p[0], zoom) - y0));
            }
            // svg кладём внутрь div: svg как корневой элемент Vaadin не отрисовывает
            String svg = "<div style=\"position:absolute;left:0;top:0;width:" + width + "px;height:" + height + "px\">"
                    + "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" + width + "\" height=\"" + height + "\">"
                    + "<polyline fill=\"none\" stroke=\"#FFFFFF\" stroke-width=\"10\" stroke-opacity=\"0.9\" "
                    + "stroke-linejoin=\"round\" stroke-linecap=\"round\" points=\"" + pts + "\"/>"
                    + "<polyline fill=\"none\" stroke=\"#1A73E8\" stroke-width=\"6\" "
                    + "stroke-linejoin=\"round\" stroke-linecap=\"round\" points=\"" + pts + "\"/>"
                    + "</svg></div>";
            overlay.add(new Html(svg));
        }

        for (Marker m : markers.values()) {
            double px = WebMercator.x(m.lon(), zoom) - x0;
            double py = WebMercator.y(m.lat(), zoom) - y0;
            if (px < -40 || px > width + 40 || py < -40 || py > height + 40) continue;
            Span s = new Span(m.emoji());
            s.getElement().setAttribute("title", m.tooltip() == null ? "" : m.tooltip());
            s.getStyle().set("position", "absolute").set("left", Math.round(px) + "px").set("top", Math.round(py) + "px")
                    .set("transform", "translate(-50%, -50%)").set("font-size", "26px").set("line-height", "26px")
                    .set("pointer-events", "none").set("user-select", "none");
            overlay.add(s);
        }
    }
}