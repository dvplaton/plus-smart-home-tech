package ru.yandex.practicum.kafka;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.yandex.practicum.kafka.telemetry.event.HubEventAvro;
import ru.yandex.practicum.kafka.telemetry.event.SensorEventAvro;
import ru.yandex.practicum.model.hub.HubEvent;
import ru.yandex.practicum.model.sensor.SensorEvent;
import ru.yandex.practicum.service.HubEventHandler;
import ru.yandex.practicum.service.SensorEventHandler;

@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaEventSenderImpl implements KafkaEventSender {

    private final SensorEventHandler sensorEventHandler;
    private final HubEventHandler hubEventHandler;
    private final Producer<String, SensorEventAvro> sensorProducer;
    private final Producer<String, HubEventAvro> hubProducer;

    @Value("${kafka.topic.sensors}")
    private String sensorsTopic;

    @Value("${kafka.topic.hubs}")
    private String hubsTopic;

    @Override
    public void send(SensorEvent event) {
        send(sensorsTopic, event.getHubId(), sensorEventHandler.toAvro(event), sensorProducer);
    }

    @Override
    public void send(HubEvent event) {
        send(hubsTopic, event.getHubId(), hubEventHandler.toAvro(event), hubProducer);
    }

    private <T> void send(String topic, String key, T payload, Producer<String, T> producer) {
        try {
            producer.send(new ProducerRecord<>(topic, key, payload)).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while sending event to " + topic, e);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to send event to " + topic, e);
        }
    }
}
