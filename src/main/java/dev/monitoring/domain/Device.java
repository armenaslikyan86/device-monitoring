package dev.monitoring.domain;

import java.util.Map;
import java.util.UUID;

public record Device(UUID id, String name, String type, String location, Map<String, Object> attributes, Status status) {
    public enum Status { ACTIVE, INACTIVE }
}
