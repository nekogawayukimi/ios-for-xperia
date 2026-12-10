plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "fr.librexperia.clock"
    defaultConfig {
        applicationId = "fr.librexperia.clock"
    }
    testOptions {
        // org.json et les classes Android renvoient des valeurs par défaut dans les tests JVM.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(libs.androidx.profileinstaller)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
