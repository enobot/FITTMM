"""
FITTMM Backend – visitor counts for the website and the Android app
===================================================================
TC-33  A visit counts once per visitor, per app, per day
TC-34  Bad apps and malformed visitor IDs are refused (422)
TC-35  Signing in later the same day ties the visit to the account
TC-36  Only Firebase accounts listed in STATS_ADMIN_EMAILS can see the counts
TC-37  Counts per app for today, 7 days, 30 days, all time, and day by day
TC-38  Deleting an account keeps its visits but unlinks them
TC-39  Visits older than the retention window are pruned
TC-40  The stored visitor is a hash, never the ID the app sent

Run from the backend/ directory:
    pytest tests/ -v
"""
from datetime import date, timedelta
from unittest.mock import patch

import jwt

from config import settings
from core.database import User, Visit
from routers import stats
from tests.conftest import TestingSessionLocal

WEB_ID = "11111111-2222-4333-8444-555555555555"
PHONE_ID = "66666666-7777-4888-9999-000000000000"
TODAY = date(2026, 12, 7)


def firebase_headers():
    # Any non-HS256 token goes to Firebase verification, which the tests patch
    token = jwt.encode({"sub": "ignored"}, None, algorithm="none")
    return {"Authorization": f"Bearer {token}"}


def claims(uid="owner-uid", email="owner@example.com"):
    return {"uid": uid, "email": email, "email_verified": True, "name": "Site Owner",
            "firebase": {"sign_in_provider": "google.com"}}


def visit(client, visitor_id=WEB_ID, platform="web", headers=None):
    return client.post("/stats/visit", json={"platform": platform, "visitor_id": visitor_id},
                       headers=headers or {})


def all_visits():
    with TestingSessionLocal() as db:
        return [(v.platform, v.visitor, v.day, v.userid) for v in db.query(Visit).order_by(Visit.id)]


def test_TC33_one_visit_per_visitor_app_and_day(client):
    with patch("routers.stats.utc_today", return_value=TODAY):
        assert visit(client).status_code == 204
        assert visit(client).status_code == 204
        assert visit(client, PHONE_ID).status_code == 204
        assert visit(client, WEB_ID, platform="android").status_code == 204
    rows = all_visits()
    assert len(rows) == 3
    assert sorted(r[0] for r in rows) == ["android", "web", "web"]

    # The next day is a new visit
    with patch("routers.stats.utc_today", return_value=TODAY + timedelta(days=1)):
        visit(client)
    assert len(all_visits()) == 4


def test_TC34_bad_platform_or_id_is_refused(client):
    assert visit(client, platform="ios").status_code == 422
    assert visit(client, visitor_id="short").status_code == 422
    assert visit(client, visitor_id="x" * 65).status_code == 422
    assert visit(client, visitor_id="1111-2222-3333-4444-<script>").status_code == 422
    assert client.post("/stats/visit", json={"platform": "web"}).status_code == 422
    assert all_visits() == []


def test_TC35_signing_in_later_ties_the_visit_to_the_account(client):
    with patch("routers.stats.utc_today", return_value=TODAY):
        visit(client)
        assert all_visits()[0][3] is None
        with patch("core.firebase_auth.verify_id_token", return_value=claims()):
            assert visit(client, headers=firebase_headers()).status_code == 204
        # A token that doesn't check out still counts, just without an account
        assert visit(client, PHONE_ID, headers={"Authorization": "Bearer not-a-token"}).status_code == 204
    rows = all_visits()
    assert len(rows) == 2
    assert rows[0][3] is not None
    assert rows[1][3] is None


