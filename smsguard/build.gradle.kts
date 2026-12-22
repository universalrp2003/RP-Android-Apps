plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Match the established RP Ideas release signer so verified updates install seamlessly.

android {
    namespace = "com.universalrp.smsguard"

    defaultConfig {
        applicationId = "com.universalrp.smsguard"
        versionCode = 33
        versionName = "1.1.27"
        vectorDrawables.useSupportLibrary = true
        // Retain the existing supported device ABIs.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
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
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

}

dependencies {
    implementation(project(":shared"))
    implementation(project(":shared-voice"))
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.okhttp)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
}

// SMS Guard speaks only with the phone's own installed TTS voices; there is no external
// synthesis service to probe, so no live-network test task exists for this module.
