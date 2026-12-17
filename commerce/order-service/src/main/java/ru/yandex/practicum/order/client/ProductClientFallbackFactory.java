package ru.yandex.practicum.order.client;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.order.exception.ProductServiceUnavailableException;

@Component
public class ProductClientFallbackFactory implements FallbackFactory<ProductClient> {

    private static final Logger log = LoggerFactory.getLogger(ProductClientFallbackFactory.class);

    @Override
    public ProductClient create(Throwable cause) {
        return id -> {
            // Бизнес-ответ (4xx) возвращаем вызывающему коду без изменений
            if (cause instanceof FeignException.FeignClientException businessError) {
                throw businessError;
            }
            log.warn("product-service недоступен, действие: получение товара productId={}, причина: {}",
                    id, cause.toString());
            throw new ProductServiceUnavailableException(id, cause);
        };
    }
}
