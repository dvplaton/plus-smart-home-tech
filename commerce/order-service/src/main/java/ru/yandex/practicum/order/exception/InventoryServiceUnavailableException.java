package ru.yandex.practicum.order.exception;

/**
 * Техническая недоступность inventory-service: таймаут, 5xx, нет экземпляров или открытый Circuit Breaker.
 * Это не бизнес-отказ: заказ можно принять на проверку.
 */
public class InventoryServiceUnavailableException extends RuntimeException {

    public InventoryServiceUnavailableException(Long productId, Throwable cause) {
        super("inventory-service технически недоступен: productId=" + productId, cause);
    }
}
