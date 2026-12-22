plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val requireStableSigner = providers.gradleProperty("appdisablerRequireStableSigner").orNull == "true"
if (requireStableSigner && android.signingConfigs.findByName("owner") == null) {
    throw GradleException("The stable System App Disabler signer is required for this candidate")
}

android {
    // SisterApps.kt is now copied into this module; no shared srcDir to avoid voice/okhttp transitive errors
    // sourceSets.getByName("main").java.srcDir(rootProject.file("shared/src/main/java"))

    namespace = "com.universalrp.appdisabler"
    testBuildType = providers.gradleProperty("appdisablerTestBuildType").orNull ?: "debug"

    defaultConfig {
        applicationId = "com.universalrp.appdisabler"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 11
        versionName = "0.5.5"
        vectorDrawables.useSupportLibrary = true
    }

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

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        // About prints the installed version from here, so it cannot drift from the manifest again.
        buildConfig = true
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }

    lint {
        disable += listOf("QueryAllPackagesPermission")
    }
}

dependencies {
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

    // Shizuku — shell privilege for disable-only (no uninstall, no root)
    // API + provider for binder to shell daemon (installed separately)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
