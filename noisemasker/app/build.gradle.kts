plugins { id("com.android.application") }

android {
    namespace = "com.universalrp.noisemasker"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.noisemasker.experimental"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1-preview"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies { testImplementation("junit:junit:4.13.2") }
