package dev.monitoring.exception;

public class AttributesTooLargeException extends RuntimeException {
    public AttributesTooLargeException() {
        super("Attributes exceed 8192 characters");
    }
}
