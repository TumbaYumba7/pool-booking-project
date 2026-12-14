package ru.mirea.practice.pool.domain;

import java.util.Optional;

public record OperationResult<T>(boolean success, String code, String message, Optional<T> value) {
    public OperationResult {
        if (code == null || message == null || value == null) throw new IllegalArgumentException("result fields are required");
    }
    public static <T> OperationResult<T> ok(T value, String message) {
        return new OperationResult<>(true, "OK", message, Optional.of(value));
    }
    public static <T> OperationResult<T> fail(String code, String message) {
        return new OperationResult<>(false, code, message, Optional.empty());
    }
}
