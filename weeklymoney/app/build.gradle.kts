plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.compose)
}
val sampleBuild = providers.gradleProperty("weeklymoneySample").orNull == "true"
android {
    namespace = "com.universalrp.weeklymoney"
    defaultConfig {
        applicationId = "com.universalrp.weeklymoney.preview"
        versionCode = 21
        versionName = "1.8.1"
        // Android also uses this label in system biometric UI. Keep version/status in About.
        manifestPlaceholders["weeklymoneyLabel"] = if (sampleBuild) "வார வசூல் · DEMO" else "வார வசூல்"
        buildConfigField("boolean", "IS_SAMPLE", sampleBuild.toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets.getByName("main").kotlin.directories.add("../core/src/main/kotlin")
    sourceSets.getByName("test").kotlin.directories.add("../core/src/test/kotlin")
    sourceSets.getByName("androidTest").assets.directories.add("../samples")
    testOptions.unitTests.all { it.systemProperty("weeklymoney.samples", rootProject.file("weeklymoney/samples").absolutePath) }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        // Both build types keep the established notebook update identity; signing comes from the convention plugin.
        debug {
            applicationIdSuffix = if (sampleBuild) ".sample" else ".notebook"
        }
        release {
            applicationIdSuffix = if (sampleBuild) ".sample" else ".notebook"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}
dependencies {
    implementation(project(":shared"))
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
