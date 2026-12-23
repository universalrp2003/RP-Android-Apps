import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension

/**
 * The library twin of RpAndroidApplicationConventionPlugin: compileSdk 37,
 * minSdk 26, Java 17 + Kotlin JVM 17, and text/XML lint reports for the
 * shared library modules (:shared today). No signing or buildTypes wiring —
 * libraries have neither. Modules keep namespace and feature flags.
 *
 * Like the application plugin it applies AGP by id without a version: AGP
 * is already on the build classpath via build-logic, and requesting it
 * again with a version fails resolution.
 */
class RpAndroidLibraryConventionPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.pluginManager.apply("com.android.library")

        // Built-in Kotlin (AGP 9): see RpAndroidApplicationConventionPlugin.
        project.extensions.withType(KotlinProjectExtension::class.java).configureEach { ext ->
            with(ext) {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_17)
                }
            }
        }

        project.extensions.configure<LibraryExtension> {
            compileSdk = 37
            defaultConfig {
                minSdk = 26
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            lint {
                textReport = true
                xmlReport = true
            }
        }
    }
}
