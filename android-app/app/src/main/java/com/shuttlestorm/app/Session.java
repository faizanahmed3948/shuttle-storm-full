package com.shuttlestorm.app;

/** Mirrors the SESSIONS array from the original web app. */
public class Session {
    public final String id;
    public final String day;
    public final String time;
    public int max;
    public int taken;
    public int left;

    public Session(String id, String day, String time) {
        this.id = id;
        this.day = day;
        this.time = time;
    }

    public boolean isFull() {
        return left <= 0;
    }

    public boolean isFewLeft() {
        return left > 0 && left <= 6;
    }
}
