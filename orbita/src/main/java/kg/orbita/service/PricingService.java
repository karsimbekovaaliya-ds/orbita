package kg.orbita.service;

import kg.orbita.core.PathResult;
import kg.orbita.core.Pricing;
import kg.orbita.domain.PricingSettings;
import kg.orbita.domain.Tariff;
import kg.orbita.repo.PricingSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PricingService {
    public record Quote(double distanceKm, double durationMin, double surgeK, long price) {}

    private final PricingSettingsRepository settingsRepo;
    private final DemandService demand;

    public PricingService(PricingSettingsRepository settingsRepo, DemandService demand) {
        this.settingsRepo = settingsRepo;
        this.demand = demand;
    }

    @Transactional(readOnly = true)
    public PricingSettings settings() {
        return settingsRepo.findById(1L).orElseGet(PricingSettings::defaults);
    }

    /** Коэффициент k для зоны отправления. */
    @Transactional(readOnly = true)
    public double surgeAt(double fromLat, double fromLon) {
        return demand.surgeK(fromLat, fromLon, settings().toParams());
    }

    public Quote quote(PathResult route, double k, Tariff tariff) {
        Pricing.Params p = settings().toParams();
        long price = Pricing.price(route.distanceKm(), route.timeMin(), k, tariff.getMultiplier(), p);
        return new Quote(route.distanceKm(), route.timeMin(), k, price);
    }
}
