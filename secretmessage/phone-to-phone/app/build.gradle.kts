// A separate, honestly branded application which shares the tested Secret Message networking,
// MLS, attachment and call sources. It has its own Android application ID and private app data.
plugins {
    id("com.android.application") version "9.1.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}

val productDir = rootDir.resolve("../product")
val sourceAppDir = rootDir.resolve("../wifi-test/app/src/main")
val sharedReleaseKeystore = rootDir.resolve("../../ci-keystore/release.p12")
val sharedReleasePassword = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")

val generateStoreHandoff by tasks.registering(Copy::class) {
    from(rootDir.resolve("../../shared/src/main/java/com/universalrp/updates"))
    include("AppUpdates.kt", "AppLanguage.kt", "SisterApps.kt", "DailyWebsiteUpdateNotice.kt",
        "BrowserReleaseUpdates.kt", "StoreUpdateRouter.kt", "OfficialReleaseVersion.kt", "UpdateReminderPolicy.kt", "ReleaseRepositorySources.kt")
    into(layout.buildDirectory.dir("generated/store-handoff/com/universalrp/updates"))
}

android {
    // Keep the implementation namespace stable for shared source/JNI; Android identity is separate.
    namespace = "com.rpideas.secretmessage.preview"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.rpideas.phonetophone"
        minSdk = 29
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // versionCode rule: minor + 1 + patch, so 1.3.7 is 11.
        versionCode = 11
        versionName = "1.3.7"
        buildConfigField("String", "APP_BRAND", "\"Phone to Phone\"")
        buildConfigField("boolean", "CALCULATOR_MODE_AVAILABLE", "false")
        buildConfigField("String", "INVITE_SCHEME", "\"phonetophone\"")
        buildConfigField("boolean", "VIDEO_CALL_AVAILABLE", "true")
        buildConfigField("boolean", "DIAGNOSTIC_TURN_AVAILABLE", "true")
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("src/main/AndroidManifest.xml")
            // Built-in Kotlin compiles only dirs registered in the kotlin set
            // (the java set alone no longer feeds Kotlin compilation, as the
            // kotlin-android plugin used to arrange), so these shared
            // Java/Kotlin source dirs are registered in both sets.
            java.directories.addAll(listOf(sourceAppDir.resolve("java").absolutePath, productDir.resolve("src/main/java").absolutePath,
                layout.buildDirectory.dir("generated/store-handoff").get().asFile.absolutePath))
            kotlin.directories.addAll(listOf(sourceAppDir.resolve("java").absolutePath, productDir.resolve("src/main/java").absolutePath,
                layout.buildDirectory.dir("generated/store-handoff").get().asFile.absolutePath))
            res.directories.addAll(listOf(sourceAppDir.resolve("res").absolutePath, productDir.resolve("src/main/res").absolutePath, "src/main/res"))
            assets.directories.addAll(listOf(sourceAppDir.resolve("assets").absolutePath, productDir.resolve("src/main/assets").absolutePath))
            jniLibs.directories.add(sourceAppDir.resolve("jniLibs").absolutePath)
        }
        getByName("test") {
            java.directories.addAll(listOf(rootDir.resolve("../wifi-test/app/src/test/java").absolutePath, productDir.resolve("src/test/java").absolutePath))
            kotlin.directories.addAll(listOf(rootDir.resolve("../wifi-test/app/src/test/java").absolutePath, productDir.resolve("src/test/java").absolutePath))
        }
        getByName("androidTest") {
            java.directories.addAll(listOf(rootDir.resolve("../wifi-test/app/src/androidTest/java").absolutePath, "src/androidTest/java"))
            kotlin.directories.addAll(listOf(rootDir.resolve("../wifi-test/app/src/androidTest/java").absolutePath, "src/androidTest/java"))
        }
    }

    signingConfigs {
        if (sharedReleaseKeystore.exists() && !sharedReleasePassword.isNullOrBlank()) {
            create("rpIdeasRelease") {
                storeFile = sharedReleaseKeystore
                storePassword = sharedReleasePassword
                keyAlias = "cleansweep"
                keyPassword = sharedReleasePassword
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            // Release APKs carry ARM libraries only: the unused x86/x86_64 WebRTC builds never
            // run on a phone/TV and roughly halved the download. Debug keeps every ABI so the
            // x86_64 emulator in CI can still load the native libraries.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            if (sharedReleaseKeystore.exists() && !sharedReleasePassword.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("rpIdeasRelease")
            }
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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
        textReport = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.6.2")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("io.github.webrtc-sdk:android:150.7871.09")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

tasks.named("preBuild").configure { dependsOn(generateStoreHandoff) }
