plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "fr.librexperia.contacts"
    defaultConfig {
        applicationId = "fr.librexperia.contacts"
    }
    buildTypes {
        getByName("release") {
            proguardFiles("proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    // Compile à l'installation les profils de démarrage fournis par Compose (APK installés hors Play Store).
    implementation(libs.androidx.profileinstaller)
    testImplementation(libs.junit)
}
