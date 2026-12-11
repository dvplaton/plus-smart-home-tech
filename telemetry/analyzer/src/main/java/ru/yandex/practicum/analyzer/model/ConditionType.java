package ru.yandex.practicum.analyzer.model;

import ru.yandex.practicum.kafka.telemetry.event.ClimateSensorAvro;
import ru.yandex.practicum.kafka.telemetry.event.ConditionTypeAvro;
import ru.yandex.practicum.kafka.telemetry.event.LightSensorAvro;
import ru.yandex.practicum.kafka.telemetry.event.MotionSensorAvro;
import ru.yandex.practicum.kafka.telemetry.event.SwitchSensorAvro;
import ru.yandex.practicum.kafka.telemetry.event.TemperatureSensorAvro;

import java.util.Optional;

public enum ConditionType {

    MOTION {
        @Override
        public Optional<Integer> extractValue(Object data) {
            return data instanceof MotionSensorAvro m ? Optional.of(toInt(m.getMotion())) : Optional.empty();
        }
    },
    LUMINOSITY {
        @Override
        public Optional<Integer> extractValue(Object data) {
            return data instanceof LightSensorAvro l ? Optional.of(l.getLuminosity()) : Optional.empty();
        }
    },
    SWITCH {
        @Override
        public Optional<Integer> extractValue(Object data) {
            return data instanceof SwitchSensorAvro s ? Optional.of(toInt(s.getState())) : Optional.empty();
        }
    },
    TEMPERATURE {
        @Override
        public Optional<Integer> extractValue(Object data) {
            return switch (data) {
                case ClimateSensorAvro c -> Optional.of(c.getTemperatureC());
                case TemperatureSensorAvro t -> Optional.of(t.getTemperatureC());
                default -> Optional.empty();
            };
        }
    },
    CO2LEVEL {
        @Override
        public Optional<Integer> extractValue(Object data) {
            return data instanceof ClimateSensorAvro c ? Optional.of(c.getCo2Level()) : Optional.empty();
        }
    },
    HUMIDITY {
        @Override
        public Optional<Integer> extractValue(Object data) {
            return data instanceof ClimateSensorAvro c ? Optional.of(c.getHumidity()) : Optional.empty();
        }
    };

    public abstract Optional<Integer> extractValue(Object sensorData);

    public static ConditionType from(ConditionTypeAvro avro) {
        return valueOf(avro.name());
    }

    private static int toInt(boolean value) {
        return value ? 1 : 0;
    }
}
