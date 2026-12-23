plugins { alias(libs.plugins.rp.application) } // Shared conventions: build-logic/
android {
    namespace = "com.universalrp.tamilkeyboard"
    // Pure-Java module: opt out of AGP built-in Kotlin (no Kotlin sources,
    // no implicit kotlin-stdlib dependency) per the AGP 9 migration guide.
    enableKotlin = false
    defaultConfig {
        applicationId = "com.universalrp.tamilkeyboard.experimental"
        versionCode = 29
        versionName = "1.19"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // CI uses the owner-managed signer (convention plugin) so experimental
    // updates can be installed over one another; local builds fall back to
    // the standard debug key.
    // Release minification is enabled deliberately for this module
    // (pinned by tools/tests/test_minify_pilot.py); rules stay narrow -
    // see proguard-rules.pro.
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}
dependencies {
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.uiautomator)
}
