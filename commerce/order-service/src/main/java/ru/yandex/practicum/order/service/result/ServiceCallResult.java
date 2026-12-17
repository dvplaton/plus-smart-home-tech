package ru.yandex.practicum.order.service.result;

/**
 * Результат обращения к соседнему сервису.
 */
public sealed interface ServiceCallResult<T> {

    /** Сервис ответил успешно. */
    record Success<T>(T data) implements ServiceCallResult<T> {
    }

    /** Бизнес-отказ: заказ нужно отклонить. */
    record Failure<T>(String message, Throwable cause) implements ServiceCallResult<T> {
    }

    /** Техническая недоступность: заказ можно принять на проверку. */
    record Degraded<T>(Throwable cause) implements ServiceCallResult<T> {
    }
}
