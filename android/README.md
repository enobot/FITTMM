# FITTMM for Android

A fitness app for planning a training week, recording the sets you actually lifted, and watching your training volume grow. This folder is the whole Android app. The website and its API are in `../web`.

## What it does

- **Sign up and log in** with an email and password, or with the Google account on the phone. Firebase Authentication checks who you are.
- **Weekly plan:** pick your training days and the exercises for each day, optionally from a suggested split (Upper/Lower and others).
- **Record workouts:** log sets, reps and weight in pounds or kilograms, and rate each exercise from 1 to 5. Volume is reps times weight.
- **Progress:** the home screen shows this week's volume, today's session, a progress chart for your top exercises (10, 30 or 90 days) and a Body card with your weight trend and BMI. The Volume page shows totals by week, day and body part, and your best set for each exercise.
- **Exercise library:** 876 exercises with photos and steps, searchable and filterable by muscle group, equipment and level. The video button opens a YouTube search.
- **Plate calculator** in lb or kg, plus **settings** for your profile, weight history, light or dark theme, removing your data and deleting your account.

## Tech stack

| Part | What I used |
|---|---|
| Languages | Kotlin for the screens, Java for the data and logic |
| UI | Jetpack Compose, Material 3, custom chart views, Coil for images |
| Sign-in | Firebase Authentication (Firebase BOM 33.7.0), Android Credential Manager, Sign in with Google (`googleid`) |
| Data on the phone | JSON files in the app's private storage, answered by `LocalServer` |
| Build | Gradle, Android Gradle Plugin, JDK 17, minSdk 24, targetSdk 35 |
| Tests | JUnit (72 unit tests) |
| CI | GitHub Actions runs the tests and builds a release APK (`.github/workflows/android.yml`) |

## Where to find the database

There is no database server. Each account's profile, plan, workouts, weigh-ins and custom exercises are saved as one JSON file in the app's private storage, in `files/accounts/` on the phone. Nothing is sent to a server, and Android's cloud backup is turned off, so uninstalling the app or **Delete account** in Settings erases the data.

- The code that reads and writes the files: `app/src/main/java/com/fittmm/app/data/PhoneData.java` and `LocalServer.java`.
- The exercise library is a read-only file bundled in the app: `app/src/main/assets/exercise_library.json` (from [free-exercise-db](https://github.com/yuhonas/free-exercise-db), public domain).
- Firebase Authentication (project `fittmm`) holds only the sign-in: the email and password (hashed) or the Google identity. It holds no workout data.
- The website's MySQL database (hosted on Aiven, code in `../web/backend`) is not used by the Android app.

## APIs used

| API or service | Used for |
|---|---|
| Firebase Authentication | Email and password sign-up and log-in, Google sign-in, password reset email, deleting the sign-in |
| Android Credential Manager with Sign in with Google | Shows the Google accounts on the phone and returns a Google ID token, which goes to Firebase |
| FITTMM API (FastAPI on Render) | Only `POST /stats/visit`, an anonymous visit count (a random ID, no email or name) |
| YouTube search link | Opens a search URL for an exercise. There is no YouTube API key |

The data code still uses the website API's paths (such as `GET /profile` and `PUT /workout/plan`), but `LocalServer` answers them on the phone, so they are not network calls.

## Where things are

| Folder | What is in it |
|---|---|
| `app/src/main/kotlin/com/fittmm/app/ui/` | The Compose screens (auth, home, plan, record, library, settings) and the theme |
| `app/src/main/java/com/fittmm/app/data/` | Repositories, `LocalServer`, `PhoneData` |
| `app/src/main/java/com/fittmm/app/logic/` | Logic that doesn't depend on the screen: volume, BMI, plate math, recommendations, account and sign-in rules |
| `app/src/test/` | The JUnit tests |
| `app/src/main/assets/` | The bundled exercise library |

## Build and run

1. Open this `android/` folder in Android Studio, or run `./gradlew assembleDebug`.
2. Put a `google-services.json` from the Firebase project in `app/` (it is git-ignored). In the Firebase console, turn on Email/Password and Google under Authentication > Sign-in method, and add your debug SHA-1 and SHA-256 fingerprints to the Android app. Without the file, debug builds sign in to a local test account (`test-account@example.com`) and release builds show an error.
3. Run the tests with `./gradlew testDebugUnitTest`.
