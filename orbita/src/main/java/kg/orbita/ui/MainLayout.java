package kg.orbita.ui;

import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import kg.orbita.domain.AppUser;

import java.util.EnumMap;
import java.util.Map;

/** Общая шапка: логотип, раздел, выбор палитры, имя пользователя, выход. */
public class MainLayout extends AppLayout {
    private final Map<Look.Palette, Div> swatches = new EnumMap<>(Look.Palette.class);

    public MainLayout(CurrentUser current) {
        Look.Palette selected = Look.saved();
        Look.apply(selected);
        AppUser user = current.user();

        // логотип: скруглённый значок + название
        Span icon = new Span("\uD83D\uDE95");
        icon.getStyle().set("font-size", "20px");
        Div iconBox = new Div(icon);
        iconBox.getStyle().set("width", "38px").set("height", "38px").set("border-radius", "12px")
                .set("background", Look.YELLOW).set("display", "flex").set("align-items", "center")
                .set("justify-content", "center").set("flex", "none");
        Span logoText = new Span("Orbita");
        logoText.getStyle().set("color", "#fff").set("font-size", "22px").set("font-weight", "800")
                .set("letter-spacing", "-0.02em");
        HorizontalLayout logo = new HorizontalLayout(iconBox, logoText);
        logo.setSpacing(false);
        logo.setAlignItems(FlexComponent.Alignment.CENTER);
        logo.getStyle().set("gap", "10px");

        String sectionName = switch (user.getRole()) {
            case PASSENGER -> "Поездка";
            case DRIVER -> "Работа водителя";
            case ADMIN -> "Панель администратора";
        };
        Span section = new Span(sectionName);
        section.getStyle().set("color", "#fff").set("font-size", "13px").set("font-weight", "600")
                .set("background", "rgba(255,255,255,0.14)").set("padding", "5px 14px")
                .set("border-radius", "999px").set("white-space", "nowrap");

        // выбор палитры: цветные кружки в одной «капсуле»
        HorizontalLayout palette = new HorizontalLayout();
        palette.setSpacing(false);
        palette.setAlignItems(FlexComponent.Alignment.CENTER);
        palette.getStyle().set("gap", "8px").set("background", "rgba(255,255,255,0.12)")
                .set("padding", "6px 10px").set("border-radius", "999px");
        for (Look.Palette p : Look.Palette.values()) {
            Div dot = new Div();
            dot.getStyle().set("width", "20px").set("height", "20px").set("border-radius", "50%")
                    .set("background", p.accent()).set("cursor", "pointer").set("box-sizing", "border-box")
                    .set("transition", "transform .12s ease");
            dot.getElement().setAttribute("title", "Палитра: " + p.label());
            dot.addClickListener(e -> {
                Look.choose(p);
                markSelected(p);
            });
            swatches.put(p, dot);
            palette.add(dot);
        }
        markSelected(selected);

        // пользователь: круглый аватар с первой буквой + имя
        String name = user.getFullName() == null ? "" : user.getFullName().trim();
        Span initial = new Span(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase());
        initial.getStyle().set("font-weight", "800").set("color", Look.HEADER);
        Div avatar = new Div(initial);
        avatar.getStyle().set("width", "34px").set("height", "34px").set("border-radius", "50%")
                .set("background", Look.YELLOW).set("display", "flex").set("align-items", "center")
                .set("justify-content", "center").set("flex", "none");
        Span who = new Span(name);
        who.getStyle().set("color", "#fff").set("font-weight", "600").set("font-size", "14px");
        HorizontalLayout me = new HorizontalLayout(avatar, who);
        me.setSpacing(false);
        me.setAlignItems(FlexComponent.Alignment.CENTER);
        me.getStyle().set("gap", "10px");

        Button logout = new Button("Выйти", e -> current.logout());
        logout.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        logout.getStyle().set("color", "#fff").set("background", "rgba(255,255,255,0.14)")
                .set("border-radius", "999px");

        HorizontalLayout header = new HorizontalLayout(logo, section, palette, me, logout);
        header.setWidthFull();
        header.setAlignItems(FlexComponent.Alignment.CENTER);
        header.expand(section);
        header.getStyle().set("background", Look.HEADER).set("padding", "10px 24px")
                .set("box-sizing", "border-box").set("gap", "16px")
                .set("box-shadow", "0 4px 20px rgba(15,23,42,0.18)");
        addToNavbar(header);
    }

    /** Белая рамка вокруг выбранной палитры. */
    private void markSelected(Look.Palette selected) {
        swatches.forEach((p, dot) -> {
            dot.getStyle().set("border", p == selected ? "3px solid #fff" : "3px solid transparent");
            dot.getStyle().set("transform", p == selected ? "scale(1.15)" : "scale(1)");
        });
    }
}