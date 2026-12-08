package kg.orbita.ui;

import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

/** Главная страница: перенаправляет пользователя на экран его роли. */
@Route(value = "", layout = MainLayout.class)
@PermitAll
public class HomeView extends VerticalLayout implements BeforeEnterObserver {
    private final CurrentUser current;

    public HomeView(CurrentUser current) {
        this.current = current;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        switch (current.user().getRole()) {
            case PASSENGER -> event.forwardTo(PassengerView.class);
            case DRIVER -> event.forwardTo(DriverView.class);
            case ADMIN -> event.forwardTo(AdminView.class);
        }
    }
}
