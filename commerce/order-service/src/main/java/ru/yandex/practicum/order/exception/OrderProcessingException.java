package ru.yandex.practicum.order.exception;

/**
 * Ожидаемая ошибка бизнес-процесса оформления заказа
 * (товар не найден, снят с продажи, не хватает остатков, сосед недоступен и т.п.).
 * Сообщение формулируется на уровне сценария заказа и безопасно для показа клиенту.
 */
public class OrderProcessingException extends RuntimeException {

    public OrderProcessingException(String message) {
        super(message);
    }

    public OrderProcessingException(String message, Throwable cause) {
        super(message, cause);
    }
}
