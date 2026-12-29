buildscript {
    dependencies {
        // The Android plugin compiles Kotlin itself. This picks the Kotlin
        // version, which has to match the two compiler plugins below.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
