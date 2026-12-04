package com.kelvsyc.gradle.xml

import com.kelvsyc.gradle.xml.internal.parseXPathOrThrow
import com.kelvsyc.gradle.xml.internal.readXmlFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/**
 * Gradle [ValueSource] that extracts a single string value from an XML file using an XPath
 * expression.
 *
 * The matched node's string-value is returned: for elements this is the concatenation of all
 * descendant text, for attributes this is the attribute value, and for text nodes this is the
 * text content.
 *
 * If the path matches zero or multiple nodes, no value is provided; a malformed XPath expression fails the build with
 * an [org.gradle.api.InvalidUserDataException].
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
abstract class XPathValueSource : ValueSource<String, XPathValueSource.Parameters> {
    /**
     * Parameters for [XPathValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The XML input file.
         */
        val inputFile: RegularFileProperty

        /**
         * The XPath expression to evaluate.
         */
        val xpath: Property<String>
    }

    override fun obtain(): String? {
        val path = parseXPathOrThrow(parameters.xpath.get())
        return readXmlFile(parameters.inputFile.get().asFile)?.let(path::queryOne)?.stringValue
    }
}
