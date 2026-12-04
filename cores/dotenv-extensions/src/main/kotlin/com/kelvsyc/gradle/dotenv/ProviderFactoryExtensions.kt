package com.kelvsyc.gradle.dotenv

import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a [Provider] providing the entries declared in a dotenv (`.env`) file.
 *
 * @param file the dotenv file to read
 * @see DotenvValueSource
 */
fun ProviderFactory.dotenvFile(file: RegularFile): Provider<Map<String, String>> =
    of(DotenvValueSource::class.java) {
        parameters.inputFile.set(file)
    }

/**
 * Returns a [Provider] providing the entries declared in a dotenv (`.env`) file.
 *
 * @param file a provider for the dotenv file to read
 * @see DotenvValueSource
 */
fun ProviderFactory.dotenvFile(file: Provider<RegularFile>): Provider<Map<String, String>> =
    of(DotenvValueSource::class.java) {
        parameters.inputFile.set(file)
    }
