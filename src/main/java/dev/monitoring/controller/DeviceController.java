package dev.monitoring.controller;

import java.util.List;
import java.util.UUID;

import dev.monitoring.dto.DeviceRequest;
import dev.monitoring.dto.DeviceResponse;
import dev.monitoring.dto.RegistrationResponse;
import dev.monitoring.service.DeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Devices")
@RestController
@RequestMapping("/api/devices")
class DeviceController {
    private final DeviceService devices;

    DeviceController(DeviceService devices) {
        this.devices = devices;
    }

    @Operation(summary = "Register a device and return its token once")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RegistrationResponse register(@Valid @RequestBody DeviceRequest details) {
        var registration = devices.register(details.toDetails());
        return new RegistrationResponse(DeviceResponse.from(registration.device()), registration.deviceToken());
    }

    @Operation(summary = "List devices")
    @GetMapping
    List<DeviceResponse> list(@RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
                              @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return devices.list(limit, offset).stream().map(DeviceResponse::from).toList();
    }

    @Operation(summary = "View a device")
    @GetMapping("/{id}")
    DeviceResponse get(@PathVariable UUID id) {
        return DeviceResponse.from(devices.get(id));
    }

    @Operation(summary = "Replace device details")
    @PutMapping("/{id}")
    DeviceResponse update(@PathVariable UUID id, @Valid @RequestBody DeviceRequest details) {
        return DeviceResponse.from(devices.update(id, details.toDetails()));
    }

    @Operation(summary = "Deactivate a device and close its alerts")
    @PostMapping("/{id}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable UUID id) {
        devices.deactivate(id);
    }
}
