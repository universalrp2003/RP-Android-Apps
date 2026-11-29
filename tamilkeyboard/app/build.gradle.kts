plugins { id("com.android.application") }
android {
    namespace = "com.universalrp.tamilkeyboard"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.universalrp.tamilkeyboard.experimental"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1-experimental"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies { testImplementation("junit:junit:4.13.2") }
