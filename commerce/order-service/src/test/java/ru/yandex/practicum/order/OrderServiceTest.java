package ru.yandex.practicum.order;

import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.yandex.practicum.order.client.InventoryClient;
import ru.yandex.practicum.order.client.ProductClient;
import ru.yandex.practicum.order.client.dto.InventoryReserveRequest;
import ru.yandex.practicum.order.client.dto.InventoryReserveResponse;
import ru.yandex.practicum.order.client.dto.ProductResponse;
import ru.yandex.practicum.order.dto.CreateOrderRequest;
import ru.yandex.practicum.order.dto.OrderDto;
import ru.yandex.practicum.order.dto.OrderItemRequest;
import ru.yandex.practicum.order.entity.Order;
import ru.yandex.practicum.order.entity.OrderStatus;
import ru.yandex.practicum.order.exception.InventoryServiceUnavailableException;
import ru.yandex.practicum.order.exception.OrderProcessingException;
import ru.yandex.practicum.order.exception.ProductServiceUnavailableException;
import ru.yandex.practicum.order.mapper.OrderMapper;
import ru.yandex.practicum.order.repository.OrderRepository;
import ru.yandex.practicum.order.service.OrderService;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ProductClient productClient;
    @Mock
    private InventoryClient inventoryClient;

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orderRepository, new OrderMapper(), productClient, inventoryClient);
    }

    @Test
    void shouldConfirmOrderReserveStockAndStoreSnapshot() {
        stubProduct(1L, "Lamp", "100.00", true);
        stubReserveOk();
        stubSave();

        OrderDto dto = service.create(request(new OrderItemRequest(1L, 2)));

        assertThat(dto.status()).isEqualTo(OrderStatus.CONFIRMED.name());
        assertThat(dto.totalPrice()).isEqualByComparingTo("200.00");
        assertThat(dto.items()).singleElement().satisfies(item -> {
            assertThat(item.productId()).isEqualTo(1L);
            assertThat(item.productName()).isEqualTo("Lamp");
            assertThat(item.price()).isEqualByComparingTo("100.00");
            assertThat(item.quantity()).isEqualTo(2);
        });
        verify(inventoryClient).reserve(new InventoryReserveRequest(1L, 2));
        verify(inventoryClient, never()).release(any());
    }

    @Test
    void shouldRequestProductOnceAndReserveSummedQuantityForRepeatedProductId() {
        stubProduct(1L, "Lamp", "100.00", true);
        stubReserveOk();
        stubSave();

        OrderDto dto = service.create(request(new OrderItemRequest(1L, 2), new OrderItemRequest(1L, 1)));

        verify(productClient, times(1)).getById(1L);
        verify(inventoryClient, times(1)).reserve(any());
        verify(inventoryClient).reserve(new InventoryReserveRequest(1L, 3));
        assertThat(dto.items()).hasSize(2);
        assertThat(dto.totalPrice()).isEqualByComparingTo("300.00");
    }

    @Test
    void shouldNotReserveAndNotSaveWhenProductIsInactive() {
        stubProduct(1L, "Lamp", "100.00", false);

        assertThatThrownBy(() -> service.create(request(new OrderItemRequest(1L, 1))))
                .isInstanceOf(OrderProcessingException.class)
                .hasMessageContaining("снят с продажи");

        verify(inventoryClient, never()).reserve(any());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldFailWithProductNotFoundWhenCatalogReturns404() {
        when(productClient.getById(1L)).thenThrow(feign(FeignException.NotFound.class));

        assertThatThrownBy(() -> service.create(request(new OrderItemRequest(1L, 1))))
                .isInstanceOf(OrderProcessingException.class)
                .hasMessageContaining("Товар не найден");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldFailWithInventoryRecordNotFoundWhenInventoryReturns404() {
        stubProduct(1L, "Lamp", "100.00", true);
        when(inventoryClient.reserve(any())).thenThrow(feign(FeignException.NotFound.class));

        assertThatThrownBy(() -> service.create(request(new OrderItemRequest(1L, 1))))
                .isInstanceOf(OrderProcessingException.class)
                .hasMessageContaining("Складская запись не найдена");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldFailWithInsufficientStockWhenInventoryReturns409() {
        stubProduct(1L, "Lamp", "100.00", true);
        when(inventoryClient.reserve(any())).thenThrow(feign(FeignException.Conflict.class));

        assertThatThrownBy(() -> service.create(request(new OrderItemRequest(1L, 1))))
                .isInstanceOf(OrderProcessingException.class)
                .hasMessageContaining("Недостаточно товара");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldHideNeighbourServiceDetailsOnOtherErrors() {
        stubProduct(1L, "Lamp", "100.00", true);
        when(inventoryClient.reserve(any())).thenThrow(feign(FeignException.InternalServerError.class));

        assertThatThrownBy(() -> service.create(request(new OrderItemRequest(1L, 1))))
                .isInstanceOf(OrderProcessingException.class)
                .hasMessageNotContaining("Feign")
                .hasMessageNotContaining("inventory-service");
    }

    @Test
    void shouldReleaseFirstReserveWhenSecondReservationFails() {
        stubProduct(1L, "Lamp", "100.00", true);
        stubProduct(2L, "Plug", "50.00", true);
        when(inventoryClient.reserve(new InventoryReserveRequest(1L, 1)))
                .thenReturn(new InventoryReserveResponse(true, 5, "ok"));
        when(inventoryClient.reserve(new InventoryReserveRequest(2L, 1)))
                .thenThrow(feign(FeignException.Conflict.class));

        assertThatThrownBy(() -> service.create(request(new OrderItemRequest(1L, 1), new OrderItemRequest(2L, 1))))
                .isInstanceOf(OrderProcessingException.class);

        verify(inventoryClient).release(new InventoryReserveRequest(1L, 1));
        verify(inventoryClient, never()).release(new InventoryReserveRequest(2L, 1));
        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldReleaseAllReservesWhenSavingOrderFails() {
        stubProduct(1L, "Lamp", "100.00", true);
        stubProduct(2L, "Plug", "50.00", true);
        stubReserveOk();
        when(orderRepository.save(any())).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.create(request(new OrderItemRequest(1L, 2), new OrderItemRequest(2L, 3))))
                .isInstanceOf(IllegalStateException.class);

        InOrder order = inOrder(inventoryClient);
        order.verify(inventoryClient).release(new InventoryReserveRequest(2L, 3));
        order.verify(inventoryClient).release(new InventoryReserveRequest(1L, 2));
    }

    @Test
    void shouldKeepOriginalErrorWhenReleaseItselfFails() {
        stubProduct(1L, "Lamp", "100.00", true);
        stubReserveOk();
        when(orderRepository.save(any())).thenThrow(new IllegalStateException("db down"));
        when(inventoryClient.release(any())).thenThrow(new RuntimeException("inventory down"));

        assertThatThrownBy(() -> service.create(request(new OrderItemRequest(1L, 1))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("db down");
    }

    @Test
    void shouldSaveOrderWithConfirmedStatus() {
        stubProduct(1L, "Lamp", "100.00", true);
        stubReserveOk();
        stubSave();

        service.create(request(new OrderItemRequest(1L, 1)));

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void shouldSavePendingOrderWithPlaceholderWhenCatalogIsUnavailable() {
        when(productClient.getById(1L))
                .thenThrow(new ProductServiceUnavailableException(1L, new RuntimeException("timeout")));
        stubReserveOk();
        stubSave();

        OrderDto dto = service.create(request(new OrderItemRequest(1L, 2)));

        assertThat(dto.status()).isEqualTo(OrderStatus.PENDING_CONFIRMATION.name());
        assertThat(dto.statusDetails()).contains("ручной проверки");
        assertThat(dto.totalPrice()).isEqualByComparingTo("0");
        assertThat(dto.items()).singleElement().satisfies(item -> {
            assertThat(item.productId()).isEqualTo(1L);
            assertThat(item.productName()).isEqualTo("Товар #1 (ожидает проверки)");
        });
        verify(inventoryClient).reserve(new InventoryReserveRequest(1L, 2));
    }

    @Test
    void shouldSavePendingOrderWhenInventoryIsUnavailable() {
        stubProduct(1L, "Lamp", "100.00", true);
        when(inventoryClient.reserve(any()))
                .thenThrow(new InventoryServiceUnavailableException(1L, new RuntimeException("timeout")));
        stubSave();

        OrderDto dto = service.create(request(new OrderItemRequest(1L, 1)));

        assertThat(dto.status()).isEqualTo(OrderStatus.PENDING_CONFIRMATION.name());
        assertThat(dto.totalPrice()).isEqualByComparingTo("100.00");
        verify(inventoryClient, never()).release(any());
    }

    @Test
    void shouldRejectOrderAndReleaseReserveWhenRefusalFollowsDegradation() {
        stubProduct(1L, "Lamp", "100.00", true);
        stubProduct(2L, "Plug", "50.00", true);
        stubProduct(3L, "Hub", "70.00", true);
        when(inventoryClient.reserve(new InventoryReserveRequest(1L, 1)))
                .thenReturn(new InventoryReserveResponse(true, 5, "ok"));
        when(inventoryClient.reserve(new InventoryReserveRequest(2L, 1)))
                .thenThrow(new InventoryServiceUnavailableException(2L, new RuntimeException("timeout")));
        when(inventoryClient.reserve(new InventoryReserveRequest(3L, 1)))
                .thenThrow(feign(FeignException.Conflict.class));

        assertThatThrownBy(() -> service.create(request(
                new OrderItemRequest(1L, 1), new OrderItemRequest(2L, 1), new OrderItemRequest(3L, 1))))
                .isInstanceOf(OrderProcessingException.class);

        verify(inventoryClient).release(new InventoryReserveRequest(1L, 1));
        verify(inventoryClient, never()).release(new InventoryReserveRequest(2L, 1));
        verify(orderRepository, never()).save(any());
    }

    private void stubProduct(Long id, String name, String price, boolean active) {
        when(productClient.getById(id)).thenReturn(new ProductResponse(id, name, new BigDecimal(price), active));
    }

    private void stubReserveOk() {
        when(inventoryClient.reserve(any())).thenReturn(new InventoryReserveResponse(true, 10, "ok"));
    }

    private void stubSave() {
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static CreateOrderRequest request(OrderItemRequest... items) {
        return new CreateOrderRequest("Иван Петров", "ivan@example.com", List.of(items));
    }

    private static FeignException feign(Class<? extends FeignException> type) {
        Request request = Request.create(Request.HttpMethod.GET, "/test", Map.of(), null,
                StandardCharsets.UTF_8, new RequestTemplate());
        if (type == FeignException.NotFound.class) {
            return new FeignException.NotFound("not found", request, null, Map.of());
        }
        if (type == FeignException.Conflict.class) {
            return new FeignException.Conflict("conflict", request, null, Map.of());
        }
        return new FeignException.InternalServerError("boom", request, null, Map.of());
    }
}
