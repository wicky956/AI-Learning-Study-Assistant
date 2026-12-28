# ExamPace for Android

Native Kotlin version of the AI Study Assistant, for Android 10 and newer.

- `core`: study rules with no Android code (FSRS card timing, daily plan, streak, readiness, quiz choice, page and quote checks).
- `app`: Room database, PDF and photo reading on the phone, daily reminder and the Compose screens.

## Build and test

Open this folder in Android Studio, or run:

    ./gradlew :core:test :app:testDebugUnitTest
    ./gradlew :app:assembleDebug

## Study set server

The app sends page text to `POST /api/study-sets/generate`, the endpoint in the web prototype's `server.ts`. Set its HTTPS address with
`exampace.serverUrl` in `gradle.properties`. While it is empty, only the sample chapter works.

The server still needs limits per user and Play Integrity before it goes online.

`core/src/test/resources/fsrs_reference.csv` holds results from py-fsrs 6.3.4, the open-source FSRS reference, with fuzzing off.
