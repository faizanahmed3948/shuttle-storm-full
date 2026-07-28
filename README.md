# Shuttle Storm — Booking App (Python + Java)

This turns the original single-file `index.html` (Firebase) version of the
Shuttle Storm badminton booking app into two real pieces:

```
shuttle-storm-full/
├── python-backend/     ← Flask + SQLite REST API (replaces Firebase)
│   ├── app.py
│   └── requirements.txt
└── android-app/         ← Native Android app, written in Java
    ├── app/src/main/java/com/shuttlestorm/app/
    │   ├── MainActivity.java
    │   ├── ApiClient.java     ← talks to the Python API
    │   ├── SessionAdapter.java
    │   ├── RosterAdapter.java
    │   ├── Session.java
    │   └── Booking.java
    └── app/src/main/res/      ← layouts, colors, theme (same lime/dark look)
```

Same rules as the original app: 3 weekly sessions, 24 players max per
session, Beginner/Intermediate/Advanced levels, duplicate-name protection,
admin "clear all" and CSV export.

## Screenshots

*(from the original web version — same look and booking flow this backend/app pair is built to match)*

| Booking page | Session roster |
|---|---|
| ![Booking page](assets/booking-page.png) | ![Session roster](assets/session-roster.png) |

## 1. Run the Python backend

```bash
cd python-backend
pip install -r requirements.txt
python app.py
```

This starts the API on `http://0.0.0.0:5000` and creates `shuttle_storm.db`
(SQLite) automatically on first run. Key endpoints:

| Method | Endpoint                          | Purpose                          |
|--------|-----------------------------------|-----------------------------------|
| GET    | `/api/sessions`                   | All sessions + spots left         |
| GET    | `/api/bookings?session_id=sat-am` | Roster for one session            |
| GET    | `/api/bookings`                   | All rosters, grouped by session   |
| POST   | `/api/bookings`                   | Create a booking                  |
| DELETE | `/api/bookings`                   | Admin: clear every booking        |
| GET    | `/api/export`                     | Admin: download bookings as CSV   |

## 2. Run the Android app

1. Open the `android-app` folder in **Android Studio** (it will fetch the
   Gradle wrapper and dependencies automatically on first open).
2. Make sure the Python backend from step 1 is running.
3. `ApiClient.java` and `MainActivity.java` both point at:
   ```java
   private static final String BASE_URL = "http://10.0.2.2:5000";
   ```
   `10.0.2.2` is the special address the **Android emulator** uses to reach
   `localhost` on your dev machine — so this works out of the box if you run
   the backend and the emulator on the same computer.
   - **Physical phone on the same Wi-Fi:** change `BASE_URL` to your
     computer's LAN IP, e.g. `http://192.168.1.20:5000`.
   - **Deployed backend:** point `BASE_URL` at its public HTTPS URL and
     remove `android:usesCleartextTraffic="true"` from
     `AndroidManifest.xml`.
4. Run the app on an emulator or device (▶ in Android Studio).

No third-party networking library is used — `ApiClient` talks to Flask with
plain `HttpURLConnection` + the `org.json` classes already bundled with
Android, so there's nothing extra to configure.

## What matches the original web app

- Same 3 sessions (Sat 10–12, Sat 12–2, Sun 2–4), same 24-player cap, same
  15 AED price.
- Same booking rules: name + level required, one booking per name per
  session, session locks once full.
- Same admin actions: clear all bookings, export CSV.
- Same visual identity: dark background, lime-green (`#C8E835`) accents.

## What's different from the Firebase version

- Data lives in a local SQLite file instead of Firestore — you own the
  database and it works fully offline from Google's services.
- Because it's a plain REST API, any client can use it — not just the
  Android app. The original `index.html` could even be pointed at these
  same endpoints instead of Firebase if you want to keep both fronts.
