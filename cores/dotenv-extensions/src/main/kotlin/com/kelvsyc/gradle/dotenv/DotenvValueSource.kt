package com.kelvsyc.gradle.dotenv

import com.kelvsyc.gradle.dotenv.internal.scanDotenv
import io.github.cdimascio.dotenv.Dotenv
import io.github.cdimascio.dotenv.DotenvException
import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.File
import java.io.IOException

/**
 * Gradle [ValueSource] that provides the entries declared in a dotenv (`.env`) file, in file order.
 *
 * Only keys declared in the file are returned; the process environment is never included. Values are literal:
 * variable expansion (`${VAR}`) is not performed, because `.env` tools (Docker Compose, python-dotenv, Node's
 * `dotenv-expand`, the shells) expand in different ways, and any one choice would give some files a different meaning.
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
            val scan = scanDotenv(file.readText())
            scan.unterminatedLine?.let {
                throw InvalidUserDataException(
                    "Cannot read dotenv file ${file.absolutePath}: unterminated quoted value starting on line $it",
                )
            }
            // The trailing separator stops dotenv-java stripping a ".env" suffix from the directory name.
            val entries = Dotenv.configure()
                .directory(file.absoluteFile.parent + File.separator)
                .filename(file.name)
                .load()
                .entries(Dotenv.Filter.DECLARED_IN_ENV_FILE)
                .associate { it.key to it.value }
            // dotenv-java returns its entries in hash order; the scan restores file order.
            scan.keys.filter { it in entries }.associateWithTo(LinkedHashMap()) { entries.getValue(it) }
        } catch (e: DotenvException) {
            throw InvalidUserDataException("Cannot read dotenv file ${file.absolutePath}: ${e.message}", e)
        } catch (e: IOException) {
            throw InvalidUserDataException("Cannot read dotenv file ${file.absolutePath}: ${e.message}", e)
        }
    }
}
