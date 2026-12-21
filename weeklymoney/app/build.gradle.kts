plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val sampleBuild = providers.gradleProperty("weeklymoneySample").orNull == "true"
android {
    namespace = "com.universalrp.weeklymoney"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.weeklymoney.preview"
        minSdk = 26
        targetSdk = 36
        versionCode = 19
        versionName = "1.7"
        // Android also uses this label in system biometric UI. Keep version/status in About.
        manifestPlaceholders["weeklymoneyLabel"] = if (sampleBuild) "வார வசூல் · DEMO" else "வார வசூல்"
        buildConfigField("boolean", "IS_SAMPLE", sampleBuild.toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets.getByName("main").java.srcDir("../core/src/main/kotlin")
    sourceSets.getByName("test").java.srcDir("../core/src/test/kotlin")
    sourceSets.getByName("androidTest").assets.srcDir("../samples")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions.unitTests.all { it.systemProperty("weeklymoney.samples", rootProject.file("weeklymoney/samples").absolutePath) }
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
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso)
    // Use maintained compatible matchers instead of Espresso's legacy library 1.3.
    androidTestImplementation(libs.hamcrest.library)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
