plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "fr.librexperia.launcher"
    defaultConfig {
        applicationId = "fr.librexperia.launcher"
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(libs.androidx.lifecycle.service)
    // Compile à l'installation les profils de démarrage fournis par Compose (APK installés hors Play Store).
    implementation(libs.androidx.profileinstaller)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
