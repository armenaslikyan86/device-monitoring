package dev.monitoring;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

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

@RestController
@RequestMapping("/api")
class MonitoringController {
    private final Monitoring monitoring;

    MonitoringController(Monitoring monitoring) {
        this.monitoring = monitoring;
    }

    @PostMapping("/metrics")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void record(Principal device, @Valid @RequestBody Monitoring.Metric metric) {
        monitoring.record(UUID.fromString(device.getName()), metric);
    }

    @GetMapping("/devices/{deviceId}/metrics")
    List<Monitoring.Metric> metrics(@PathVariable UUID deviceId,
                                    @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
                                    @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return monitoring.metrics(deviceId, limit, offset);
    }

    @GetMapping("/alerts")
    List<Monitoring.Alert> alerts(@RequestParam(required = false) UUID deviceId,
                                  @RequestParam(required = false) Monitoring.Status status,
                                  @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
                                  @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return monitoring.alerts(deviceId, status, limit, offset);
    }
}
