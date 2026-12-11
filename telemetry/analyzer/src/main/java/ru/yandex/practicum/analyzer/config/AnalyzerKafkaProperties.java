package ru.yandex.practicum.analyzer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;
import java.util.Properties;

@ConfigurationProperties("analyzer.kafka")
public record AnalyzerKafkaProperties(ConsumerSettings hubEvents,
                                      ConsumerSettings snapshots) {

    public record ConsumerSettings(String topic,
                                   Duration pollTimeout,
                                   Map<String, String> properties) {

        public Properties toKafkaProperties() {
            Properties props = new Properties();
            if (properties != null) {
                props.putAll(properties);
            }
            return props;
        }
    }
}
