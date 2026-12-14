package ru.yandex.practicum.kafka;

import ru.yandex.practicum.kafka.telemetry.event.HubEventAvro;
import ru.yandex.practicum.kafka.telemetry.event.SensorEventAvro;

public interface KafkaEventSender {
    void send(SensorEventAvro event);

    void send(HubEventAvro event);
}
