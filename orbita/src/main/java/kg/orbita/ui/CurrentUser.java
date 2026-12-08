package kg.orbita.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.server.VaadinServletRequest;
import kg.orbita.domain.AppUser;
import kg.orbita.service.UserService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Component;

/** Текущий вошедший пользователь для экранов Vaadin. */
@Component
public class CurrentUser {
    private final UserService users;

    public CurrentUser(UserService users) {
        this.users = users;
    }

    public AppUser user() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !a.isAuthenticated() || a instanceof AnonymousAuthenticationToken) {
            throw new IllegalStateException("Вход не выполнен");
        }
        return users.byPhone(a.getName());
    }

    public void logout() {
        UI.getCurrent().getPage().setLocation("login");
        new SecurityContextLogoutHandler().logout(VaadinServletRequest.getCurrent().getHttpServletRequest(), null, null);
    }
}
