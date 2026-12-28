# ExamPace for Android

Native Kotlin version of the AI Study Assistant, for Android 10 and newer.

- `core`: study rules with no Android code (FSRS card timing, daily plan, streak, readiness, quiz choice, page and quote checks).
- `app`: Room database, PDF and photo reading on the phone, daily reminder and the Compose screens.

## Build and test

Open this folder in Android Studio, or run:

    ./gradlew :core:test :app:testDebugUnitTest
    ./gradlew :app:assembleDebug

## Study set server

The app sends page text to the server in `../server`. Its README has the setup steps. Two settings in `gradle.properties` connect the app to it:

- `exampace.serverUrl`: HTTPS address of the server. While it is empty, only the sample chapter works.
- `exampace.cloudProjectNumber`: needed once the server's Play Integrity check is on.

`core/src/test/resources/fsrs_reference.csv` holds results from py-fsrs 6.3.4, the open-source FSRS reference, with fuzzing off.
