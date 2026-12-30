plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
val sampleBuild = providers.gradleProperty("dailycollectionSample").orNull == "true"
android {
    namespace = "com.universalrp.dailycollection"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.dailycollection.preview"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
        // Android also uses this label in system biometric UI. Keep version/status in About.
        manifestPlaceholders["dailycollectionLabel"] = if (sampleBuild) "தின வசூல் · DEMO" else "தின வசூல்"
        buildConfigField("boolean", "IS_SAMPLE", sampleBuild.toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets.getByName("main").java.directories.add(file("../core/src/main/kotlin"))
    sourceSets.getByName("test").java.directories.add(file("../core/src/test/kotlin"))
    sourceSets.getByName("androidTest").assets.directories.add(file("../samples"))
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.all { it.systemProperty("dailycollection.samples", rootProject.file("dailycollection/samples").absolutePath) }
    buildFeatures { compose = true; buildConfig = true }
    signingConfigs {
        val password = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")
        val key = rootProject.file("ci-keystore/release.p12")
        if (key.exists() && !password.isNullOrBlank()) create("ownerPreview") {
            storeFile = key; storePassword = password; keyAlias = "cleansweep"; keyPassword = password; storeType = "PKCS12"
        }
    }
    buildTypes {
        // Both build types keep the established notebook update identity and persistent signer.
        debug {
            applicationIdSuffix = if (sampleBuild) ".sample" else ".notebook"
            signingConfig = signingConfigs.findByName("ownerPreview") ?: signingConfigs.getByName("debug")
        }
        release {
            applicationIdSuffix = if (sampleBuild) ".sample" else ".notebook"
            signingConfig = signingConfigs.findByName("ownerPreview")
            isMinifyEnabled = false
            isDebuggable = false
        }
    }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation(project(":shared"))
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.08.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    // Use maintained compatible matchers instead of Espresso's legacy library 1.3.
    androidTestImplementation("org.hamcrest:hamcrest-library:2.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
