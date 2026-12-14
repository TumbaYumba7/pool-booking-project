package ru.mirea.practice.pool.port;

import ru.mirea.practice.pool.domain.Booking;
import ru.mirea.practice.pool.domain.OperationResult;
import ru.mirea.practice.pool.domain.Visit;

public interface PoolRepository {
    OperationResult<Booking> createBooking(long clientId, long sessionId);
    OperationResult<Visit> registerVisit(long bookingId, boolean admitted);
}
