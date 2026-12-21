"""Run with:  pip install -r requirements.txt pytest && pytest"""
import os
import tempfile
from concurrent.futures import ThreadPoolExecutor

os.environ["DB_PATH"] = os.path.join(tempfile.mkdtemp(), "test.db")
os.environ["ADMIN_KEY"] = "organiser-code"

import pytest

import app as backend

ADMIN = {"X-Admin-Key": "organiser-code"}


@pytest.fixture(autouse=True)
def empty_db():
    backend.app.test_client().delete("/api/bookings", headers=ADMIN)


def book(name="Sara", session="sat-am", level="Beginner", phone="+971 50 000 0000"):
    return backend.app.test_client().post(
        "/api/bookings", json={"session_id": session, "name": name, "phone": phone, "level": level})


def test_booking_takes_a_spot():
    assert book().status_code == 201
    first = backend.app.test_client().get("/api/sessions").get_json()[0]
    assert (first["taken"], first["left"]) == (1, 23)


def test_same_name_is_refused_once_per_session():
    assert book("Sara").status_code == 201
    assert book("  sARA ").status_code == 409
    assert book("Sara", session="sun-af").status_code == 201


@pytest.mark.parametrize("change", [{"name": "A"}, {"name": "x" * 61}, {"level": "Pro"}, {"session": "mon"}])
def test_bad_bookings_are_refused(change):
    assert book(**change).status_code == 400


def test_never_more_than_24_even_at_the_same_moment():
    with ThreadPoolExecutor(12) as pool:
        codes = list(pool.map(lambda i: book(f"Player {i}").status_code, range(40)))
    assert codes.count(201) == 24 and codes.count(409) == 16


def test_phone_numbers_are_private():
    book()
    client = backend.app.test_client()
    assert client.get("/api/bookings?session_id=sat-am").get_json()[0]["phone"] == ""
    assert client.get("/api/bookings?session_id=sat-am", headers=ADMIN).get_json()[0]["phone"] == "+971 50 000 0000"


def test_admin_actions_need_the_code():
    book()
    client = backend.app.test_client()
    for headers in ({}, {"X-Admin-Key": "guess"}):
        assert client.delete("/api/bookings", headers=headers).status_code == 403
        assert client.get("/api/export", headers=headers).status_code == 403
    assert client.delete("/api/bookings", headers=ADMIN).status_code == 200


def test_export_cannot_run_formulas():
    book('=HYPERLINK("http://x")')
    text = backend.app.test_client().get("/api/export", headers=ADMIN).get_data(as_text=True)
    assert "'=HYPERLINK" in text and "+971 50 000 0000" in text and "'+971" not in text


def test_web_page_is_served():
    assert b"SHUTTLE" in backend.app.test_client().get("/").data
