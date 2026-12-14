package ru.yandex.practicum.analyzer.handler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.avro.specific.SpecificRecordBase;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.analyzer.repository.ScenarioRepository;
import ru.yandex.practicum.kafka.telemetry.event.HubEventAvro;
import ru.yandex.practicum.kafka.telemetry.event.ScenarioRemovedEventAvro;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScenarioRemovedEventHandler implements HubEventHandler {

    private final ScenarioRepository scenarioRepository;

    @Override
    public Class<? extends SpecificRecordBase> getPayloadType() {
        return ScenarioRemovedEventAvro.class;
    }

    @Override
    @Transactional
    public void handle(HubEventAvro event) {
        String name = ((ScenarioRemovedEventAvro) event.getPayload()).getName();
        scenarioRepository.findByHubIdAndName(event.getHubId(), name)
                .ifPresentOrElse(scenario -> {
                    scenarioRepository.delete(scenario);
                    log.info("Хаб {}: удалён сценарий '{}'", event.getHubId(), name);
                }, () -> log.debug("Хаб {}: сценарий '{}' уже удалён", event.getHubId(), name));
    }
}
