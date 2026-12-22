// PulseEQ — 20-band sound equalizer module (:equalizer).
plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release APKs use the stable CI keystore so upgrades keep the published signature.

android {
    namespace = "com.universalrp.pulseeq"

    defaultConfig {
        applicationId = "com.universalrp.pulseeq"
        versionCode = 15
        versionName = "1.14"
    }

    buildTypes {
        debug {
            // Debug candidates are a separate install and use Android's generated debug key.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        // Release minification is enabled deliberately for this module
        // (pinned by tools/tests/test_minify_pilot.py); rules stay narrow
        // - see proguard-rules.pro.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
    }

}

dependencies {
    implementation(project(":shared"))
    testImplementation(libs.junit)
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
}
