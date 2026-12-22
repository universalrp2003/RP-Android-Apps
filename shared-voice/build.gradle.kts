plugins {
    // Shared SDK/lint conventions live in build-logic (rp.android.library).
    alias(libs.plugins.rp.library)
    alias(libs.plugins.kotlin.android)
}

// The neural-voice engine package (com.universalrp.voice), split out of
// :shared so only apps that speak depend on OkHttp. Apps that use it add
// implementation(project(":shared-voice")); see test_shared_module.py.
android {
    namespace = "com.universalrp.sharedvoice"
}

dependencies {
    implementation(libs.okhttp)
}
