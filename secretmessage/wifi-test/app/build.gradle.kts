// Secret Message, the published app: the WhisperPad product screens from ../../product, compiled
// unchanged, plus the connection in this directory, which uses the mls-rs/AWS-LC session from
// ../../native-mls-rs through JNI, directly on the same Wi-Fi or over the Internet through the owner's
// relay (../relay). It grew from the owner-approved test builds of 17 October 2026 (same Wi-Fi, then
// the Internet relay); the owner then asked to publish it without an independent security review.
// The release APK is built unsigned here and signed in CI with the project's private key; debug
// builds use their own package (".debug") so they never collide with it. The offline preview
// (../../product) keeps its own build, permissions and checks.
plugins {
    id("com.android.application") version "9.1.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}

val productDir = rootDir.resolve("../product")

// Share only the audited read-only update handoff sources; never compile voice/other apps.
val generateStoreHandoff by tasks.registering(Copy::class) {
    from(rootDir.resolve("../../shared/src/main/java/com/universalrp/updates"))
    include("AppUpdates.kt", "AppLanguage.kt", "SisterApps.kt", "DailyWebsiteUpdateNotice.kt",
        "BrowserReleaseUpdates.kt", "StoreUpdateRouter.kt", "OfficialReleaseVersion.kt", "UpdateReminderPolicy.kt", "ReleaseRepositorySources.kt")
    into(layout.buildDirectory.dir("generated/store-handoff/com/universalrp/updates"))
}


android {
    // The product sources generate BuildConfig in this namespace; the application ID keeps this
    // test build separate from the offline preview, so both can be installed side by side.
    namespace = "com.rpideas.secretmessage.preview"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.rpideas.secretmessage"
        minSdk = 26
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Raise versionCode by one and versionName (1.x.y: y for fixes, x for new features) for every
        // published version, together with EXPECTED_VERSION/EXPECTED_CODE in
        // .github/workflows/secret-message-wifi-test.yml.
        versionCode = 9
        versionName = "1.3.1"
        manifestPlaceholders["appLabel"] = "Calculator"
        manifestPlaceholders["normalLauncherLabel"] = "Secret Message"
        buildConfigField("String", "APP_BRAND", "\"Secret Message\"")
        buildConfigField("boolean", "CALCULATOR_MODE_AVAILABLE", "true")
        buildConfigField("String", "INVITE_SCHEME", "\"secretmessage\"")
        buildConfigField("boolean", "VIDEO_CALL_AVAILABLE", "true")
        // The published Secret Message app stays STUN-only. Only Phone to Phone exposes the
        // explicit, persistent Keystore-encrypted TURN setting.
        buildConfigField("boolean", "DIAGNOSTIC_TURN_AVAILABLE", "false")
    }

    sourceSets {
        getByName("main") {
            // Built-in Kotlin compiles only dirs registered in the kotlin set
            // (the java set alone no longer feeds Kotlin compilation, as the
            // kotlin-android plugin used to arrange), so these shared
            // Java/Kotlin source dirs are registered in both sets.
            java.directories.addAll(listOf("src/main/java", productDir.resolve("src/main/java").absolutePath, layout.buildDirectory.dir("generated/store-handoff").get().asFile.absolutePath))
            kotlin.directories.addAll(listOf("src/main/java", productDir.resolve("src/main/java").absolutePath, layout.buildDirectory.dir("generated/store-handoff").get().asFile.absolutePath))
            res.directories.addAll(listOf("src/main/res", productDir.resolve("src/main/res").absolutePath))
            assets.directories.addAll(listOf("src/main/assets", productDir.resolve("src/main/assets").absolutePath))
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appLabel"] = "Calculator (debug)"
            manifestPlaceholders["normalLauncherLabel"] = "Secret Message (debug)"
        }
        release {
            // Not shrunk, so JNI and OkHttp behave exactly as in the tested debug build.
            isMinifyEnabled = false
            // Release APKs carry ARM libraries only: the unused x86/x86_64 WebRTC builds never
            // run on a phone/TV and roughly halved the download. Debug keeps every ABI so the
            // x86_64 emulator in CI can still load the native libraries.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        // The product's own lint gate runs in the preview workflow; here lint reports without blocking.
        abortOnError = false
        checkReleaseBuilds = false
        textReport = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.6.2")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // Candidate-only WebRTC core, pinned for foreground one-to-one direct voice transport.
    implementation("io.github.webrtc-sdk:android:150.7871.09")
    // WebSocket client for the Internet relay; it adds no permissions (INTERNET is already declared).
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

tasks.named("preBuild").configure { dependsOn(generateStoreHandoff) }
