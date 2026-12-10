plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "fr.librexperia.calendar"
    defaultConfig {
        applicationId = "fr.librexperia.calendar"
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.profileinstaller)
    testImplementation(libs.junit)
}
