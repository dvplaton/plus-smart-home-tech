package ru.yandex.practicum.order.mapper;

import org.springframework.stereotype.Component;
import ru.yandex.practicum.order.client.dto.ProductResponse;
import ru.yandex.practicum.order.dto.OrderDto;
import ru.yandex.practicum.order.dto.OrderItemDto;
import ru.yandex.practicum.order.dto.OrderItemRequest;
import ru.yandex.practicum.order.entity.Order;
import ru.yandex.practicum.order.entity.OrderItem;

import java.math.BigDecimal;

@Component
public class OrderMapper {

    /**
     * Строит позицию заказа со снимком товарных данных (название и цена) из product-service.
     */
    public OrderItem toEntity(OrderItemRequest request, ProductResponse product) {
        OrderItem item = new OrderItem();
        item.setProductId(request.productId());
        item.setProductName(product.name());
        item.setQuantity(request.quantity());
        item.setPrice(product.price());
        return item;
    }

    /**
     * Позиция без данных каталога: сохраняем productId, чтобы восстановить название и цену при проверке.
     */
    public OrderItem toPendingEntity(OrderItemRequest request) {
        OrderItem item = new OrderItem();
        item.setProductId(request.productId());
        item.setProductName("Товар #" + request.productId() + " (ожидает проверки)");
        item.setQuantity(request.quantity());
        item.setPrice(BigDecimal.ZERO);
        return item;
    }

    public OrderItemDto toDto(OrderItem item) {
        return new OrderItemDto(item.getId(), item.getProductId(), item.getProductName(),
                item.getQuantity(), item.getPrice());
    }

    public OrderDto toDto(Order order) {
        return new OrderDto(
                order.getId(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getStatus().name(),
                order.getTotalPrice(),
                order.getStatusDetails(),
                order.getCreatedAt(),
                order.getItems().stream().map(this::toDto).toList()
        );
    }
}
