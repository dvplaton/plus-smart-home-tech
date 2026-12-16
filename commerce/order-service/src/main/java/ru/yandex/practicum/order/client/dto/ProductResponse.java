package ru.yandex.practicum.order.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/**
 * Часть ответа product-service, нужная order-service. Остальные поля (категория, описание и т.д.) игнорируются.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductResponse(

        Long id,

        String name,

        BigDecimal price,

        Boolean active
) {
}
