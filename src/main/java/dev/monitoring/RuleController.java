package dev.monitoring;

import java.util.List;
import java.util.UUID;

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

@RestController
@RequestMapping("/api/devices/{deviceId}/rules")
class RuleController {
    private final Rules rules;

    RuleController(Rules rules) {
        this.rules = rules;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Rules.Rule create(@PathVariable UUID deviceId, @Valid @RequestBody Rules.Definition rule) {
        return rules.create(deviceId, rule);
    }

    @GetMapping
    List<Rules.Rule> list(@PathVariable UUID deviceId,
                          @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
                          @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return rules.list(deviceId, limit, offset);
    }

    @GetMapping("/{id}")
    Rules.Rule get(@PathVariable UUID deviceId, @PathVariable UUID id) {
        return rules.get(deviceId, id);
    }

    @PutMapping("/{id}")
    Rules.Rule update(@PathVariable UUID deviceId, @PathVariable UUID id,
                      @Valid @RequestBody Rules.Definition rule) {
        return rules.update(deviceId, id, rule);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID deviceId, @PathVariable UUID id) {
        rules.delete(deviceId, id);
    }
}
