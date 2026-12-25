package ru.yandex.practicum.order.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Ответ inventory-service на резервирование / снятие резерва.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InventoryReserveResponse(

        boolean success,

        Integer availableQuantity,

        String message
) {
}
