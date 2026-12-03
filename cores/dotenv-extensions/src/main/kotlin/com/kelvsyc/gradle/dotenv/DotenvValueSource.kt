package com.kelvsyc.gradle.dotenv

import com.kelvsyc.gradle.dotenv.internal.findUnterminatedQuote
import io.github.cdimascio.dotenv.Dotenv
import io.github.cdimascio.dotenv.DotenvException
import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.IOException

/**
 * Gradle [ValueSource] that provides the entries declared in a dotenv (`.env`) file, in file order.
 *
 * Only keys declared in the file are returned; the process environment is never included. Variable expansion
 * (`${VAR}`) is not performed.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed or cannot be read, the build fails with an [InvalidUserDataException] naming the file.
 *
 * **Configuration cache and sensitive files:** Gradle serializes the entire result to the configuration cache in
 * plaintext when the cache is written. If the dotenv file contains sensitive values — passwords, tokens, API keys —
 * those values will be stored in `.gradle/configuration-cache/`. This applies regardless of how the resulting
 * [org.gradle.api.provider.Provider] is stored: a task `@Input`, `@get:Internal`, or private `val` all cause
 * `obtain()` to run at configuration time and the result to be cached. For files containing sensitive data, read and
 * use the file entirely within a `@TaskAction` or [org.gradle.workers.WorkAction.execute] body instead.
 */
abstract class DotenvValueSource : ValueSource<Map<String, String>, DotenvValueSource.Parameters> {
    /**
     * Parameters for [DotenvValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The dotenv input file.
         */
        val inputFile: RegularFileProperty
    }

    override fun obtain(): Map<String, String>? {
        val file = parameters.inputFile.get().asFile
        if (!file.exists()) return null
        if (!file.isFile) throw InvalidUserDataException("Cannot read dotenv file ${file.absolutePath}: not a file")
        return try {
            findUnterminatedQuote(file.readText())?.let {
                throw InvalidUserDataException("Cannot read dotenv file ${file.absolutePath}: unterminated quote on line $it")
            }
            Dotenv.configure()
                .directory(file.absoluteFile.parent)
                .filename(file.name)
                .load()
                .entries(Dotenv.Filter.DECLARED_IN_ENV_FILE)
                .associateTo(LinkedHashMap()) { it.key to it.value }
        } catch (e: DotenvException) {
            throw InvalidUserDataException("Cannot read dotenv file ${file.absolutePath}: ${e.message}", e)
        } catch (e: IOException) {
            throw InvalidUserDataException("Cannot read dotenv file ${file.absolutePath}: ${e.message}", e)
        }
    }
}
