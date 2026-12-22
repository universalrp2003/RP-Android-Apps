plugins {
    // Shared SDK/lint/signing conventions live in build-logic (rp.android.application).
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.universalrp.launcher"
    testBuildType = "release"

    defaultConfig {
        applicationId = "com.universalrp.launcher"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 9
        versionName = "1.8"
        vectorDrawables.useSupportLibrary = true
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }

}

dependencies {
    // Versions live in gradle/libs.versions.toml (pilot module; see test_version_catalog.py).
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(project(":shared"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(composeBom)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.ui.tooling.preview)

    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.uiautomator)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
