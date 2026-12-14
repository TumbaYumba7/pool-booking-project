package ru.mirea.practice.pool.domain;

public final class Employee extends Person {
    private final String role;

    public Employee(long id, String fullName, boolean active, String role) {
        super(id, fullName, active);
        if (role == null || role.isBlank()) throw new IllegalArgumentException("role is required");
        this.role = role;
    }
    public String role() { return role; }
}
