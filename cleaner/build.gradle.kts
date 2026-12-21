// CleanSweep - junk & cache cleaner app module.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI generates this keystore once and commits it, so every build is signed with
// the SAME key -> new APKs install as updates over older ones.
val stableKeystore = rootProject.file("ci-keystore/release.p12")
val releaseStorePassword = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")

android {
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/src/main/java"))
    namespace = "com.universalrp.cleansweep"
    compileSdk = 36
    testBuildType = "release"

    defaultConfig {
        applicationId = "com.universalrp.cleansweep"
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 36
        // Severe forecast wording and verified bulletin movement.
        versionCode = 126
        versionName = "3.21"
    }

    signingConfigs {
        if (stableKeystore.exists() && !releaseStorePassword.isNullOrBlank()) {
            create("stable") {
                storeFile = stableKeystore
                storePassword = releaseStorePassword
                keyAlias = "cleansweep"
                keyPassword = releaseStorePassword
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (stableKeystore.exists() && !releaseStorePassword.isNullOrBlank()) signingConfig = signingConfigs.getByName("stable")
        }
        debug {
            if (stableKeystore.exists() && !releaseStorePassword.isNullOrBlank()) signingConfig = signingConfigs.getByName("stable")
        }
    }

    // Keep every supported ABI. Compress/extract JNI libraries instead of putting
    // all ABI native payloads uncompressed into the universal download (82 MB in2.38).
    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    testOptions { unitTests.isIncludeAndroidResources = true }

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
    // Both are borrowed from the debug unit-test task, and read only when this task is asked for,
    // so no other build resolves them.
    testClassesDirs = files(provider { tasks.named<Test>("testDebugUnitTest").get().testClassesDirs })
    classpath = files(provider { tasks.named<Test>("testDebugUnitTest").get().classpath })
    filter {
        isFailOnNoMatchingTests = false
        includeTestsMatching("com.universalrp.cleansweep.voice.LiveStudioVoiceSynthesisTest")
    }
    // Report a failure instead of blocking anything: this task is monitoring, and a scheduled run
    // that turns red on a network blip trains people to ignore red.
    ignoreFailures = true
}

dependencies {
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
