package com.healthvision.shared.error;

/** One invalid input. The rejected value is deliberately omitted: it may be sensitive. */
public record FieldViolation(String field, String message) {
}
