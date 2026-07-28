package com.shuttlestorm.app;

public class Booking {
    public final String name;
    public final String phone;
    public final String level;
    public final String bookedAt;

    public Booking(String name, String phone, String level, String bookedAt) {
        this.name = name;
        this.phone = phone;
        this.level = level;
        this.bookedAt = bookedAt;
    }
}
