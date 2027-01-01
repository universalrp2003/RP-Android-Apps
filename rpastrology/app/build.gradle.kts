plugins {
    alias(libs.plugins.rp.application) // Shared conventions: build-logic/
    alias(libs.plugins.kotlin.compose)
}

// RP Astrology: offline KP/stellar astrology. The astronomical core is the
// official Swiss Ephemeris C library (Astrodienst, GNU AGPL-3.0) compiled
// through the NDK; see ../LICENSE and src/main/cpp/. Everything else
// (KP tables, dasha, UI) is ordinary Kotlin in this module.
android {
    namespace = "com.universalrp.rpastrology"

    defaultConfig {
        applicationId = "com.universalrp.rpastrology"
        versionCode = 52
        versionName = "0.8.25"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }
    ndkVersion = "27.2.12479018"

    buildFeatures {
        compose = true
        // About page shows BuildConfig.VERSION_NAME (owner 0.8.8).
        buildConfig = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        // Release signing comes from the convention plugin. Minification
        // stays off for now (the tools/tests/test_minify_pilot.py pilot set
        // is exact); revisit when the app leaves preview.
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
