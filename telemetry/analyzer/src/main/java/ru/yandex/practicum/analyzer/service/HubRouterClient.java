package ru.yandex.practicum.analyzer.service;

import io.grpc.StatusRuntimeException;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.stereotype.Service;
import ru.yandex.practicum.grpc.telemetry.event.DeviceActionRequest;
import ru.yandex.practicum.grpc.telemetry.hubrouter.HubRouterControllerGrpc.HubRouterControllerBlockingStub;

@Slf4j
@Service
public class HubRouterClient {

    private final HubRouterControllerBlockingStub hubRouterClient;

    public HubRouterClient(@GrpcClient("hub-router") HubRouterControllerBlockingStub hubRouterClient) {
        this.hubRouterClient = hubRouterClient;
    }

    public void send(DeviceActionRequest request) {
        try {
            hubRouterClient.handleDeviceAction(request);
            log.info("Хаб {}: сценарий '{}' -> {} {}",
                    request.getHubId(), request.getScenarioName(),
                    request.getAction().getType(), request.getAction().getSensorId());
        } catch (StatusRuntimeException e) {
            log.error("Не удалось отправить команду хабу {} (сценарий '{}'): {}",
                    request.getHubId(), request.getScenarioName(), e.getStatus(), e);
        }
    }
}
