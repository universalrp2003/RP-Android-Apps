plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.universalrp.kurippu"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.kurippu"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "1.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    signingConfigs {
        val password = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")
        val key = rootProject.file("ci-keystore/release.p12")
        if (key.exists() && !password.isNullOrBlank()) create("ownerCandidate") {
            storeFile = key; storePassword = password; keyAlias = "cleansweep"; keyPassword = password; storeType = "PKCS12"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.findByName("ownerCandidate") ?: signingConfigs.getByName("debug") }
        release { signingConfig = signingConfigs.findByName("ownerCandidate"); isMinifyEnabled = false; isDebuggable = false }
    }
}
dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso)
}
