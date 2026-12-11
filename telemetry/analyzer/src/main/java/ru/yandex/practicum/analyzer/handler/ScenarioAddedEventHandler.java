package ru.yandex.practicum.analyzer.handler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.avro.specific.SpecificRecordBase;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.analyzer.model.Action;
import ru.yandex.practicum.analyzer.model.ActionType;
import ru.yandex.practicum.analyzer.model.Condition;
import ru.yandex.practicum.analyzer.model.ConditionOperation;
import ru.yandex.practicum.analyzer.model.ConditionType;
import ru.yandex.practicum.analyzer.model.Scenario;
import ru.yandex.practicum.analyzer.repository.ScenarioRepository;
import ru.yandex.practicum.analyzer.repository.SensorRepository;
import ru.yandex.practicum.kafka.telemetry.event.DeviceActionAvro;
import ru.yandex.practicum.kafka.telemetry.event.HubEventAvro;
import ru.yandex.practicum.kafka.telemetry.event.ScenarioAddedEventAvro;
import ru.yandex.practicum.kafka.telemetry.event.ScenarioConditionAvro;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScenarioAddedEventHandler implements HubEventHandler {

    private final ScenarioRepository scenarioRepository;
    private final SensorRepository sensorRepository;

    @Override
    public Class<? extends SpecificRecordBase> getPayloadType() {
        return ScenarioAddedEventAvro.class;
    }

    @Override
    @Transactional
    public void handle(HubEventAvro event) {
        String hubId = event.getHubId();
        ScenarioAddedEventAvro payload = (ScenarioAddedEventAvro) event.getPayload();

        Set<String> sensorIds = Stream.concat(
                        payload.getConditions().stream().map(ScenarioConditionAvro::getSensorId),
                        payload.getActions().stream().map(DeviceActionAvro::getSensorId))
                .collect(Collectors.toSet());

        if (sensorRepository.countByIdInAndHubId(sensorIds, hubId) != sensorIds.size()) {
            log.warn("Хаб {}: сценарий '{}' пропущен — не все устройства {} зарегистрированы в хабе",
                    hubId, payload.getName(), sensorIds);
            return;
        }

        Map<String, Condition> conditions = payload.getConditions().stream()
                .collect(Collectors.toMap(ScenarioConditionAvro::getSensorId, this::toCondition, (a, b) -> b));
        Map<String, Action> actions = payload.getActions().stream()
                .collect(Collectors.toMap(DeviceActionAvro::getSensorId, this::toAction, (a, b) -> b));

        Scenario scenario = scenarioRepository.findByHubIdAndName(hubId, payload.getName())
                .orElseGet(() -> new Scenario(hubId, payload.getName()));
        scenario.getConditions().clear();
        scenario.getConditions().putAll(conditions);
        scenario.getActions().clear();
        scenario.getActions().putAll(actions);

        if (scenario.getId() == null) {
            scenarioRepository.save(scenario);
        }
        log.info("Хаб {}: сохранён сценарий '{}' ({} условий, {} действий)",
                hubId, payload.getName(), conditions.size(), actions.size());
    }

    private Condition toCondition(ScenarioConditionAvro avro) {
        return new Condition(
                ConditionType.from(avro.getType()),
                ConditionOperation.from(avro.getOperation()),
                toInteger(avro.getValue()));
    }

    private Action toAction(DeviceActionAvro avro) {
        return new Action(ActionType.from(avro.getType()), avro.getValue());
    }

    private Integer toInteger(Object value) {
        return switch (value) {
            case null -> null;
            case Integer i -> i;
            case Boolean b -> b ? 1 : 0;
            default -> throw new IllegalArgumentException("Неподдерживаемое значение условия: " + value);
        };
    }
}
