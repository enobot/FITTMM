# FITTMM

**Live site:** https://enobot.github.io/FITMM/

**Demo video:** https://youtu.be/qnr3QiOUB7o

FITTMM is a fitness web app I made for planning a training week, logging workouts, and tracking training volume (reps × weight). I wanted something simpler than most workout apps, where the plan comes first and the exercise library is there when you need it.

## Features

- Sign up and log in with Google or email
- Weekly plan builder: pick your days, then pick exercises for each day
- Record workouts set by set, in lb or kg
- Volume page with weekly and daily charts, body parts, and best sets
- Exercise library with 876 exercises, photos, steps and form tips
- Settings for profile, weight history, BMI, password and light/dark theme

## Built with

React (JavaScript), React Router, Firebase Authentication, FastAPI, SQLAlchemy and MySQL. The React app is on GitHub Pages, the API is on Render, and the database is on Aiven.

## Run it locally

1. Start the Firebase Auth emulator: `firebase emulators:start --only auth --project demo-fittmm`
2. API: in `backend/`, install `requirements.txt`, copy `.env.example` to `.env` and fill it in, then run `alembic upgrade head` and `uvicorn main:app --reload`
3. Website: in `frontend/`, run `npm install --legacy-peer-deps` and `npm start`

## Tests

- Frontend: `npm test` in `frontend/`
- Backend: `python -m pytest tests/` in `backend/`
- End to end: `.github/workflows/e2e.yml` runs the whole app with MySQL and clicks through it in a browser

GitHub Actions runs all of these on every push, and publishes the site from `main`.

## Author

Tracy Tran, Computer Science student at California State University, Fullerton
[GitHub](https://github.com/enobot)
