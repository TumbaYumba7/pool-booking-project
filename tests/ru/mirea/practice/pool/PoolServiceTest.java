package ru.mirea.practice.pool;

import ru.mirea.practice.pool.adapter.InMemoryPoolRepository;
import ru.mirea.practice.pool.domain.*;
import ru.mirea.practice.pool.service.BookingService;
import ru.mirea.practice.pool.service.VisitService;

import java.util.List;

public final class PoolServiceTest {
    private static int passed;
    private PoolServiceTest() { }

    public static void main(String[] args) {
        run("booking succeeds", PoolServiceTest::bookingSucceeds);
        run("invalid identifiers are rejected", PoolServiceTest::invalidIdsRejected);
        run("inactive client is rejected", PoolServiceTest::inactiveClientRejected);
        run("missing client is rejected", PoolServiceTest::missingClientRejected);
        run("closed session is rejected", PoolServiceTest::closedSessionRejected);
        run("missing session is rejected", PoolServiceTest::missingSessionRejected);
        run("capacity is enforced", PoolServiceTest::capacityIsEnforced);
        run("duplicate active booking is rejected", PoolServiceTest::duplicateBookingRejected);
        run("attendance is recorded", PoolServiceTest::attendanceRecorded);
        run("refusal is recorded", PoolServiceTest::refusalIsRecorded);
        run("visit cannot be recorded twice", PoolServiceTest::duplicateVisitRejected);
        run("unconfirmed booking cannot be checked in", PoolServiceTest::unconfirmedBookingRejected);
        run("attendance keeps the place occupied", PoolServiceTest::attendanceKeepsPlaceOccupied);
        run("client cannot book the same session after attendance", PoolServiceTest::attendedBookingRejected);
        run("refusal makes the place available", PoolServiceTest::refusalReleasesPlace);
        run("refusal cannot be recorded twice", PoolServiceTest::duplicateRefusalRejected);
        System.out.println("Итог: пройдено сценариев — " + passed + ".");
    }

    private static InMemoryPoolRepository repo(int capacity, boolean active, boolean open) {
        return new InMemoryPoolRepository(
                List.of(new Client(1, "Тестовый клиент", active, "", "")),
                List.of(new TrainingSession(10, 1, 1, 1, capacity, open)));
    }
    private static void bookingSucceeds() {
        var result = new BookingService(repo(2, true, true)).create(1, 10);
        check(result.success() && result.value().orElseThrow().status() == BookingStatus.CONFIRMED, "Expected confirmed booking");
    }
    private static void invalidIdsRejected() {
        var repository = repo(2, true, true);
        var result = new BookingService(repository).create(0, 10);
        check(!result.success() && result.code().equals("INVALID_ID"), "Expected INVALID_ID");
        check(new VisitService(repository).register(-1, false).code().equals("INVALID_ID"),
                "Expected INVALID_ID when registering a visit");
    }
    private static void inactiveClientRejected() {
        var result = new BookingService(repo(2, false, true)).create(1, 10);
        check(!result.success() && result.code().equals("CLIENT_UNAVAILABLE"), "Expected CLIENT_UNAVAILABLE");
    }
    private static void missingClientRejected() {
        var result = new BookingService(repo(2, true, true)).create(99, 10);
        check(!result.success() && result.code().equals("CLIENT_UNAVAILABLE"), "Expected CLIENT_UNAVAILABLE");
    }
    private static void closedSessionRejected() {
        var result = new BookingService(repo(2, true, false)).create(1, 10);
        check(!result.success() && result.code().equals("SESSION_UNAVAILABLE"), "Expected SESSION_UNAVAILABLE");
    }
    private static void missingSessionRejected() {
        var result = new BookingService(repo(2, true, true)).create(1, 99);
        check(!result.success() && result.code().equals("SESSION_UNAVAILABLE"), "Expected SESSION_UNAVAILABLE");
    }
    private static void capacityIsEnforced() {
        var repository = new InMemoryPoolRepository(
                List.of(new Client(1, "Первый", true, "", ""), new Client(2, "Второй", true, "", "")),
                List.of(new TrainingSession(10, 1, 1, 1, 1, true)));
        check(repository.createBooking(1, 10).success(), "First booking should fit");
        var second = repository.createBooking(2, 10);
        check(!second.success() && second.code().equals("SESSION_FULL"), "Expected SESSION_FULL");
    }
    private static void duplicateBookingRejected() {
        var repository = repo(2, true, true);
        check(repository.createBooking(1, 10).success(), "First booking should succeed");
        var duplicate = repository.createBooking(1, 10);
        check(!duplicate.success() && duplicate.code().equals("DUPLICATE_BOOKING"), "Expected DUPLICATE_BOOKING");
    }
    private static void attendanceRecorded() {
        var repository = repo(2, true, true);
        var booking = repository.createBooking(1, 10).value().orElseThrow();
        var result = new VisitService(repository).register(booking.id(), true);
        check(result.success() && result.value().orElseThrow().result() == VisitResult.ATTENDED, "Expected attendance");
    }
    private static void refusalIsRecorded() {
        var repository = repo(2, true, true);
        var booking = repository.createBooking(1, 10).value().orElseThrow();
        var result = new VisitService(repository).register(booking.id(), false);
        check(result.success() && result.value().orElseThrow().result() == VisitResult.NOT_ADMITTED, "Expected refusal result");
    }
    private static void duplicateVisitRejected() {
        var repository = repo(2, true, true);
        var booking = repository.createBooking(1, 10).value().orElseThrow();
        check(repository.registerVisit(booking.id(), true).success(), "First visit should be recorded");
        var repeat = repository.registerVisit(booking.id(), true);
        check(!repeat.success() && repeat.code().equals("VISIT_ALREADY_RECORDED"), "Expected VISIT_ALREADY_RECORDED");
    }
    private static void unconfirmedBookingRejected() {
        var result = new VisitService(repo(2, true, true)).register(99, true);
        check(!result.success() && result.code().equals("BOOKING_NOT_CONFIRMED"), "Expected BOOKING_NOT_CONFIRMED");
    }

