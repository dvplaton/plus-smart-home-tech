package ru.yandex.practicum.analyzer.service;

import com.google.protobuf.Timestamp;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.analyzer.model.Action;
import ru.yandex.practicum.analyzer.model.Scenario;
import ru.yandex.practicum.analyzer.repository.ScenarioRepository;
import ru.yandex.practicum.grpc.telemetry.event.DeviceActionProto;
import ru.yandex.practicum.grpc.telemetry.event.DeviceActionRequest;
import ru.yandex.practicum.kafka.telemetry.event.SensorStateAvro;
import ru.yandex.practicum.kafka.telemetry.event.SensorsSnapshotAvro;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class ScenarioAnalyzer {

    private final ScenarioRepository scenarioRepository;

    @Transactional(readOnly = true)
    public List<DeviceActionRequest> analyze(SensorsSnapshotAvro snapshot) {
        Map<String, SensorStateAvro> states = snapshot.getSensorsState();
        Timestamp now = toTimestamp(Instant.now());

        return scenarioRepository.findByHubId(snapshot.getHubId()).stream()
                .filter(scenario -> isTriggered(scenario, states))
                .flatMap(scenario -> toRequests(scenario, now))
                .toList();
    }

    private boolean isTriggered(Scenario scenario, Map<String, SensorStateAvro> states) {
        return !scenario.getConditions().isEmpty()
                && scenario.getConditions().entrySet().stream()
                .allMatch(entry -> {
                    SensorStateAvro state = states.get(entry.getKey());
                    return state != null && entry.getValue().isSatisfiedBy(state.getData());
                });
    }

    private Stream<DeviceActionRequest> toRequests(Scenario scenario, Timestamp timestamp) {
        return scenario.getActions().entrySet().stream()
                .map(entry -> DeviceActionRequest.newBuilder()
                        .setHubId(scenario.getHubId())
                        .setScenarioName(scenario.getName())
                        .setAction(toProto(entry.getKey(), entry.getValue()))
                        .setTimestamp(timestamp)
                        .build());
    }

    private DeviceActionProto toProto(String sensorId, Action action) {
        DeviceActionProto.Builder builder = DeviceActionProto.newBuilder()
                .setSensorId(sensorId)
                .setType(action.getType().toProto());
        if (action.getValue() != null) {
            builder.setValue(action.getValue());
        }
        return builder.build();
    }

    private static Timestamp toTimestamp(Instant instant) {
        return Timestamp.newBuilder()
                .setSeconds(instant.getEpochSecond())
                .setNanos(instant.getNano())
                .build();
    }
}
