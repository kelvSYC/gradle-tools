package com.kelvsyc.gradle.hocon

import com.kelvsyc.gradle.hocon.internal.ConfinedIncluder
import com.kelvsyc.gradle.hocon.internal.parseHoconOrThrow
import com.typesafe.config.ConfigFactory
import com.typesafe.config.ConfigParseOptions
import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/**
 * Gradle [ValueSource] that provides a [HoconObject] parsed from a HOCON file, with its `include`s and `${...}`
 * substitutions resolved.
 *
 * **Guardrails:** only file includes are allowed, each resolved inside [Parameters.includeRoot] (by default the input
 * file's directory); `include url(...)`, `include classpath(...)` and includes escaping the root fail the build, and a
 * missing relative include is never looked up on the classpath. Substitutions read only the environment variables in
 * [Parameters.allowedEnvironmentVariables]; one that would read any other variable that is set fails the build.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed or cannot be read, or a required `include` or substitution cannot be resolved, the build fails with an
 * [InvalidUserDataException] naming the file.
 *
 * **Configuration cache and sensitive files:** Gradle serializes the entire [HoconObject] to the configuration cache in
 * plaintext when the cache is written. If the HOCON file contains sensitive values — passwords, tokens, API keys —
 * those values will be stored in `.gradle/configuration-cache/`. This applies regardless of how the resulting
 * [org.gradle.api.provider.Provider] is stored: a task `@Input`, `@get:Internal`, or private `val` all cause
 * `obtain()` to run at configuration time and the result to be cached. For files containing sensitive data, read and
 * use the file entirely within a `@TaskAction` or [org.gradle.workers.WorkAction.execute] body instead.
 */
abstract class HoconValueSource : ValueSource<HoconObject, HoconValueSource.Parameters> {
    /**
     * Parameters for [HoconValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The HOCON input file.
         */
        val inputFile: RegularFileProperty

        /**
         * The directory that every file `include` must resolve inside, symbolic links followed. Defaults to the input
         * file's directory.
         */
        val includeRoot: DirectoryProperty

        /**
         * The environment variables `${VAR}` and `${?VAR}` substitutions may read. Empty by default: a substitution
         * that would read any other variable that is set fails the build.
         */
        val allowedEnvironmentVariables: SetProperty<String>
    }

    override fun obtain(): HoconObject? {
        val file = parameters.inputFile.get().asFile
        if (!file.exists()) return null
        // Typesafe Config reads an unreadable path as an empty document, so fail here instead.
        if (!file.isFile || !file.canRead()) {
            throw InvalidUserDataException("Cannot read HOCON file ${file.absolutePath}")
        }
        val root = parameters.includeRoot.orNull?.asFile ?: file.absoluteFile.parentFile
        val options = ConfigParseOptions.defaults().setAllowMissing(false).setIncluder(ConfinedIncluder(root))
        return parseHoconOrThrow(file.absolutePath, parameters.allowedEnvironmentVariables.get()) {
            ConfigFactory.parseFile(file, options)
        }
    }
}
