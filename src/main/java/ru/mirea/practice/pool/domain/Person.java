package ru.mirea.practice.pool.domain;

public abstract class Person {
    private final long id;
    private final String fullName;
    private final boolean active;

    protected Person(long id, String fullName, boolean active) {
        if (id <= 0) throw new IllegalArgumentException("id must be positive");
        if (fullName == null || fullName.isBlank()) throw new IllegalArgumentException("fullName is required");
        this.id = id;
        this.fullName = fullName;
        this.active = active;
    }
    public long id() { return id; }
    public String fullName() { return fullName; }
    public boolean active() { return active; }
}
