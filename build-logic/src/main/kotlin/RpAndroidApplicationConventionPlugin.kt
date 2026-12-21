import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByName
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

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

        project.pluginManager.withPlugin("org.jetbrains.kotlin.android") {
            project.extensions.configure<KotlinAndroidProjectExtension> {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_17)
                }
            }
        }

        project.extensions.configure<ApplicationExtension> {
            compileSdk = 36
            defaultConfig {
                minSdk = 26
                targetSdk = 36
            }
            compileOptions {
                sourceCompatibility = JavaVersionCompat.VERSION_17
                targetCompatibility = JavaVersionCompat.VERSION_17
            }
            lint {
                textReport = true
                xmlReport = true
            }
            signingConfigs {
                if (signerAvailable) {
                    create("owner") {
                        storeFile = keystore
                        storePassword = password
                        keyAlias = "cleansweep"
                        keyPassword = password
                        storeType = "PKCS12"
                    }
                }
            }
            buildTypes {
                getByName("debug") {
                    signingConfig = signingConfigs.findByName("owner")
                        ?: signingConfigs.getByName("debug")
                }
                getByName("release") {
                    signingConfig = signingConfigs.findByName("owner")
                    isMinifyEnabled = false
                    isDebuggable = false
                }
            }
        }
    }
}
