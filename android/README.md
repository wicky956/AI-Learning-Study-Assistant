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
- Ads are Google's test ads.
- Settings ends with test tools: Pro on or off, go to the next day, and reset all limits (also on the Pro page). After a reset the server counts this phone as a new one.

This code is only in `app/src/debug`. The release build cannot contain it.

## Settings

All of them are in `gradle.properties`, with an explanation next to each: the server address, the Google Cloud project number and the AdMob ids. None of them is a secret.

## Release

Do the steps in `../server/README.md` first. Then:

1. Create the app `app.learnstead` in Play Console.
2. In Play Console, create a subscription with the id `learnstead_pro` and three base plans: `exam-pass` (prepaid, 3 months, $19.99), `yearly` (renews, $44.99) and `monthly` (renews, $9.99). For a free trial, add an offer with a free phase to `yearly`. The app shows the prices and trials that Google Play returns.
3. In AdMob, create the app, one native ad unit and one rewarded ad unit, and a consent message under Privacy & messaging. Put the three ids in `gradle.properties`.
4. Create an upload key: `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000`. Then create `keystore.properties` in this folder with `storeFile=upload.jks`, `storePassword`, `keyAlias=upload` and `keyPassword`. Git ignores both files. Keep a copy of them somewhere safe.
5. Raise `versionCode` in `app/build.gradle.kts`, run `./gradlew :app:bundleRelease` and upload `app/build/outputs/bundle/release/app-release.aab` to the internal testing track. Real purchases and the Play Integrity check work only in a build from Google Play. License testers in Play Console pay nothing.
6. Fill in the Play Console forms: the privacy policy address (`learnstead.serverUrl` followed by `/privacy`), the target audience of 13 and older, ads, and data safety. For data safety: the app sends page text and tutor questions to the server and to the AI company, a device id for the limits, purchase data, photos of questions and papers that the student sends to be solved or graded, and what the AdMob SDK collects. Lecture recordings are written down on the phone and never sent.
7. The app records lectures with a foreground service of the type microphone. Play Console asks for a declaration under App content: the task is "Recording a lecture that the student started", and it needs a short video of the feature.

The Lexend and Patrick Hand fonts (`app/src/main/assets/licenses`, OFL) and the Material Symbols icons (Apache 2.0) are free to use in the app.

`core/src/test/resources/fsrs_reference.csv` holds results from py-fsrs 6.3.4, the open-source FSRS reference, with fuzzing off.
