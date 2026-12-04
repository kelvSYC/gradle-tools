package com.kelvsyc.gradle.pkl

import org.gradle.api.Action
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a [Provider] providing a string value extracted from a Pkl file using a
 * dot-notation path expression.
 *
 * @param file the Pkl file to evaluate
 * @param pklPath the dot-notation path expression
 * @see PklPathValueSource
 */
fun ProviderFactory.pklPath(file: RegularFile, pklPath: String): Provider<String> =
    of(PklPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.pklPath.set(pklPath)
    }

/**
 * Returns a [Provider] providing a string value extracted from a Pkl file using a
 * dot-notation path expression.
 *
 * @param file a provider for the Pkl file to evaluate
 * @param pklPath the dot-notation path expression
 * @see PklPathValueSource
 */
fun ProviderFactory.pklPath(file: Provider<RegularFile>, pklPath: String): Provider<String> =
    of(PklPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.pklPath.set(pklPath)
    }

/**
 * Returns a [Provider] providing a string value extracted from a Pkl file using a
 * dot-notation path expression.
 *
 * @param file the Pkl file to evaluate
 * @param pklPath a provider for the dot-notation path expression
 * @see PklPathValueSource
 */
fun ProviderFactory.pklPath(file: RegularFile, pklPath: Provider<String>): Provider<String> =
    of(PklPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.pklPath.set(pklPath)
    }

/**
 * Returns a [Provider] providing a string value extracted from a Pkl file using a
 * dot-notation path expression.
 *
 * @param file a provider for the Pkl file to evaluate
 * @param pklPath a provider for the dot-notation path expression
 * @see PklPathValueSource
 */
fun ProviderFactory.pklPath(file: Provider<RegularFile>, pklPath: Provider<String>): Provider<String> =
    of(PklPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.pklPath.set(pklPath)
    }

/**
 * Returns a [Provider] providing a string value extracted from a Pkl file using a dot-notation path expression, with
 * the evaluation's parameters configured by [configure], for example to allow environment variables or Pkl packages.
 *
 * @param file the Pkl file to evaluate
 * @param pklPath the dot-notation path expression
 * @param configure configures the [PklPathValueSource.Parameters]; the input file and path are already set
 * @see PklPathValueSource
 */
fun ProviderFactory.pklPath(
    file: RegularFile,
    pklPath: String,
    configure: Action<in PklPathValueSource.Parameters>,
): Provider<String> = of(PklPathValueSource::class.java) {
    parameters.inputFile.set(file)
    parameters.pklPath.set(pklPath)
    configure.execute(parameters)
}

/**
 * Returns a [Provider] providing a string value extracted from a Pkl file using a dot-notation path expression, with
 * the evaluation's parameters configured by [configure], for example to allow environment variables or Pkl packages.
 *
 * @param file a provider for the Pkl file to evaluate
 * @param pklPath the dot-notation path expression
 * @param configure configures the [PklPathValueSource.Parameters]; the input file and path are already set
 * @see PklPathValueSource
 */
fun ProviderFactory.pklPath(
    file: Provider<RegularFile>,
    pklPath: String,
    configure: Action<in PklPathValueSource.Parameters>,
): Provider<String> = of(PklPathValueSource::class.java) {
    parameters.inputFile.set(file)
    parameters.pklPath.set(pklPath)
    configure.execute(parameters)
}

/**
 * Returns a [Provider] providing a string value extracted from a Pkl file using a dot-notation path expression, with
 * the evaluation's parameters configured by [configure], for example to allow environment variables or Pkl packages.
 *
 * @param file the Pkl file to evaluate
 * @param pklPath a provider for the dot-notation path expression
 * @param configure configures the [PklPathValueSource.Parameters]; the input file and path are already set
 * @see PklPathValueSource
 */
fun ProviderFactory.pklPath(
    file: RegularFile,
    pklPath: Provider<String>,
    configure: Action<in PklPathValueSource.Parameters>,
): Provider<String> = of(PklPathValueSource::class.java) {
    parameters.inputFile.set(file)
    parameters.pklPath.set(pklPath)
    configure.execute(parameters)
}

/**
 * Returns a [Provider] providing a string value extracted from a Pkl file using a dot-notation path expression, with
 * the evaluation's parameters configured by [configure], for example to allow environment variables or Pkl packages.
 *
 * @param file a provider for the Pkl file to evaluate
 * @param pklPath a provider for the dot-notation path expression
 * @param configure configures the [PklPathValueSource.Parameters]; the input file and path are already set
 * @see PklPathValueSource
 */
fun ProviderFactory.pklPath(
    file: Provider<RegularFile>,
    pklPath: Provider<String>,
    configure: Action<in PklPathValueSource.Parameters>,
): Provider<String> = of(PklPathValueSource::class.java) {
    parameters.inputFile.set(file)
    parameters.pklPath.set(pklPath)
    configure.execute(parameters)
}
