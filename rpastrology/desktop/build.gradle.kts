plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    application
}

// The desktop candidate intentionally reuses the Android module's pure-Kotlin
// engine/kp directories. Only the two *.android.kt adapters are excluded; the
// desktop adapters and the Phase 1 UI live in this module.
kotlin {
    sourceSets {
        main {
            kotlin.srcDir("../app/src/main/java/com/universalrp/rpastrology/engine")
            kotlin.srcDir("../app/src/main/java/com/universalrp/rpastrology/kp")
            kotlin.exclude("**/*.android.kt")
            resources.srcDir("../app/src/main/assets")
            resources.srcDir("src/main/resources")
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

compose {
    desktop {
        application {
            mainClass = "com.universalrp.rpastrology.desktop.MainKt"
        }
    }
}

dependencies {
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(compose.desktop.currentOs)

    testImplementation(libs.junit)
    testImplementation(compose.desktop.uiTestJUnit4)
}

val nativeOutput = layout.buildDirectory.dir("native")
val cppDirectory = rootProject.file("rpastrology/app/src/main/cpp")

/** Build the exact same C translation units as the Android NDK build. */
val nativeSwissEphConfigure = tasks.register<Exec>("nativeSwissEphConfigure") {
    inputs.files(fileTree(cppDirectory))
    outputs.dir(nativeOutput)
    val buildDirectory = nativeOutput.get().asFile
    commandLine(
        "cmake", "-S", cppDirectory.absolutePath, "-B", buildDirectory.absolutePath,
        "-DCMAKE_BUILD_TYPE=Release"
    )
    environment("JAVA_HOME", System.getProperty("java.home"))
}

val nativeSwissEph = tasks.register<Exec>("nativeSwissEph") {
    dependsOn(nativeSwissEphConfigure)
    inputs.files(fileTree(cppDirectory))
    outputs.dir(nativeOutput)
    val buildDirectory = nativeOutput.get().asFile
    commandLine("cmake", "--build", buildDirectory.absolutePath, "--config", "Release")
}

tasks.withType<Test> {
    dependsOn(nativeSwissEph)
    useJUnit()
    systemProperty("rpastrology.native.dir", nativeOutput.get().asFile.absolutePath)
    systemProperty(
        "rpastrology.screenshot.dir",
        layout.buildDirectory.dir("screenshots").get().asFile.absolutePath
    )
    systemProperty("java.awt.headless", "true")
}

tasks.withType<JavaExec> {
    dependsOn(nativeSwissEph)
    systemProperty("rpastrology.native.dir", nativeOutput.get().asFile.absolutePath)
}

tasks.matching { it.name == "assemble" || it.name == "installDist" }.configureEach {
    dependsOn(nativeSwissEph)
}
