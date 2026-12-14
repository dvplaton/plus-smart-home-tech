package ru.yandex.practicum.analyzer.handler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.kafka.telemetry.event.HubEventAvro;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Component
public class HubEventDispatcher {

    private final Map<Class<?>, HubEventHandler> handlers;

    public HubEventDispatcher(List<HubEventHandler> handlers) {
        this.handlers = handlers.stream()
                .collect(Collectors.toMap(HubEventHandler::getPayloadType, Function.identity()));
    }

    public void dispatch(HubEventAvro event) {
        Object payload = event.getPayload();
        HubEventHandler handler = payload == null ? null : handlers.get(payload.getClass());
        if (handler == null) {
            log.warn("Нет обработчика для события хаба {}: {}", event.getHubId(), payload);
            return;
        }
        handler.handle(event);
    }
}
