plugins {
    alias(libs.plugins.kotlin.serialization)
    kotlin("jvm")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.encoding)
    implementation(libs.brotli)
    // Módulo JVM sin dependencia de Android: usa Napier para logging, igual que el resto de PaltaSound.
    implementation("io.github.aakira:napier:2.7.1")
    testImplementation(libs.junit)
}

