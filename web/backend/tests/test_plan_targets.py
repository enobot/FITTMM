"""A saved plan keeps each exercise's sets, rep range, rest and progression."""

import pytest

from tests.test_accounts_and_tracking import legacy_token as signed_up


def make_exercise(client, headers, name="Hip Thrust Test"):
    res = client.post(
        "/workout/exercises",
        json={"name": name, "description": "", "image": ""},
        headers=headers,
    )
    assert res.status_code == 200, res.text
    return res.json()["id"]


def plan_body(row):
    return {
        "name": "Glute focus",
        "description": "Muscle growth",
        "workouts": [{"name": "Weekly", "description": "", "workout_exercises": [row]}],
    }


TARGETS = {
    "sets": 4,
    "reps": 8,
    "reps_max": 12,
    "rest_seconds": 120,
    "progression": "Add 5 lb when every set reaches 12 reps.",
}


@pytest.mark.parametrize("method", ["put", "post"])
def test_targets_are_saved_and_returned(client, method):
    headers = signed_up(client)
    ex = make_exercise(client, headers)
    url = "/workout/plan" if method == "put" else "/workout/plans"
    res = getattr(client, method)(
        url, json=plan_body({"exerciseid": ex, "day_of_week": 1, **TARGETS}), headers=headers
    )
    assert res.status_code == 200, res.text

    saved = client.get("/workout/plan", headers=headers).json()["workouts"][0]["workout_exercises"][0]
    for key, value in TARGETS.items():
        assert saved[key] == value


def test_targets_are_optional(client):
    headers = signed_up(client)
    ex = make_exercise(client, headers)
    res = client.put(
        "/workout/plan", json=plan_body({"exerciseid": ex, "day_of_week": 1}), headers=headers
    )
    assert res.status_code == 200, res.text
    saved = res.json()["workouts"][0]["workout_exercises"][0]
    assert all(saved[key] is None for key in TARGETS)


@pytest.mark.parametrize(
    "bad",
    [{"sets": 0}, {"sets": 21}, {"reps": 101}, {"rest_seconds": -1}, {"progression": "x" * 251}],
)
def test_out_of_range_targets_are_rejected(client, bad):
    headers = signed_up(client)
    ex = make_exercise(client, headers)
    res = client.put(
        "/workout/plan",
        json=plan_body({"exerciseid": ex, "day_of_week": 1, **bad}),
        headers=headers,
    )
    assert res.status_code == 422