def test_TC36_only_listed_firebase_accounts_see_counts(client):
    with patch("core.firebase_auth.verify_id_token", return_value=claims()):
        # Nobody is listed by default
        assert client.get("/stats/visits", headers=firebase_headers()).status_code == 403
        with patch.object(settings, "STATS_ADMIN_EMAILS", "someone@example.com"):
            assert client.get("/stats/visits", headers=firebase_headers()).status_code == 403
        with patch.object(settings, "STATS_ADMIN_EMAILS", " Owner@Example.com , other@example.com"):
            assert client.get("/stats/visits", headers=firebase_headers()).status_code == 200
    # Signed out
    assert client.get("/stats/visits").status_code in (401, 403)

    # A legacy password account with the same email isn't enough
    client.post("/auth/register", json={
        "email": "boss@example.com", "password": "SecurePass123", "fname": "B", "lname": "Oss",
        "date_of_birth": "1990-01-01", "gender": "female", "weight": 150.0, "height": 65,
    })
    login = client.post("/auth/login", data={"username": "boss@example.com", "password": "SecurePass123"})
    legacy = {"Authorization": f"Bearer {login.json()['access_token']}"}
    with patch.object(settings, "STATS_ADMIN_EMAILS", "boss@example.com"):
        assert client.get("/stats/visits", headers=legacy).status_code == 403


def test_TC37_counts_per_app_and_day(client):
    with TestingSessionLocal() as db:
        def add(platform, visitor, days_ago, userid=None):
            db.add(Visit(platform=platform, visitor=visitor, day=TODAY - timedelta(days=days_ago), userid=userid))
        add("web", "a", 0)
        add("web", "b", 0)
        add("web", "a", 1)          # a again yesterday: still one visitor over the week
        add("web", "c", 10)
        add("web", "d", 45)
        add("android", "p", 0)
        add("android", "q", 6)
        add("android", "r", 7)      # just outside the last 7 days
        db.commit()

    with patch("routers.stats.utc_today", return_value=TODAY), \
            patch("core.firebase_auth.verify_id_token", return_value=claims()), \
            patch.object(settings, "STATS_ADMIN_EMAILS", "owner@example.com"):
        res = client.get("/stats/visits?days=7", headers=firebase_headers())
    assert res.status_code == 200, res.text
    body = res.json()
    web, android = body["platforms"]["web"], body["platforms"]["android"]
    assert (web["today"], web["last_7_days"], web["last_30_days"], web["all_time"]) == (2, 2, 3, 4)
    assert (android["today"], android["last_7_days"], android["last_30_days"], android["all_time"]) == (1, 2, 3, 3)
    # Every account in the database (startup's demo user plus the owner made by this request)
    with TestingSessionLocal() as db:
        assert body["accounts"] == db.query(User).count() >= 1
    assert body["today"] == "2026-12-07"
    assert len(body["daily"]) == 7
    assert body["daily"][0] == {"day": "2026-12-01", "web": 0, "android": 1}
    assert body["daily"][-1] == {"day": "2026-12-07", "web": 2, "android": 1}
    assert body["daily"][-2] == {"day": "2026-12-06", "web": 1, "android": 0}


def test_TC38_deleting_an_account_unlinks_its_visits(client):
    with patch("core.firebase_auth.verify_id_token", return_value=claims(uid="leaver", email="leaver@example.com")):
        visit(client, headers=firebase_headers())
        assert all_visits()[0][3] is not None
        assert client.delete("/auth/me", headers=firebase_headers()).status_code == 200
    rows = all_visits()
    assert len(rows) == 1
    assert rows[0][3] is None


def test_TC39_old_visits_are_pruned(client):
    keep = settings.VISIT_RETENTION_DAYS
    with TestingSessionLocal() as db:
        db.add(Visit(platform="web", visitor="old", day=TODAY - timedelta(days=keep + 1)))
        db.add(Visit(platform="web", visitor="edge", day=TODAY - timedelta(days=keep)))
        db.add(Visit(platform="web", visitor="new", day=TODAY))
        db.commit()
        with patch("routers.stats.utc_today", return_value=TODAY):
            assert stats.prune_old_visits(db) == 1
    assert sorted(r[1] for r in all_visits()) == ["edge", "new"]


def test_TC40_the_stored_visitor_is_a_hash(client):
    visit(client)
    stored = all_visits()[0][1]
    assert stored != WEB_ID
    assert len(stored) == 64
    assert stored == stats.hashed(WEB_ID)
