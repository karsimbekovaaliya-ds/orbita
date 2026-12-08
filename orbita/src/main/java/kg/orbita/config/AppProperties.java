package kg.orbita.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Настройки приложения (префикс orbita в application.yml). */
@ConfigurationProperties(prefix = "orbita")
public record AppProperties(
        @DefaultValue("data/bishkek.osm") String osmFile,
        @DefaultValue("true") boolean osmAutoDownload,
        @DefaultValue("data/sample.osm") String osmFallback,
        @DefaultValue("admin") String adminPhone,
        @DefaultValue("admin123") String adminPassword,
        @DefaultValue("15") int offerTimeoutSec,
        @DefaultValue("0.1") double cardDeclineRate,
        @DefaultValue("10") double speedFactor) {
}
