package kg.orbita.service;

import jakarta.annotation.PostConstruct;
import kg.orbita.config.AppProperties;
import kg.orbita.core.AStar;
import kg.orbita.core.GeoUtils;
import kg.orbita.core.OsmImporter;
import kg.orbita.core.PathResult;
import kg.orbita.core.RoadGraph;
import kg.orbita.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;

/** Граф дорог в памяти: загрузка при старте, привязка точек к графу, поиск маршрута (A*). */
@Service
public class GraphService {
    private static final Logger log = LoggerFactory.getLogger(GraphService.class);
    /** Максимальное расстояние от точки до ближайшего перекрестка, метры. */
    private static final double MAX_SNAP_M = 1500;

    private final AppProperties props;
    private RoadGraph graph;
    private double[] bounds;

    public GraphService(AppProperties props) {
        this.props = props;
    }

    @PostConstruct
    void load() throws Exception {
        Path p = Path.of(props.osmFile());
        boolean downloaded = false;
        if (!Files.exists(p) && props.osmAutoDownload()) {
            log.info("Файл {} не найден. Скачиваю дорожную сеть Бишкека с Overpass API (1-2 минуты, нужен интернет)...",
                    p.toAbsolutePath());
            try {
                OsmDownloader.download(p);
                downloaded = true;
                log.info("Дорожная сеть скачана: {}", p.toAbsolutePath());
            } catch (Exception e) {
                log.warn("Не удалось скачать дорожную сеть: {}", e.toString());
            }
        }
        long t0 = System.currentTimeMillis();
        RoadGraph g = null;
        if (Files.exists(p)) {
            g = OsmImporter.load(p);
            if (downloaded && g.nodeCount() < 100) {
                log.warn("Скачанный файл не содержит дорог, удаляю его");
                Files.deleteIfExists(p);
                g = null;
            }
        }
        if (g == null) {
            Path fb = Path.of(props.osmFallback());
            if (!Files.exists(fb)) {
                throw new IllegalStateException("Не найден файл дорожной сети: " + p.toAbsolutePath()
                        + ". Положи туда .osm (см. README) или проверь интернет для автоматической загрузки");
            }
            log.warn("Используется ЗАПАСНАЯ синтетическая сетка {}: маршруты работают только в ее небольшой области. "
                    + "Для реального Бишкека нужен файл {} (проверь интернет и перезапусти приложение).", fb, p);
            g = OsmImporter.load(fb);
        }
        graph = g;
        computeBounds();
        log.info("Граф дорог готов за {} мс: вершин {}, ребер {}",
                System.currentTimeMillis() - t0, graph.nodeCount(), graph.edgeCount());
    }

    public RoadGraph graph() { return graph; }

    private void computeBounds() {
        double minLat = 90, minLon = 180, maxLat = -90, maxLon = -180;
        for (int v = 0; v < graph.nodeCount(); v++) {
            minLat = Math.min(minLat, graph.lat(v));
            maxLat = Math.max(maxLat, graph.lat(v));
            minLon = Math.min(minLon, graph.lon(v));
            maxLon = Math.max(maxLon, graph.lon(v));
        }
        bounds = new double[]{minLat, minLon, maxLat, maxLon};
    }

    /** Границы графа: minLat, minLon, maxLat, maxLon (для начального вида карты). */
    public double[] bounds() { return bounds; }

    public double[] center() { return new double[]{(bounds[0] + bounds[2]) / 2, (bounds[1] + bounds[3]) / 2}; }

    /** Ближайшая вершина графа; для точки вне зоны обслуживания бросает ошибку 400. */
    public int snap(double lat, double lon) {
        int v = graph.nearestNode(lat, lon);
        if (v < 0 || GeoUtils.haversine(lat, lon, graph.lat(v), graph.lon(v)) > MAX_SNAP_M) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Точка находится вне зоны обслуживания");
        }
        return v;
    }

    public PathResult route(int from, int to) {
        PathResult r = AStar.path(graph, from, to);
        if (r == null) throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Маршрут не найден");
        return r;
    }
}
