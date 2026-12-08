package kg.orbita.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;

import java.util.function.Consumer;

/** Определение местоположения через геолокацию браузера (работает на localhost или по HTTPS). */
public final class Gps {
    private Gps() {}

    public record Position(double lat, double lon) {}

    private static final String JS = "return new Promise(function(resolve){"
            + "if(!navigator.geolocation){resolve('');return;}"
            + "navigator.geolocation.getCurrentPosition("
            + "function(p){resolve(p.coords.latitude+','+p.coords.longitude);},"
            + "function(){resolve('');},"
            + "{enableHighAccuracy:true,timeout:10000,maximumAge:5000});});";

    /** Постоянное слежение: браузер сам вызывает у компонента gpsFix(lat, lon, accuracy) и gpsFail(code). */
    private static final String WATCH_JS =
            "if(!navigator.geolocation){$0.$server.gpsFail(0);return;}"
                    + "if(window._orbWatch!=null){navigator.geolocation.clearWatch(window._orbWatch);}"
                    + "window._orbWatch=navigator.geolocation.watchPosition("
                    + "function(p){$0.$server.gpsFix(p.coords.latitude,p.coords.longitude,p.coords.accuracy||0);},"
                    + "function(e){$0.$server.gpsFail(e.code);},"
                    + "{enableHighAccuracy:true,maximumAge:2000,timeout:20000});";

    private static final String STOP_JS =
            "if(window._orbWatch!=null){navigator.geolocation.clearWatch(window._orbWatch);window._orbWatch=null;}";

    public static void locate(Consumer<Position> onOk, Runnable onFail) {
        UI ui = UI.getCurrent();
        if (ui == null) {
            onFail.run();
            return;
        }
        ui.getPage().executeJs(JS).then(String.class, s -> {
            Position p = parse(s);
            if (p == null) onFail.run(); else onOk.accept(p);
        }, err -> onFail.run());
    }

    /** Запускает слежение. У компонента должны быть @ClientCallable методы gpsFix и gpsFail. */
    public static void watch(Component owner) {
        owner.getElement().executeJs(WATCH_JS, owner.getElement());
    }

    public static void stopWatch(UI ui) {
        if (ui != null) ui.getPage().executeJs(STOP_JS);
    }

    /** Лежит ли точка внутри области дорожной сети (minLat, minLon, maxLat, maxLon). */
    public static boolean inside(double[] bounds, Position p) {
        return p.lat() >= bounds[0] && p.lat() <= bounds[2] && p.lon() >= bounds[1] && p.lon() <= bounds[3];
    }

    private static Position parse(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            String[] a = s.split(",");
            return new Position(Double.parseDouble(a[0]), Double.parseDouble(a[1]));
        } catch (Exception e) {
            return null;
        }
    }
}