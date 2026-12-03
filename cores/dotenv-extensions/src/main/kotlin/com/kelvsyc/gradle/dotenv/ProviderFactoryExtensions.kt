package com.kelvsyc.gradle.dotenv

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
 * Returns a [Provider] providing the entries declared in a dotenv (`.env`) file.
 *
 * @param file the dotenv file to read
 * @see DotenvValueSource
 */
fun ProviderFactory.dotenvFile(file: RegularFile): Provider<Map<String, String>> =
    ofKt(DotenvValueSource::class) {
        parameters.inputFile.set(file)
    }

/**
 * Returns a [Provider] providing the entries declared in a dotenv (`.env`) file.
 *
 * @param file a provider for the dotenv file to read
 * @see DotenvValueSource
 */
fun ProviderFactory.dotenvFile(file: Provider<RegularFile>): Provider<Map<String, String>> =
    ofKt(DotenvValueSource::class) {
        parameters.inputFile.set(file)
    }
