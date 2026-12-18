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
    moduleName.set("AWS Kotlin Gradle Extensions")
}

dependencies {
    api("com.kelvsyc.gradle:clients-base")
    api("com.kelvsyc.gradle:credentials-core")

    api(libs.aws.smithy.client)
    api(libs.aws.smithy.credentials)
    implementation(libs.aws.config.kotlin)
    implementation(libs.aws.smithy.runtime.core)

    testImplementation(libs.mockk)
}
