package ru.yandex.practicum.analyzer.model;

import ru.yandex.practicum.kafka.telemetry.event.ConditionOperationAvro;

import java.util.function.BiPredicate;

public enum ConditionOperation {

    EQUALS((actual, expected) -> actual.intValue() == expected.intValue()),
    GREATER_THAN((actual, expected) -> actual > expected),
    LOWER_THAN((actual, expected) -> actual < expected);

    private final BiPredicate<Integer, Integer> predicate;

    ConditionOperation(BiPredicate<Integer, Integer> predicate) {
        this.predicate = predicate;
    }

    public boolean test(Integer actual, Integer expected) {
        return predicate.test(actual, expected);
    }

    public static ConditionOperation from(ConditionOperationAvro avro) {
        return valueOf(avro.name());
    }
}
