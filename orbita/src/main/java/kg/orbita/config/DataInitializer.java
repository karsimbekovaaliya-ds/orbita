package kg.orbita.config;

import kg.orbita.domain.AppUser;
import kg.orbita.domain.PricingSettings;
import kg.orbita.domain.Role;
import kg.orbita.domain.Tariff;
import kg.orbita.repo.PricingSettingsRepository;
import kg.orbita.repo.TariffRepository;
import kg.orbita.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Начальные данные: тарифы, параметры формул, учетная запись администратора. */
@Component
public class DataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final TariffRepository tariffs;
    private final PricingSettingsRepository settings;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    public DataInitializer(TariffRepository tariffs, PricingSettingsRepository settings,
                           UserRepository users, PasswordEncoder encoder, AppProperties props) {
        this.tariffs = tariffs;
        this.settings = settings;
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (tariffs.count() == 0) {
            tariffs.save(new Tariff("Эконом", 1.0));
            tariffs.save(new Tariff("Комфорт", 1.3));
        }
        if (settings.count() == 0) {
            settings.save(PricingSettings.defaults());
        }
        if (!users.existsByRole(Role.ADMIN)) {
            AppUser admin = new AppUser();
            admin.setFullName("Администратор");
            admin.setPhone(props.adminPhone());
            admin.setPasswordHash(encoder.encode(props.adminPassword()));
            admin.setRole(Role.ADMIN);
            users.save(admin);
            log.warn("Создан администратор '{}'. Смени пароль (orbita.admin-password) перед реальным использованием.",
                    props.adminPhone());
        }
    }
}
