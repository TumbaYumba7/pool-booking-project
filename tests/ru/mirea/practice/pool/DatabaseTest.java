package ru.mirea.practice.pool;

import ru.mirea.practice.pool.adapter.JdbcPoolRepository;
import ru.mirea.practice.pool.domain.*;
import ru.mirea.practice.pool.service.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

public final class DatabaseTest {
    private static int passed;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        System.out.println("D" + (++passed) + " PASS: " + name);
    }
    private static String script(String file) throws Exception {
        return Files.readString(Path.of(file));
    }
    private static void expectSql(Statement st, String sql, String state, String name) throws SQLException {
        try {
            st.executeUpdate(sql);
            throw new AssertionError("Unexpected success: " + name);
        } catch (SQLException ex) {
            if (!state.equals(ex.getSQLState())) throw ex;
            check(true, name + " SQLSTATE=" + state);
        }
    }
    private static SessionSummary summary(JdbcPoolRepository db, long id) {
        return db.sessionReport().value().orElseThrow().stream()
                .filter(row -> row.sessionId() == id).findFirst().orElseThrow();
    }
    private static long count(Statement st, String sql) throws SQLException {
        try (var rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
    public static void main(String[] args) throws Exception {
        String url = Objects.requireNonNull(System.getenv("POOL_JDBC_URL"), "Set POOL_JDBC_URL");
        if (url.contains("?")) throw new IllegalArgumentException("Use a JDBC URL without query parameters");
        String user = System.getenv("POOL_DB_USER"), password = System.getenv("POOL_DB_PASSWORD");
        String schema = "practice_" + UUID.randomUUID().toString().replace("-", "");
        try (var c = DriverManager.getConnection(url, user, password); var st = c.createStatement()) {
            System.out.println("PostgreSQL " + c.getMetaData().getDatabaseProductVersion());
            st.execute("CREATE SCHEMA " + schema);
            try {
                st.execute("SET search_path TO " + schema);
                st.execute(script("db/01_schema.sql"));
                st.execute(script("db/02_demo_data.sql"));
                var db = new JdbcPoolRepository(url + "?currentSchema=" + schema, user, password);
                exercise(db, st);
                // D16 uses a fresh schema so the upgrade exercises the old constraints.
                String legacy = schema + "_old";
                st.execute("CREATE SCHEMA " + legacy);
                try {
                    st.execute("SET search_path TO " + legacy);
                    st.execute(script("tests/legacy/01_schema.sql"));
                    st.execute(script("tests/legacy/02_demo_data.sql"));
                    st.execute(script("db/migrations/01_consistent_booking.sql"));
                    var upgraded = new JdbcPoolRepository(url + "?currentSchema=" + legacy, user, password);
                    var id = upgraded.createBooking(1,10).value().orElseThrow().id();
                    check(upgraded.registerVisit(id,true).success() &&
                            upgraded.createBooking(1,10).code().equals("DUPLICATE_BOOKING") &&
                            count(st,"INSERT INTO client(full_name) VALUES ('Test') RETURNING client_id")==2 &&
                            summary(upgraded,10).attended()==1, "migration: id=2, attended=1, duplicate rejected");
                } finally {
                    st.execute("ROLLBACK");
                    st.execute("DROP SCHEMA " + legacy + " CASCADE");
                }
            } finally {
                st.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
        System.out.println("PostgreSQL PASS: " + passed);
    }
    private static void exercise(JdbcPoolRepository db, Statement st) throws Exception {
        var book = new BookingService(db);
        var visit = new VisitService(db);
        var empty = summary(db, 10);
        check(empty.available() == 2 && empty.occupied() == 0 && empty.demand() == 0, "empty session: 0/2");
        var first = book.create(1,10).value().orElseThrow();
        check(first.id() == 1 && summary(db,10).occupied() == 1 && summary(db,10).attended() == 0,
                "book 1 10 -> id=1, 1/2 occupied, 0 attended");
        check(visit.register(first.id(),true).success() && count(st, """
                SELECT COUNT(*) FROM booking b JOIN visit v USING (booking_id)
                WHERE b.booking_id=1 AND b.status='attended' AND v.result='attended'
                """) == 1, "fresh connection: booking=attended, visit=attended");
        check(book.create(1,10).code().equals("DUPLICATE_BOOKING"), "DUPLICATE_BOOKING after attendance");
        check(visit.register(1,false).code().equals("VISIT_ALREADY_RECORDED") && summary(db,10).attended()==1,
                "VISIT_ALREADY_RECORDED, original result retained");
        var second = book.create(2,10).value().orElseThrow();
        check(book.create(3,10).code().equals("SESSION_FULL") && summary(db,10).available()==0, "2/2 -> SESSION_FULL");
        visit.register(second.id(),false).value().orElseThrow();
        var after = summary(db,10);
        check(after.available()==1 && after.refused()==1 && after.attended()==1 && after.demand()==2,
                "refusal: 1/2 occupied, 1 free, 1 attended, 1 refused, demand=2");
        check(book.create(3,10).success() && summary(db,10).occupied()==2, "third client takes released place");
        st.executeUpdate("INSERT INTO subscription(client_id,valid_from,valid_until,total_visits,status) VALUES (1,CURRENT_DATE,CURRENT_DATE,1,'active')");
        expectSql(st, "INSERT INTO booking(client_id,session_id,subscription_id,status) VALUES(2,10,1,'confirmed')",
                "23503", "subscription owner mismatch");
        expectSql(st, "INSERT INTO booking(client_id,session_id,status) VALUES(1,10,'confirmed')",
                "23505", "duplicate rejected by partial index");
        st.executeUpdate("""
                INSERT INTO training_session(service_id, employee_id, resource_id, starts_at, ends_at, capacity, status)
                SELECT service_id, employee_id, resource_id, ends_at, ends_at + interval '1 hour', 1, 'open'
                FROM training_session WHERE session_id=10
                """);
        var gate = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(2)) {
            var a = threads.submit(() -> {gate.await(); return book.create(2,11);});
            var b = threads.submit(() -> {gate.await(); return book.create(3,11);});
            gate.countDown();
            var codes = new HashSet<>(List.of(a.get(15,TimeUnit.SECONDS).code(),b.get(15,TimeUnit.SECONDS).code()));
            check(codes.equals(Set.of("OK","SESSION_FULL")) &&
                    count(st,"SELECT count(*) FROM booking WHERE session_id=11")==1, "race: OK + SESSION_FULL, one row");
        }
        check(summary(db,10).demand()==4 && summary(db,11).demand()==4, "service demand=4 across 2 sessions");
        st.executeUpdate("UPDATE training_session SET status='cancelled' WHERE session_id=11");
        check(summary(db,10).demand()==3 && summary(db,11).available()==0 &&
                book.create(1,11).code().equals("SESSION_UNAVAILABLE"), "cancelled session excluded, demand=3");
        long id = count(st, "SELECT booking_id FROM booking WHERE session_id=10 AND client_id=3");
        st.execute("ALTER TABLE booking ADD CONSTRAINT force_error CHECK (booking_id<>"+id+" OR status='confirmed')");
        check(visit.register(id,true).code().equals("DATABASE_ERROR") &&
                count(st,"SELECT count(*) FROM visit WHERE booking_id="+id)==0 &&
                count(st,"SELECT count(*) FROM booking WHERE status='confirmed' AND booking_id="+id)==1,
                "forced UPDATE error rolls back INSERT, booking stays confirmed");
        st.execute("ALTER TABLE booking DROP CONSTRAINT force_error");
        check(visit.register(id,true).success() && summary(db,10).attended()==2, "retry succeeds after rollback");
    }
}

