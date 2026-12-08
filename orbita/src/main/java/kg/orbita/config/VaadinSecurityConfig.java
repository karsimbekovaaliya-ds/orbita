package kg.orbita.config;

import com.vaadin.flow.spring.security.VaadinWebSecurity;
import kg.orbita.ui.LoginView;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;

/** Безопасность веб-интерфейса Vaadin: страница входа и доступ к экранам по ролям (@RolesAllowed). */
@EnableWebSecurity
@Configuration
public class VaadinSecurityConfig extends VaadinWebSecurity {

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        super.configure(http);
        setLoginView(http, LoginView.class);
    }
}
