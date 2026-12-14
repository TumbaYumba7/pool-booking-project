package ru.mirea.practice.pool.adapter;

import ru.mirea.practice.pool.domain.*;
import ru.mirea.practice.pool.port.PoolRepository;

import java.sql.*;

public final class JdbcPoolRepository implements PoolRepository {
    private static final String OCCUPIED_STATUSES = "status IN ('confirmed', 'attended')";

    private final String url;
    private final String user;
    private final String password;

    public JdbcPoolRepository(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    @Override
    public OperationResult<Booking> createBooking(long clientId, long sessionId) {
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try {
                Boolean active = null;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT active FROM client WHERE client_id = ? FOR SHARE")) {
                    query.setLong(1, clientId);
                    try (ResultSet rs = query.executeQuery()) { if (rs.next()) active = rs.getBoolean(1); }
                }
                if (active == null || !active)
                    return rollback(connection, "CLIENT_UNAVAILABLE", "Клиент не найден или неактивен.");

                String sessionStatus = null;
                int capacity = 0;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT status, capacity FROM training_session WHERE session_id = ? FOR UPDATE")) {
                    query.setLong(1, sessionId);
                    try (ResultSet rs = query.executeQuery()) {
                        if (rs.next()) { sessionStatus = rs.getString("status"); capacity = rs.getInt("capacity"); }
                    }
                }
                if (sessionStatus == null || !sessionStatus.equals("open"))
                    return rollback(connection, "SESSION_UNAVAILABLE", "Занятие не найдено или закрыто для записи.");

                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT EXISTS (SELECT 1 FROM booking WHERE client_id = ? AND session_id = ? AND "
                                + OCCUPIED_STATUSES + ")")) {
                    query.setLong(1, clientId);
                    query.setLong(2, sessionId);
                    try (ResultSet rs = query.executeQuery()) {
                        rs.next();
                        if (rs.getBoolean(1))
                            return rollback(connection, "DUPLICATE_BOOKING", "Клиент уже записан на это занятие или посетил его.");
                    }
                }
                long occupied;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT COUNT(*) FROM booking WHERE session_id = ? AND " + OCCUPIED_STATUSES)) {
                    query.setLong(1, sessionId);
                    try (ResultSet rs = query.executeQuery()) { rs.next(); occupied = rs.getLong(1); }
                }
                if (occupied >= capacity)
                    return rollback(connection, "SESSION_FULL", "Свободных мест нет.");

                long bookingId;
                java.time.Instant createdAt;
                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO booking(client_id, session_id, status, payment_status) " +
                                "VALUES (?, ?, 'confirmed', 'pending') " +
                                "ON CONFLICT (client_id, session_id) WHERE " + OCCUPIED_STATUSES +
                                " DO NOTHING RETURNING booking_id, created_at")) {
                    insert.setLong(1, clientId);
                    insert.setLong(2, sessionId);
                    try (ResultSet rs = insert.executeQuery()) {
                        if (!rs.next())
                            return rollback(connection, "DUPLICATE_BOOKING", "Клиент уже записан на это занятие или посетил его.");
                        bookingId = rs.getLong(1);
                        createdAt = rs.getTimestamp(2).toInstant();
                    }
                }
                connection.commit();
                return OperationResult.ok(new Booking(bookingId, clientId, sessionId, BookingStatus.CONFIRMED, createdAt), "Запись подтверждена.");
            } catch (SQLException ex) {
                rollbackQuietly(connection);
                return OperationResult.fail("DATABASE_ERROR", "Не удалось сохранить запись в базе данных.");
            }
        } catch (SQLException ex) {
            return OperationResult.fail("DATABASE_ERROR", "Не удалось подключиться к базе данных.");
        }
    }

    @Override
    public OperationResult<Visit> registerVisit(long bookingId, boolean admitted) {
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try {
                String status = null;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT status FROM booking WHERE booking_id = ? FOR UPDATE")) {
                    query.setLong(1, bookingId);
                    try (ResultSet rs = query.executeQuery()) { if (rs.next()) status = rs.getString(1); }
                }
                if (status != null) {
                    try (PreparedStatement query = connection.prepareStatement(
                            "SELECT EXISTS (SELECT 1 FROM visit WHERE booking_id = ?)")) {
                        query.setLong(1, bookingId);
                        try (ResultSet rs = query.executeQuery()) {
                            rs.next();
                            if (rs.getBoolean(1))
                                return rollback(connection, "VISIT_ALREADY_RECORDED", "Результат посещения уже сохранён.");
                        }
                    }
                }
                if (!"confirmed".equals(status))
                    return rollback(connection, "BOOKING_NOT_CONFIRMED", "Подтверждённая запись не найдена.");

                VisitResult result = admitted ? VisitResult.ATTENDED : VisitResult.NOT_ADMITTED;
                String newStatus = admitted ? "attended" : "not_admitted";
                long visitId;
                java.time.Instant recordedAt;
                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO visit(booking_id, result) VALUES (?, ?) " +
                                "ON CONFLICT (booking_id) DO NOTHING RETURNING visit_id, recorded_at")) {
                    insert.setLong(1, bookingId);
                    insert.setString(2, newStatus);
                    try (ResultSet rs = insert.executeQuery()) {
                        if (!rs.next())
                            return rollback(connection, "VISIT_ALREADY_RECORDED", "Результат посещения уже сохранён.");
                        visitId = rs.getLong(1);
                        recordedAt = rs.getTimestamp(2).toInstant();
                    }
                }
                try (PreparedStatement update = connection.prepareStatement(
                        "UPDATE booking SET status = ? WHERE booking_id = ?")) {
                    update.setString(1, newStatus);
                    update.setLong(2, bookingId);
                    update.executeUpdate();
                }
                connection.commit();
                String message = admitted ? "Посещение зафиксировано." : "Отказ в допуске зафиксирован.";
                return OperationResult.ok(new Visit(visitId, bookingId, result, recordedAt), message);
            } catch (SQLException ex) {
                rollbackQuietly(connection);
                return OperationResult.fail("DATABASE_ERROR", "Не удалось сохранить результат посещения.");
            }
        } catch (SQLException ex) {
            return OperationResult.fail("DATABASE_ERROR", "Не удалось подключиться к базе данных.");
        }
    }

    // A single statement gives all totals the same snapshot of the schedule.
    public OperationResult<java.util.List<SessionSummary>> sessionReport() {
        String sql = """
                SELECT s.service_id, s.name, t.session_id, t.starts_at, t.status, t.capacity,
                       COUNT(*) FILTER (WHERE b.status IN ('confirmed', 'attended')) AS occupied,
                       COUNT(*) FILTER (WHERE b.status = 'attended') AS attended,
                       COUNT(*) FILTER (WHERE b.status = 'not_admitted') AS refused,
                       SUM(COUNT(b.booking_id) FILTER (WHERE b.status <> 'cancelled'
                           AND t.status <> 'cancelled')) OVER (PARTITION BY s.service_id) AS demand
                FROM training_session t
                JOIN service s USING (service_id)
                LEFT JOIN booking b USING (session_id)
                GROUP BY s.service_id, t.session_id
                ORDER BY s.service_id, t.starts_at, t.session_id
                """;
        try (var connection = connect(); var stmt = connection.prepareStatement(sql);
             var rs = stmt.executeQuery()) {
            var rows = new java.util.ArrayList<SessionSummary>();
            while (rs.next()) {
                rows.add(new SessionSummary(rs.getLong("service_id"), rs.getString("name"),
                        rs.getLong("session_id"), rs.getTimestamp("starts_at").toInstant(),
                        rs.getString("status"), rs.getInt("capacity"), rs.getLong("occupied"),
                        rs.getLong("attended"), rs.getLong("refused"), rs.getLong("demand")));
            }
            return OperationResult.ok(java.util.List.copyOf(rows), "Сводка сформирована.");
        } catch (SQLException ex) {
            return OperationResult.fail("DATABASE_ERROR", "Не удалось получить сводку по занятиям.");
        }
    }

    private static <T> OperationResult<T> rollback(Connection connection, String code, String message) throws SQLException {
        connection.rollback();
        return OperationResult.fail(code, message);
    }

    private static void rollbackQuietly(Connection connection) {
        try { connection.rollback(); } catch (SQLException ignored) { /* connection will close */ }
    }
}
