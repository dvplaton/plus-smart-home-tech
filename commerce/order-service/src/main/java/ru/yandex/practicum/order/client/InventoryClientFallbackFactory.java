package ru.yandex.practicum.order.client;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.order.client.dto.InventoryReserveRequest;
import ru.yandex.practicum.order.client.dto.InventoryReserveResponse;
import ru.yandex.practicum.order.exception.InventoryServiceUnavailableException;

@Component
public class InventoryClientFallbackFactory implements FallbackFactory<InventoryClient> {

    private static final Logger log = LoggerFactory.getLogger(InventoryClientFallbackFactory.class);

    @Override
    public InventoryClient create(Throwable cause) {
        return new InventoryClient() {
            @Override
            public InventoryReserveResponse reserve(InventoryReserveRequest request) {
                throw unavailable("резервирование", request, cause);
            }

            @Override
            public InventoryReserveResponse release(InventoryReserveRequest request) {
                throw unavailable("снятие резерва", request, cause);
            }
        };
    }

    private RuntimeException unavailable(String action, InventoryReserveRequest request, Throwable cause) {
        // Бизнес-ответ (404, 409 и другие 4xx) возвращаем вызывающему коду без изменений
        if (cause instanceof FeignException.FeignClientException businessError) {
            return businessError;
        }
        log.warn("inventory-service недоступен, действие: {} {}, причина: {}", action, request, cause.toString());
        return new InventoryServiceUnavailableException(request.productId(), cause);
    }
}
