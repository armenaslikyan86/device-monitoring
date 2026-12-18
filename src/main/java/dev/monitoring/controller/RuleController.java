package dev.monitoring.controller;

import java.util.List;
import java.util.UUID;

import dev.monitoring.dto.RuleRequest;
import dev.monitoring.dto.RuleResponse;
import dev.monitoring.service.RuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Alert rules")
@RestController
@RequestMapping("/api/devices/{deviceId}/rules")
class RuleController {
    private final RuleService rules;

    RuleController(RuleService rules) {
        this.rules = rules;
    }

    @Operation(summary = "Create an alert rule")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RuleResponse create(@PathVariable UUID deviceId, @Valid @RequestBody RuleRequest rule) {
        return RuleResponse.from(rules.create(deviceId, rule.toDefinition()));
    }

    @Operation(summary = "List rules for a device",
            description = "Returns an empty list if there are no rules and 404 if the device does not exist.")
    @GetMapping
    List<RuleResponse> list(@PathVariable UUID deviceId,
                            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
                            @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return rules.list(deviceId, limit, offset).stream().map(RuleResponse::from).toList();
    }

    @Operation(summary = "View a rule")
    @GetMapping("/{id}")
    RuleResponse get(@PathVariable UUID deviceId, @PathVariable UUID id) {
        return RuleResponse.from(rules.get(deviceId, id));
    }

    @Operation(summary = "Replace a rule or change its enabled flag")
    @PutMapping("/{id}")
    RuleResponse update(@PathVariable UUID deviceId, @PathVariable UUID id,
                        @Valid @RequestBody RuleRequest rule) {
        return RuleResponse.from(rules.update(deviceId, id, rule.toDefinition()));
    }

    @Operation(summary = "Delete a rule and preserve its alert history")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID deviceId, @PathVariable UUID id) {
        rules.delete(deviceId, id);
    }
}
