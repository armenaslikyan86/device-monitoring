package dev.monitoring.domain;

import java.math.BigDecimal;

public enum Operator {
    GREATER_THAN, LESS_THAN, EQUALS;

    public boolean matches(BigDecimal value, BigDecimal threshold) {
        int comparison = value.compareTo(threshold);
        return switch (this) {
            case GREATER_THAN -> comparison > 0;
            case LESS_THAN -> comparison < 0;
            case EQUALS -> comparison == 0;
        };
    }
}
