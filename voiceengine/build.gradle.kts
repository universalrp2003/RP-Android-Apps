import java.security.MessageDigest
plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val sherpaOnnxVersion = "1.12.23"
val sherpaOnnxAarName = "sherpa-onnx-$sherpaOnnxVersion.aar"
val sherpaOnnxAar = layout.projectDirectory.file("libs/$sherpaOnnxAarName")

val downloadSherpaOnnxAar by tasks.registering {
    group = "build setup"
    description = "Download the sherpa-onnx Android AAR used for optional offline TTS voices."
    outputs.file(sherpaOnnxAar)
    doLast {
        val dest = sherpaOnnxAar.asFile
        dest.parentFile.mkdirs()
        val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/$sherpaOnnxAarName"
        ant.withGroovyBuilder {
            "get"("src" to url, "dest" to dest, "usetimestamp" to true)
        }
        check(MessageDigest.getInstance("SHA-256").digest(dest.readBytes()).joinToString(""){"%02x".format(it)} == "67aa920e08c6fb6d784009ae8c58f8a151c59041bdf77fd90bbbe56eb9522975")
        if (!dest.exists() || dest.length() <= 1_000_000L) {
            throw GradleException("Failed to download sherpa-onnx AAR from $url")
        }
    }
}

tasks.matching { it.name == "preBuild" || it.name.contains("AarMetadata") || it.name.contains("NavigationResources") }.configureEach {
    dependsOn(downloadSherpaOnnxAar)
}

android {
    namespace = "com.universalrp.voiceengine"
    defaultConfig {
        applicationId = "com.universalrp.voiceengine"
        ndk { abiFilters.add("arm64-v8a") }
        versionCode = 9
        versionName = "0.9"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Signing comes from the convention plugin. Release minification is
    // enabled deliberately for this module (pinned by
    // tools/tests/test_minify_pilot.py); the sherpa-onnx keep in
    // proguard-rules.pro protects the JNI boundary - see it.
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
    implementation(libs.okhttp)
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation(files(sherpaOnnxAar).builtBy(downloadSherpaOnnxAar))
    implementation(libs.commons.compress)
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
    testImplementation(libs.junit)
}

