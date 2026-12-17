package dev.monitoring.service;

import java.util.List;
import java.util.UUID;

import dev.monitoring.domain.Device;
import dev.monitoring.dto.DeviceRequest;
import dev.monitoring.dto.DeviceResponse;
import dev.monitoring.dto.RegistrationResponse;
import dev.monitoring.exception.ResourceNotFoundException;
import dev.monitoring.logging.AfterCommitLogger;
import dev.monitoring.repository.AlertRepository;
import dev.monitoring.repository.DeviceRepository;
import dev.monitoring.security.BearerTokens;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeviceService {
    private final DeviceRepository devices;
    private final AlertRepository alerts;

    public DeviceService(DeviceRepository devices, AlertRepository alerts) {
        this.devices = devices;
        this.alerts = alerts;
    }

    @Transactional
    public RegistrationResponse register(DeviceRequest request) {
        Device device = request.toDevice(UUID.randomUUID(), Device.Status.ACTIVE);
        String token = BearerTokens.generate();
        devices.insert(device, BearerTokens.hash(token));
        AfterCommitLogger.info("event=device_registered deviceId={}", device.id());
        return new RegistrationResponse(DeviceResponse.from(device), token);
    }

    public List<Device> list(int limit, int offset) {
        return devices.findAll(limit, offset);
    }

    public Device get(UUID id) {
        return devices.findById(id).orElseThrow(DeviceService::missingDevice);
    }

    @Transactional
    public Device update(UUID id, DeviceRequest request) {
        Device device = request.toDevice(id, lockStatus(id));
        devices.updateDetails(device);
        AfterCommitLogger.info("event=device_updated deviceId={}", id);
        return device;
    }

    @Transactional
    public void deactivate(UUID id) {
        if (lockStatus(id) == Device.Status.ACTIVE) {
            devices.deactivate(id);
            int closed = alerts.closeForDevice(id);
            AfterCommitLogger.info("event=device_deactivated deviceId={} alertsClosed={}", id, closed);
        }
    }

    Device.Status lockStatus(UUID id) {
        return devices.lockStatus(id).orElseThrow(DeviceService::missingDevice);
    }

    private static ResourceNotFoundException missingDevice() {
        return new ResourceNotFoundException("Device not found");
    }
}
