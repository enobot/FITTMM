# FITTMM

**Live site: https://enobot.github.io/FITMM/**

A fitness web app for planning a training week, recording what you actually lifted, and watching your training volume grow. It started as a three-person team project for a software engineering course: a React and FastAPI web app backed by MySQL. I've since rebuilt the accounts, added an exercise library with photos and tutorial video search, volume tracking and a settings page, and made it deployable to GitHub Pages.

The Android app lives in the original repository, [enobot/FITTMM](https://github.com/enobot/FITTMM).

## Overview

I came up with the idea and led the team. I wanted something simpler than most workout apps: decide which exercises go on which days, follow that plan, log your sets, and see your progress, without wading through a giant exercise library first. It's meant for people who lift and want a light weekly structure. The library is there when you need it: if you don't know a lift, open it to see photos, steps, form pointers and a link to tutorial videos.

## Two ways to run it

The same React code runs in two modes, chosen at build time:

| | **Standalone** (the live site) | **Full stack** |
|---|---|---|
| Accounts | Email and password, kept in the visitor's browser | Firebase Authentication: email, Google, Apple, phone recovery |
| Data | `localStorage` in the visitor's browser | FastAPI + MySQL/MariaDB, shared with the Android app |
| Hosting | GitHub Pages, deployed by GitHub Actions on every push to `main` | Firebase Hosting (web) and any Docker host (API) |
| Build flag | `REACT_APP_STORAGE=standalone` | none |

Standalone mode exists so the app can be used at a public URL with no server, database or paid accounts. It answers the same API routes as the FastAPI backend, with the same validation and response shapes, from browser storage, so every page works unchanged in both modes.

## Features

**Accounts**

- **Sign up and log in** with email and password. A password strength meter, a 13+ age check, and a welcome step for height, weight and units.
- **Stay signed in.** "Keep me signed in on this device" keeps you logged in across visits; unticked, you're signed out when the browser closes.
- **Full-stack mode adds** Google and Apple sign-in, email verification, and password reset by email link or by a code texted to a recovery phone.

**Training**

- **Weekly plan builder.** Tick your training days, then choose exercises for each one from the photo library or your own exercises, review the week, and save.
- **Recording workouts** set by set, in lb or kg, with a 1 to 5 rating per exercise. Days with nothing planned point you to the plan instead.
- **Volume tracking.** Volume is reps × weight. The Volume page shows totals for 7 days to a year, week-over-week change, volume per week and per day, a body-part split, and each exercise's best set and estimated one-rep max (Epley).
- **Homepage** led by this week's volume drawn as a loaded barbell (one plate per training day, thicker for more volume), the week's plan with logged days ticked, today's breakdown with photos, the progress chart, body stats and the plate calculator.

**Exercise library**

- **876 exercises with photos and step-by-step instructions**, filterable by body part, equipment and level, plus any custom exercises you add.
- **Form pointers** written for each movement pattern, the muscles worked, and a YouTube search for "how to do … proper form". Full-stack mode with a YouTube API key also lets you pick and play a video on the page.

**Settings**

- Profile: name, birthday (age is calculated), gender, height, current and goal weight, and imperial or metric units.
- BMI with its category, and a weight history with a trend chart; logging a new weigh-in keeps the previous one.
- Change your password, switch between light and dark themes, remove all training data, or delete the account.

**Tools:** the plate calculator (lb or kg, details in [docs/plate-calculator.md](docs/plate-calculator.md)) and BMI.

## Technologies

| Part | Built with |
|---|---|
| Frontend | React 19 (Create React App), React Router 6, Recharts, self-hosted Big Shoulders Display and Barlow fonts |
| Standalone storage | `localStorage`, Web Crypto (PBKDF2-SHA256 password hashing) |
| Full-stack sign-in | Firebase Auth JS SDK (loaded only in full-stack builds) |
| Backend | FastAPI, SQLAlchemy, Alembic, MySQL or MariaDB, firebase-admin (ID token verification), httpx (YouTube Data API) |
| Exercise data | [free-exercise-db](https://github.com/yuhonas/free-exercise-db) (public domain), photos served from the jsDelivr CDN at a pinned commit |
| Hosting and CI | GitHub Pages and GitHub Actions; Firebase Hosting and Docker for full stack |
| Tests | Jest with React Testing Library, pytest with FastAPI's TestClient on SQLite |

## Architecture

```
Standalone (GitHub Pages)

  Browser (React)
     │ pages call the same API functions in both modes
     ▼
  api/backendFetch.js ── standalone ──▶ local/localApi.js ──▶ localStorage
     │                                   (same routes, validation and JSON as FastAPI)
     │                  local/localAuth.js: accounts, PBKDF2 hashes, sign-in tokens
     │
     └── full stack ──▶ fetch + Bearer <Firebase ID token> ──▶ FastAPI ──▶ MySQL / MariaDB
                        Firebase JS SDK ──▶ Firebase Auth          └──▶ YouTube Data API (cached)
```

- **One seam for data.** Every API call goes through `backendFetch`. In standalone builds it hands the request to `local/localApi.js`, which routes it like FastAPI does and returns a normal `Response`, so the pages don't know which backend they're using.
- **One seam for sign-in.** `auth/firebase.js` returns either the Firebase SDK or `local/localAuth.js`, which offers the same calls the app makes on Firebase (`createUserWithEmailAndPassword`, `onIdTokenChanged`, `updatePassword`, and so on). Methods that need a server fail with Firebase's own "not allowed" error, and the pages hide those options.
- **Same numbers in both modes.** `local/volume.js` is a line-for-line JavaScript copy of `backend/core/volume.py`, and its tests use the backend's test cases.
- **Exercise library.** The API seeds `backend/data/exercise_library.json` into the `exercises` table. Standalone builds copy the same file into `public/data/` at build time (`scripts/copy-exercise-library.js`) and load it on first use.
- **GitHub Pages routing.** The site is served from `/FITMM/`, so the build sets `PUBLIC_URL` and React Router's `basename`. GitHub Pages serves `404.html` (a copy of `index.html`) for unknown paths, so deep links like `/FITMM/volume` load the app.

Database tables (full stack): `users`, `weight_entries`, `workout_plans`, `workouts`, `exercises`, `workout_exercises`, `workout_sessions`, `user_progress`, `video_cache`.

## Project structure

```
frontend/src/
  config/         mode.js: standalone or full stack, and which features each has
  local/          standalone mode: localApi (routes), localAuth (accounts), localStore,
                  volume, exerciseLibrary (+ tests)
  auth/           Firebase setup, sign-in helpers, auth context and route guard, auth layout
  pages/          Login, Signup, VerifyEmail, ForgotPassword, AuthAction (email links), Welcome,
                  Homepage, ExerciseLibrary, ExerciseDetail, Volume, Settings (+ tests)
  components/     TopNav, PlateStack, ProfileForm, plan flow, RecordWorkout, TodaysBreakdown,
                  MyProgress, PlateCalculator (+ tests)
  api/            backendFetch.js, workoutApi.js (plans, sessions), accountApi.js (profile, volume, videos)
  hooks/          useWorkoutPlan, useExerciseCatalog
  styles/         design tokens (colors, type scale, light and dark themes)
frontend/scripts/ copy-exercise-library.js (runs before start and build)
backend/
  main.py         app setup, CORS, gzip, startup seeding, /health
  routers/        auth.py, profile.py, workout.py (plans, exercises, videos, sessions, volume), bmi.py
  core/           database models, security (JWT + Firebase), firebase_auth, exercise_library,
                  volume, youtube, crud, schemas
  data/           exercise_library.json (876 exercises)
  alembic/        migrations
  tests/          pytest suites (SQLite)
.github/workflows/
  deploy-pages.yml  test, build in standalone mode and publish to GitHub Pages
  tests.yml         backend and frontend tests and both builds on every push
firebase.json       Firebase Hosting config and the local Auth emulator
docker-compose.yml  self-hosted API + MariaDB
```

## Running locally

**Prerequisites:** Node.js 20 or newer. For full stack also Python 3.12, MySQL 8 or MariaDB, and the Firebase CLI (`npm install -g firebase-tools`).

```bash
git clone https://github.com/enobot/FITMM.git
cd FITMM/frontend
npm install --legacy-peer-deps
```

`--legacy-peer-deps` is required: without it, npm tries to add peer packages that aren't in `package-lock.json` and the install fails.

### Standalone (no server)

macOS or Linux:

```bash
REACT_APP_STORAGE=standalone npm start
```

Windows PowerShell:

```powershell
$env:REACT_APP_STORAGE="standalone"; npm start
```

The app runs at http://localhost:3000. Accounts and data stay in that browser.

### Full stack

1. **Auth emulator.** From the repo root: `firebase emulators:start --only auth --project demo-fittmm`. It runs on port 9099. Verification emails and texted codes aren't sent anywhere; read them at `http://127.0.0.1:9099/emulator/v1/projects/demo-fittmm/oobCodes` and `.../verificationCodes`.
2. **Database.** Create a database and user in MySQL or MariaDB:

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

   Fill in `DATABASE_URL` and `SECRET_KEY` in `.env` (`.env.example` explains each setting) and keep `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099` for local work. Never commit `.env`. The API runs at http://127.0.0.1:8000 with interactive docs at `/docs`.
4. **Web app.** From `frontend/`: `npm start`. Through `.env.development` it signs in against the emulator, where "Continue with Google" and "Continue with Apple" open a stand-in sign-in page.

## Deploying

### GitHub Pages (standalone)

`.github/workflows/deploy-pages.yml` runs on every push to `main`: it installs, runs the frontend tests, builds with `REACT_APP_STORAGE=standalone` and `PUBLIC_URL=/<repository>`, adds `404.html`, and publishes to GitHub Pages. The repository's **Settings > Pages > Source** must be set to **GitHub Actions**. The site appears at `https://<owner>.github.io/<repository>/`.

### Full stack

1. **Firebase project.** Create a project at console.firebase.google.com and add a Web app. Under **Authentication > Sign-in method** enable Email/Password, Google, Apple and Phone (Apple needs an Apple Developer Program membership; phone codes need the pay-as-you-go Blaze plan). Add your site under **Authorized domains**, and under **Templates** set each email's action URL to `https://<your-site>/auth/action`.
2. **API and database.** Deploy `backend/` with its `Dockerfile` (it runs `alembic upgrade head` on start and listens on `$PORT`) to any Docker host, with a MySQL 8 or MariaDB database. Set:

   | Variable | Value |
   |---|---|
   | `DATABASE_URL` | `mysql+mysqlconnector://user:password@host:3306/fitness_app` |
   | `SECRET_KEY` | a long random string (`python -c "import secrets; print(secrets.token_hex(32))"`) |
   | `FIREBASE_PROJECT_ID` | your Firebase project ID |
   | `CORS_ORIGINS` | your site's origin(s), comma-separated |
   | `ENABLE_LEGACY_PASSWORD_AUTH` | `false` |
   | `SEED_DEMO_USER` | `false` |
   | `YOUTUBE_API_KEY` | optional; a key restricted to YouTube Data API v3 |

   Don't set `FIREBASE_AUTH_EMULATOR_HOST` in production. The health check is `GET /health`. To self-host on one machine, copy `.env.compose.example` to `.env`, fill it in, and run `docker compose up -d --build`, with HTTPS in front (Caddy or nginx).
3. **Web app.** In `frontend/`, copy `.env.example` to `.env.production.local`, fill in the Firebase web config and `REACT_APP_API_URL`, then from the repo root run `npm --prefix frontend run build`, `firebase use --add` and `firebase deploy --only hosting`.

## How to use

1. Create an account, then fill in a short profile (or skip it).
2. Build your weekly plan: tick your training days, pick exercises for each, review, and save.
3. Each training day, record your sets. The homepage, Volume page and progress chart update from what you log.
4. Don't know a lift? Open it in Exercises for photos, steps, form pointers and tutorial videos.
5. In Settings, log your weight, set a goal, and switch units or theme.

## Testing and validation

| Suite | Command | Covers |
|---|---|---|
| Frontend | `npm test -- --watchAll=false` (from `frontend/`) | Plate calculator, sign-up and log-in pages, password rules, units and age; standalone mode: the local API's routes, validation and per-account isolation, local accounts (hashing, sign-in, sign-out revoking tokens, password change, deletion), volume against the backend's own test cases, and which features each build mode shows |
| Backend | `python -m pytest tests/ -v` (from `backend/`, after installing `requirements.txt` and `requirements_test.txt`) | Firebase tokens (new user, unverified email refused, verified email links an old account, takeover blocked, bad token), profile age and BMI, birthday and unit validation, weight history, the seeded library and its filters, per-user custom exercise names, volume totals and timezone handling, video search with and without a key, legacy auth switch, data wipe and account deletion, form pointers |
| CI | `.github/workflows/tests.yml` | Both suites, plus full-stack and standalone production builds, on every push |

Results from Dec 3, 2026:

- **Frontend:** 40 of 40 passed on Windows 11 with Node 26.13.0.
- **Standalone end to end**, in a browser against the production build served from `/FITMM/` as GitHub Pages serves it: sign-up and the welcome step, building a plan for chosen days, reviewing and saving it, recording a workout (2,210 lb, checked by hand), the homepage and Volume page totals, the library and an exercise page, Settings, log-out, a wrong password refused, logging back in, staying signed in after a reload, deep links, phone-width layouts, and light and dark themes.

## Security and privacy

**Standalone (the live site)**

- Nothing is sent to a server: accounts, plans, workouts and weigh-ins stay in the visitor's browser `localStorage`. The site loads exercise photos from the jsDelivr CDN and has no analytics.
- Passwords are stored only as salted PBKDF2-SHA256 hashes (600,000 iterations) made with the browser's Web Crypto API.
- Each request needs the signed-in session's token, and each account can only read its own data. Signing in or out revokes the previous token.
- Anyone using the same browser profile can read or clear its site data, so standalone accounts are as private as the browser itself. Data isn't synced between devices, and clearing site data deletes it. A forgotten password can't be reset; the account can be removed from the browser and created again.

**Full stack**

- Passwords are handled by Firebase Authentication; FITTMM's own database stores none for Firebase accounts. Legacy accounts' passwords are hashed with Argon2.
- Firebase ID tokens expire after an hour and are verified on every API request; unverified email accounts are refused by both the app and the API.
- Phone recovery never creates accounts, and deleting the account asks for your password (or Google or Apple) again first.
- Requests are validated by Pydantic schemas; CORS is limited to the configured site in production. The YouTube key stays on the server, and searches are cached and capped per user.

Limitations: the full-stack ID token is kept in `localStorage`, which a cross-site scripting bug could read, and the API has no rate limiting beyond what Firebase applies to sign-in.

## Limitations and future work

- Standalone accounts live in one browser: no sync, no email-based reset, and no backup or export yet.
- GitHub Pages answers deep links with a 404 status before the app loads them; visitors don't see it, but link checkers do.
- Full-stack items not yet covered by automated tests: Google and Apple through their real sign-in windows, real SMS and email delivery, a live YouTube API key, and the Docker image itself.
- Tokens moved to httpOnly cookies, and API rate limiting.

## Team

| Who | What |
|---|---|
| **Tracy Tran ([@enobot](https://github.com/enobot))** | Project idea, team lead and repository owner; React frontend; Android app; later the session, body-part and account-wipe endpoints |
| **[@IsaacMorrell13](https://github.com/IsaacMorrell13)** | FastAPI backend and MySQL schema |
| **[@g-mora5](https://github.com/g-mora5)** | FastAPI backend and MySQL schema |

## Author

Tracy Tran, Computer Science student at California State University, Fullerton (graduating May 2027).
[tracythutran.com](https://www.tracythutran.com) · [GitHub](https://github.com/enobot)
