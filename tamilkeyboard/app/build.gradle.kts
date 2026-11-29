plugins { id("com.android.application") }
android {
    namespace = "com.universalrp.tamilkeyboard"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.tamilkeyboard.experimental"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "0.6-preview"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // CI uses the owner-managed signer so experimental updates can be installed
    // over one another. Local builds fall back to the standard debug key.
    signingConfigs {
        val password = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")
        val key = rootProject.file("ci-keystore/release.p12")
        if (key.exists() && !password.isNullOrBlank()) create("ownerPreview") {
            storeFile = key; storePassword = password; keyAlias = "cleansweep"; keyPassword = password; storeType = "PKCS12"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.findByName("ownerPreview") ?: signingConfigs.getByName("debug") }
        getByName("release") { signingConfig = signingConfigs.findByName("ownerPreview") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
