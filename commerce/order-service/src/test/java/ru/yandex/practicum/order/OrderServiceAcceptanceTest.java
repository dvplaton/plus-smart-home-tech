package ru.yandex.practicum.order;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.yandex.practicum.order.client.InventoryClient;
import ru.yandex.practicum.order.client.ProductClient;
import ru.yandex.practicum.order.client.dto.InventoryReserveRequest;
import ru.yandex.practicum.order.client.dto.InventoryReserveResponse;
import ru.yandex.practicum.order.client.dto.ProductResponse;
import ru.yandex.practicum.order.dto.CreateOrderRequest;
import ru.yandex.practicum.order.dto.OrderItemRequest;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@SuppressWarnings("unchecked")
class OrderServiceAcceptanceTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockBean
    private ProductClient productClient;

    @MockBean
    private InventoryClient inventoryClient;

    @Test
    void shouldCreateOrderStoreProductSnapshotAndFindOrderByIdAndEmail() throws Exception {
        when(productClient.getById(1L))
                .thenReturn(new ProductResponse(1L, "Acceptance Smart Lamp", new BigDecimal("3490.00"), true));
        when(productClient.getById(2L))
                .thenReturn(new ProductResponse(2L, "Acceptance Smart Plug", new BigDecimal("1290.00"), true));
        when(inventoryClient.reserve(any()))
                .thenReturn(new InventoryReserveResponse(true, 10, "ok"));

        CreateOrderRequest request = new CreateOrderRequest(
                "Acceptance Buyer",
                "acceptance-buyer@example.com",
                List.of(new OrderItemRequest(1L, 2), new OrderItemRequest(2L, 1))
        );

        MvcResult createResponse = postJson("/api/orders", request);

        assertThat(status(createResponse))
                .as("POST /api/orders должен создавать заказ и возвращать HTTP 201 Created")
                .isEqualTo(201);
        Map<String, Object> created = readMap(createResponse);
        Long orderId = asLong(created.get("id"));
        assertThat(orderId).as("Созданный заказ должен содержать поле id").isNotNull();
        assertThat(created.get("status"))
                .as("Подтверждённый заказ должен сохраняться в статусе CONFIRMED")
                .isEqualTo("CONFIRMED");
        assertThat(asDecimal(created.get("totalPrice")))
                .as("totalPrice считается по ценам из product-service")
                .isEqualByComparingTo("8270.00");
        assertThat((List<?>) created.get("items"))
                .hasSize(2)
                .anySatisfy(item -> assertThat((Map<String, Object>) item)
                        .as("Позиция хранит снимок названия из product-service")
                        .containsEntry("productName", "Acceptance Smart Lamp"));
        verify(inventoryClient).reserve(new InventoryReserveRequest(1L, 2));
        verify(inventoryClient).reserve(new InventoryReserveRequest(2L, 1));

        MvcResult byIdResponse = mvc.perform(get("/api/orders/{id}", orderId)).andReturn();
        assertThat(status(byIdResponse)).isEqualTo(200);
        assertThat(readMap(byIdResponse).get("customerEmail")).isEqualTo("acceptance-buyer@example.com");

        MvcResult byEmailResponse = mvc.perform(get("/api/orders/by-email")
                .param("email", "acceptance-buyer@example.com")).andReturn();
        assertThat(status(byEmailResponse)).isEqualTo(200);
        assertThat(readList(byEmailResponse))
                .anySatisfy(item -> assertThat(item).containsEntry("customerEmail", "acceptance-buyer@example.com"));
    }

    @Test
    void shouldReturnUnprocessableEntityWhenProductIsInactive() throws Exception {
        when(productClient.getById(7L))
                .thenReturn(new ProductResponse(7L, "Old Lamp", new BigDecimal("100.00"), false));

        MvcResult response = postJson("/api/orders", new CreateOrderRequest(
                "Buyer", "inactive@example.com", List.of(new OrderItemRequest(7L, 1))));

        assertThat(status(response))
                .as("OrderProcessingException должен превращаться в HTTP 422")
                .isEqualTo(422);
        assertThat(readMap(response).get("message").toString()).contains("снят с продажи");
        verify(inventoryClient, never()).reserve(any());
    }

    @Test
    void shouldReturnBadRequestForInvalidOrderPayload() throws Exception {
        CreateOrderRequest invalidRequest = new CreateOrderRequest("", "not-an-email", List.of());

        MvcResult response = postJson("/api/orders", invalidRequest);

        assertThat(status(response))
                .as("POST /api/orders с невалидным телом запроса должен возвращать HTTP 400 Bad Request")
                .isEqualTo(400);
        assertThat(readMap(response)).containsKeys("message", "validationErrors");
    }

    private MvcResult postJson(String url, Object body) throws Exception {
        return mvc.perform(post(url)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)))
                .andReturn();
    }

    private static int status(MvcResult result) {
        return result.getResponse().getStatus();
    }

    private Map<String, Object> readMap(MvcResult result) throws Exception {
        return json.readValue(result.getResponse().getContentAsString(StandardCharsets.UTF_8), new TypeReference<>() {
        });
    }

    private List<Map<String, Object>> readList(MvcResult result) throws Exception {
        return json.readValue(result.getResponse().getContentAsString(StandardCharsets.UTF_8), new TypeReference<>() {
        });
    }

    private static Long asLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static BigDecimal asDecimal(Object value) {
        return new BigDecimal(value.toString());
    }
}
