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
import java.util.Collections

/**
 * Gradle [ValueSource] that provides the entries declared in a dotenv (`.env`) file, in file order, as a read-only map.
 *
 * Only keys declared in the file are returned; the process environment is never included. Values are literal:
 * variable expansion (`${VAR}`) is not performed, because `.env` tools (Docker Compose, python-dotenv, Node's
 * `dotenv-expand`, the shells) expand in different ways, and any one choice would give some files a different meaning.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed or cannot be read, the build fails with an [InvalidUserDataException] naming the file.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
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
            Collections.unmodifiableMap(
                scan.keys.filter { it in entries }.associateWithTo(LinkedHashMap()) { entries.getValue(it) },
            )
        } catch (e: DotenvException) {
            throw InvalidUserDataException("Cannot read dotenv file ${file.absolutePath}: ${e.message}", e)
        } catch (e: IOException) {
            throw InvalidUserDataException("Cannot read dotenv file ${file.absolutePath}: ${e.message}", e)
        }
    }
}
