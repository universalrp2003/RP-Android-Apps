plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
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

tasks.matching { it.name == "preBuild" || it.name.contains("AarMetadata") || it.name.contains("NavigationResources") }.configureEach {
    dependsOn(downloadSherpaOnnxAar)
}

android {
    namespace = "com.universalrp.smartvision"
    compileSdk = 36
    ndkVersion = "27.2.12479018"
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
    androidResources { noCompress += listOf("cact","tflite","onnx") }
    defaultConfig {
        applicationId = "com.universalrp.smartvision"
        minSdk = 26
        ndk { abiFilters.add("arm64-v8a") }
        targetSdk = 36
        versionCode = 7
        manifestPlaceholders["visionLabel"] = if(project.hasProperty("lite")) "RP Smart Vision Lite" else "RP Smart Vision AI"
        versionName = "0.7"
        if (project.hasProperty("lite")) applicationIdSuffix = ".lite"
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
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    implementation("org.tensorflow:tensorflow-lite:2.14.0")
    implementation("org.tensorflow:tensorflow-lite-task-vision:0.4.4")
    implementation("com.google.zxing:core:3.5.3")
    implementation(files(sherpaOnnxAar).builtBy(downloadSherpaOnnxAar))
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("androidx.biometric:biometric:1.1.0")
    for (part in listOf("camera2","lifecycle","view")) implementation("androidx.camera:camera-$part:1.4.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}

val offlineOcr = layout.buildDirectory.dir(if(project.hasProperty("lite")) "generated/liteOcr" else "generated/offlineOcr")
val ocrAssets = tasks.register<Exec>("prepareLocalOcr") {
    val script = file("../ci/ocr.py")
    inputs.file(script)
    outputs.dir(offlineOcr)
    commandLine("python3", script.absolutePath, offlineOcr.get().asFile.absolutePath)
}
android.sourceSets.getByName("main").assets.srcDir(offlineOcr)
tasks.named("preBuild").configure { dependsOn(ocrAssets) }
val mirage = tasks.register<Exec>("stageVision") {
    inputs.file("../ci/model.sh")
    outputs.dir(layout.buildDirectory.dir("engine"))
    outputs.dir(layout.buildDirectory.dir("visionAssets"))
    commandLine("bash", "../ci/model.sh", layout.buildDirectory.get().asFile.absolutePath)
}
android.sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("visionAssets"))
tasks.configureEach { if (name == "preBuild" || name.startsWith("configureCMake") || name.startsWith("buildCMake")) dependsOn(mirage) }
