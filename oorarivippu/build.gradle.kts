plugins {
    alias(libs.plugins.rp.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Match the established RP Ideas release signer so verified updates can be installed.

android {
    namespace = "com.oorarivippu.voiceannouncer"

    testBuildType = "release"

    defaultConfig {
        applicationId = "com.oorarivippu.voiceannouncer"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 31
        versionName = "1.1.26"
        // Configured only after the separate family service passes its real HTTPS checks.
        val familyUrl = providers.gradleProperty("oorFamilyServiceUrl").orElse("").get()
        require(familyUrl.isEmpty() || familyUrl.matches(Regex("https://oor-family-relay\\.[a-z0-9-]+\\.workers\\.dev")))
        buildConfigField("String", "FAMILY_SERVICE_URL", "\"$familyUrl\"")
        vectorDrawables.useSupportLibrary = true
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("debug") }
        // Release minification is enabled deliberately for this module
        // (pinned by tools/tests/test_minify_pilot.py); rules stay narrow
        // - see proguard-rules.pro.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        // Emit text + XML lint reports for CI diagnostics.
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":shared-voice"))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.okhttp)
    implementation(libs.okhttp)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.android)
}
