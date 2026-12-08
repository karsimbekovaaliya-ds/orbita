package kg.orbita.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.dom.Style;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinResponse;
import com.vaadin.flow.server.VaadinService;
import jakarta.servlet.http.Cookie;

/** Единое оформление приложения: выбираемые палитры, карточки, плитки статистики, значки. Всё на Java. */
public final class Look {

    /** Палитры на выбор. Цвета подставляются в переменные страницы, поэтому меняются мгновенно. */
    public enum Palette {
        BLUE("Синяя", "#2563EB", "37, 99, 235", "#2563EB", "#FFFFFF", "#60A5FA", "#0F172A",
                "#EFF6FF", "#DBEAFE", "#1E40AF", "#F1F5F9"),
        YELLOW("Жёлтая", "#FFCC00", "255, 204, 0", "#1A1A1A", "#1A1A1A", "#FFCC00", "#1A1A1A",
                "#FFF8D6", "#FFF1B8", "#6B5400", "#F3F4F6"),
        GREEN("Зелёная", "#16A34A", "22, 163, 74", "#16A34A", "#FFFFFF", "#4ADE80", "#052E16",
                "#F0FDF4", "#DCFCE7", "#166534", "#F1F5F2"),
        PURPLE("Фиолетовая", "#7C3AED", "124, 58, 237", "#7C3AED", "#FFFFFF", "#A78BFA", "#2E1065",
                "#F5F3FF", "#EDE9FE", "#5B21B6", "#F4F2FA"),
        ORANGE("Оранжевая", "#EA580C", "234, 88, 12", "#EA580C", "#FFFFFF", "#FB923C", "#431407",
                "#FFF7ED", "#FFEDD5", "#9A3412", "#F5F3F0");

        private final String label, accent, rgb, text, contrast, light, header, tint, tint2, tintText, bg;

        Palette(String label, String accent, String rgb, String text, String contrast, String light,
                String header, String tint, String tint2, String tintText, String bg) {
            this.label = label;
            this.accent = accent;
            this.rgb = rgb;
            this.text = text;
            this.contrast = contrast;
            this.light = light;
            this.header = header;
            this.tint = tint;
            this.tint2 = tint2;
            this.tintText = tintText;
            this.bg = bg;
        }

        public String label() { return label; }

        public String accent() { return accent; }
    }

    // Ссылки на переменные палитры: сам цвет подставляет apply()
    public static final String ACCENT = "var(--orb-accent)";
    public static final String YELLOW = "var(--orb-accent-light)";   // светлый акцент (имя осталось от прежней версии)
    public static final String HEADER = "var(--orb-header)";
    public static final String BG = "var(--orb-bg)";
    public static final String TINT = "var(--orb-tint)";
    public static final String TINT2 = "var(--orb-tint2)";
    public static final String TINT_TEXT = "var(--orb-tint-text)";
    public static final String DARK = "#0F172A";
    public static final String MUTED = "#64748B";
    public static final String SHADOW = "0 8px 30px rgba(15,23,42,0.08)";

    private static final String COOKIE = "orbita-palette";

    private Look() {}

    /** Палитра, сохранённая в браузере (по умолчанию синяя). */
    public static Palette saved() {
        VaadinRequest req = VaadinRequest.getCurrent();
        if (req != null && req.getCookies() != null) {
            for (Cookie c : req.getCookies()) {
                if (COOKIE.equals(c.getName())) {
                    try {
                        return Palette.valueOf(c.getValue());
                    } catch (IllegalArgumentException ignored) {
                        // неизвестное значение, берем палитру по умолчанию
                    }
                }
            }
        }
        return Palette.BLUE;
    }

    /** Применяет сохранённую палитру к странице. */
    public static void apply() {
        apply(saved());
    }

