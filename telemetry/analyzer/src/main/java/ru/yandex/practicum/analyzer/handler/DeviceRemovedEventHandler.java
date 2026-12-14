package ru.yandex.practicum.analyzer.handler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.avro.specific.SpecificRecordBase;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.analyzer.model.Scenario;
import ru.yandex.practicum.analyzer.repository.ScenarioRepository;
import ru.yandex.practicum.analyzer.repository.SensorRepository;
import ru.yandex.practicum.kafka.telemetry.event.DeviceRemovedEventAvro;
import ru.yandex.practicum.kafka.telemetry.event.HubEventAvro;

@Slf4j
@Component
@RequiredArgsConstructor
public class DeviceRemovedEventHandler implements HubEventHandler {

    private final SensorRepository sensorRepository;
    private final ScenarioRepository scenarioRepository;

    @Override
    public Class<? extends SpecificRecordBase> getPayloadType() {
        return DeviceRemovedEventAvro.class;
    }

    @Override
    @Transactional
    public void handle(HubEventAvro event) {
        String hubId = event.getHubId();
        String sensorId = ((DeviceRemovedEventAvro) event.getPayload()).getId();

        sensorRepository.findByIdAndHubId(sensorId, hubId).ifPresentOrElse(sensor -> {
            for (Scenario scenario : scenarioRepository.findByHubId(hubId)) {
                if (scenario.getConditions().containsKey(sensorId)) {
                    log.info("Хаб {}: удаляем сценарий '{}' — он зависит от удалённого датчика {}",
                            hubId, scenario.getName(), sensorId);
                    scenarioRepository.delete(scenario);
                } else if (scenario.getActions().remove(sensorId) != null && scenario.getActions().isEmpty()) {
                    log.info("Хаб {}: удаляем сценарий '{}' — в нём не осталось действий", hubId, scenario.getName());
                    scenarioRepository.delete(scenario);
                }
            }
            sensorRepository.delete(sensor);
            log.info("Хаб {}: удалено устройство {}", hubId, sensorId);
        }, () -> log.debug("Хаб {}: устройство {} уже удалено", hubId, sensorId));
    }
}
