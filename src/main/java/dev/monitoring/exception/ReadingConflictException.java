package dev.monitoring.exception;

public class ReadingConflictException extends RuntimeException {
    public ReadingConflictException(String message) {
        super(message);
    }
}
