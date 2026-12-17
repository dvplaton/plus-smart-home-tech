package ru.yandex.practicum.order.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import ru.yandex.practicum.order.client.dto.InventoryReserveRequest;
import ru.yandex.practicum.order.client.dto.InventoryReserveResponse;

/**
 * Клиент склада. Имя сервиса разрешается через Eureka + LoadBalancer.
 */
@FeignClient(
        name = "inventory-service",
        fallbackFactory = InventoryClientFallbackFactory.class
)
public interface InventoryClient {

    @PostMapping("/api/inventory/reserve")
    InventoryReserveResponse reserve(@RequestBody InventoryReserveRequest request);

    @PostMapping("/api/inventory/release")
    InventoryReserveResponse release(@RequestBody InventoryReserveRequest request);
}
