package dev.monitoring.dto;

import java.util.Map;
import java.util.UUID;

import dev.monitoring.domain.Device;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Device")
public record DeviceResponse(UUID id, String name, String type, String location,
                             Map<String, Object> attributes, Device.Status status) {
    public static DeviceResponse from(Device device) {
        return new DeviceResponse(device.id(), device.name(), device.type(), device.location(),
                device.attributes(), device.status());
    }
}
