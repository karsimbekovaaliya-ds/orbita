package kg.orbita.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import kg.orbita.domain.Role;
import kg.orbita.service.UserService;
import kg.orbita.web.ApiException;
import kg.orbita.web.Dto;

import java.util.List;

/** FR-025: регистрация пассажира или водителя. */
@Route("register")
@PageTitle("Регистрация | Orbita")
@AnonymousAllowed
public class RegisterView extends VerticalLayout {
    private static final String PASSENGER = "Пассажир";
    private static final String DRIVER = "Водитель";

    private final UserService users;
    private final TextField name = new TextField("Имя и фамилия");
    private final TextField phone = new TextField("Телефон (например, +996700123456)");
    private final TextField email = new TextField("Email (необязательно)");
    private final PasswordField password = new PasswordField("Пароль (не менее 6 символов)");
    private final Select<String> role = new Select<>();
    private final TextField brand = new TextField("Марка автомобиля");
    private final TextField model = new TextField("Модель");
    private final TextField plate = new TextField("Госномер");

    public RegisterView(UserService users) {
        this.users = users;
        setSizeFull();
        Look.apply();
        Look.page(this);

        // страница прокручивается, если форма не помещается по высоте
        setPadding(false);
        setSpacing(false);
        getStyle().set("overflow", "auto");

        role.setLabel("Я");
        role.setItems(List.of(PASSENGER, DRIVER));
        role.setValue(PASSENGER);
        role.addValueChangeListener(e -> updateVehicleFields());
        updateVehicleFields();

        name.setWidthFull();
        phone.setWidthFull();
        email.setWidthFull();
        password.setWidthFull();
        role.setWidthFull();
        brand.setWidthFull();
        model.setWidthFull();
        plate.setWidthFull();

        FormLayout form = new FormLayout(name, phone, email, password, role, brand, model, plate);
        form.setWidthFull();
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));

        Button submit = new Button("Зарегистрироваться", e -> register());
        submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        submit.setWidthFull();

        H2 title = new H2("Регистрация");
        title.getStyle().set("margin", "0 0 8px 0").set("text-align", "center");

        RouterLink loginLink = new RouterLink("Уже есть аккаунт? Войти", LoginView.class);

        // карточка по центру: margin:auto работает независимо от настроек родителя
        VerticalLayout card = new VerticalLayout(title, form, submit, loginLink);
        card.setWidth("440px");
        card.setMaxWidth("100%");
        card.setPadding(true);
        card.setSpacing(true);
        card.setDefaultHorizontalComponentAlignment(FlexComponent.Alignment.CENTER);
        card.getStyle()
                .set("background", "#fff")
                .set("border-radius", "20px")
                .set("box-shadow", "0 6px 20px rgba(15,23,42,0.10)")
                .set("margin", "auto")
                .set("box-sizing", "border-box")
                .set("flex-shrink", "0");

        add(card);
    }

    private void updateVehicleFields() {
        boolean driver = DRIVER.equals(role.getValue());
        brand.setVisible(driver);
        model.setVisible(driver);
        plate.setVisible(driver);
    }

    private void register() {
        String ph = phone.getValue().trim();
        if (name.getValue().isBlank()) {
            Ru.error("Укажите имя");
            return;
        }
        if (!ph.matches("\\+?[0-9]{9,15}")) {
            Ru.error("Некорректный номер телефона");
            return;
        }
        if (password.getValue().length() < 6) {
            Ru.error("Пароль должен быть не короче 6 символов");
            return;
        }
        boolean driver = DRIVER.equals(role.getValue());
        try {
            users.register(new Dto.RegisterRequest(
                    name.getValue().trim(), ph,
                    email.getValue().isBlank() ? null : email.getValue().trim(),
                    password.getValue(),
                    driver ? Role.DRIVER : Role.PASSENGER,
                    driver ? brand.getValue() : null, driver ? model.getValue() : null, driver ? plate.getValue() : null));
        } catch (ApiException e) {
            Ru.error(e.getMessage());
            return;
        }
        Ru.notify(driver
                ? "Регистрация выполнена. Дождитесь подтверждения администратором, затем войдите."
                : "Регистрация выполнена. Теперь войдите.");
        UI.getCurrent().navigate(LoginView.class);
    }
}