import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `java-gradle-plugin`
    alias(libs.plugins.kotlin.jvm)
}

repositories {
    google()
    mavenCentral()
}

dependencies {
    implementation(libs.android.gradle.plugin)
    implementation(libs.kotlin.gradle.plugin)
    implementation(gradleKotlinDsl())
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

gradlePlugin {
    plugins {
        create("rpAndroidApplication") {
            id = "rp.android.application"
            implementationClass = "RpAndroidApplicationConventionPlugin"
        }
        create("rpAndroidLibrary") {
            id = "rp.android.library"
            implementationClass = "RpAndroidLibraryConventionPlugin"
        }
    }
}
