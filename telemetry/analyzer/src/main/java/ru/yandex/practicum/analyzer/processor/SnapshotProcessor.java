package ru.yandex.practicum.analyzer.processor;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.WakeupException;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.analyzer.config.AnalyzerKafkaProperties;
import ru.yandex.practicum.analyzer.service.HubRouterClient;
import ru.yandex.practicum.analyzer.service.ScenarioAnalyzer;
import ru.yandex.practicum.kafka.telemetry.event.SensorsSnapshotAvro;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class SnapshotProcessor {

    private final Consumer<String, SensorsSnapshotAvro> consumer;
    private final ScenarioAnalyzer scenarioAnalyzer;
    private final HubRouterClient hubRouterClient;
    private final String topic;
    private final Duration pollTimeout;
    private final Map<TopicPartition, OffsetAndMetadata> currentOffsets = new HashMap<>();
    private final CountDownLatch stopped = new CountDownLatch(1);

    public SnapshotProcessor(Consumer<String, SensorsSnapshotAvro> consumer,
                             ScenarioAnalyzer scenarioAnalyzer,
                             HubRouterClient hubRouterClient,
                             AnalyzerKafkaProperties properties) {
        this.consumer = consumer;
        this.scenarioAnalyzer = scenarioAnalyzer;
        this.hubRouterClient = hubRouterClient;
        this.topic = properties.snapshots().topic();
        this.pollTimeout = properties.snapshots().pollTimeout();
    }

    public void start() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "snapshot-processor-shutdown"));
        try {
            consumer.subscribe(List.of(topic));
            log.info("SnapshotProcessor подписан на топик {}", topic);

            while (true) {
                ConsumerRecords<String, SensorsSnapshotAvro> records = consumer.poll(pollTimeout);
                for (ConsumerRecord<String, SensorsSnapshotAvro> record : records) {
                    handle(record.value());
                    commitOffset(record);
                }
            }
        } catch (WakeupException ignored) {
        } catch (Exception e) {
            log.error("Ошибка в цикле обработки снапшотов", e);
        } finally {
            try {
                consumer.commitSync(currentOffsets);
            } catch (Exception e) {
                log.warn("Не удалось зафиксировать смещения при завершении: {}", currentOffsets, e);
            } finally {
                log.info("Закрываем консьюмер снапшотов");
                consumer.close();
                stopped.countDown();
            }
        }
    }

    private void handle(SensorsSnapshotAvro snapshot) {
        if (snapshot == null) {
            return;
        }
        try {
            scenarioAnalyzer.analyze(snapshot).forEach(hubRouterClient::send);
        } catch (Exception e) {
            log.error("Ошибка анализа снапшота хаба {}", snapshot.getHubId(), e);
        }
    }

    private void commitOffset(ConsumerRecord<String, SensorsSnapshotAvro> record) {
        TopicPartition partition = new TopicPartition(record.topic(), record.partition());
        OffsetAndMetadata offset = new OffsetAndMetadata(record.offset() + 1);
        currentOffsets.put(partition, offset);
        consumer.commitAsync(Map.of(partition, offset), (offsets, exception) -> {
            if (exception != null) {
                log.warn("Ошибка фиксации смещений {}", offsets, exception);
            }
        });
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
