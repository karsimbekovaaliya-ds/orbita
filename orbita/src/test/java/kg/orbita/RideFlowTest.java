package kg.orbita;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Сквозной сценарий: регистрация, подтверждение водителя, заказ, поездка, оплата, оценка. */
@SpringBootTest(properties = {"orbita.offer-timeout-sec=600", "orbita.osm-file=data/sample.osm",
        "orbita.osm-auto-download=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RideFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    private static final String ADMIN = "admin";
    private static final String ADMIN_PW = "admin123";
    private static final String PASSENGER = "+996700000001";
    private static final String DRIVER = "+996700000002";

    private JsonNode json(MockHttpServletRequestBuilder req, String user, String pw, int expectedStatus, String body)
            throws Exception {
        MockHttpServletRequestBuilder b = req.with(httpBasic(user, pw));
        if (body != null) b = b.contentType(MediaType.APPLICATION_JSON).content(body);
        String content = mvc.perform(b).andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
        return content.isBlank() ? null : om.readTree(content);
    }

    private void register(String name, String phone, String password, String role, String vehicle) throws Exception {
        String body = "{\"fullName\":\"" + name + "\",\"phone\":\"" + phone + "\",\"password\":\"" + password
                + "\",\"role\":\"" + role + "\""
                + (vehicle == null ? "" : ",\"vehicleBrand\":\"Toyota\",\"vehicleModel\":\"Camry\",\"vehiclePlate\":\"B 1234 AB\"")
                + "}";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }

    @Test
    void fullRideFlow() throws Exception {
        register("Айбек Пассажиров", PASSENGER, "secret1", "PASSENGER", null);
        register("Бакыт Водителев", DRIVER, "secret2", "DRIVER", "car");

        // неподтвержденный водитель не может выйти на линию
        json(post("/api/driver/online"), DRIVER, "secret2", 403, null);

        // администратор подтверждает водителя
        JsonNode drivers = json(get("/api/admin/drivers"), ADMIN, ADMIN_PW, 200, null);
        long driverId = drivers.get(0).get("id").asLong();
        json(post("/api/admin/drivers/" + driverId + "/approve"), ADMIN, ADMIN_PW, 200, null);

        // водитель на линии, рядом с точкой подачи
        json(post("/api/driver/online"), DRIVER, "secret2", 200, null);
        json(put("/api/driver/position"), DRIVER, "secret2", 200, "{\"lat\":42.8700,\"lon\":74.5800}");

        // расчет маршрута и цены
        String coords = "\"fromLat\":42.8715,\"fromLon\":74.5815,\"toLat\":42.8805,\"toLon\":74.5945";
        JsonNode quote = json(post("/api/passenger/quote"), PASSENGER, "secret1", 200, "{" + coords + "}");
        assertTrue(quote.get("distanceKm").asDouble() > 0);
        assertTrue(quote.get("tariffs").size() >= 2);
        long tariffId = quote.get("tariffs").get(0).get("tariffId").asLong();
        long quotedPrice = quote.get("tariffs").get(0).get("price").asLong();

        // создание заказа: водитель подобран сразу
        JsonNode order = json(post("/api/passenger/orders"), PASSENGER, "secret1", 200,
                "{" + coords + ",\"tariffId\":" + tariffId + ",\"paymentMethod\":\"CASH\"}");
        assertEquals("ASSIGNED", order.get("status").asText());
        assertEquals("Бакыт Водителев", order.get("driverName").asText());
        assertEquals(quotedPrice, order.get("price").asLong());
        long orderId = order.get("id").asLong();

        // второй активный заказ создать нельзя
        json(post("/api/passenger/orders"), PASSENGER, "secret1", 409,
                "{" + coords + ",\"tariffId\":" + tariffId + "}");

        // водитель видит предложение и проводит поездку
        JsonNode offer = json(get("/api/driver/offer"), DRIVER, "secret2", 200, null);
        assertEquals(orderId, offer.get("id").asLong());
        assertEquals("DRIVER_EN_ROUTE", json(post("/api/driver/orders/" + orderId + "/accept"), DRIVER, "secret2", 200, null).get("status").asText());
        assertEquals("DRIVER_ARRIVED", json(post("/api/driver/orders/" + orderId + "/arrived"), DRIVER, "secret2", 200, null).get("status").asText());
        assertEquals("IN_PROGRESS", json(post("/api/driver/orders/" + orderId + "/start"), DRIVER, "secret2", 200, null).get("status").asText());
        assertEquals("COMPLETED", json(post("/api/driver/orders/" + orderId + "/complete"), DRIVER, "secret2", 200, null).get("status").asText());

        // оплата и оценка
        JsonNode pay = json(post("/api/passenger/orders/" + orderId + "/pay"), PASSENGER, "secret1", 200, "{\"method\":\"CASH\"}");
        assertEquals("PAID", pay.get("status").asText());
        json(post("/api/passenger/orders/" + orderId + "/rate"), PASSENGER, "secret1", 200, "{\"stars\":4,\"comment\":\"Хорошо\"}");

        // история и заработок
        assertEquals(1, json(get("/api/passenger/orders"), PASSENGER, "secret1", 200, null).size());
        JsonNode earnings = json(get("/api/driver/earnings"), DRIVER, "secret2", 200, null);
        assertEquals(quotedPrice, earnings.get("totalSom").asLong());
        assertEquals(4.0, earnings.get("rating").asDouble(), 1e-9);
    }

    @Test
    void accessControlAndValidation() throws Exception {
        // без входа
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        // пассажир не имеет доступа к панели администратора
        register("Ермек Тестов", "+996700000003", "secret3", "PASSENGER", null);
        json(get("/api/admin/users"), "+996700000003", "secret3", 403, null);
        // неверные данные регистрации
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"X\",\"phone\":\"abc\",\"password\":\"123\",\"role\":\"PASSENGER\"}"))
                .andExpect(status().isBadRequest());
        // регистрация администратора запрещена
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Хакер\",\"phone\":\"+996700000009\",\"password\":\"secret9\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        // точка вне зоны обслуживания
        json(post("/api/passenger/quote"), "+996700000003", "secret3", 400,
                "{\"fromLat\":10.0,\"fromLon\":10.0,\"toLat\":42.88,\"toLon\":74.59}");
    }
}
