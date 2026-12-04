package com.kelvsyc.gradle.xml

import com.kelvsyc.kotlin.xml.XmlElement
import com.kelvsyc.gradle.xml.internal.readXmlFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/**
 * Gradle [ValueSource] that provides an [XmlElement] tree parsed from an XML file.
 *
 * The parser is non-validating, does not process DTDs, and disables external entity resolution.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed (including empty) or cannot be read, the build fails with an [org.gradle.api.InvalidUserDataException]
 * naming the file.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class XmlValueSource : ValueSource<XmlElement, XmlValueSource.Parameters> {
    /**
     * Parameters for [XmlValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The XML input file.
         */
        val inputFile: RegularFileProperty
    }

    override fun obtain(): XmlElement? = readXmlFile(parameters.inputFile.get().asFile)
}
