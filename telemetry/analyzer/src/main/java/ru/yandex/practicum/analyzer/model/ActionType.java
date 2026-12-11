package ru.yandex.practicum.analyzer.model;

import ru.yandex.practicum.grpc.telemetry.event.ActionTypeProto;
import ru.yandex.practicum.kafka.telemetry.event.ActionTypeAvro;

public enum ActionType {
    ACTIVATE,
    DEACTIVATE,
    INVERSE,
    SET_VALUE;

    public static ActionType from(ActionTypeAvro avro) {
        return valueOf(avro.name());
    }

    public ActionTypeProto toProto() {
        return ActionTypeProto.valueOf(name());
    }
}
