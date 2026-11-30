// Root build file. Plugins are declared here once and applied in app/build.gradle.kts.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    // Applied by the app module only when app/google-services.json exists (see app/build.gradle.kts).
    alias(libs.plugins.google.services) apply false
}