    private static void attendanceKeepsPlaceOccupied() {
        var repository = twoClientsOnePlace();
        var booking = repository.createBooking(1, 10).value().orElseThrow();
        check(repository.registerVisit(booking.id(), true).success(), "Expected attendance");
        check(repository.createBooking(2, 10).code().equals("SESSION_FULL"), "Attendance should still occupy the place");
    }

    private static void attendedBookingRejected() {
        var repository = repo(2, true, true);
        var booking = repository.createBooking(1, 10).value().orElseThrow();
        check(repository.registerVisit(booking.id(), true).success(), "Expected attendance");
        check(repository.createBooking(1, 10).code().equals("DUPLICATE_BOOKING"),
                "Client should not book the same session again after attending");
    }

    private static void refusalReleasesPlace() {
        var repository = twoClientsOnePlace();
        var booking = repository.createBooking(1, 10).value().orElseThrow();
        check(repository.registerVisit(booking.id(), false).success(), "Expected refusal");
        check(repository.createBooking(2, 10).success(), "A refused booking should release the place");
    }

    private static void duplicateRefusalRejected() {
        var repository = repo(2, true, true);
        var booking = repository.createBooking(1, 10).value().orElseThrow();
        check(repository.registerVisit(booking.id(), false).success(), "Expected refusal");
        check(repository.registerVisit(booking.id(), false).code().equals("VISIT_ALREADY_RECORDED"),
                "A refusal should also prevent a second visit result");
    }

    private static InMemoryPoolRepository twoClientsOnePlace() {
        return new InMemoryPoolRepository(
                List.of(new Client(1, "Первый", true, "", ""), new Client(2, "Второй", true, "", "")),
                List.of(new TrainingSession(10, 1, 1, 1, 1, true)));
    }
    private static void run(String name, Runnable test) {
        try { test.run(); passed++; System.out.println("PASS: " + name); }
        catch (RuntimeException | AssertionError ex) { throw new AssertionError("FAIL: " + name + " — " + ex.getMessage(), ex); }
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
