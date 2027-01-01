// CleanSweep - junk & cache cleaner app module.
plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.compose)
}

// CI generates this keystore once and commits it, so every build is signed with
// the SAME key -> new APKs install as updates over older ones.

android {
    namespace = "com.universalrp.cleansweep"
    testBuildType = "release"

    defaultConfig {
        applicationId = "com.universalrp.cleansweep"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // v3.24: Daily Prices repair - the published file now parses into items on Android's own
        // org.json, one rupee sign per row, unknown prices stay unknown instead of reading "null",
        // the sheet fetches on first open, "Preview speech" checks every enabled category, and the
        // producer converts per-10g / per-1kg bullion quotes and reads whole-rupee prices.
        versionCode = 129
        versionName = "3.24"
    }

    // Keep every supported ABI. Compress/extract JNI libraries instead of putting
    // all ABI native payloads uncompressed into the universal download (82 MB in2.38).
    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    testOptions { unitTests.isIncludeAndroidResources = true }

    // Signing comes from the convention plugin. Release minification is
    // enabled deliberately for this module (pinned by
    // tools/tests/test_minify_pilot.py); rules stay narrow - see
    // proguard-rules.pro.
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // androidTest R8 does not inherit the app rules above; its one
            // proven build-time need is the error-prone annotation reference
            // - see test-proguard-rules.pro.
            testProguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "test-proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

}

// ---------------------------------------------------------------------------
// C1: the one live-network suite is not a build gate.
//
// LiveStudioVoiceSynthesisTest really calls the Edge TTS service. That is a monitoring concern,
// not a correctness concern: no unit test can prove an external service is up, and a red build
// cannot bring it back. It used to run inside `test`, which is exactly what turned `main` red on
// 25 October 2026 and blocked a release that had nothing to do with voice.
//
// So it is excluded from every normal test task and runs only from `testLiveStudioVoice`, which
// the scheduled "Live Studio Voice Check" workflow calls. The suite itself still retries three
// times and skips when there is no DNS, so a blip cannot fail it either.
// ---------------------------------------------------------------------------
tasks.withType<Test>().configureEach {
    if (name != "testLiveStudioVoice") {
        filter {
            isFailOnNoMatchingTests = false
            excludeTestsMatching("com.universalrp.cleansweep.voice.LiveStudioVoiceSynthesisTest")
        }
    }
}

tasks.register<Test>("testLiveStudioVoice") {
    group = "verification"
    description = "Live network synthesis check. Deliberately NOT part of any build or release gate."
    // A Test task registered by hand has no test classes and no classpath of its own. Gradle then
    // stops with "Test.getTestClassesDirs() is null" before any test: every weekly run from
    // 1 November to 13 December 2026 failed that way, so the voice service was never probed.
    // Both are borrowed from the release unit-test task (this module's tested build type), and read only when this task is asked for,
    // so no other build resolves them.
    testClassesDirs = files(provider { tasks.named<Test>("testReleaseUnitTest").get().testClassesDirs })
    classpath = files(provider { tasks.named<Test>("testReleaseUnitTest").get().classpath })
    filter {
        isFailOnNoMatchingTests = false
        includeTestsMatching("com.universalrp.cleansweep.voice.LiveStudioVoiceSynthesisTest")
    }
    // Report a failure instead of blocking anything: this task is monitoring, and a scheduled run
    // that turns red on a network blip trains people to ignore red.
    ignoreFailures = true
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":shared-voice"))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.org.json)
    testImplementation(libs.okhttp)
    implementation(libs.okhttp)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.datastore.preferences)
    // v2.40: the ML Kit translate/language-id dependencies were removed with the retired
    // notification reader. Core Live Guard ships no message-reading or translation path.

    // The hourly health watch (battery low/full, overheating, the daily brief). WorkManager
    // survives reboots and is the only scheduler Google allows for this kind of background work.
    implementation(libs.androidx.work.runtime.ktx)
}
