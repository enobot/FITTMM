"""A saved plan reads its exercises back in the order they were saved."""

import pytest
from sqlalchemy import event
from sqlalchemy.pool import Pool

from tests.test_accounts_and_tracking import legacy_token as signed_up
from tests.test_plan_targets import make_exercise


@pytest.fixture
def reversed_unordered_selects():
    """A database may return rows in any order unless the query asks for one.

    SQLite usually hands them back as inserted, so tell it not to.
    """

    def reverse(connection, _record, _proxy):
        connection.execute("PRAGMA reverse_unordered_selects = ON")

    def restore(connection, _record):
        connection.execute("PRAGMA reverse_unordered_selects = OFF")

    # "checkout" also covers connections the pool already holds
    event.listen(Pool, "checkout", reverse)
    event.listen(Pool, "checkin", restore)
    yield
    event.remove(Pool, "checkout", reverse)
    event.remove(Pool, "checkin", restore)



@pytest.mark.parametrize("method", ["put", "post"])
def test_exercises_keep_their_order(client, reversed_unordered_selects, method):
    headers = signed_up(client)
    ids = [make_exercise(client, headers, f"Order {n}") for n in ("C", "A", "B")]
    body = {
        "name": "Ordered",
        "description": "",
        "workouts": [
            {
                "name": "Weekly",
                "description": "",
                "workout_exercises": [{"exerciseid": i, "day_of_week": 1} for i in ids],
            }
        ],
    }
    url = "/workout/plan" if method == "put" else "/workout/plans"
    res = getattr(client, method)(url, json=body, headers=headers)
    assert res.status_code == 200, res.text

    saved = client.get("/workout/plan", headers=headers).json()
    assert [e["exerciseid"] for e in saved["workouts"][0]["workout_exercises"]] == ids
