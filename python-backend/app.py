"""
Shuttle Storm Badminton Club — Booking API
-------------------------------------------
A small Flask + SQLite backend that replaces the Firebase logic from the
original single-file HTML app with a real REST API. This is what the
Android app (in ../android-app) talks to.

Run:
    pip install -r requirements.txt
    python app.py

Server listens on http://0.0.0.0:5000
"""

import csv
import io
import sqlite3
from datetime import datetime
from pathlib import Path

from flask import Flask, g, jsonify, request, send_file
from flask_cors import CORS

DB_PATH = Path(__file__).parent / "shuttle_storm.db"
MAX_PLAYERS = 24

# Same three weekly sessions as the original web app.
SESSIONS = [
    {"id": "sat-am", "day": "Saturday", "time": "10:00 AM – 12:00 PM"},
    {"id": "sat-pm", "day": "Saturday", "time": "12:00 PM – 2:00 PM"},
    {"id": "sun-af", "day": "Sunday", "time": "2:00 PM – 4:00 PM"},
]
SESSION_IDS = {s["id"] for s in SESSIONS}

app = Flask(__name__)
CORS(app)  # allow the Android app / any client to call this freely


def get_db():
    if "db" not in g:
        g.db = sqlite3.connect(DB_PATH)
        g.db.row_factory = sqlite3.Row
    return g.db


@app.teardown_appcontext
def close_db(_exc):
    db = g.pop("db", None)
    if db is not None:
        db.close()


def init_db():
    conn = sqlite3.connect(DB_PATH)
    conn.execute(
        """
        CREATE TABLE IF NOT EXISTS bookings (
            id          INTEGER PRIMARY KEY AUTOINCREMENT,
            session_id  TEXT NOT NULL,
            name        TEXT NOT NULL,
            phone       TEXT,
            level       TEXT NOT NULL,
            booked_at   TEXT NOT NULL
        )
        """
    )
    conn.commit()
    conn.close()


def spots_left(db, session_id):
    taken = db.execute(
        "SELECT COUNT(*) AS c FROM bookings WHERE session_id = ?", (session_id,)
    ).fetchone()["c"]
    return MAX_PLAYERS - taken


@app.get("/api/sessions")
def list_sessions():
    """All sessions with live spots-left / taken counts."""
    db = get_db()
    out = []
    for s in SESSIONS:
        taken = MAX_PLAYERS - spots_left(db, s["id"])
        out.append({**s, "max": MAX_PLAYERS, "taken": taken, "left": MAX_PLAYERS - taken})
    return jsonify(out)


@app.get("/api/bookings")
def list_bookings():
    """Roster for one session (?session_id=...) or all sessions grouped."""
    db = get_db()
    session_id = request.args.get("session_id")

    if session_id:
        if session_id not in SESSION_IDS:
            return jsonify({"error": "unknown session_id"}), 400
        rows = db.execute(
            "SELECT name, phone, level, booked_at FROM bookings "
            "WHERE session_id = ? ORDER BY id ASC",
            (session_id,),
        ).fetchall()
        return jsonify([dict(r) for r in rows])

    result = {}
    for s in SESSIONS:
        rows = db.execute(
            "SELECT name, phone, level, booked_at FROM bookings "
            "WHERE session_id = ? ORDER BY id ASC",
            (s["id"],),
        ).fetchall()
        result[s["id"]] = [dict(r) for r in rows]
    return jsonify(result)


@app.post("/api/bookings")
def create_booking():
    """Reserve a spot. Body: {session_id, name, phone, level}"""
    data = request.get_json(silent=True) or {}
    session_id = (data.get("session_id") or "").strip()
    name = (data.get("name") or "").strip()
    phone = (data.get("phone") or "").strip()
    level = (data.get("level") or "").strip()

    if session_id not in SESSION_IDS:
        return jsonify({"error": "unknown session_id"}), 400
    if not name or len(name) < 2:
        return jsonify({"error": "name is required"}), 400
    if level not in ("Beginner", "Intermediate", "Advanced"):
        return jsonify({"error": "level must be Beginner, Intermediate or Advanced"}), 400

    db = get_db()

    if spots_left(db, session_id) <= 0:
        return jsonify({"error": "Session is full"}), 409

    dup = db.execute(
        "SELECT 1 FROM bookings WHERE session_id = ? AND LOWER(name) = LOWER(?)",
        (session_id, name),
    ).fetchone()
    if dup:
        return jsonify({"error": "You already have a spot in this session"}), 409

    booked_at = datetime.now().strftime("%d/%m/%Y, %H:%M:%S")
    db.execute(
        "INSERT INTO bookings (session_id, name, phone, level, booked_at) "
        "VALUES (?, ?, ?, ?, ?)",
        (session_id, name, phone, level, booked_at),
    )
    db.commit()

    return jsonify({"ok": True, "left": spots_left(db, session_id)}), 201


@app.delete("/api/bookings")
def clear_all():
    """Admin: wipe every booking."""
    db = get_db()
    db.execute("DELETE FROM bookings")
    db.commit()
    return jsonify({"ok": True})


@app.get("/api/export")
def export_csv():
    """Admin: download all bookings as CSV, same columns as the web app."""
    db = get_db()
    buf = io.StringIO()
    writer = csv.writer(buf)
    writer.writerow(["Session", "#", "Name", "Phone", "Level", "Booked At"])

    for s in SESSIONS:
        rows = db.execute(
            "SELECT name, phone, level, booked_at FROM bookings "
            "WHERE session_id = ? ORDER BY id ASC",
            (s["id"],),
        ).fetchall()
        for i, r in enumerate(rows, start=1):
            writer.writerow(
                [f"{s['day']} {s['time']}", i, r["name"], r["phone"] or "", r["level"], r["booked_at"]]
            )

    mem = io.BytesIO(buf.getvalue().encode("utf-8"))
    return send_file(
        mem,
        mimetype="text/csv",
        as_attachment=True,
        download_name="shuttle-storm-bookings.csv",
    )


@app.get("/api/health")
def health():
    return jsonify({"status": "ok"})


if __name__ == "__main__":
    init_db()
    app.run(host="0.0.0.0", port=5000, debug=True)
