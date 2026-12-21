import java.security.MessageDigest
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val stableKeystore = rootProject.file("ci-keystore/release.p12")
val releaseStorePassword = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")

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
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.speechengine"
        minSdk = 26
        ndk { abiFilters.add("arm64-v8a") }
        targetSdk = 36
        versionCode = 9
        versionName = "0.9"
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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { textReport = true; xmlReport = true }
}

dependencies {
    testImplementation(libs.junit)
    implementation(files(sherpaOnnxAar).builtBy(downloadSherpaOnnxAar))
}
