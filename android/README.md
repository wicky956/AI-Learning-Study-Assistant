# Learnstead for Android

Native Kotlin version of the AI Study Assistant, for Android 10 and newer.

- `core`: study rules with no Android code (FSRS card timing, daily plan, streak, readiness, quiz choice, page and quote checks).
- `app`: Room database, PDF and photo reading on the phone, daily reminder and the Compose screens.

## Build and test

Open this folder in Android Studio, or run:

    ./gradlew :core:test :app:testDebugUnitTest
    ./gradlew :app:assembleDebug

## Test build

`assembleDebug` makes a build in which every feature works without any account:

- While `learnstead.testServerUrl` is empty, simple rules on the phone (`PretendAi`) write the cards, questions, practice exams and tutor replies. With an address, the build uses the test server.
- Purchases are pretend and cost nothing. They show the planned prices.
- Settings ends with test tools: Pro on or off, go to the next day, and reset all limits (also on the Pro page). After a reset the server counts this phone as a new one.

This code is only in `app/src/debug`. The release build cannot contain it.

## Settings

All of them are in `gradle.properties`, with an explanation next to each: the server address and the Google Cloud project number. None of them is a secret.

## Release

Do the steps in `../server/README.md` first. Then:

1. Create the app `app.learnstead` in Play Console.
2. In Play Console, create a subscription with the id `learnstead_pro` and three base plans: `exam-pass` (prepaid, 3 months, $19.99), `yearly` (renews, $44.99) and `monthly` (renews, $9.99). For a free trial, add an offer with a free phase to `yearly`. The app shows the prices and trials that Google Play returns.
3. Create an upload key: `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000`. Then create `keystore.properties` in this folder with `storeFile=upload.jks`, `storePassword`, `keyAlias=upload` and `keyPassword`. Git ignores both files. Keep a copy of them somewhere safe.
4. Raise `versionCode` in `app/build.gradle.kts`, run `./gradlew :app:bundleRelease` and upload `app/build/outputs/bundle/release/app-release.aab` to the internal testing track. Real purchases and the Play Integrity check work only in a build from Google Play. License testers in Play Console pay nothing.
5. Fill in the Play Console forms: the privacy policy address (`learnstead.serverUrl` followed by `/privacy`), the target audience of 13 and older, ads (none), and data safety. For data safety: the app sends page text and tutor questions to the server and to the AI company, a device id for the limits, purchase data, photos of questions and papers that the student sends to be solved or graded. The app has no ads and no advertising ID. Lecture recordings are written down on the phone and never sent.
6. The app records lectures with a foreground service of the type microphone. Play Console asks for a declaration under App content: the task is "Recording a lecture that the student started", and it needs a short video of the feature. Lessons and quizzes go on in the background with a second one of the type shortService, which needs no declaration.

## Lectures

The phone writes down lectures by itself with sherpa-onnx (Apache 2.0). English uses NVIDIA Parakeet TDT-CTC 110M (CC BY 4.0), the other languages Whisper base (MIT), and Silero VAD (MIT) finds the speech. The models are too large for the app, so the phone loads each one once: 105 MB for English, 208 MB for the others. `learnstead.speechUrl` says from where.

The Lexend and Patrick Hand fonts (`app/src/main/assets/licenses`, OFL) and the Material Symbols icons (Apache 2.0) are free to use in the app.

`core/src/test/resources/fsrs_reference.csv` holds results from py-fsrs 6.3.4, the open-source FSRS reference, with fuzzing off.
