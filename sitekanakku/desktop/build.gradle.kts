import org.gradle.api.tasks.Sync
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// Compile the exact pure-Kotlin files used by Android. Android activities,
// Compose screens, resources and manifest are deliberately not on this source
// path. Sync keeps this usable on Windows without symlinks.
val sharedMainSources = layout.buildDirectory.dir("shared-main-sources")
val sharedTestSources = layout.buildDirectory.dir("shared-test-sources")
val prepareSharedMainSources = tasks.register<Sync>("prepareSharedMainSources") {
    from("../app/src/main/java/com/universalrp/sitekanakku") {
        include(
            "Domain.kt", "Money.kt", "SettlementCalculator.kt", "SiteReportCalculator.kt",
            "LedgerActions.kt", "LedgerCodec.kt", "L10n.kt", "ExportText.kt"
        )
        into("com/universalrp/sitekanakku")
    }
    into(sharedMainSources)
}
val prepareSharedTestSources = tasks.register<Sync>("prepareSharedTestSources") {
    from("../app/src/test/java/com/universalrp/sitekanakku") {
        include(
            "LedgerTestFixtures.kt", "LedgerCodecTest.kt", "LocalizationTest.kt",
            "SettlementCalculatorTest.kt", "SiteReportCalculatorTest.kt", "ExportTextTest.kt"
        )
        into("com/universalrp/sitekanakku")
    }
    into(sharedTestSources)
}

kotlin {
    sourceSets {
        main {
            kotlin.srcDir(sharedMainSources.get().asFile)
            resources.srcDir("../app/src/main/assets")
        }
        test {
            kotlin.srcDir(sharedTestSources.get().asFile)
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

val windowsHost = System.getProperty("os.name").orEmpty().lowercase().contains("win")
compose.desktop {
    application {
        mainClass = "com.universalrp.sitekanakku.desktop.MainKt"
        nativeDistributions {
            packageName = "Site-Ledger-Desktop"
            packageVersion = "1.0"
            copyright = "Copyright Site Ledger contributors"
            description = "Offline bilingual construction-site attendance and wage ledger"
            vendor = "Site Ledger"
            licenseFile.set(rootProject.file("LICENSE"))
            // Native JSON/CSV/PDF choosers use AWT; PDFBox reads XML metadata.
            modules("java.xml", "java.desktop")
            targetFormats(if (windowsHost) TargetFormat.Msi else TargetFormat.Deb)
            windows {
                packageName = "Site-Ledger-Desktop"
                packageVersion = "1.0"
                msiPackageVersion = "1.0.0"
                perUserInstall = false
                shortcut = true
                menu = true
                upgradeUuid = "b7e4a21c-6f42-4f68-9d31-2a8c5e710f10"
                iconFile.set(rootProject.file("sitekanakku/desktop/src/main/resources/icons/site-ledger.ico"))
            }
            linux {
                packageName = "site-ledger-desktop"
                packageVersion = "1.0"
                debPackageVersion = "1.0"
                debMaintainer = "Site Ledger contributors"
                appCategory = "Office"
                shortcut = true
                iconFile.set(rootProject.file("sitekanakku/desktop/src/main/resources/icons/site-ledger.png"))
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
    implementation(libs.org.json)
    implementation(libs.pdfbox)

    testImplementation(libs.junit)
    testImplementation(compose.desktop.uiTestJUnit4)
}

tasks.named("compileKotlin") { dependsOn(prepareSharedMainSources) }
tasks.named("compileTestKotlin") { dependsOn(prepareSharedTestSources) }
tasks.withType<Test> {
    dependsOn(prepareSharedMainSources, prepareSharedTestSources)
    useJUnit()
    systemProperty(
        "sitekanakku.screenshot.dir",
        layout.buildDirectory.dir("screenshots").get().asFile.absolutePath
    )
    systemProperty("java.awt.headless", "true")
}
tasks.matching {
    it.name == "run" || it.name == "installDist" || it.name == "createDistributable" ||
        it.name == "packageMsi" || it.name == "packageDeb"
}.configureEach { dependsOn(prepareSharedMainSources) }
