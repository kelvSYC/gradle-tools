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
    moduleName.set("Ant Bridge")
    // The plumbing behind the API (see INTERNALS.md) is not part of it.
    dokkaSourceSets.configureEach {
        perPackageOption {
            matchingRegex.set("""com\.kelvsyc\.gradle\.ant\.internal(\..*)?""")
            suppress.set(true)
        }
    }
}

gradlePlugin {
    plugins.register("ant-bridge") {
        id = "com.kelvsyc.gradle.ant-bridge"
        implementationClass = "com.kelvsyc.gradle.plugins.AntBridgePlugin"
    }
}

// The Ant shim: plain Java compiled against Ant, defined at run time in an isolated class loader next to the consumer's
// Ant. See INTERNALS.md for why it is Java and why it ships as resources.
val antShim = sourceSets.create("antShim")

dependencies {
    api("com.kelvsyc.gradle:clients-base")
    api("com.kelvsyc.gradle:gradle-extensions")

    "antShimCompileOnly"(local.ant)
    "antShimCompileOnly"(local.ant.junit)

    testImplementation(gradleTestKit())
    testImplementation(libs.mockk)
}

// Shim classes ship as resources under a non-class name: the plugin's loader never sees them as classes and
// verifyGradleLinkage does not scan their Ant references.
tasks.processResources {
    from(antShim.output.classesDirs) {
        into("ant-bridge-shim")
        rename { "$it.bin" }
    }
}

val antTestClasspath = configurations.resolvable("antTestClasspath") {
    isTransitive = true
}
val antContribTestClasspath = configurations.resolvable("antContribTestClasspath") {
    isTransitive = true
}
val antTestDeps = configurations.dependencyScope("antTestDeps")
val antContribTestDeps = configurations.dependencyScope("antContribTestDeps")
antTestClasspath.configure { extendsFrom(antTestDeps.get()) }
antContribTestClasspath.configure {
    extendsFrom(antContribTestDeps.get())
    exclude(group = "ant")
}
// JDBC drivers for the tests of driver cleanup and of the <sql> recipe, off every test classpath like Ant itself.
val jdbcTestClasspath = configurations.resolvable("jdbcTestClasspath") {
    isTransitive = true
}
val jdbcTestDeps = configurations.dependencyScope("jdbcTestDeps")
jdbcTestClasspath.configure { extendsFrom(jdbcTestDeps.get()) }
val mysqlTestClasspath = configurations.resolvable("mysqlTestClasspath") {
    isTransitive = true
}
val mysqlTestDeps = configurations.dependencyScope("mysqlTestDeps")
mysqlTestClasspath.configure { extendsFrom(mysqlTestDeps.get()) }
dependencies {
    jdbcTestDeps(local.h2)
    mysqlTestDeps(local.mysql.connector.j)
}

dependencies {
    antTestDeps(local.ant)
    antTestDeps(local.ant.junit)
    antContribTestDeps(local.ant.contrib)
}

tasks.test {
    // One AntBridgeGradleVersionSpec subclass per Gradle version (com.kelvsyc.gradle.plugins.gradleversions), each in its
    // own test JVM. Each version's TestKit directory is a subdirectory of gradleVersionTest.testKitDir.
    maxParallelForks = 2
    val antClasspath = files(antTestClasspath)
    val contribClasspath = files(antContribTestClasspath)
    val h2Classpath = files(jdbcTestClasspath)
    val mysqlClasspath = files(mysqlTestClasspath)
    inputs.files(h2Classpath).withNormalizer(ClasspathNormalizer::class.java)
    inputs.files(mysqlClasspath).withNormalizer(ClasspathNormalizer::class.java)
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "-DantBridge.test.h2Classpath=${h2Classpath.files.joinToString(File.pathSeparator)}",
            "-DantBridge.test.mysqlClasspath=${mysqlClasspath.files.joinToString(File.pathSeparator)}",
        )
    })
    val catalogAntVersion = local.versions.ant
    val testKitDir = layout.buildDirectory.dir("gradle-version-testkit")
    inputs.files(antClasspath).withNormalizer(ClasspathNormalizer::class.java)
    inputs.files(contribClasspath).withNormalizer(ClasspathNormalizer::class.java)
    inputs.property("catalogAntVersion", catalogAntVersion)
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "-DantBridge.test.antClasspath=${antClasspath.files.joinToString(File.pathSeparator)}",
            "-DantBridge.test.contribClasspath=${contribClasspath.files.joinToString(File.pathSeparator)}",
            "-DantBridge.test.catalogAntVersion=${catalogAntVersion.get()}",
            "-DgradleVersionTest.testKitDir=${testKitDir.get().asFile.path}",
        )
    })
}
