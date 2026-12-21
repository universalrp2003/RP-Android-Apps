plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val stableKeystore = rootProject.file("ci-keystore/release.p12")
val releaseStorePassword = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")

android {
    namespace = "com.universalrp.smartgallery"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.smartgallery"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.10"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (stableKeystore.exists() && !releaseStorePassword.isNullOrBlank()) {
            create("ownerCandidate") {
                storeFile = stableKeystore
                storePassword = releaseStorePassword
                keyAlias = "cleansweep"
                keyPassword = releaseStorePassword
                storeType = "PKCS12"
            }
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.findByName("ownerCandidate") ?: signingConfigs.getByName("debug") }
        release {
            signingConfig = signingConfigs.findByName("ownerCandidate")
            isMinifyEnabled = false
            isDebuggable = false
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { textReport = true; xmlReport = true }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    implementation(libs.androidx.biometric)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

val offlineOcr = layout.buildDirectory.dir("generated/offlineOcr")
val ocrAssets = tasks.register<Exec>("prepareLocalOcr") {
    val script = file("../ci/ocr.py")
    inputs.file(script)
    outputs.dir(offlineOcr)
    commandLine("python3", script.absolutePath, offlineOcr.get().asFile.absolutePath)
}
android.sourceSets.getByName("main").assets.srcDir(offlineOcr)
tasks.named("preBuild").configure { dependsOn(ocrAssets) }
