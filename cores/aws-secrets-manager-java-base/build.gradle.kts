import org.jetbrains.dokka.gradle.DokkaExtension

plugins {
    id("com.kelvsyc.internal.dokka")
    id("com.kelvsyc.internal.jacoco")
    id("com.kelvsyc.internal.kotlin-gradle-library")
    id("com.kelvsyc.internal.gradle-tools.core")
    id("com.kelvsyc.internal.gradle-tools.detekt")
    id("com.kelvsyc.internal.gradle-tools.gradle-integration-test")
    id("com.kelvsyc.internal.github-publishing")
}

configure<DokkaExtension> {
    moduleName.set("Secrets Manager Java Base")
}

dependencies {
    api("com.kelvsyc.gradle:clients-base")
    api("com.kelvsyc.gradle:aws-java-extensions")
    implementation("com.kelvsyc.gradle:gradle-extensions")

    api(libs.aws.secrets.manager.java)
    api(libs.aws.secrets.manager.caching.java)

    testImplementation(libs.mockk)
}

licensee {
    allowDependency("com.github.spotbugs", "spotbugs-annotations", "4.9.8") {
        because(
            "LGPL-2.1, verified by hand: an unbundled, unmodified transitive dependency of the AWS Secrets Manager " +
                "caching client; allowed for this artifact and version only",
        )
    }
}
