package com.kelvsyc.gradle.toml

import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.provider.ValueSourceSpec
import kotlin.reflect.KClass

private fun <T : Any, P : ValueSourceParameters> ProviderFactory.ofKt(
    valueSourceType: KClass<out ValueSource<T, P>>,
    configuration: ValueSourceSpec<P>.() -> Unit
) = of(valueSourceType.java) { configuration(it) }

/**
 * Returns a [Provider] providing a [TomlTable] parsed from a TOML file.
 *
 * @param file the TOML file to read
 * @see TomlValueSource
 */
fun ProviderFactory.tomlFile(file: RegularFile): Provider<TomlTable> =
    ofKt(TomlValueSource::class) {
        parameters.inputFile.set(file)
    }

/**
 * Returns a [Provider] providing a [TomlTable] parsed from a TOML file.
 *
 * @param file a provider for the TOML file to read
 * @see TomlValueSource
 */
fun ProviderFactory.tomlFile(file: Provider<RegularFile>): Provider<TomlTable> =
    ofKt(TomlValueSource::class) {
        parameters.inputFile.set(file)
    }
