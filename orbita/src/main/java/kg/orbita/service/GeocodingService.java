package kg.orbita.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Поиск адресов и мест по названию (геокодер Nominatim, данные OpenStreetMap), только в пределах Бишкека.
 * Правила Nominatim: не чаще 1 запроса в секунду и обязательный User-Agent, поэтому есть пауза и кэш.
 * Данные: © участники OpenStreetMap (лицензия ODbL).
 */
@Service
public class GeocodingService {
    private static final Logger log = LoggerFactory.getLogger(GeocodingService.class);

    /** Найденное место: подпись и координаты. */
    public record Place(String label, double lat, double lon) {}

    private static final String URL = "https://nominatim.openstreetmap.org/search";
    /** Рамка поиска: левая долгота, верхняя широта, правая долгота, нижняя широта. */
    private static final String VIEWBOX = "74.45,42.95,74.75,42.78";

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, List<Place>> cache = Collections.synchronizedMap(
            new LinkedHashMap<String, List<Place>>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<Place>> eldest) {
                    return size() > 200;
                }
            });
    private long lastCallMillis = 0;

    /** Ищет места по тексту; при ошибке сети возвращает пустой список. */
    public List<Place> search(String text) {
        String q = text == null ? "" : text.trim();
        if (q.length() < 3) return List.of();
        String key = q.toLowerCase(Locale.ROOT);
        List<Place> cached = cache.get(key);
        if (cached != null) return cached;
        List<Place> found = request(q);
        if (found == null) return List.of();   // ошибки не кэшируем
        cache.put(key, found);
        return found;
    }

    private synchronized List<Place> request(String q) {
        try {
            long wait = 1100 - (System.currentTimeMillis() - lastCallMillis);
            if (wait > 0) Thread.sleep(wait);
            String url = URL + "?format=jsonv2&limit=6&accept-language=ru&bounded=1&viewbox=" + VIEWBOX
                    + "&q=" + URLEncoder.encode(q + ", Бишкек", StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", "OrbitaTaxi/0.3 (student project)")
                    .GET().build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                log.warn("Геокодер ответил кодом {}", resp.statusCode());
                return null;
            }
            List<Place> result = new ArrayList<>();
            for (JsonNode n : mapper.readTree(resp.body())) {
                String name = n.path("display_name").asText("");
                String[] parts = name.split(", ");
                String label = String.join(", ", java.util.Arrays.copyOf(parts, Math.min(3, parts.length)));
                result.add(new Place(label, Double.parseDouble(n.path("lat").asText()),
                        Double.parseDouble(n.path("lon").asText())));
            }
            return result;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("Поиск адреса не удался: {}", e.toString());
            return null;
        } finally {
            lastCallMillis = System.currentTimeMillis();
        }
    }
}