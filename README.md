# FITTMM

**Live site:** https://enobot.github.io/FITMM/

**Demo video (website):** https://youtu.be/qnr3QiOUB7o

**Demo video (Android):** [FITTMM_Android_Demo.mp4](FITTMM_Android_Demo.mp4)

FITTMM is a fitness app I made, for the web and Android, for planning a training week, logging workouts, and tracking training volume (reps × weight). I wanted something simpler than most workout apps, where the plan comes first and the exercise library is there when you need it. The website and the Android app share one account and one API, so a workout logged on the phone shows up on the website.

## Features

- Sign up and log in with Google or email
- Weekly plan builder: pick your days, then pick exercises for each day
- Record workouts set by set, in lb or kg
- Volume page with weekly and daily charts, body parts, and best sets
- Exercise library with 876 exercises, photos, steps and form tips
- Settings for profile, weight history, BMI, password and light/dark theme

## Android app

The Android app in `android/` has the same plan builder, workout recording, volume charts, exercise library, plate calculator and settings, plus a home screen with today's session, a progress chart and a Body card for quick weigh-ins.

- Build it in Android Studio, or run `./gradlew assembleDebug` in `android/`. The debug build signs in through the Auth emulator and calls the API on your computer (10.0.2.2 from the emulator).
- `.github/workflows/android.yml` runs the unit tests and builds a release APK whenever `android/` changes. For a release that uses the live API, set the `FITTMM_API_URL` variable and the `GOOGLE_SERVICES_JSON` secret.
- `.github/workflows/android-demo.yml` records the Android demo on an emulator, with `demo/android/` setting up a demo account and tapping through the app.

## Visitor counts

Both apps tell the API when they're opened, so I can see how many people use each one. Signed in with an email listed in the API's `STATS_ADMIN_EMAILS` setting, Settings shows a **Visitors** link to `/stats`: visitors per app today, in the last 7 and 30 days, signed-in accounts, and a day-by-day chart.

- **What's sent:** a random ID the app makes for itself (kept in the browser's local storage or the app's private settings) and which app it is. When someone is signed in, the visit is tied to their account.
- **What's stored:** a SHA-256 hash of that ID, the app, the UTC day and the account if any. No names, emails, IP addresses or page lists. Each browser or phone counts at most once a day per app.
- **How long:** visits older than 400 days are deleted when the API starts (`VISIT_RETENTION_DAYS`). Deleting an account keeps its visits but unlinks them.
- **Opting out:** the website sends nothing when the browser has Global Privacy Control or Do Not Track turned on.
- **Limits:** it counts browsers and phones, not people, so clearing site data or switching browsers counts as a new visitor. Anyone can call the visit endpoint, so the numbers could be inflated on purpose.

## Built with

React (JavaScript), React Router, Firebase Authentication, FastAPI, SQLAlchemy and MySQL. The React app is on GitHub Pages, the API is on Render, and the database is on Aiven. The Android app is written in Kotlin and Java with Material 3.

## Run it locally

1. Start the Firebase Auth emulator: `firebase emulators:start --only auth --project demo-fittmm`
2. API: in `backend/`, install `requirements.txt`, copy `.env.example` to `.env` and fill it in, then run `alembic upgrade head` and `uvicorn main:app --reload`
3. Website: in `frontend/`, run `npm install --legacy-peer-deps` and `npm start`

## Tests

- Frontend: `npm test` in `frontend/`
- Backend: `python -m pytest tests/` in `backend/`
- End to end: `.github/workflows/e2e.yml` runs the whole app with MySQL and clicks through it in a browser
- Android: `./gradlew testDebugUnitTest` in `android/`

GitHub Actions runs all of these on every push, and publishes the site from `main`.

## Author

Tracy Tran, Computer Science student at California State University, Fullerton
[GitHub](https://github.com/enobot)
