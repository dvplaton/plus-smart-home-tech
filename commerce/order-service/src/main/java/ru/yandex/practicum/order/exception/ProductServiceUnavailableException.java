package ru.yandex.practicum.order.exception;

/**
 * Техническая недоступность product-service: таймаут, 5xx, нет экземпляров или открытый Circuit Breaker.
 * Это не бизнес-отказ: заказ можно принять на проверку.
 */
public class ProductServiceUnavailableException extends RuntimeException {

    public ProductServiceUnavailableException(Long productId, Throwable cause) {
        super("product-service технически недоступен: productId=" + productId, cause);
    }
}
