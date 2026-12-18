package dev.monitoring.domain;

import java.util.Map;
import java.util.UUID;

public record Device(UUID id, String name, String type, String location, Map<String, Object> attributes, Status status) {
    public enum Status { ACTIVE, INACTIVE }

    public record Details(String name, String type, String location, Map<String, Object> attributes) {
        public Device toDevice(UUID id, Status status) {
            return new Device(id, name, type, location, attributes, status);
        }
    }
}
