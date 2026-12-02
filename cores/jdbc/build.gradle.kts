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
    moduleName.set("JDBC")
    dokkaSourceSets.configureEach {
        perPackageOption {
            matchingRegex.set("""com\.kelvsyc\.gradle\.jdbc\.internal(\..*)?""")
            suppress.set(true)
        }
    }
}

// The driver shim: plain Java defined at run time inside each isolated driver class loader. See INTERNALS.md for why
// it is Java and why it ships as resources.
val driverShim = sourceSets.create("driverShim")

// Shim classes ship as resources under a non-class name: the plugin's loader never sees them as classes, and the main
// source set has no Java for the javadoc task to reject.
tasks.processResources {
    from(driverShim.output.classesDirs) {
        into("jdbc-driver-shim")
        rename { "$it.bin" }
    }
}

dependencies {
    api("com.kelvsyc.gradle:clients-base")

    testImplementation(gradleTestKit())
}

// H2 for the tests and integration tests, kept off every test runtime classpath: the tests load it in an isolated class
// loader, as users' drivers are, and check that the test JVM's DriverManager cannot see it.
val h2TestDeps = configurations.dependencyScope("h2TestDeps")
val h2TestClasspath = configurations.resolvable("h2TestClasspath") {
    extendsFrom(h2TestDeps.get())
}
// MySQL Connector/J, likewise off every test classpath: loading it starts a cleanup thread that the connector must stop.
val mysqlTestDeps = configurations.dependencyScope("mysqlTestDeps")
val mysqlTestClasspath = configurations.resolvable("mysqlTestClasspath") {
    extendsFrom(mysqlTestDeps.get())
}
dependencies {
    h2TestDeps(local.h2)
    mysqlTestDeps(local.mysql.connector.j)
}

tasks.withType<Test>().configureEach {
    val h2Classpath = files(h2TestClasspath)
    val mysqlClasspath = files(mysqlTestClasspath)
    inputs.files(h2Classpath).withNormalizer(ClasspathNormalizer::class.java)
    inputs.files(mysqlClasspath).withNormalizer(ClasspathNormalizer::class.java)
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "-Djdbc.test.h2Classpath=${h2Classpath.files.joinToString(File.pathSeparator)}",
            "-Djdbc.test.mysqlClasspath=${mysqlClasspath.files.joinToString(File.pathSeparator)}",
        )
    })
}

gradlePlugin {
    plugins.register("jdbc") {
        id = "com.kelvsyc.gradle.jdbc"
        implementationClass = "com.kelvsyc.gradle.plugins.JdbcPlugin"
    }
}
