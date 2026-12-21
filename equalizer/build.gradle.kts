// PulseEQ — 20-band sound equalizer module (:equalizer).
plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release APKs use the stable CI keystore so upgrades keep the published signature.

android {
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/src/main/java"))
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
    }

    buildFeatures {
        compose = true
    }

}

dependencies {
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
