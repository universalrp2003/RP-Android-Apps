plugins {
    // Shared SDK/lint conventions live in build-logic (rp.android.library).
    alias(libs.plugins.rp.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// The shared RP Ideas sources (updates UI, weather, SMS Guard engine) as a
// real Android library module. Apps depend on project(":shared") instead of
// injecting these sources through sourceSets; see
// tools/tests/test_shared_module.py for the migration guard. The sources
// themselves did not move — shared/src/main/java is the standard library
// layout — so the non-root Secret Message builds that copy the updates
// package at build time are unaffected.
//
// :shared builds ON :shared-voice: the weather announcement runtime speaks
// through SharedNeuralVoiceEngine (online neural TTS first, system TTS
// fallback). The edge is one-way — :shared-voice references nothing here —
// and it is `implementation`, not `api`: no voice type appears in any
// :shared public signature, so consumers only see voice classes when they
// also depend on :shared-voice directly (cleaner, oorarivippu, smsguard,
// voicenotes). That is also why OkHttp (the voice engine's HTTP stack)
// arrives transitively with :shared even though it is declared in
// :shared-voice only.
android {
    namespace = "com.universalrp.shared"

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared-voice"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
}
