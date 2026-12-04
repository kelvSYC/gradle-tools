package com.kelvsyc.gradle.toml

import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a [Provider] providing a [TomlTable] parsed from a TOML file.
 *
 * @param file the TOML file to read
 * @see TomlValueSource
 */
fun ProviderFactory.tomlFile(file: RegularFile): Provider<TomlTable> =
    of(TomlValueSource::class.java) {
        parameters.inputFile.set(file)
    }

/**
 * Returns a [Provider] providing a [TomlTable] parsed from a TOML file.
 *
 * @param file a provider for the TOML file to read
 * @see TomlValueSource
 */
fun ProviderFactory.tomlFile(file: Provider<RegularFile>): Provider<TomlTable> =
    of(TomlValueSource::class.java) {
        parameters.inputFile.set(file)
    }
