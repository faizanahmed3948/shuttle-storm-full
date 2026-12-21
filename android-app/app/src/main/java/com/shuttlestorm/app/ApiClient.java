package com.shuttlestorm.app;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Talks to the Flask backend in ../python-backend/app.py
 *
 * Base URL notes:
 *  - Android emulator reaching a server on your dev machine: 10.0.2.2
 *  - Physical device on the same Wi-Fi as the server: your machine's LAN IP
 *  - Deployed backend: its public URL (use https and remove
 *    android:usesCleartextTraffic from the manifest)
 */
public class ApiClient {

    private static final String BASE_URL = "http://10.0.2.2:5000";

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    public static void fetchSessions(Callback<List<Session>> cb) {
        EXECUTOR.execute(() -> {
            try {
                String body = httpGet(BASE_URL + "/api/sessions");
                JSONArray arr = new JSONArray(body);
                List<Session> out = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Session s = new Session(o.getString("id"), o.getString("day"), o.getString("time"));
                    s.max = o.getInt("max");
                    s.taken = o.getInt("taken");
                    s.left = o.getInt("left");
                    out.add(s);
                }
                postSuccess(cb, out);
            } catch (Exception e) {
                postError(cb, friendlyError(e));
            }
        });
    }

    public static void fetchRoster(String sessionId, Callback<List<Booking>> cb) {
        EXECUTOR.execute(() -> {
            try {
                String body = httpGet(BASE_URL + "/api/bookings?session_id=" + sessionId);
                JSONArray arr = new JSONArray(body);
                List<Booking> out = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    out.add(new Booking(
                            o.getString("name"),
                            o.optString("phone", ""),
                            o.getString("level"),
                            o.getString("booked_at")
                    ));
                }
                postSuccess(cb, out);
            } catch (Exception e) {
                postError(cb, friendlyError(e));
            }
        });
    }

    public static void createBooking(String sessionId, String name, String phone, String level, Callback<Void> cb) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("session_id", sessionId);
                payload.put("name", name);
                payload.put("phone", phone);
                payload.put("level", level);
                httpPost(BASE_URL + "/api/bookings", payload.toString());
                postSuccess(cb, null);
            } catch (Exception e) {
                postError(cb, friendlyError(e));
            }
        });
    }

    /** Organiser only: the server refuses this unless the code is right. */
    public static void exportCsv(String adminKey, Callback<String> cb) {
        EXECUTOR.execute(() -> {
            try {
                postSuccess(cb, httpAdmin("GET", BASE_URL + "/api/export", adminKey));
            } catch (Exception e) {
                postError(cb, friendlyError(e));
            }
        });
    }

    /** Organiser only: the server refuses this unless the code is right. */
    public static void clearAll(String adminKey, Callback<Void> cb) {
        EXECUTOR.execute(() -> {
            try {
                httpAdmin("DELETE", BASE_URL + "/api/bookings", adminKey);
                postSuccess(cb, null);
            } catch (Exception e) {
                postError(cb, friendlyError(e));
            }
        });
    }

    // ---------------------------------------------------------------
    // low-level HTTP helpers (no third-party libraries required)
    // ---------------------------------------------------------------

    private static String httpGet(String urlStr) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        return readResponse(conn);
    }

    private static String httpPost(String urlStr, String jsonBody) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        return readResponse(conn);
    }

    private static String httpAdmin(String method, String urlStr, String adminKey) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("X-Admin-Key", adminKey);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        return readResponse(conn);
    }

    private static String readResponse(HttpURLConnection conn) throws IOException {
        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        String text = streamToString(stream);

        if (code < 200 || code >= 300) {
            String message = "Request failed (" + code + ")";
            try {
                JSONObject err = new JSONObject(text);
                message = err.optString("error", message);
            } catch (Exception ignored) {
                // body wasn't JSON, fall back to generic message
            }
            throw new ApiError(message);
        }
        return text;
    }

    private static String streamToString(InputStream in) throws IOException {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private static String friendlyError(Exception e) {
        if (e instanceof ApiError) return e.getMessage(); // the server explained what went wrong
        return "Couldn't reach the server. Check your connection and try again.";
    }

    private static <T> void postSuccess(Callback<T> cb, T result) {
        MAIN.post(() -> cb.onSuccess(result));
    }

    private static <T> void postError(Callback<T> cb, String message) {
        MAIN.post(() -> cb.onError(message));
    }

    /** Thrown for a well-formed error response from the API (4xx/5xx with a JSON "error" field). */
    private static class ApiError extends IOException {
        ApiError(String message) {
            super(message);
        }
    }
}
