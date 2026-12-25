package ru.yandex.practicum.order.client.dto;

/**
 * Тело запросов POST /api/inventory/reserve и POST /api/inventory/release.
 */
public record InventoryReserveRequest(

        Long productId,

        Integer quantity
) {
}
