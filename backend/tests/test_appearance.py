"""
FITTMM Backend - saved appearance settings
==========================================
TC-41  Only a signed-in user can read or save
TC-42  A saved document reads back, and each user sees only their own
TC-43  Saving from an old revision is refused with the current copy (409)
TC-44  Anything outside the format is refused (422), oversize bodies too (413)
TC-45  "Remove my data" resets the record and old palettes can't come back
TC-46  Deleting the account removes the record
TC-47  The migration adds the table without touching existing users

Run from the backend/ directory:
    pytest tests/ -v
"""
import importlib.util
from pathlib import Path
from unittest.mock import patch

import jwt
import pytest
from alembic.migration import MigrationContext
from alembic.operations import Operations
from sqlalchemy import create_engine, inspect, text

from core.database import UserAppearance
from tests.conftest import TestingSessionLocal

COLORS = {"primary": "#1F4FBF", "secondary": "#18212B", "accent": "#1F4FBF",
          "background": "#E8EBED", "surface": "#F8F9FA", "text": "#18212B"}
PALETTE_ID = "11111111-2222-4333-8444-555555555555"
OLD = "2026-01-01T00:00:00Z"


def palette(name="Morning run", **changes):
    return {"id": PALETTE_ID, "name": name, "light": COLORS, "dark": COLORS,
            "generated": None, "updatedAt": OLD, **changes}


def document(**changes):
    return {"schemaVersion": 1, "mode": "dark", "activePaletteId": PALETTE_ID,
            "settingsUpdatedAt": OLD, "palettes": [palette()], "deletedPalettes": [], **changes}


@pytest.fixture
def sign_in():
    """Returns headers for a made-up Firebase user. Verification is patched."""
    def claims(token):
        uid = jwt.decode(token, options={"verify_signature": False})["sub"]
        return {"uid": uid, "email": f"{uid}@example.com", "email_verified": True, "name": uid,
                "firebase": {"sign_in_provider": "google.com"}}

    with patch("core.firebase_auth.verify_id_token", side_effect=claims):
        yield lambda uid="ana": {"Authorization": f"Bearer {jwt.encode({'sub': uid}, None, algorithm='none')}"}


def save(client, headers, base=0, **changes):
    return client.put("/appearance", json={"baseRevision": base, "document": document(**changes)},
                      headers=headers)


def test_sign_in_is_required(client):
    assert client.get("/appearance").status_code in (401, 403)
    assert client.put("/appearance", json={}).status_code in (401, 403)


def test_first_save_reads_back(client, sign_in):
    headers = sign_in()
    assert client.get("/appearance", headers=headers).json() == {"revision": 0, "document": None}
    assert save(client, headers).json()["revision"] == 1
    stored = client.get("/appearance", headers=headers).json()
    assert stored["revision"] == 1
    assert stored["document"]["palettes"][0]["name"] == "Morning run"
    assert "resetAt" not in stored["document"]


def test_users_only_see_their_own(client, sign_in):
    save(client, sign_in("ana"))
    assert client.get("/appearance", headers=sign_in("ben")).json()["document"] is None
    save(client, sign_in("ben"), mode="light")
    assert client.get("/appearance", headers=sign_in("ana")).json()["document"]["mode"] == "dark"


def test_stale_revision_is_refused_with_the_current_copy(client, sign_in):
    headers = sign_in()
    save(client, headers)
    save(client, headers, base=1, mode="light")
    for stale in (0, 1, 7):
        response = save(client, headers, base=stale, mode="system")
        assert response.status_code == 409
        assert response.json()["revision"] == 2
        assert response.json()["document"]["mode"] == "light"


@pytest.mark.parametrize("changes", [
    {"extra": 1},
    {"schemaVersion": 2},
    {"mode": "sepia"},
    {"activePaletteId": "<script>"},
    {"palettes": [palette(light={**COLORS, "primary": "red;}"})]},
    {"palettes": [palette(name="x" * 41)]},
    {"palettes": [palette(name="   ")]},
    {"palettes": [palette()] * 41},
])
def test_bad_documents_are_refused(client, sign_in, changes):
    headers = sign_in()
    assert save(client, headers, **changes).status_code == 422
    assert client.get("/appearance", headers=headers).json()["revision"] == 0


def test_oversize_body_is_refused(client, sign_in):
    assert save(client, sign_in(), extra="x" * 70000).status_code == 413


def test_removing_data_resets_and_old_palettes_stay_gone(client, sign_in):
    headers = sign_in()
    save(client, headers)
    assert client.delete("/auth/me/data", headers=headers).status_code == 200

    stored = client.get("/appearance", headers=headers).json()
    assert stored["revision"] == 2
    assert stored["document"]["palettes"] == []
    assert stored["document"]["mode"] == "system"
    assert stored["document"]["resetAt"]

    # Another device still holds the old palette and sends it again
    saved = save(client, headers, base=2).json()["document"]
    assert saved["palettes"] == []
    assert saved["activePaletteId"] == "fittmm-default"
    assert saved["resetAt"] == stored["document"]["resetAt"]


def test_removing_data_counts_even_before_a_first_save(client, sign_in):
    headers = sign_in()
    client.delete("/auth/me/data", headers=headers)
    assert save(client, headers).status_code == 409


def test_deleting_the_account_removes_the_record(client, sign_in):
    headers = sign_in()
    save(client, headers)
    assert client.delete("/auth/me", headers=headers).status_code == 200
    with TestingSessionLocal() as db:
        assert db.query(UserAppearance).count() == 0


def test_migration_adds_the_table_and_keeps_users(tmp_path):
    path = Path(__file__).parent.parent / "alembic" / "versions" / "f2c8d5b0a7e4_user_appearance.py"
    spec = importlib.util.spec_from_file_location("appearance_migration", path)
    migration = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(migration)

    engine = create_engine(f"sqlite:///{tmp_path / 'old.db'}")
    with engine.begin() as connection:
        connection.execute(text("CREATE TABLE users (id INTEGER PRIMARY KEY, email VARCHAR(255))"))
        connection.execute(text("INSERT INTO users (email) VALUES ('ana@example.com')"))
        with Operations.context(MigrationContext.configure(connection)):
            migration.upgrade()
            migration.upgrade()  # a second run must not fail
            assert inspect(connection).has_table("user_appearance")
            migration.downgrade()
            assert not inspect(connection).has_table("user_appearance")
        assert connection.execute(text("SELECT COUNT(*) FROM users")).scalar() == 1
    engine.dispose()
