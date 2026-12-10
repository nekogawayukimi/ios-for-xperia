plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "fr.librexperia.privacy"
    defaultConfig {
        applicationId = "fr.librexperia.privacy"
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(libs.androidx.profileinstaller)
    testImplementation(libs.junit)
}
