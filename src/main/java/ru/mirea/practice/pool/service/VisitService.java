package ru.mirea.practice.pool.service;

import ru.mirea.practice.pool.domain.OperationResult;
import ru.mirea.practice.pool.domain.Visit;
import ru.mirea.practice.pool.port.PoolRepository;

public final class VisitService {
    private final PoolRepository repository;

    public VisitService(PoolRepository repository) { this.repository = repository; }

    public OperationResult<Visit> register(long bookingId, boolean admitted) {
        if (bookingId <= 0)
            return OperationResult.fail("INVALID_ID", "Идентификатор записи должен быть положительным.");
        return repository.registerVisit(bookingId, admitted);
    }
}
