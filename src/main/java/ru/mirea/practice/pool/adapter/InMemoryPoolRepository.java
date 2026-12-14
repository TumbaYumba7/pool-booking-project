package ru.mirea.practice.pool.adapter;

import ru.mirea.practice.pool.domain.*;
import ru.mirea.practice.pool.port.PoolRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public final class InMemoryPoolRepository implements PoolRepository {
    private final Map<Long, Client> clients = new LinkedHashMap<>();
    private final Map<Long, TrainingSession> sessions = new LinkedHashMap<>();
    private final Map<Long, Booking> bookings = new LinkedHashMap<>();
    private final Map<Long, Visit> visitsByBooking = new LinkedHashMap<>();
    private long nextBookingId = 1;
    private long nextVisitId = 1;

    public InMemoryPoolRepository(Collection<Client> clients, Collection<TrainingSession> sessions) {
        clients.forEach(item -> this.clients.put(item.id(), item));
        sessions.forEach(item -> this.sessions.put(item.id(), item));
    }

    @Override
    public synchronized OperationResult<Booking> createBooking(long clientId, long sessionId) {
        Client client = clients.get(clientId);
        if (client == null || !client.active())
            return OperationResult.fail("CLIENT_UNAVAILABLE", "Клиент не найден или неактивен.");
        TrainingSession session = sessions.get(sessionId);
        if (session == null || !session.open())
            return OperationResult.fail("SESSION_UNAVAILABLE", "Занятие не найдено или закрыто для записи.");
        long occupied = 0;
        for (Booking row : bookings.values()) {
            if (row.sessionId() == sessionId && row.status().occupiesSeat()) {
                if (row.clientId() == clientId)
                    return OperationResult.fail("DUPLICATE_BOOKING", "Клиент уже записан на это занятие или посетил его.");
                occupied++;
            }
        }
        if (occupied >= session.capacity()) return OperationResult.fail("SESSION_FULL", "Свободных мест нет.");
        Booking booking = new Booking(nextBookingId++, clientId, sessionId, BookingStatus.CONFIRMED, Instant.now());
        bookings.put(booking.id(), booking);
        return OperationResult.ok(booking, "Запись подтверждена.");
    }

    @Override
    public synchronized OperationResult<Visit> registerVisit(long bookingId, boolean admitted) {
        Booking booking = bookings.get(bookingId);
        if (visitsByBooking.containsKey(bookingId))
            return OperationResult.fail("VISIT_ALREADY_RECORDED", "Результат посещения уже сохранён.");
        if (booking == null || booking.status() != BookingStatus.CONFIRMED)
            return OperationResult.fail("BOOKING_NOT_CONFIRMED", "Подтверждённая запись не найдена.");
        VisitResult result = admitted ? VisitResult.ATTENDED : VisitResult.NOT_ADMITTED;
        Visit visit = new Visit(nextVisitId++, bookingId, result, Instant.now());
        visitsByBooking.put(bookingId, visit);
        BookingStatus status = admitted ? BookingStatus.ATTENDED : BookingStatus.NOT_ADMITTED;
        bookings.put(bookingId, booking.withStatus(status));
        return OperationResult.ok(visit, admitted ? "Посещение зафиксировано." : "Отказ в допуске зафиксирован.");
    }
}
