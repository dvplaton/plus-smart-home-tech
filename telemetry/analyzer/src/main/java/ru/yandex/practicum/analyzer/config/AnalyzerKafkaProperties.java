package ru.yandex.practicum.analyzer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.Map;
import java.util.Properties;

@ConfigurationProperties("analyzer.kafka")
public record AnalyzerKafkaProperties(
        @DefaultValue HubEvents hubEvents,
        @DefaultValue Snapshots snapshots) {

    public interface ConsumerSettings {
        String topic();

        Duration pollTimeout();

        Map<String, String> properties();

        default Properties toKafkaProperties() {
            Properties props = new Properties();
            if (properties() != null) {
                props.putAll(properties());
            }
            return props;
        }
    }

    public record HubEvents(
            @DefaultValue("telemetry.hubs.v1") String topic,
            @DefaultValue("1000ms") Duration pollTimeout,
            @DefaultValue Map<String, String> properties) implements ConsumerSettings {
    }

    public record Snapshots(
            @DefaultValue("telemetry.snapshots.v1") String topic,
            @DefaultValue("100ms") Duration pollTimeout,
            @DefaultValue Map<String, String> properties) implements ConsumerSettings {
    }
}
