package ru.yandex.practicum.service.handler;

import com.google.protobuf.Timestamp;

import java.time.Instant;

public final class ProtoTimestamps {

    private ProtoTimestamps() {
    }

    public static Instant toInstant(Timestamp timestamp) {
        if (timestamp == null) {
            return Instant.now();
        }
        return Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos());
    }
}
