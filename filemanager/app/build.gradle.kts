plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    // The shared language switch, guide screen and daily update notice every RP Ideas app renders.
    namespace = "com.universalrp.smartfiles"
    defaultConfig {
        applicationId = "com.universalrp.smartfiles"
        versionCode = 11
        versionName = "0.11"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }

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
        // Several Apache libraries carry the same licence files; their notices are shown in About.
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES", "/META-INF/LICENSE*", "/META-INF/NOTICE*")
        resources.excludes += setOf("META-INF/versions/*/OSGI-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    // ZIP, 7z and TAR in plain Java: no native code. XZ for Java supplies LZMA for 7z and .tar.xz.
    implementation(libs.commons.compress)
    implementation(libs.commons.lang3)
    implementation(libs.commons.io)
    implementation(libs.commons.codec)
    implementation(libs.androidx.biometric)
    implementation(libs.pdfbox.android)
    implementation(libs.zip4j)
    implementation(libs.xz)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
