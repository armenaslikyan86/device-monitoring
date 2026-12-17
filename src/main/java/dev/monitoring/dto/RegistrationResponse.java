package dev.monitoring.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Registration")
public record RegistrationResponse(DeviceResponse device, String deviceToken) {
    @Override
    public String toString() {
        return "RegistrationResponse[deviceId=" + device.id() + "]";
    }
}
