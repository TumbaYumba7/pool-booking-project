package ru.mirea.practice.pool.domain;

public final class Client extends Person {
    private final String phone;
    private final String email;

    public Client(long id, String fullName, boolean active, String phone, String email) {
        super(id, fullName, active);
        this.phone = phone == null ? "" : phone;
        this.email = email == null ? "" : email;
    }
    public String phone() { return phone; }
    public String email() { return email; }
}
