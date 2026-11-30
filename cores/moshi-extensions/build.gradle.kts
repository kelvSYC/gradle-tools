import org.jetbrains.dokka.gradle.DokkaExtension

plugins {
    id("com.kelvsyc.internal.dokka")
    id("com.kelvsyc.internal.jacoco")
    id("com.kelvsyc.internal.kotlin-gradle-library")
    id("com.kelvsyc.internal.gradle-tools.core")
    id("com.kelvsyc.internal.gradle-tools.detekt")
    id("com.kelvsyc.internal.github-publishing")
}

configure<DokkaExtension> {
    moduleName.set("Moshi Extensions")
}

dependencies {
    api(local.kotlin.tools.moshi.extensions)
    api(libs.moshi)
    implementation(libs.moshi.kotlin)

    testImplementation(libs.kotest.property)
    testImplementation(libs.mockk)
}

licensee {
    // Temporary: remove once kotlin-tools declares a license in its POMs (that repository decides its own license).
    ignoreDependencies("com.kelvsyc.kotlin", "moshi-extensions") {
        because("First-party kotlin-tools library; its POM declares no license yet")
    }
}
