plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Match the established RP Ideas release signer so verified updates install seamlessly.

android {
    // shared/ is a plain source tree, not a Gradle module, so this app includes only the finance
    // parser and update/UI packages it needs. INTERNET is used only by the once-daily foreground
    // public release-metadata check; SMS and ledger content are not uploaded. Keep unrelated voice,
    // weather and network engines out of this app's source set.
    sourceSets.getByName("main").java.srcDir(
        rootProject.file("shared/src/main/java/com/universalrp/smsguard/engine"),
    )
    sourceSets.getByName("main").java.srcDir(
        rootProject.file("shared/src/main/java/com/universalrp/updates"),
    )
    namespace = "com.universalrp.expensetracker"

    defaultConfig {
        applicationId = "com.universalrp.expensetracker"
        versionCode = 3
        versionName = "1.2"
        vectorDrawables.useSupportLibrary = true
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

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    debugImplementation(composeBom)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.ui.tooling.preview)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // org.json ships with Android, so the APK needs nothing extra; the artifact is here purely so
    // the ledger's encode/decode round-trip is testable on the JVM. Without it the Android stubs
    // throw "not mocked" and the store's tests fail for a reason that has nothing to do with the
    // store. Same line every other module in this repository carries.
    testImplementation(libs.org.json)

    implementation(libs.kotlinx.coroutines.android)
}
