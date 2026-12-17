import org.jetbrains.dokka.gradle.DokkaExtension

plugins {
    id("com.kelvsyc.internal.dokka")
    id("com.kelvsyc.internal.jacoco")
    id("com.kelvsyc.internal.kotlin-gradle-plugin")
    id("com.kelvsyc.internal.gradle-tools.core")
    id("com.kelvsyc.internal.gradle-tools.detekt")
    id("com.kelvsyc.internal.gradle-tools.gradle-integration-test")
    id("com.kelvsyc.internal.github-publishing")
}

configure<DokkaExtension> {
    moduleName.set("1Password CLI Core")
}

gradlePlugin {
    plugins.register("onepassword-cli-core") {
        id = "com.kelvsyc.gradle.onepassword-cli-core"
        implementationClass = "com.kelvsyc.gradle.plugins.OnePasswordCliPlugin"
    }
}

dependencies {
    api("com.kelvsyc.gradle:clients-base")
    api("com.kelvsyc.gradle:credentials-core")
    implementation(libs.moshi)

    testImplementation(libs.mockk)
}
