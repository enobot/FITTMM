# FITTMM

**Live site:** https://enobot.github.io/FITTMM/

**Demo video (website):** https://youtu.be/qnr3QiOUB7o

**Demo video (Android):** [FITTMM_Android_Demo.mp4](FITTMM_Android_Demo.mp4)

FITTMM is a fitness app I made, for the web, Android and iPhone, for planning a training week, logging workouts, and tracking training volume (reps × weight). I wanted something simpler than most workout apps, where the plan comes first and the exercise library is there when you need it. The website keeps its accounts and workouts in the API's database. The Android app signs in with Firebase (email and password, or Google) and keeps everything on the phone, so the two don't share data. There is also an iPhone app, still in testing, that has no sign-in and keeps everything on the phone.

## Features

- Sign up and log in with Google or email on the website, and with Google or email on Android
- Weekly plan builder: pick your days, then pick exercises for each day
- Recommend a workout (website): choose muscle growth or strength, focus muscles, days and split, get a week with sets, reps, rest and progression plus the research behind it, then swap or edit it before saving
- Record workouts set by set, in lb or kg
- Volume page with weekly and daily charts, body parts, and best sets
- Exercise library with 876 exercises, photos, steps and form tips
- Settings for profile, weight history, BMI, password and appearance
- Appearance (website): System, Light or Dark, and your own color palettes, built by hand or from one color, with a live preview and contrast checks. Saved to your account

## Android app

The Android app in `android/` has the same plan builder, workout recording, volume charts, exercise library, plate calculator and settings, plus a home screen with today's session, a progress chart and a Body card for quick weigh-ins. "Recommend a workout" suggests a cited weekly plan from the same rules as the website (`logic/Recommender.java` mirrors `frontend/src/plan/recommend.js`).

