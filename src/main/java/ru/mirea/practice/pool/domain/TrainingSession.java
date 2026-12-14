package ru.mirea.practice.pool.domain;

public record TrainingSession(long id, long serviceId, long employeeId, long resourceId,
                              int capacity, boolean open) {
    public TrainingSession {
        if (id <= 0 || serviceId <= 0 || employeeId <= 0 || resourceId <= 0)
            throw new IllegalArgumentException("session references must be positive");
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be positive");
    }
}
