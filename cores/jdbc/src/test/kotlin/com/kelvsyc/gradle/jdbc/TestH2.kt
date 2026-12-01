package com.kelvsyc.gradle.jdbc

import java.io.File

/** The H2 driver classpath for tests, resolved by the build and passed as a system property; never on the test classpath. */
object TestH2 {
    /** H2's jar. */
    val classpath: List<File> =
        System.getProperty("jdbc.test.h2Classpath").split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File)
}
