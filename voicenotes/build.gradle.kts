// Voice Notes (குரல் குறிப்பு) - dictate a note in Tamil, hear it back, keep it on the phone.
//
// B1 of the roadmap: a standalone recorder-and-read-back app built on the neural-voice pipeline
// that Live Guard 2.71 proved. Notes stay in private app storage; selected text is sent only when
// the owner explicitly requests HD neural playback. No account is required.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Same stable CI keystore as the other modules, so every APK keeps one signature.
val stableKeystore = rootProject.file("ci-keystore/release.p12")
val releaseStorePassword = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")

android {
    // The shared neural-voice engine, curated voices and the bilingual UI strings live here.
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/src/main/java"))
    namespace = "com.universalrp.voicenotes"
    compileSdk = 36
    testBuildType = "release"

    defaultConfig {
        applicationId = "com.universalrp.voicenotes"
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 36
        versionCode = 8
        versionName = "1.3.4"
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
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (stableKeystore.exists() && !releaseStorePassword.isNullOrBlank()) signingConfig = signingConfigs.getByName("stable")
        }
        debug {
            // Keep owner/CI debug builds installable beside the release without sharing its ID or signer.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    buildFeatures {
        compose = true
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

dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("org.json:json:20240303")

    // The neural voice engine speaks over a web socket, so okhttp is a runtime need, not a test one.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // org.json is part of the Android SDK; the artifact is here so the store's round-trip is
    // testable on the JVM.
    implementation("org.json:json:20240303")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}

// External-service availability is isolated from the ordinary deterministic unit-test lane.
val liveNoteTest = "com.universalrp.voicenotes.LiveNoteHdTest"
tasks.withType<Test>().configureEach {
    if (name != "testLiveNoteHd") filter { excludeTestsMatching(liveNoteTest) }
}
tasks.register<Test>("testLiveNoteHd") {
    group = "verification"
    description = "Synthetic long Tamil/English note synthesis using the real production budget."
    dependsOn("testReleaseUnitTest")
    filter { includeTestsMatching(liveNoteTest) }
    testClassesDirs = files(provider { tasks.named<Test>("testReleaseUnitTest").get().testClassesDirs })
    classpath = files(provider { tasks.named<Test>("testReleaseUnitTest").get().classpath })
}
