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
    moduleName.set("SnakeYAML Extensions")
}

dependencies {
    api(local.kotlin.tools.snakeyaml.extensions)

    testImplementation(libs.kotest.property)
    testImplementation(libs.mockk)
}

licensee {
    // Temporary: remove once kotlin-tools declares a license in its POMs (that repository decides its own license).
    ignoreDependencies("com.kelvsyc.kotlin", "snakeyaml-extensions") {
        because("First-party kotlin-tools library; its POM declares no license yet")
    }
}
