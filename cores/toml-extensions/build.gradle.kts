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
    moduleName.set("TOML Extensions")
}

dependencies {
    implementation(local.tomlj)

    testImplementation(libs.kotest.property)
}

licensee {
    allowDependency("org.antlr", "antlr4-runtime", "4.11.1") {
        because(
            "BSD-3-Clause, verified by hand: the POM names BSD-3-Clause but its only URL (antlr.org/license.html) is " +
                "not in the shared URL mappings; a transitive dependency of tomlj",
        )
    }
}
