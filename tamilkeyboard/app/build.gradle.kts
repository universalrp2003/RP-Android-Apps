plugins { alias(libs.plugins.rp.application) } // Shared conventions: build-logic/
android {
    namespace = "com.universalrp.tamilkeyboard"
    defaultConfig {
        applicationId = "com.universalrp.tamilkeyboard.experimental"
        versionCode = 29
        versionName = "1.19"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // CI uses the owner-managed signer (convention plugin) so experimental
    // updates can be installed over one another; local builds fall back to
    // the standard debug key.
}
dependencies {
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.uiautomator)
}
