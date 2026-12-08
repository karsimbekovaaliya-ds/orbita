package kg.orbita.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;

/**
 * Загрузка дорожной сети Бишкека из OpenStreetMap через Overpass API.
 * Данные OpenStreetMap: © участники OpenStreetMap, лицензия ODbL.
 */
public final class OsmDownloader {

    private static final List<String> ENDPOINTS = List.of(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter");

    private static final String QUERY = "[out:xml][timeout:300];"
            + "way[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street"
            + "|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$\"](42.78,74.45,42.95,74.75);"
            + "(._;>;);out;";

    private OsmDownloader() {}

    public static void download(Path target) throws IOException, InterruptedException {
        if (target.getParent() != null) Files.createDirectories(target.getParent());
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        String body = "data=" + URLEncoder.encode(QUERY, StandardCharsets.UTF_8);
        IOException last = null;
        for (String url : ENDPOINTS) {
            Path tmp = target.resolveSibling(target.getFileName() + ".part");
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofMinutes(6))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .header("User-Agent", "Orbita-coursework/1.0")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
                HttpResponse<Path> resp = client.send(req, HttpResponse.BodyHandlers.ofFile(tmp));
                if (resp.statusCode() == 200 && Files.size(tmp) > 100_000) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                    return;
                }
                last = new IOException(url + ": статус " + resp.statusCode() + ", размер " + Files.size(tmp));
            } catch (IOException e) {
                last = e;
            } finally {
                Files.deleteIfExists(tmp);
            }
        }
        throw last != null ? last : new IOException("Не удалось скачать данные");
    }
}
