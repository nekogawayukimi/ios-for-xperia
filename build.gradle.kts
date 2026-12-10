import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// Numéro de build : celui de la CI GitHub (GITHUB_RUN_NUMBER) pour que chaque APK
// s'installe par-dessus le précédent.
val libreVersionCode: Int = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
val libreVersionName: String = "0.1.$libreVersionCode"

// Signature : clé de release fournie par les secrets GitHub si présents,
// sinon clé de développement partagée du dépôt (keystore/libre-xperia-dev.jks).
fun env(name: String): String? = System.getenv(name)?.takeUnless { it.isBlank() }
val customKeystore: File? = env("LIBRE_XPERIA_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
val releaseStoreFile: File = customKeystore ?: rootProject.file("keystore/libre-xperia-dev.jks")
val releaseStorePassword: String = (if (customKeystore != null) env("LIBRE_XPERIA_KEYSTORE_PASSWORD") else null) ?: "libre-xperia-dev-public"
val releaseKeyAlias: String = (if (customKeystore != null) env("LIBRE_XPERIA_KEY_ALIAS") else null) ?: "libre-xperia"
val releaseKeyPassword: String = (if (customKeystore != null) env("LIBRE_XPERIA_KEY_PASSWORD") else null) ?: "libre-xperia-dev-public"

subprojects {
    plugins.withId("com.android.application") {
        extensions.configure<ApplicationExtension> {
            compileSdk = 36
            defaultConfig {
                minSdk = 31
                targetSdk = 36
                versionCode = libreVersionCode
                versionName = libreVersionName
                vectorDrawables.useSupportLibrary = true
            }
            signingConfigs {
                create("libre") {
                    storeFile = releaseStoreFile
                    storePassword = releaseStorePassword
                    keyAlias = releaseKeyAlias
                    keyPassword = releaseKeyPassword
                    enableV2Signing = true
                    enableV3Signing = true
                }
            }
            buildTypes {
                getByName("debug") {
                    signingConfig = signingConfigs.getByName("libre")
                    applicationIdSuffix = ".debug"
                }
                getByName("release") {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    signingConfig = signingConfigs.getByName("libre")
                    proguardFiles(
                        getDefaultProguardFile("proguard-android-optimize.txt"),
                        rootProject.file("proguard-common.pro"),
                    )
                }
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            buildFeatures {
                compose = true
                buildConfig = true
            }
            packaging {
                resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
            }
            lint {
                abortOnError = false
                checkReleaseBuilds = false
            }
        }
    }
    plugins.withId("com.android.library") {
        extensions.configure<LibraryExtension> {
            compileSdk = 36
            defaultConfig {
                minSdk = 31
                consumerProguardFiles("consumer-rules.pro")
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            lint {
                abortOnError = false
            }
        }
    }
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
}
