package dev.monitoring.controller;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.monitoring.domain.Alert;
import dev.monitoring.domain.Metric;
import dev.monitoring.dto.AlertResponse;
import dev.monitoring.dto.MetricDto;
import dev.monitoring.service.MonitoringService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class MonitoringController {
    private final MonitoringService monitoring;

    MonitoringController(MonitoringService monitoring) {
        this.monitoring = monitoring;
    }

    @Operation(summary = "Submit a reading as the authenticated device", tags = "Metrics",
            security = @SecurityRequirement(name = "device"))
    @PostMapping("/metrics")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void record(Principal device, @Valid @RequestBody MetricDto metric) {
        Metric reading = metric.toMetric(UUID.fromString(device.getName()));
        if (reading.isTooFarAheadOf(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Timestamp exceeds server time by more than " + Metric.MAX_CLOCK_SKEW_SECONDS + " seconds");
        }
        monitoring.record(reading);
    }

    @Operation(summary = "View device readings, newest first", tags = "Metrics",
            description = "Returns an empty list if there are no readings and 404 if the device does not exist.")
    @GetMapping("/devices/{deviceId}/metrics")
    List<MetricDto> metrics(@PathVariable UUID deviceId,
                            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
                            @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return monitoring.metrics(deviceId, limit, offset).stream().map(MetricDto::from).toList();
    }

    @Operation(summary = "View alerts by device or status", tags = "Alerts")
    @GetMapping("/alerts")
    List<AlertResponse> alerts(@RequestParam(required = false) UUID deviceId,
                               @RequestParam(required = false) Alert.Status status,
                               @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
                               @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return monitoring.alerts(deviceId, status, limit, offset).stream().map(AlertResponse::from).toList();
    }
}
