import com.android.build.api.dsl.ApplicationBuildType
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

/** A setting from gradle.properties, which may be empty. */
fun setting(name: String) = providers.gradleProperty("learnstead.$name").getOrElse("").trim()

val keystore = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

android {
    namespace = "app.learnstead"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.learnstead"
        minSdk = 29
        targetSdk = 37
        versionCode = 45
        versionName = "0.32.0"
        // The release takes the speech models from the own server. Without a setting they come from their makers.
        buildConfigField("String", "SPEECH_URL", "\"${setting("speechUrl").ifEmpty { "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models" }.trimEnd('/')}\"")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"${setting("googleClientId")}\"")
        buildConfigField("long", "CLOUD_PROJECT_NUMBER", "${setting("cloudProjectNumber").ifEmpty { "0" }}L")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (!keystore.isEmpty) create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }

    buildTypes {
        fun server(type: ApplicationBuildType, name: String) =
            type.buildConfigField("String", "SERVER_URL", "\"${setting(name).trimEnd('/')}\"")
        debug {
            server(this, "testServerUrl")
            versionNameSuffix = "-test"
        }
        release {
            server(this, "serverUrl")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":core"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.core:core-ktx:1.20.0")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.work:work-runtime:2.12.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    // Writes down lectures on the phone. It is not in a Maven repository, see settings.gradle.kts.
    implementation("com.k2fsa:sherpa-onnx-static-link-onnxruntime:2.0.4@aar")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("com.google.android.play:integrity:1.7.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    implementation("com.android.billingclient:billing-ktx:9.2.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("androidx.work:work-testing:2.12.0")
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
