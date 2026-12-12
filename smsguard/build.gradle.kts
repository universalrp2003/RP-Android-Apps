plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Match the established RP Ideas release signer so verified updates install seamlessly.
val stableKeystore = rootProject.file("ci-keystore/release.p12")
val releaseStorePassword = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")

// sherpa-onnx AAR (on-device TTS engine). Downloaded at build time so the binary is not
// committed to git. Hosted on the official k2-fsa/sherpa-onnx GitHub release.
val sherpaOnnxVersion = "1.12.23"
val sherpaOnnxAarName = "sherpa-onnx-$sherpaOnnxVersion.aar"
val sherpaOnnxAar = layout.projectDirectory.file("libs/$sherpaOnnxAarName")

val downloadSherpaOnnxAar by tasks.registering {
    group = "build setup"
    description = "Download the sherpa-onnx Android AAR used for optional offline TTS voices."
    outputs.file(sherpaOnnxAar)
    doLast {
        val dest = sherpaOnnxAar.asFile
        if (dest.exists() && dest.length() > 1_000_000L) return@doLast
        dest.parentFile.mkdirs()
        val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/$sherpaOnnxAarName"
        ant.withGroovyBuilder {
            "get"("src" to url, "dest" to dest, "usetimestamp" to true)
        }
        if (!dest.exists() || dest.length() <= 1_000_000L) {
            throw GradleException("Failed to download sherpa-onnx AAR from $url")
        }
    }
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(downloadSherpaOnnxAar)
}

android {
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/src/main/java"))
    namespace = "com.universalrp.smsguard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.universalrp.smsguard"
        minSdk = 26
        targetSdk = 36
        versionCode = 31
        versionName = "1.1.25"
        vectorDrawables.useSupportLibrary = true
        // sherpa-onnx bundles native libs; keep real-phone ABIs to limit APK size.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        if (stableKeystore.exists() && !releaseStorePassword.isNullOrBlank()) {
            create("stable") {
                storeFile = stableKeystore
                storePassword = releaseStorePassword
                keyAlias = "cleansweep"
                keyPassword = releaseStorePassword
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        debug {
            if (stableKeystore.exists() && !releaseStorePassword.isNullOrBlank()) signingConfig = signingConfigs.getByName("stable")
        }
        release {
            isMinifyEnabled = false
            if (stableKeystore.exists() && !releaseStorePassword.isNullOrBlank()) signingConfig = signingConfigs.getByName("stable")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        textReport = true
        xmlReport = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Optional on-device downloadable TTS voices (sherpa-onnx). AAR is downloaded by
    // downloadSherpaOnnxAar so it is not committed to the repo.
    implementation(files("libs/$sherpaOnnxAarName"))
    // tar.bz2 extraction for official sherpa-onnx model packages.
    implementation("org.apache.commons:commons-compress:1.27.1")
}

// SMS Guard speaks only with the phone's own installed TTS voices; there is no external
// synthesis service to probe, so no live-network test task exists for this module.
