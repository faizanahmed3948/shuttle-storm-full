"""
Shuttle Storm Badminton Club — Booking API
-------------------------------------------
A small Flask + SQLite backend that replaces the Firebase logic from the
original single-file HTML app with a real REST API. This is what the
Android app (in ../android-app) and the web page (in ../web) talk to.

Run:
    pip install -r requirements.txt
    ADMIN_KEY=choose-a-code python app.py

Then open http://localhost:5000

ADMIN_KEY protects the admin actions: clearing bookings, exporting them, and
seeing players' phone numbers. If it is not set, those actions are off.
"""

import csv
import hmac
import io
import os
import sqlite3
from datetime import datetime, timedelta, timezone
from functools import wraps
from pathlib import Path

from flask import Flask, g, jsonify, request, send_file, send_from_directory
from flask_cors import CORS

HERE = Path(__file__).resolve().parent
DB_PATH = Path(os.environ.get("DB_PATH", HERE / "shuttle_storm.db"))
WEB_DIR = HERE.parent / "web"
ADMIN_KEY = os.environ.get("ADMIN_KEY", "").strip()
UAE_TIME = timezone(timedelta(hours=4))
MAX_PLAYERS = 24
LEVELS = ("Beginner", "Intermediate", "Advanced")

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


def is_admin():
    """True if the request carries the right X-Admin-Key header."""
    given = request.headers.get("X-Admin-Key", "")
    return bool(ADMIN_KEY) and hmac.compare_digest(given.encode(), ADMIN_KEY.encode())


def admin_only(view):
    @wraps(view)
    def wrapper(*args, **kwargs):
        if not is_admin():
            message = "Wrong admin code" if ADMIN_KEY else "Admin actions are off. Set ADMIN_KEY on the server."
            return jsonify({"error": message}), 403
        return view(*args, **kwargs)
    return wrapper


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
    # The database itself refuses a second booking with the same name.
    conn.execute(
        "CREATE UNIQUE INDEX IF NOT EXISTS one_spot_per_name "
        "ON bookings (session_id, name COLLATE NOCASE)"
    )
    conn.commit()
    conn.close()


def roster(db, session_id):
    """Players in one session. Phone numbers are only included for the admin."""
    rows = db.execute(
        "SELECT name, phone, level, booked_at FROM bookings "
        "WHERE session_id = ? ORDER BY id ASC",
        (session_id,),
    ).fetchall()
    show_phone = is_admin()
    return [{**dict(r), "phone": (r["phone"] or "") if show_phone else ""} for r in rows]


def csv_safe(value):
    """Stop spreadsheets from running a name like "=1+1" as a formula."""
    text = str(value or "")
    return "'" + text if text[:1] in ("=", "+", "-", "@") and not text[1:].replace(" ", "").isdigit() else text


def spots_left(db, session_id):
    taken = db.execute(
        "SELECT COUNT(*) AS c FROM bookings WHERE session_id = ?", (session_id,)
    ).fetchone()["c"]
    return MAX_PLAYERS - taken


@app.get("/")
def index():
    return send_from_directory(WEB_DIR, "index.html")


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
        return jsonify(roster(db, session_id))

    return jsonify({s["id"]: roster(db, s["id"]) for s in SESSIONS})


@app.post("/api/bookings")
def create_booking():
    """Reserve a spot. Body: {session_id, name, phone, level}"""
    data = request.get_json(silent=True) or {}
    session_id, name, phone, level = (
        " ".join(str(data.get(key) or "").split()) for key in ("session_id", "name", "phone", "level")
    )

    if session_id not in SESSION_IDS:
        return jsonify({"error": "unknown session_id"}), 400
    if not 2 <= len(name) <= 60:
        return jsonify({"error": "name must be 2 to 60 characters"}), 400
    if len(phone) > 20:
        return jsonify({"error": "phone number is too long"}), 400
    if level not in LEVELS:
        return jsonify({"error": "level must be Beginner, Intermediate or Advanced"}), 400

    db = get_db()
    booked_at = datetime.now(UAE_TIME).strftime("%d/%m/%Y, %H:%M:%S")

    # Check and book inside one locked transaction, so two people booking at the
    # same moment can never both take the last spot.
    try:
        db.execute("BEGIN IMMEDIATE")
        if spots_left(db, session_id) <= 0:
            db.rollback()
            return jsonify({"error": "Session is full"}), 409
        db.execute(
            "INSERT INTO bookings (session_id, name, phone, level, booked_at) "
            "VALUES (?, ?, ?, ?, ?)",
            (session_id, name, phone, level, booked_at),
        )
        db.commit()
    except sqlite3.IntegrityError:
        db.rollback()
        return jsonify({"error": "You already have a spot in this session"}), 409

    return jsonify({"ok": True, "left": spots_left(db, session_id)}), 201


@app.delete("/api/bookings")
@admin_only
def clear_all():
    """Admin: wipe every booking."""
    db = get_db()
    db.execute("DELETE FROM bookings")
    db.commit()
    return jsonify({"ok": True})


@app.get("/api/export")
@admin_only
def export_csv():
    """Admin: download all bookings as CSV, same columns as the web app."""
    db = get_db()
    buf = io.StringIO()
    writer = csv.writer(buf)
    writer.writerow(["Session", "#", "Name", "Phone", "Level", "Booked At"])

    for s in SESSIONS:
        for i, r in enumerate(roster(db, s["id"]), start=1):
            writer.writerow(
                [f"{s['day']} {s['time']}", i, csv_safe(r["name"]), csv_safe(r["phone"]), r["level"], r["booked_at"]]
            )

    mem = io.BytesIO(buf.getvalue().encode("utf-8-sig"))  # the BOM makes Excel read Arabic names correctly
    return send_file(
        mem,
        mimetype="text/csv",
        as_attachment=True,
        download_name="shuttle-storm-bookings.csv",
    )


@app.get("/api/health")
def health():
    return jsonify({"status": "ok"})


init_db()  # also runs under gunicorn, not only with "python app.py"

if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.environ.get("PORT", 5000)), debug=os.environ.get("FLASK_DEBUG") == "1")
