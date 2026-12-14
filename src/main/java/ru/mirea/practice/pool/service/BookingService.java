package ru.mirea.practice.pool.service;

import ru.mirea.practice.pool.domain.Booking;
import ru.mirea.practice.pool.domain.OperationResult;
import ru.mirea.practice.pool.port.PoolRepository;

public final class BookingService {
    private final PoolRepository repository;

    public BookingService(PoolRepository repository) { this.repository = repository; }

    public OperationResult<Booking> create(long clientId, long sessionId) {
        if (clientId <= 0 || sessionId <= 0)
            return OperationResult.fail("INVALID_ID", "Идентификаторы должны быть положительными.");
        return repository.createBooking(clientId, sessionId);
    }
}
