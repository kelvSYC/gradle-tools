package com.kelvsyc.gradle.hocon

import org.gradle.api.Action
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a [Provider] providing a [HoconObject] parsed from a HOCON file.
 *
 * @param file the HOCON file to read
 * @see HoconValueSource
 */
fun ProviderFactory.hoconFile(file: RegularFile): Provider<HoconObject> =
    of(HoconValueSource::class.java) {
        parameters.inputFile.set(file)
    }

/**
 * Returns a [Provider] providing a [HoconObject] parsed from a HOCON file.
 *
 * @param file a provider for the HOCON file to read
 * @see HoconValueSource
 */
fun ProviderFactory.hoconFile(file: Provider<RegularFile>): Provider<HoconObject> =
    of(HoconValueSource::class.java) {
        parameters.inputFile.set(file)
    }

/**
 * Returns a [Provider] providing a [HoconObject] parsed from a HOCON file, with its parameters configured by
 * [configure], for example to allow environment variables or widen the include root.
 *
 * @param file the HOCON file to read
 * @param configure configures the [HoconValueSource.Parameters]; the input file is already set
 * @see HoconValueSource
 */
fun ProviderFactory.hoconFile(
    file: RegularFile,
    configure: Action<in HoconValueSource.Parameters>,
): Provider<HoconObject> = of(HoconValueSource::class.java) {
    parameters.inputFile.set(file)
    configure.execute(parameters)
}

/**
 * Returns a [Provider] providing a [HoconObject] parsed from a HOCON file, with its parameters configured by
 * [configure], for example to allow environment variables or widen the include root.
 *
 * @param file a provider for the HOCON file to read
 * @param configure configures the [HoconValueSource.Parameters]; the input file is already set
 * @see HoconValueSource
 */
fun ProviderFactory.hoconFile(
    file: Provider<RegularFile>,
    configure: Action<in HoconValueSource.Parameters>,
): Provider<HoconObject> = of(HoconValueSource::class.java) {
    parameters.inputFile.set(file)
    configure.execute(parameters)
}