    /** Применяет палитру к странице: переменные приложения и тема Lumo. */
    public static void apply(Palette p) {
        UI ui = UI.getCurrent();
        if (ui == null) return;
        Style s = ui.getElement().getStyle();
        s.set("--lumo-font-family", "'Inter','Segoe UI',system-ui,-apple-system,Roboto,sans-serif");
        s.set("--orb-accent", p.accent);
        s.set("--orb-accent-light", p.light);
        s.set("--orb-header", p.header);
        s.set("--orb-tint", p.tint);
        s.set("--orb-tint2", p.tint2);
        s.set("--orb-tint-text", p.tintText);
        s.set("--orb-bg", p.bg);
        s.set("--lumo-primary-color", p.accent);
        s.set("--lumo-primary-color-50pct", "rgba(" + p.rgb + ", 0.5)");
        s.set("--lumo-primary-color-10pct", "rgba(" + p.rgb + ", 0.12)");
        s.set("--lumo-primary-text-color", p.text);
        s.set("--lumo-primary-contrast-color", p.contrast);
        s.set("--lumo-border-radius-m", "12px");
        s.set("--lumo-border-radius-l", "16px");
    }

    /** Выбор палитры пользователем: применяется сразу и запоминается в cookie браузера. */
    public static void choose(Palette p) {
        apply(p);
        VaadinResponse resp = VaadinService.getCurrentResponse();
        if (resp != null) {
            Cookie c = new Cookie(COOKIE, p.name());
            c.setPath("/");
            c.setMaxAge(60 * 60 * 24 * 365);
            resp.addCookie(c);
        }
    }

    /** Фон страницы. */
    public static void page(HasStyle c) {
        c.getStyle().set("background", BG);
    }

    /** Белая карточка со скруглением и тенью. */
    public static void card(HasStyle c) {
        c.getStyle().set("background", "#fff").set("border-radius", "20px")
                .set("box-shadow", SHADOW).set("padding", "20px").set("box-sizing", "border-box");
    }

    public static H3 title(String text) {
        H3 h = new H3(text);
        h.getStyle().set("margin", "0").set("font-size", "22px").set("font-weight", "800")
                .set("letter-spacing", "-0.01em").set("color", DARK);
        return h;
    }

    public static Span muted(String text) {
        Span s = new Span(text);
        s.getStyle().set("color", MUTED).set("font-size", "14px");
        return s;
    }

    /** Строка текста внутри карточки. */
    public static Div line(String text, boolean bold) {
        Div d = new Div(text);
        d.getStyle().set("font-weight", bold ? "700" : "400").set("color", bold ? DARK : MUTED);
        return d;
    }

    /** Цветной значок-«таблетка». */
    public static Span badge(String text, String bg, String fg) {
        Span s = new Span(text);
        s.getStyle().set("background", bg).set("color", fg).set("padding", "4px 12px")
                .set("border-radius", "999px").set("font-weight", "600").set("font-size", "13px")
                .set("width", "fit-content").set("white-space", "nowrap").set("display", "inline-block");
        return s;
    }

    /** Плитка статистики: подпись и крупное значение. */
    public static Div stat(String title, String value) {
        Span t = new Span(title);
        t.getStyle().set("font-size", "12px").set("color", MUTED).set("font-weight", "600");
        Span v = new Span(value);
        v.getStyle().set("font-size", "24px").set("font-weight", "800").set("color", DARK)
                .set("letter-spacing", "-0.01em");
        Div d = new Div(t, v);
        d.getStyle().set("display", "flex").set("flex-direction", "column").set("gap", "4px")
                .set("padding", "14px 18px").set("background", "#fff").set("border-radius", "18px")
                .set("box-shadow", "0 2px 10px rgba(15,23,42,0.07)").set("min-width", "140px")
                .set("border-left", "4px solid " + ACCENT);
        return d;
    }

    /** Растягиваемая плитка (для узких панелей): значок, подпись, значение. */
    public static Div tile(String icon, String title, String value) {
        Span i = new Span(icon);
        i.getStyle().set("font-size", "20px");
        Span t = new Span(title);
        t.getStyle().set("font-size", "12px").set("color", MUTED).set("font-weight", "600");
        Span v = new Span(value);
        v.getStyle().set("font-size", "20px").set("font-weight", "800").set("color", DARK);
        Div d = new Div(i, t, v);
        d.getStyle().set("display", "flex").set("flex-direction", "column").set("gap", "2px")
                .set("flex", "1").set("min-width", "0").set("padding", "12px 14px")
                .set("background", TINT).set("border-radius", "16px");
        return d;
    }

    /** Ряд плиток, переносится на новую строку при нехватке места. */
    public static Div statRow(Component... items) {
        Div row = new Div(items);
        row.getStyle().set("display", "flex").set("flex-wrap", "wrap").set("gap", "12px");
        return row;
    }
}