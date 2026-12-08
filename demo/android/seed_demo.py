"""
Sets up the demo account before the Android demo is recorded: a verified
sign-in on the Firebase Auth emulator, a finished profile, a few weeks of
weigh-ins and some past workouts, so the progress chart and Body card have
something to show. The plan is left empty on purpose, because the demo
starts by building one.

Only talks to the local Auth emulator and API that the workflow starts.
"""
import json
import urllib.request
from datetime import date, timedelta

AUTH = "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1"
EMULATOR = "http://127.0.0.1:9099/emulator/v1/projects/demo-fittmm"
KEY = "demo-fittmm-key"
API = "http://127.0.0.1:8000"

# Made-up demo account that only exists on the throwaway emulator
EMAIL = "alex@example.com"
PASSWORD = "DemoPass123"

BENCH = "Barbell Bench Press - Medium Grip"

# (days ago, [(exercise, sets, reps, pounds)])
PAST_WORKOUTS = [
    (9, [("Squats", 3, 5, 165), (BENCH, 3, 5, 105)]),
    (7, [("Deadlifts", 3, 5, 205), ("Romanian Deadlift", 3, 8, 115)]),
    (5, [("Squats", 3, 5, 175), (BENCH, 3, 5, 110)]),
    (3, [("Deadlifts", 3, 5, 215), ("Hip Thrusts", 3, 10, 135)]),
    (2, [("Squats", 3, 5, 180), (BENCH, 3, 5, 115)]),
]

# (days ago, pounds): a slow cut toward the 150 lb goal
WEIGH_INS = [(19, 158.4), (16, 157.6), (13, 157.0), (10, 156.2), (7, 155.8), (4, 155.0), (1, 154.6)]


def call(method, url, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(url, data=data, method=method)
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", f"Bearer {token}")
    with urllib.request.urlopen(request, timeout=30) as response:
        text = response.read().decode()
        return json.loads(text) if text else {}


def sign_in():
    call("POST", f"{AUTH}/accounts:signUp?key={KEY}",
         {"email": EMAIL, "password": PASSWORD, "returnSecureToken": True})
    first = call("POST", f"{AUTH}/accounts:signInWithPassword?key={KEY}",
                 {"email": EMAIL, "password": PASSWORD, "returnSecureToken": True})

    # Verify the email the normal way: ask for the link, then use its code
    call("POST", f"{AUTH}/accounts:sendOobCode?key={KEY}",
         {"requestType": "VERIFY_EMAIL", "idToken": first["idToken"]})
    codes = call("GET", f"{EMULATOR}/oobCodes")["oobCodes"]
    code = next(c["oobCode"] for c in codes if c["email"] == EMAIL and c["requestType"] == "VERIFY_EMAIL")
    call("POST", f"{AUTH}/accounts:update?key={KEY}", {"oobCode": code})

    # A fresh token carries email_verified, which the API requires
    again = call("POST", f"{AUTH}/accounts:signInWithPassword?key={KEY}",
                 {"email": EMAIL, "password": PASSWORD, "returnSecureToken": True})
    return again["idToken"]


def workout_payload(day, exercises):
    payload_exercises = []
    total = 0
    for name, sets, reps, pounds in exercises:
        rows = [{"set": i + 1, "reps": reps, "weight": pounds, "weightLbs": pounds} for i in range(sets)]
        volume = sets * reps * pounds
        total += volume
        payload_exercises.append({"name": name, "rating": 4, "sets": rows, "totalVolume": volume})
    return {
        "day": day.strftime("%A"),
        "date": f"{day.isoformat()}T17:30:00.000Z",
        "local_date": day.isoformat(),
        "exercises": payload_exercises,
        "totalVolume": total,
    }


def main():
    token = sign_in()
    today = date.today()
    call("GET", f"{API}/profile", token=token)

    for days_ago, pounds in WEIGH_INS:
        day = today - timedelta(days=days_ago)
        call("POST", f"{API}/profile/weights", {"weight": pounds, "recorded_on": day.isoformat()}, token)

    profile = call("PATCH", f"{API}/profile", {
        "fname": "Alex",
        "lname": "Rivera",
        "date_of_birth": "1998-05-14",
        "height": 66,
        "goal_weight": 150,
        "unit_system": "imperial",
    }, token)

    for days_ago, exercises in PAST_WORKOUTS:
        day = today - timedelta(days=days_ago)
        call("POST", f"{API}/workout/sessions", {"payload": workout_payload(day, exercises)}, token)

    sessions = call("GET", f"{API}/workout/sessions", token=token)
    print(f"Demo account ready: {EMAIL}, profile complete: {profile.get('profile_complete')}, "
          f"weight {profile.get('weight')} lb, {len(sessions)} past workouts, today is {today:%A %Y-%m-%d}")
    if not profile.get("profile_complete"):
        raise SystemExit("The profile should be complete so the app opens straight to Home")


if __name__ == "__main__":
    main()