**Sign-in goes through Firebase; data stays on the phone.** Sign-in and sign-up use Firebase Authentication, with an email and password or the Google account picked on the phone (Android's Credential Manager). Firebase holds the email, the password (hashed) or the Google identity, and can send a password reset email. The app keeps only the account's email, to tell accounts apart, and its name. Each account's profile, plan, logged workouts, weigh-ins and custom exercises are saved in a JSON file in the app's private storage (`files/accounts/`). Nothing else is sent to Firebase or the FITTMM API, and Android's cloud backup is turned off for the app.

- Uninstalling the app, or **Delete account** in Settings, erases that data for good. Delete account also deletes the Firebase sign-in first; if Firebase asks for a recent login, nothing is deleted and the app says so. There's no copy anywhere else.
- Anyone who can unlock the phone can open the app, the same as any other app's local data.
- The repositories still use the API's paths (`GET /profile`, `PUT /workout/plan`, ...), but `LocalServer.java` answers them on the phone with the same JSON and rules as the FastAPI routes. Its unit tests mirror the server's tests.
- The 876-exercise library ships inside the app (`app/src/main/assets/exercise_library.json`). It comes from [free-exercise-db](https://github.com/yuhonas/free-exercise-db), which is public domain (Unlicense), at commit `f00c92c`. Exercise photos still load from that commit on the jsDelivr CDN, and "Watch videos" opens a YouTube search.
- The only network call left is the anonymous visit count (see below).

Building it:

- Build it in Android Studio, or run `./gradlew assembleDebug` in `android/`.
- Sign-in needs a `google-services.json` from the Firebase project in `android/app/`. In the Firebase console, turn on Email/Password and Google under Authentication > Sign-in method. It also holds the OAuth web client ID for Google, and register the app's SHA-1 signing fingerprint for the `com.fittmm.app` Android client in the same Google Cloud project. Without the file, debug builds sign in to a local test account (`test-account@example.com`) so the app can still be tried on an emulator, and release builds show an error instead. Real Google sign-in needs a phone with a Google account; the emulator image here can't add one.
- `.github/workflows/android.yml` runs the unit tests and builds a release APK whenever `android/` changes. It reads the `GOOGLE_SERVICES_JSON` secret for the client ID, and the `FITTMM_API_URL` variable for the visit count.
- `.github/workflows/android-demo.yml` and `demo/android/` record the older demo, which signed in through the Firebase Auth emulator and the API. They haven't been updated for phone-only accounts yet.

## iPhone app

The iPhone app in `ios/` is written in Swift with SwiftUI and Swift Charts, for iOS 17 and later. It has the Android app's plan builder, "Recommend a workout", workout recording, volume charts, exercise library, BMI and plate calculators, home screen and settings.

**It isn't on the App Store yet.** It builds for the iOS Simulator, where its screen tests are still being finished, and it hasn't been tried on a physical iPhone.

- There's no sign-in and no visit counter, so it's one person per phone. The profile on first launch is optional.
- Your profile, plan, workouts, weigh-ins and custom exercises are saved in one JSON file in the app's private storage, left out of iCloud backup. Deleting the app erases it.
- It ships the same exercise library file as the Android app. Exercise photos load from the jsDelivr CDN, and the video button opens a YouTube search.
- The rules and math are in the `ios/FittmmCore` Swift package, apart from the screens, with unit tests ported from the Android app's.

Building it needs a Mac with Xcode: install [XcodeGen](https://github.com/yonaskolb/XcodeGen), run `xcodegen generate` in `ios/`, and open `FITTMM.xcodeproj`. `.github/workflows/ios.yml` runs the unit tests and the UI flows in the Simulator.

## Visitor counts

The website and the Android app tell the API when they're opened, so I can see how many people use each one. Signed in with an email listed in the API's `STATS_ADMIN_EMAILS` setting, Settings shows a **Visitors** link to `/stats`: visitors per app today, in the last 7 and 30 days, signed-in accounts, and a day-by-day chart.

- **What's sent:** a random ID the app makes for itself (kept in the browser's local storage or the app's private settings) and which app it is. When someone is signed in on the website, the visit is tied to their account. Android visits are always anonymous.
- **What's stored:** a SHA-256 hash of that ID, the app, the UTC day and the account if any. No names, emails, IP addresses or page lists. Each browser or phone counts at most once a day per app.
- **How long:** visits older than 400 days are deleted when the API starts (`VISIT_RETENTION_DAYS`). Deleting an account keeps its visits but unlinks them.
- **Opting out:** the website sends nothing when the browser has Global Privacy Control or Do Not Track turned on.
- **Limits:** it counts browsers and phones, not people, so clearing site data or switching browsers counts as a new visitor. Anyone can call the visit endpoint, so the numbers could be inflated on purpose.

## Appearance and palettes

**Settings → Appearance** on the website. Pick the default FITTMM look, one of five presets (Forest, Ember, Plum, Lagoon, Graphite) or your own palette. A palette is six colors (primary, secondary, accent, background, surface, text) for light and for dark; the rest of the page colors are worked out from them. Success, warning, error, plate and progress chart colors never change.

- The browser keeps a copy for each account, so the look applies before the page draws and changes made offline are sent later. Signing out goes back to the default look.
- The API stores one JSON document per account in the `user_appearance` table (`GET` and `PUT /appearance`), with a revision number. When two devices save, the website merges them. If both edited the same palette, the newer edit wins and the page says which one was replaced.
- **Limits:** 20 saved palettes (the server accepts 40 after a merge), names up to 40 characters, colors as `#RRGGBB`, 64 KB per account.
- **Not yet:** themes from a photo, export and import, Android and iOS.

## Built with

React (JavaScript), React Router, Firebase Authentication, FastAPI, SQLAlchemy and MySQL. The React app is on GitHub Pages, the API is on Render, and the database is on Aiven. The Android app is written in Kotlin and Java with Material 3, and the iPhone app in Swift with SwiftUI.

## Run it locally

1. Start the Firebase Auth emulator: `firebase emulators:start --only auth --project demo-fittmm`
2. API: in `web/backend/`, install `requirements.txt`, copy `.env.example` to `.env` and fill it in, then run `alembic upgrade head` and `uvicorn main:app --reload`
3. Website: in `web/frontend/`, run `npm install --legacy-peer-deps` and `npm start`

## Tests

- Frontend: `npm test` in `web/frontend/`
- Backend: `python -m pytest tests/` in `web/backend/`
- End to end: `.github/workflows/e2e.yml` runs the whole app with MySQL and clicks through it in a browser
- Android: `./gradlew testDebugUnitTest` in `android/`
- iPhone: `swift test` in `ios/FittmmCore/` (on a Mac)

GitHub Actions runs the website, API and Android tests, and publishes the site from `main`. The iPhone tests run when the `ios-app` branch changes `ios/`, or by hand.

## Author

Tracy Tran, founder of FITTMM. Software Engineer at Melissa and computer science student at California State University, Fullerton, graduating May 2027.
[GitHub](https://github.com/enobot)
