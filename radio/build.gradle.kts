// Ramesh Radio (Tamilnadu FM Radio) - online Tamil FM + world news + local audio + 10-band EQ.
plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Same stable CI keystore as the other modules, so every APK keeps one signature.

android {
    namespace = "com.universalrp.tamilnadufm"

    defaultConfig {
        applicationId = "com.universalrp.tamilnadufm"
        versionCode = 34
        versionName = "1.34"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
    }

    // Signing comes from the convention plugin. Release minification is
    // enabled deliberately for this module (pinned by
    // tools/tests/test_minify_pilot.py); rules stay narrow - see
    // proguard-rules.pro.
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(project(":shared"))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp)
    implementation(libs.okhttp)
    testImplementation(libs.org.json)
    // Media3/ExoPlayer: streaming (MP3/AAC + HLS), background playback, notification,
    // lock-screen controls and audio focus.
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.session)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Coroutines: the station store, directory search and the sleep timer run here.
    implementation(libs.kotlinx.coroutines.android)
}
