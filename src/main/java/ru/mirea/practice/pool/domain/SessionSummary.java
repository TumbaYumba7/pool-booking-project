package ru.mirea.practice.pool.domain;

import java.time.Instant;

public record SessionSummary(long serviceId, String service, long sessionId, Instant start,
                             String status, int capacity, long occupied, long attended,
                             long refused, long demand) {
    public long available() {
        return "open".equals(status) ? Math.max(0, capacity - occupied) : 0;
    }
}
