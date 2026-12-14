package ru.mirea.practice.pool.domain;

public enum BookingStatus {
    CONFIRMED, CANCELLED, ATTENDED, NOT_ADMITTED;

    public boolean occupiesSeat() {
        return this == CONFIRMED || this == ATTENDED;
    }
}
