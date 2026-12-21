plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    // The shared About/Guide/update screens every RP Ideas app renders (same source tree as the other apps).
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/src/main/java/com/universalrp/updates"))
    namespace = "com.universalrp.animalvoice"
    defaultConfig {
        applicationId = "com.universalrp.animalvoice.experimental"
        versionCode = 23
        versionName = "0.23"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "tflite" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.tensorflow.lite.task.audio)
    implementation("org.tensorflow:tensorflow-lite:2.14.0")
    // No tensorflow-lite-select-tf-ops: only the retired BirdNET-Lite V2.4 model needed the Flex ops, and it
    // added ~400 MB of uncompressed native libraries for four ABIs. YAMNet and BirdNET+ V3 run on plain LiteRT.
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
