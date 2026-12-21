# Shuttle Storm: badminton booking app

**24 spots. Three sessions. One tap to get on court.**

<p align="center">
  <img src="assets/booking.gif" width="560" alt="A player picks a session, types a name, chooses a level and reserves a spot, then appears on the player list">
</p>

Players reserve a spot in three weekly badminton sessions in Sharjah, from a
web page or a native Android app. Both use the same Python API.

- 3 weekly sessions (Saturday 10–12, Saturday 12–2, Sunday 2–4), 24 players
  at most in each, 15 AED per person
- Beginner, Intermediate and Advanced levels
- One booking per name in each session, and a session locks once it is full
- Phone numbers are visible only to the organiser
- The organiser can clear all bookings and export them to CSV

## Screenshots

| Booking page | Session roster |
|---|---|
| ![Booking page](assets/booking-page.png) | ![Session roster](assets/session-roster.png) |

Web and Android share the same look: a dark background with lime-green
(`#C8E835`) accents.

## The last-spot problem

It's Friday night and one spot is left. Two people press **Reserve** in the
same second. Who gets it?

In a simple app, both do. Each request checks, sees one free spot and books it,
and now 25 people turn up for 24 places. Here, the server locks the booking
list while it checks and books, so the second person gets a clear "Session is
full". A test fires 40 bookings at once and makes sure exactly 24 get in.

## How it fits together

```mermaid
flowchart LR
    W["Web app<br>HTML, CSS, JavaScript"] --> A["REST API<br>Python and Flask"]
    M["Android app<br>Java"] --> A
    A --> D[("SQLite<br>bookings")]
```

```
shuttle-storm-full/
├── python-backend/     ← Flask + SQLite REST API, also serves the web page
│   ├── app.py
│   ├── test_app.py
│   └── requirements.txt
├── web/index.html      ← web app (plain HTML, CSS and JavaScript)
└── android-app/        ← native Android app, written in Java
    ├── app/src/main/java/com/shuttlestorm/app/
    │   ├── MainActivity.java
    │   ├── ApiClient.java     ← talks to the Python API
    │   ├── SessionAdapter.java
    │   ├── RosterAdapter.java
    │   ├── Session.java
    │   └── Booking.java
    └── app/src/main/res/      ← layouts, colors, theme (same lime/dark look)
```

### From one file to three apps

Shuttle Storm began as a single `index.html` page that saved its bookings in
Firebase. Moving to its own API changed a few things:

- Data lives in a local SQLite file instead of Firestore — you own the
  database and it works fully offline from Google's services.
- Because it's a plain REST API, any client can use it — not just the
  Android app. The web page now uses the same endpoints.

## 1. Run the API and web app

```bash
cd python-backend
pip install -r requirements.txt
ADMIN_KEY=choose-a-code python app.py
```

Open `http://localhost:5000`. The SQLite database (`shuttle_storm.db`) is created on the first run.

`ADMIN_KEY` is the organiser's code. In the web app, open **Players** and press
**Organiser sign-in**. If you don't set a code, organiser actions are off.

| Method | Endpoint                          | Purpose                          |
|--------|-----------------------------------|-----------------------------------|
| GET    | `/api/sessions`                   | All sessions + spots left         |
| GET    | `/api/bookings?session_id=sat-am` | Roster for one session            |
| GET    | `/api/bookings`                   | All rosters, grouped by session   |
| POST   | `/api/bookings`                   | Create a booking                  |
| DELETE | `/api/bookings`                   | Organiser: clear every booking    |
| GET    | `/api/export`                     | Organiser: download CSV           |

Organiser requests need the code in an `X-Admin-Key` header. Rosters include
phone numbers only when that header is correct.

To run the tests: `pip install pytest && pytest`

## 2. Run the Android app

1. Open the `android-app` folder in **Android Studio** (it will fetch the
   Gradle wrapper and dependencies automatically on first open).
2. Make sure the Python backend from step 1 is running.
3. `ApiClient.java` points at:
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
