import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension

/**
 * The shared Android application conventions for every RP Ideas module:
 * compileSdk/minSdk/targetSdk, Java 17 + Kotlin JVM 17, text/XML lint
 * reports, and the owner signing identity (ci-keystore/release.p12,
 * cleansweep alias) wired into debug (with debug-key fallback) and release.
 *
 * Modules apply this plugin and keep only what differs: namespace,
 * applicationId, versions, ndk/packaging/sourceSets extras, and any
 * buildType overrides (modules' own android {} blocks run after this
 * plugin, so their settings win). Minify stays off here; a module that
 * enables it overrides isMinifyEnabled in its own buildTypes block.
 *
 * tools/tests/test_convention_plugin.py guards the migration: migrated
 * modules must not re-declare the keystore/signing boilerplate this
 * plugin owns.
 */
class RpAndroidApplicationConventionPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.pluginManager.apply("com.android.application")

        // Same signer facts every module used to copy: stable keystore file,
        // password from the environment, cleansweep alias, PKCS12.
        val keystore = project.rootProject.file("ci-keystore/release.p12")
        val password = System.getenv("RP_RELEASE_KEYSTORE_PASSWORD")
        val signerAvailable = keystore.exists() && !password.isNullOrBlank()

        // Built-in Kotlin (AGP 9): AGP registers the kotlin extension
        // itself, so there is no kotlin-android plugin left to key a
        // withPlugin block on. configureEach tolerates the registration
        // timing and fires only on modules that have the extension.
        project.extensions.withType(KotlinProjectExtension::class.java).configureEach { ext ->
            with(ext) {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_17)
                }
            }
        }

        project.extensions.configure<ApplicationExtension> {
            compileSdk = 37
            defaultConfig {
                minSdk = 26
                targetSdk = 36
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            lint {
                textReport = true
                xmlReport = true
            }
            signingConfigs {
                if (signerAvailable) {
                    // Explicit parameter: create's Action lambda has no
                    // receiver in compiled plugin code.
                    create("owner") { sc ->
                        sc.storeFile = keystore
                        sc.storePassword = password
                        sc.keyAlias = "cleansweep"
                        sc.keyPassword = password
                        sc.storeType = "PKCS12"
                    }
                }
            }
            val ownerSigningConfig = signingConfigs.findByName("owner")
            val debugSigningConfig = signingConfigs.getByName("debug")
            buildTypes {
                named("debug") { bt ->
                    bt.signingConfig = ownerSigningConfig ?: debugSigningConfig
                }
                named("release") { bt ->
                    bt.signingConfig = ownerSigningConfig
                    bt.isMinifyEnabled = false
                    bt.isDebuggable = false
                }
            }
        }
    }
}
