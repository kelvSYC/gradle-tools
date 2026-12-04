@file:JvmName("ProviderFactoryExtensionsKt")
@file:JvmMultifileClass

package com.kelvsyc.gradle.providers

import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a [Provider] providing a [Properties][java.util.Properties] object read from a file.
 *
 * @see [PropertiesFromFileValueSource]
 */
fun ProviderFactory.propertiesFile(file: RegularFile) = of(PropertiesFromFileValueSource::class.java) {
    parameters.inputFile.set(file)
}

/**
 * Returns a [Provider] providing a [Properties][java.util.Properties] object read from a file.
 *
 * @see [PropertiesFromFileValueSource]
 */
fun ProviderFactory.propertiesFile(file: Provider<RegularFile>) = of(PropertiesFromFileValueSource::class.java) {
    parameters.inputFile.set(file)
}

/**
 * Returns a [Provider] providing the checksum of a file as a lowercase hex-encoded string.
 *
 * @param file the file to compute the checksum of
 * @param algorithm the digest algorithm to use (e.g. `SHA-256`, `SHA-512`, `MD5`)
 * @see [ChecksumValueSource]
 */
fun ProviderFactory.checksum(file: RegularFile, algorithm: String) = of(ChecksumValueSource::class.java) {
    parameters.inputFile.set(file)
    parameters.algorithm.set(algorithm)
}

/**
 * Returns a [Provider] providing the checksum of a file as a lowercase hex-encoded string.
 *
 * @param file the file to compute the checksum of
 * @param algorithm the digest algorithm to use (e.g. `SHA-256`, `SHA-512`, `MD5`)
 * @see [ChecksumValueSource]
 */
fun ProviderFactory.checksum(file: Provider<RegularFile>, algorithm: String) = of(ChecksumValueSource::class.java) {
    parameters.inputFile.set(file)
    parameters.algorithm.set(algorithm)
}

/**
 * Returns a [Provider] providing the checksum of a file as a lowercase hex-encoded string.
 *
 * @param file the file to compute the checksum of
 * @param algorithm a [Provider] for the digest algorithm to use
 * @see [ChecksumValueSource]
 */
fun ProviderFactory.checksum(file: RegularFile, algorithm: Provider<String>) = of(ChecksumValueSource::class.java) {
    parameters.inputFile.set(file)
    parameters.algorithm.set(algorithm)
}

/**
 * Returns a [Provider] providing the checksum of a file as a lowercase hex-encoded string.
 *
 * @param file the file to compute the checksum of
 * @param algorithm a [Provider] for the digest algorithm to use
 * @see [ChecksumValueSource]
 */
fun ProviderFactory.checksum(file: Provider<RegularFile>, algorithm: Provider<String>) = of(ChecksumValueSource::class.java) {
    parameters.inputFile.set(file)
    parameters.algorithm.set(algorithm)
}
