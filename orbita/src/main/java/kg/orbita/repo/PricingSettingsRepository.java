package kg.orbita.repo;

import kg.orbita.domain.PricingSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PricingSettingsRepository extends JpaRepository<PricingSettings, Long> {
}
