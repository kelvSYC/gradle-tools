package com.kelvsyc.gradle.snakeyaml

import com.kelvsyc.kotlin.snakeyaml.YamlValue
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a [Provider] providing a [YamlValue] tree parsed from a YAML file.
 *
 * @param file the YAML file to parse
 * @see YamlValueSource
 */
fun ProviderFactory.yamlFile(file: RegularFile): Provider<YamlValue> = of(YamlValueSource::class.java) {
    parameters.inputFile.set(file)
}

/**
 * Returns a [Provider] providing a [YamlValue] tree parsed from a YAML file.
 *
 * @param file a provider for the YAML file to parse
 * @see YamlValueSource
 */
fun ProviderFactory.yamlFile(file: Provider<RegularFile>): Provider<YamlValue> = of(YamlValueSource::class.java) {
    parameters.inputFile.set(file)
}
