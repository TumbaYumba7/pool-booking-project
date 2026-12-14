package ru.mirea.practice.pool.domain;

import java.time.Instant;

public record Booking(long id, long clientId, long sessionId, BookingStatus status, Instant createdAt) {
    public Booking {
        if (id <= 0 || clientId <= 0 || sessionId <= 0) throw new IllegalArgumentException("identifiers must be positive");
        if (status == null || createdAt == null) throw new IllegalArgumentException("status and createdAt are required");
    }
    public Booking withStatus(BookingStatus newStatus) {
        return new Booking(id, clientId, sessionId, newStatus, createdAt);
    }
}
