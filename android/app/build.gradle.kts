plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services") apply false
}

// google-services.json configures Firebase Authentication (email and Google sign-in) and the
// Google sign-in client ID (default_web_client_id). Only identity goes to Firebase; the plan,
// workouts and weigh-ins stay on the phone.
if (file("google-services.json").exists()) {
    pluginManager.apply("com.google.gms.google-services")
}

// The FITTMM API, which now only receives the anonymous visit count. Debug builds
// default to the computer running the emulator; override with
// -PfittmmApiUrl=https://api.example.com (or in gradle.properties).
val debugApiUrl = (findProperty("fittmmDebugApiUrl") as String?) ?: "http://10.0.2.2:8000"
val releaseApiUrl = (findProperty("fittmmApiUrl") as String?) ?: "https://api.example.com"

// Release signing key, from Gradle properties or environment variables (the
// GitHub Actions workflow sets these from repository secrets). Without a key,
// release builds are signed with the debug key so the APK still installs for
// testing; that APK can't be uploaded to the Play Store.
fun setting(property: String, env: String): String? =
    (findProperty(property) as String?)?.takeIf { it.isNotBlank() }
        ?: System.getenv(env)?.takeIf { it.isNotBlank() }

val releaseKeystore = setting("fittmmKeystore", "FITTMM_KEYSTORE")

android {
    namespace = "com.fittmm.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fittmm.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // One debug key shared through the repo (fittmm-debug.keystore, the standard debug
        // password), so every computer builds with the same fingerprint and Google sign-in
        // works for anyone. It is not the release key.
        getByName("debug") {
            storeFile = file("fittmm-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = setting("fittmmKeystorePassword", "FITTMM_KEYSTORE_PASSWORD")
                keyAlias = setting("fittmmKeyAlias", "FITTMM_KEY_ALIAS")
                keyPassword = setting("fittmmKeyPassword", "FITTMM_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$debugApiUrl\"")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiUrl\"")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    // Google sign-in through Android's Credential Manager
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // Firebase Authentication: email/password and Google identity (no data sync)
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    // Exercise photos and video thumbnails
    implementation("io.coil-kt:coil:2.7.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Jetpack Compose: screens are moved over one at a time
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // Android's org.json is a stub on the JVM; use the real one in unit tests
    testImplementation("org.json:json:20240303")
}
