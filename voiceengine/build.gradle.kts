import java.security.MessageDigest
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val stableKeystore = rootProject.file("ci-keystore/release.p12")
val releaseStorePassword = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")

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
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.voiceengine"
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
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { textReport = true; xmlReport = true }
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

