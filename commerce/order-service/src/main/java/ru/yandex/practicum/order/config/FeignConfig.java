package ru.yandex.practicum.order.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

/**
 * Глобальные настройки Feign-клиентов, которые нельзя вынести во внешний YAML.
 * Таймауты и уровни логирования лежат в config-repo/commerce/order-service.yml.
 */
@Configuration
public class FeignConfig {

    static final String SOURCE_HEADER = "X-Source-Service";
    static final String SOURCE_NAME = "order-service";

    /**
     * Добавляет технические заголовки ко всем исходящим Feign-запросам.
     */
    @Bean
    public RequestInterceptor technicalHeadersInterceptor() {
        return template -> {
            template.header(SOURCE_HEADER, SOURCE_NAME);
            template.header(RequestIdFilter.HEADER, currentRequestId());
        };
    }

    private static String currentRequestId() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            Object id = attributes.getRequest().getAttribute(RequestIdFilter.ATTRIBUTE);
            if (id != null) {
                return id.toString();
            }
        }
        return UUID.randomUUID().toString();
    }
}
