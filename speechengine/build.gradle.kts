import java.security.MessageDigest
plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
}

val sherpaOnnxVersion = "2.0.4"
val sherpaOnnxAarName = "sherpa-onnx-$sherpaOnnxVersion.aar"
val sherpaOnnxAar = layout.projectDirectory.file("libs/$sherpaOnnxAarName")

val downloadSherpaOnnxAar by tasks.registering {
    group = "build setup"
    description = "Download the sherpa-onnx Android AAR used for local speech recognition."
    outputs.file(sherpaOnnxAar)
    doLast {
        val dest = sherpaOnnxAar.asFile
        dest.parentFile.mkdirs()
        val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/$sherpaOnnxAarName"
        ant.withGroovyBuilder {
            "get"("src" to url, "dest" to dest, "usetimestamp" to true)
        }
        check(MessageDigest.getInstance("SHA-256").digest(dest.readBytes()).joinToString(""){"%02x".format(it)} == "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc")
        if (!dest.exists() || dest.length() <= 1_000_000L) {
            throw GradleException("Failed to download sherpa-onnx AAR from $url")
        }
    }
}

tasks.matching { it.name == "preBuild" || it.name.contains("AarMetadata") || it.name.contains("NavigationResources") }.configureEach {
    dependsOn(downloadSherpaOnnxAar)
}

android {
    namespace = "com.universalrp.speechengine"
    defaultConfig {
        applicationId = "com.universalrp.speechengine"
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
}

dependencies {
    testImplementation(libs.junit)
    implementation(files(sherpaOnnxAar).builtBy(downloadSherpaOnnxAar))
}
