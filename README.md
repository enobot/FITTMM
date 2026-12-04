# FITTMM

**Live site:** https://enobot.github.io/FITMM/

FITTMM is a fitness web app for planning a training week, recording what you actually lifted, and watching your training volume grow. It's a React app (JavaScript) that signs in with Firebase (Google or email) and saves everything through my FastAPI API into a MySQL database.

FITTMM is my own project. I came up with the idea and the design, built the React app, rebuilt the accounts with Firebase, added the exercise library, volume tracking and the settings page, and set it up to deploy. The Android version lives in my other repository, [enobot/FITTMM](https://github.com/enobot/FITTMM), and uses the same API and accounts.

## Features

**Accounts**

- Sign up and log in with Google, or with email and password. Email accounts confirm their address before they can use the app.
- Forgot password sends a reset link by email.
- "Keep me signed in on this device" keeps you logged in across visits; unticked, you're signed out when the browser closes.
- A short welcome step asks for height, weight and units so BMI and weight trends work right away.

**Training**

- **Weekly plan builder.** Tick your training days, pick exercises for each day from the photo library or your own exercises, review the week, and save.
- **Recording workouts** set by set, in lb or kg, with a 1 to 5 rating per exercise.
- **Volume tracking.** Volume is reps × weight. The Volume page shows totals for 7 days to a year, week-over-week change, volume per week and per day, a body-part split, and each exercise's best set and estimated one-rep max (Epley).
- **Homepage** with this week's volume drawn as a loaded barbell, the week's plan with logged days ticked, today's session with photos, a progress chart, body stats and the plate calculator.

**Exercise library**

- 876 exercises with photos and step-by-step instructions, filterable by body part, equipment and level, plus any custom exercises you add.
- Each exercise page has form pointers, the muscles worked, and tutorial videos from YouTube.

**Settings**

- Profile, BMI, weight history with a chart, change password, connect or disconnect Google, light and dark themes, remove all training data, or delete the account.

**Tools:** the plate calculator (details in [docs/plate-calculator.md](docs/plate-calculator.md)) and BMI.

Apple sign-in and resetting a password by text message are already in the code but turned off, because they need paid setup (an Apple Developer membership, and Firebase's pay-as-you-go plan). Building with `REACT_APP_ENABLE_APPLE=true` or `REACT_APP_ENABLE_PHONE=true` turns them on.

## Technologies

| Part | Built with |
|---|---|
| Frontend | React 19 (Create React App), JavaScript, React Router 6, Recharts, Firebase Auth JS SDK |
| Backend | FastAPI, SQLAlchemy, Alembic migrations, firebase-admin (checks sign-in tokens), httpx (YouTube Data API) |
| Database | MySQL 8 or MariaDB |
| Exercise data | [free-exercise-db](https://github.com/yuhonas/free-exercise-db) (public domain), photos from the jsDelivr CDN at a pinned commit |
| Hosting | GitHub Pages for the React app, Render for the API (`render.yaml`), any MySQL host for the database |
| Tests and CI | Jest with React Testing Library, pytest with FastAPI's TestClient on SQLite, GitHub Actions |

## How it works

```
Browser (React on GitHub Pages)
   │  "Continue with Google" or email ──▶ Firebase Authentication
   │                                        │ gives the app an ID token
   └── fetch + Authorization: Bearer <ID token> ──▶ FastAPI on Render ──▶ MySQL
                                                       │
                                                       └──▶ YouTube Data API (cached)
```

- **Signing in.** Firebase opens Google's sign-in popup and handles the back and forth with Google, then gives the app an ID token. The app sends that token with every API request, and the API checks it with firebase-admin. The first request from a new account creates its row in the `users` table.
- **Data.** Every page calls the API through `src/api/workoutApi.js` and `src/api/accountApi.js`. The API validates the request with Pydantic and saves it with SQLAlchemy.
- **Database tables:** `users`, `weight_entries`, `workout_plans`, `workouts`, `exercises`, `workout_exercises`, `workout_sessions`, `user_progress`, `video_cache`. Alembic migrations create them; the API seeds the exercise library on startup.
- **GitHub Pages.** The site lives under `/FITMM/`, so the build sets `PUBLIC_URL` and React Router's `basename`. GitHub Pages shows `404.html` (a copy of the app) for unknown paths, so links like `/FITMM/volume` still open the app.

## Project structure

```
frontend/src/
  auth/         Firebase setup, sign-in helpers, auth context and route guard, sign-in layout
  pages/        Login, Signup, VerifyEmail, ForgotPassword, AuthAction (email links), Welcome,
                Homepage, ExerciseLibrary, ExerciseDetail, Volume, Settings (+ tests)
  components/   TopNav, PlateStack, ProfileForm, plan builder pages, RecordWorkout,
                TodaysBreakdown, MyProgress, PlateCalculator (+ tests)
  api/          workoutApi.js (plans, workouts), accountApi.js (profile, volume, videos)
  config/       features.js (turns Apple and phone recovery on or off)
  hooks/        useWorkoutPlan, useExerciseCatalog
  styles/       design tokens (colors, type sizes, light and dark themes)
backend/
  main.py       app setup, CORS, startup seeding, /health
  routers/      auth.py, profile.py, workout.py, bmi.py
  core/         database models, token checks, exercise library, volume, YouTube, schemas
  data/         exercise_library.json (876 exercises)
  alembic/      migrations
  tests/        pytest suites (SQLite)
.github/workflows/
  deploy-pages.yml   test, build and publish the React app to GitHub Pages
  tests.yml          backend and frontend tests and a production build on every push
render.yaml          deploys the API on Render
```

## Running it locally

**You need:** Node.js 20 or newer, Python 3.12, MySQL 8 or MariaDB, and the Firebase CLI (`npm install -g firebase-tools`). Locally the app signs in against the Firebase Auth emulator, so you don't need a Firebase project.

1. **Auth emulator.** From the repo root:

   ```bash
   firebase emulators:start --only auth --project demo-fittmm
   ```

   Verification emails and reset links aren't really sent; read them at `http://127.0.0.1:9099/emulator/v1/projects/demo-fittmm/oobCodes`.

2. **Database.** In MySQL or MariaDB:

   ```sql
   CREATE DATABASE fitness_app;
   CREATE USER 'fitness_user'@'localhost' IDENTIFIED BY 'somepassword';
   GRANT ALL PRIVILEGES ON fitness_app.* TO 'fitness_user'@'localhost';
   FLUSH PRIVILEGES;
   ```

3. **API.** From `backend/`:

   ```bash
   python -m venv venv
   source venv/bin/activate        # Windows: venv\Scripts\activate
   pip install -r requirements.txt
   cp .env.example .env            # Windows: copy .env.example .env
   alembic upgrade head
   uvicorn main:app --reload
   ```

   Fill in `DATABASE_URL` and `SECRET_KEY` in `.env` (`.env.example` explains each one) and keep `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099`. Never commit `.env`. The API runs at http://127.0.0.1:8000 with docs at `/docs`.

4. **React app.** From `frontend/`:

   ```bash
   npm install --legacy-peer-deps
   npm start
   ```

   `--legacy-peer-deps` is needed or npm tries to add packages that aren't in `package-lock.json`. The app runs at http://localhost:3000. With the emulator, "Continue with Google" opens a stand-in sign-in page where you make up an account.

## Deploying

The order matters: Firebase first, then the database and API, then the website.

### 1. Firebase (free Spark plan)

1. Create a project at https://console.firebase.google.com and add a **Web app**. Keep the config it shows (`apiKey`, `authDomain`, `projectId`, `appId`).
2. **Authentication > Sign-in method:** turn on **Email/Password** and **Google**.
3. **Authentication > Settings > Authorized domains:** add `enobot.github.io`.
4. **Authentication > Templates:** for each email, choose *Customize action URL* and set `https://enobot.github.io/FITMM/auth/action`.

### 2. MySQL database

Any MySQL 8 or MariaDB host works. Aiven has a free MySQL plan: create the service and copy its host, port, user, password and database name. The API's `DATABASE_URL` is written as:

```
mysql+mysqlconnector://USER:PASSWORD@HOST:PORT/DATABASE
```

Leave off any `?ssl-mode=...` part; the driver uses an encrypted connection on its own when the server offers one.

### 3. API on Render

In Render, choose **New > Blueprint** and pick this repository. `render.yaml` builds `backend/Dockerfile`, runs the migrations on start, sets the production settings, generates `SECRET_KEY`, and allows requests from `https://enobot.github.io`. Render asks for `DATABASE_URL`, `FIREBASE_PROJECT_ID` and the optional `YOUTUBE_API_KEY`. When it's live, `https://<service-name>.onrender.com/health` returns `{"status": "ok"}`. Free Render services sleep when nobody uses them, so the first request after a break can take up to a minute.

### 4. React app on GitHub Pages

1. **Settings > Pages > Source:** choose **GitHub Actions**.
2. **Settings > Secrets and variables > Actions > Variables:** add `REACT_APP_API_URL` (the Render address) and `REACT_APP_FIREBASE_API_KEY`, `REACT_APP_FIREBASE_AUTH_DOMAIN`, `REACT_APP_FIREBASE_PROJECT_ID`, `REACT_APP_FIREBASE_APP_ID` from step 1. These are public identifiers, not secrets.
3. Push to `main` (or run the workflow from the Actions tab). `deploy-pages.yml` runs the tests, builds the app for `/FITMM/`, and publishes it. It stops with a clear message if a variable is missing.

## How to use

1. Sign up with Google or email, then fill in a short profile (or skip it).
2. Build your weekly plan: tick your training days, pick exercises for each one, review, and save.
3. Each training day, record your sets. The homepage, Volume page and progress chart update from what you log.
4. Don't know a lift? Open it in Exercises for photos, steps, form pointers and videos.
5. In Settings, log your weight, set a goal, and switch units or theme.

## Testing

| Suite | Command | What it covers |
|---|---|---|
| Frontend | `npm test -- --watchAll=false` (from `frontend/`) | Plate calculator, sign-up and log-in pages, password rules and strength, phone formatting, Firebase error messages, units and age, the reset page, that Apple and reset-by-text stay hidden unless turned on, that a blocked Google popup shows a message, and the page-not-found route |
| Backend | `python -m pytest tests/ -v` (from `backend/`, after installing `requirements.txt` and `requirements_test.txt`) | Firebase tokens (new user, unverified email refused, verified email links an old account, takeover blocked, bad token), profile age and BMI, birthday and unit checks, weight history, the exercise library and filters, per-user custom exercises, volume totals and time zones, video search, data wipe and account deletion, form pointers |
| End to end | `.github/workflows/e2e.yml` (Playwright, in `e2e/`) | Runs the whole app the way it's deployed: MySQL 8.4, the API built from `backend/Dockerfile`, the Firebase Auth emulator, and the production build served from `/FITMM/`. A real browser signs up with email, verifies the address, fills in the welcome step, builds a plan, records a workout, checks the volume, reloads, logs out and back in, signs in with Google in a popup, and opens an unknown address. Then it checks the rows in MySQL |

Results from Dec 4, 2026:

- **Frontend:** 21 of 21 passed (Windows 11, Node 26.13.0).
- **Backend, frontend and production build on GitHub Actions** (Ubuntu, Python 3.12, Node 22): passed.
- **End to end on GitHub Actions:** 4 of 4 passed. MySQL then held 2 users (the email one and the Google one), 1 plan, 1 logged workout, 1 weigh-in and the 876 library exercises. The workout's volume showed as 2,210 lb on the homepage and the Volume page, which matches 5 × 135 + 5 × 155 + 8 × 95.
- **Checkboxes:** the plan builder's day checkboxes all line up in one column (checked by measuring each checkbox's position), and so do the review page's checkboxes when a name wraps.

**Not tested yet:** the live site with the real Firebase project and the hosted API and database, and Google's real sign-in popup (the end-to-end test uses the Firebase emulator's stand-in Google page).

## Security and privacy

- Passwords are handled by Firebase; my database doesn't store them. Older accounts from the original project have Argon2 password hashes.
- Every API request needs a Firebase ID token, which expires after an hour, and the API checks it each time. Email accounts must verify their address first, and the API refuses their tokens until they do.
- Each user can only read and change their own plan, workouts and weigh-ins.
- The API checks every request with Pydantic, and in production only accepts browser requests from `https://enobot.github.io`.
- Deleting the account asks for your password (or Google) again first.
- The YouTube key stays on the server, and searches are cached and capped per user.

Known limits: the ID token is kept in `localStorage`, which a cross-site scripting bug could read, and the API has no rate limiting beyond what Firebase does for sign-in.

## Author

Tracy Tran, Computer Science student at California State University, Fullerton (graduating May 2027).
[tracythutran.com](https://www.tracythutran.com) · [GitHub](https://github.com/enobot)
