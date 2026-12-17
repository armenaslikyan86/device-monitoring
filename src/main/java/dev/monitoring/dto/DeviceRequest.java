package dev.monitoring.dto;

import java.util.Map;
import java.util.UUID;

import dev.monitoring.domain.Device;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "Details", example = """
        {"name":"Warehouse-A Temp Sensor","type":"SENSOR","location":"Building 3","attributes":{"vendor":"Acme"}}
        """)
public record DeviceRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 50) String type,
        @NotBlank @Size(max = 200) String location,
        @Size(max = 50) Map<@NotBlank @Size(max = 80) String, Object> attributes) {

    public Device toDevice(UUID id, Device.Status status) {
        return new Device(id, name, type, location, attributes == null ? Map.of() : attributes, status);
    }
}
