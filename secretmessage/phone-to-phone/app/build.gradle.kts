// A separate, honestly branded application which shares the tested Secret Message networking,
// MLS, attachment and call sources. It has its own Android application ID and private app data.
plugins {
    id("com.android.application") version "8.13.0"
    id("org.jetbrains.kotlin.android") version "2.2.21"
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
    compileSdk = 36

    defaultConfig {
        applicationId = "com.rpideas.phonetophone"
        minSdk = 26
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 3
        versionName = "1.2.0"
        buildConfigField("String", "APP_BRAND", "\"Phone to Phone\"")
        buildConfigField("boolean", "CALCULATOR_MODE_AVAILABLE", "false")
        buildConfigField("String", "INVITE_SCHEME", "\"phonetophone\"")
        buildConfigField("boolean", "VIDEO_CALL_AVAILABLE", "true")
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("src/main/AndroidManifest.xml")
            java.srcDirs(sourceAppDir.resolve("java"), productDir.resolve("src/main/java"),
                layout.buildDirectory.dir("generated/store-handoff"))
            res.srcDirs(sourceAppDir.resolve("res"), productDir.resolve("src/main/res"), "src/main/res")
            assets.srcDirs(sourceAppDir.resolve("assets"), productDir.resolve("src/main/assets"))
            jniLibs.srcDirs(sourceAppDir.resolve("jniLibs"))
        }
        getByName("test") {
            java.srcDirs(rootDir.resolve("../wifi-test/app/src/test/java"), productDir.resolve("src/test/java"))
        }
        getByName("androidTest") {
            java.srcDirs(rootDir.resolve("../wifi-test/app/src/androidTest/java"), "src/androidTest/java")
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

/*
 * The instrumentation test checks that the chat activity can be answered from the lock screen. There
 * is no public API to read a running package's own manifest, so the merged manifest is copied into
 * the test APK's assets and read from there. This task runs after the manifest merger has produced
 * the file, so what the test reads is what the app was built from, not the source fragment.
 */
val copyMergedManifestForTests = tasks.register<Copy>("copyMergedManifestForTests") {
    from(layout.buildDirectory.file("intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml"))
    into(layout.buildDirectory.dir("generated/merged-manifest-asset"))
    rename { "phone-to-phone-manifest.xml" }
}

androidComponents {
    onVariants { variant ->
        if (variant.buildType == "debug") {
            val name = variant.name.replaceFirstChar { it.uppercase() }
            tasks.named("pre${name}Build").configure { dependsOn(copyMergedManifestForTests) }
            android.sourceSets.getByName("androidTest").assets.srcDir(
                layout.buildDirectory.dir("generated/merged-manifest-asset"),
            )
        }
    }
}
