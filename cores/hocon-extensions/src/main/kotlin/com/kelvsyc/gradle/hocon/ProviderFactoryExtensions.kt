package com.kelvsyc.gradle.hocon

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
 * Returns a [Provider] providing a [HoconObject] parsed from a HOCON file.
 *
 * @param file the HOCON file to read
 * @see HoconValueSource
 */
fun ProviderFactory.hoconFile(file: RegularFile): Provider<HoconObject> =
    ofKt(HoconValueSource::class) {
        parameters.inputFile.set(file)
    }

/**
 * Returns a [Provider] providing a [HoconObject] parsed from a HOCON file.
 *
 * @param file a provider for the HOCON file to read
 * @see HoconValueSource
 */
fun ProviderFactory.hoconFile(file: Provider<RegularFile>): Provider<HoconObject> =
    ofKt(HoconValueSource::class) {
        parameters.inputFile.set(file)
    }
