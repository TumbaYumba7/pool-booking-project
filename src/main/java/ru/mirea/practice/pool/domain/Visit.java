package ru.mirea.practice.pool.domain;

import java.time.Instant;

public record Visit(long id, long bookingId, VisitResult result, Instant recordedAt) {
    public Visit {
        if (id <= 0 || bookingId <= 0) throw new IllegalArgumentException("identifiers must be positive");
        if (result == null || recordedAt == null) throw new IllegalArgumentException("result and recordedAt are required");
    }
}
