package com.kelvsyc.gradle.pkl

import com.kelvsyc.gradle.pkl.internal.confinedEvaluator
import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.pkl.core.ModuleSource
import org.pkl.core.PModule
import org.pkl.core.PklException

/**
 * Abstract base class for [ValueSource] implementations that evaluate a Pkl file.
 *
 * Subclasses implement [doObtain] to transform the evaluated [PModule] into a value of type [T].
 * This class handles file evaluation, error handling, and evaluator lifecycle.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but
 * cannot be read or evaluated (a syntax error, or an evaluation error such as a failed type constraint), the build
 * fails with an [org.gradle.api.InvalidUserDataException] naming the file and Pkl's message.
 *
 * **Guardrails:** modules may come only from `pkl:` and `file:`, and resources only from `file:` and `env:`, plus the
 * schemes in [Parameters.allowedSchemes] (`package` also allows the `https:` reads Pkl downloads packages with).
 * `http:` and `https:` requests, redirects included, may reach only the hosts in [Parameters.allowedHosts], a whole
 * host at a time: any module, including downloaded package code, may use any URL on an allowed host.
 * `file:` URIs must resolve inside [Parameters.includeRoot], by default the input file's directory. `env:` reads see
 * only [Parameters.allowedEnvironmentVariables]; reading any other variable that is set fails the build. There are no
 * external (system) properties. Anything else the module imports or reads fails the build.
 *
 * **Configuration cache compatibility is incomplete.** For this ValueSource to be compatible
 * with Gradle's configuration cache, [T] must implement [java.io.Serializable]. [PModule] itself
 * does not, so subclasses that return [PModule] directly will fail under `--configuration-cache`.
 * For a config-cache-safe alternative that extracts scalar string values, use [PklPathValueSource].
 */
abstract class AbstractPklValueSource<T : Any, P : AbstractPklValueSource.Parameters> : ValueSource<T, P> {
    /**
     * Base parameters interface for [AbstractPklValueSource].
     *
     * Extend this interface to supply additional parameters to the subclass.
     */
    interface Parameters : ValueSourceParameters {
        /** The Pkl input file to evaluate. */
        val inputFile: RegularFileProperty

        /**
         * The directory that every `file:` module or resource must resolve inside (Pkl's root directory), symbolic
         * links followed. It must contain the input file itself. Defaults to the input file's real directory.
         */
        val includeRoot: DirectoryProperty

        /**
         * The environment variables `read("env:…")` may read. Empty by default: reading any other variable that is
         * set fails the build.
         */
        val allowedEnvironmentVariables: SetProperty<String>

        /**
         * URI schemes allowed for imports and `read(…)` besides `pkl`, `file` and `env`, for example `package` for
         * Pkl packages (which also allows the `https:` reads packages are downloaded with) or `https`. Empty by
         * default. `http:` and `https:` also need the host in [allowedHosts].
         */
        val allowedSchemes: SetProperty<String>

        /**
         * The hosts `http:` and `https:` imports, reads and package downloads may reach, each redirect included,
         * compared by name. Empty by default. A host is allowed as a whole: any URL on it, for any module.
         */
        val allowedHosts: SetProperty<String>
    }

    /**
     * Transforms the evaluated [PModule] into the desired value.
     *
     * Called once per [obtain] invocation, after successful evaluation of the Pkl file.
     *
     * @param module the evaluated Pkl module
     * @return the extracted value, or `null` if the module does not contain the expected data
     */
    abstract fun doObtain(module: PModule): T?

    override fun obtain(): T? {
        val file = parameters.inputFile.get().asFile
        if (!file.exists()) return null
        if (!file.isFile || !file.canRead()) {
            throw InvalidUserDataException("Cannot read Pkl file ${file.absolutePath}")
        }
        // The real file's directory, so that a symbolically linked input file reads with the default root.
        val root = (parameters.includeRoot.orNull?.asFile ?: file.canonicalFile.parentFile).canonicalFile
        if (!file.canonicalFile.toPath().startsWith(root.toPath())) {
            throw InvalidUserDataException(
                "Pkl file ${file.absolutePath} is outside includeRoot $root; set includeRoot to a directory containing it",
            )
        }
        val evaluator = confinedEvaluator(
            root,
            parameters.allowedEnvironmentVariables.get(),
            parameters.allowedSchemes.get(),
            parameters.allowedHosts.get(),
        )
        val module = try {
            evaluator.build().use { it.evaluate(ModuleSource.path(file.canonicalFile.toPath())) }
        } catch (e: PklException) {
            throw InvalidUserDataException("Cannot evaluate Pkl file ${file.absolutePath}: ${e.message}", e)
        }
        return doObtain(module)
    }
}
