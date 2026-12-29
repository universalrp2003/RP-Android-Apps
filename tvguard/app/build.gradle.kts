plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.compose)
}

// Only CI's disposable-emulator upgrade fixture uses the older code. Never ship it.
val upgradeFixture = providers.gradleProperty("tvguardSignedUpgradeFixture").orNull == "true"
val requireStableSigner = providers.gradleProperty("tvguardRequireStableSigner").orNull == "true"
if (upgradeFixture && !requireStableSigner) {
    throw GradleException("The disposable upgrade fixture requires the stable signer")
}
if (requireStableSigner && android.signingConfigs.findByName("owner") == null) {
    throw GradleException("The stable TV Guard signing identity is required for this candidate")
}

android {
    // Reuse the suite's single official links and sister-app directory.
    namespace = "com.universalrp.tvguard"
    // Keep the release-test default; allow a disposable emulator to use a debug app.
    testBuildType = (project.findProperty("tvguardTestBuildType") as? String) ?: "release"

    testOptions {
        // Robolectric needs the merged resources/manifest to inflate real Android views.
        unitTests.isIncludeAndroidResources = true
    }

    defaultConfig {
        applicationId = "com.universalrp.tvguard"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The signed 1.0 test candidate is code 2; later public updates must increase this
        // code and use the same signing identity. Code 5 is the redesign: the pill is one short
        // top strip with exact values, the in-app duplicate row, the AI/voice feature, the
        // per-reading switches and the long-press menu are gone, the pill switch no longer
        // depends on the in-app header, and uploaded files appear in the hub. It updates the
        // rejected code 4 install in place. Code 15 (1.5.8) adds today's data use to the pill
        // and keeps today's and this month's totals. Code 16 (1.5.9) gives those totals their own
        // card and screen in Tools: on the TV the owner could not find the one small line 1.5.8 had.
        // Code 17 (1.5.10) rebuilds the browser remote: the apps of the TV it is served from, a touch
        // pad, restart and power off, and controls that only a POST from the hub's own page can use.
        // Code 18 (1.5.11): the hub page fits a phone whose browser is in "Desktop site" mode, the
        // power buttons draw their own icons, and the Shizuku texts say the remote uses it too.
        versionCode = if (upgradeFixture) 1 else 19
        // The upgrade fixture deliberately impersonates the older 1.0 / code 1 install so a
        // same-signer in-place upgrade can be exercised; only the real candidate moves on.
        versionName = if (upgradeFixture) "1.0" else "1.5.12"
        vectorDrawables.useSupportLibrary = true
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // androidTest R8 does not inherit the app rules above; its one proven
            // build-time need is the error-prone annotation reference (see
            // test-proguard-rules.pro).
            testProguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "test-proguard-rules.pro")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures { compose = true }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }

    lint {
        disable += listOf("QueryAllPackagesPermission", "ScopedStorage")
    }
}

dependencies {
    implementation(project(":shared"))
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(composeBom)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.ui.tooling.preview)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // D-pad/Home integration tests run only when connectedAndroidTest is requested.
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.uiautomator)

    testImplementation(libs.junit)
    // Renders the pill to a real bitmap so a broken layout cannot pass on assertions alone.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.org.json)
}
