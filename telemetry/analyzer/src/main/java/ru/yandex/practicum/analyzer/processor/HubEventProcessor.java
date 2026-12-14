package ru.yandex.practicum.analyzer.processor;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.errors.WakeupException;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.analyzer.config.AnalyzerKafkaProperties;
import ru.yandex.practicum.analyzer.handler.HubEventDispatcher;
import ru.yandex.practicum.kafka.telemetry.event.HubEventAvro;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class HubEventProcessor implements Runnable {

    private final Consumer<String, HubEventAvro> consumer;
    private final HubEventDispatcher dispatcher;
    private final String topic;
    private final Duration pollTimeout;
    private final CountDownLatch stopped = new CountDownLatch(1);

    public HubEventProcessor(Consumer<String, HubEventAvro> consumer,
                             HubEventDispatcher dispatcher,
                             AnalyzerKafkaProperties properties) {
        this.consumer = consumer;
        this.dispatcher = dispatcher;
        this.topic = properties.hubEvents().topic();
        this.pollTimeout = properties.hubEvents().pollTimeout();
    }

    @Override
    public void run() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "hub-event-processor-shutdown"));
        try {
            consumer.subscribe(List.of(topic));
            log.info("HubEventProcessor подписан на топик {}", topic);

            while (true) {
                ConsumerRecords<String, HubEventAvro> records = consumer.poll(pollTimeout);
                for (ConsumerRecord<String, HubEventAvro> record : records) {
                    handle(record);
                }
            }
        } catch (WakeupException ignored) {
        } catch (Exception e) {
            log.error("Ошибка в цикле обработки событий хабов", e);
        } finally {
            try {
                log.info("Закрываем консьюмер событий хабов");
                consumer.close();
            } finally {
                stopped.countDown();
            }
        }
    }

    private void handle(ConsumerRecord<String, HubEventAvro> record) {
        if (record.value() == null) {
            return;
        }
        try {
            dispatcher.dispatch(record.value());
        } catch (Exception e) {
            log.error("Ошибка обработки события хаба (offset {}): {}", record.offset(), record.value(), e);
        }
    }

    private void stop() {
        consumer.wakeup();
        try {
            stopped.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
