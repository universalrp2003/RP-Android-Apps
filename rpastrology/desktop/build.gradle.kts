import org.gradle.api.tasks.Sync
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    application
}

// Reuse the Android module's pure-Kotlin engine/kp sources. Only the two
// platform adapters are replaced by the desktop implementations in this module.
kotlin {
    sourceSets {
        main {
            kotlin.srcDir("../app/src/main/java/com/universalrp/rpastrology/engine")
            kotlin.srcDir("../app/src/main/java/com/universalrp/rpastrology/kp")
            kotlin.exclude("**/*.android.kt")
            resources.srcDir("../app/src/main/assets")
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

application {
    mainClass.set("com.universalrp.rpastrology.desktop.MainKt")
}

val nativeOutput = layout.buildDirectory.dir("native")
val nativeAppResources = layout.buildDirectory.dir("native-app-resources")
val cppDirectory = rootProject.file("rpastrology/app/src/main/cpp")
val windowsHost = System.getProperty("os.name").orEmpty().lowercase().contains("win")
val nativeFileName = if (windowsHost) "swisseph_jni.dll" else "libswisseph.so"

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

/** Compose copies common/native into $APPDIR/resources/native in installers. */
val prepareNativeAppResources = tasks.register<Sync>("prepareNativeAppResources") {
    dependsOn(nativeSwissEph)
    from(nativeOutput.map { it.file(nativeFileName) }) { into("common/native") }
    into(nativeAppResources)
}

compose.desktop {
    application {
        mainClass = "com.universalrp.rpastrology.desktop.MainKt"
        nativeDistributions {
            packageName = "RP-Astrology-Desktop"
            packageVersion = "0.8.27"
            copyright = "Copyright RP Astrology contributors"
            description = "Offline bilingual KP astrology, Porutham, Panchangam and live sky"
            vendor = "RP Astrology"
            licenseFile.set(rootProject.file("rpastrology/LICENSE"))
            appResourcesRootDir.set(nativeAppResources)
            // java.desktop is needed by the native AWT file choosers; XML is
            // used by PDFBox's font/metadata readers.
            modules("java.xml")
            targetFormats(if (windowsHost) TargetFormat.Msi else TargetFormat.Deb)
            windows {
                packageName = "RP-Astrology-Desktop"
                packageVersion = "0.8.27"
                msiPackageVersion = "0.8.27"
                perUserInstall = false
                shortcut = true
                menu = true
                upgradeUuid = "8f3e7f26-9c52-4f34-9f6f-2a7c1d5e9b01"
            }
            linux {
                packageName = "rp-astrology-desktop"
                packageVersion = "0.8.27"
                debPackageVersion = "0.8.27"
                debMaintainer = "RP Astrology contributors"
                appCategory = "Education"
                shortcut = true
            }
        }
    }
}

// Compose Multiplatform publishes empty runtime alias jars beside the real
// AndroidX desktop jars with identical filenames. Keep the real classes and
// omit only the alias files; do not broadly discard duplicate dependencies.
distributions {
    main {
        contents {
            eachFile {
                val isComposeRuntimeAlias = file.path.contains("org.jetbrains.compose.runtime") &&
                    (file.name.startsWith("runtime-desktop-") ||
                        file.name.startsWith("runtime-saveable-desktop-"))
                if (isComposeRuntimeAlias) exclude()
            }
        }
    }
}

dependencies {
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(compose.desktop.currentOs)
    implementation(libs.pdfbox)

    testImplementation(libs.junit)
    testImplementation(compose.desktop.uiTestJUnit4)
}

tasks.matching { it.name == "prepareAppResources" }.configureEach {
    dependsOn(prepareNativeAppResources)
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
    dependsOn(nativeSwissEph, prepareNativeAppResources)
    systemProperty("rpastrology.native.dir", nativeOutput.get().asFile.absolutePath)
}

tasks.matching {
    it.name == "assemble" || it.name == "installDist" ||
        it.name == "createDistributable" || it.name == "packageMsi" || it.name == "packageDeb"
}.configureEach {
    dependsOn(nativeSwissEph, prepareNativeAppResources)
}
