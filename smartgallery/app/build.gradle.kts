plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.universalrp.smartgallery"
    defaultConfig {
        applicationId = "com.universalrp.smartgallery"
        versionCode = 12
        versionName = "0.12"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
    buildFeatures { compose = true }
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
android.sourceSets.getByName("main").assets.directories.add(offlineOcr.get().asFile.absolutePath)
tasks.named("preBuild").configure { dependsOn(ocrAssets) }
