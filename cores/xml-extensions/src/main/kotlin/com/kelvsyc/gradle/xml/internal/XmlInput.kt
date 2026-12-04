package com.kelvsyc.gradle.xml.internal

import com.kelvsyc.kotlin.xml.XPath
import com.kelvsyc.kotlin.xml.XmlElement
import com.kelvsyc.kotlin.xml.parseXml
import org.gradle.api.InvalidUserDataException
import java.io.File
import java.io.IOException
import javax.xml.stream.XMLStreamException

/**
 * Parses [file] as XML: `null` if it does not exist, [InvalidUserDataException] if it cannot be read or parsed.
 */
internal fun readXmlFile(file: File): XmlElement? {
    if (!file.exists()) return null
    return parseOrThrow("XML file ${file.absolutePath}") { file.inputStream().use { it.parseXml() } }
}

/**
 * Parses [text] as XML, throwing [InvalidUserDataException] if it is not valid XML.
 */
internal fun parseXmlOrThrow(text: String): XmlElement = parseOrThrow("XML string") { text.parseXml() }

/**
 * Parses an XPath [expression], throwing [InvalidUserDataException] if it is malformed.
 */
internal fun parseXPathOrThrow(expression: String): XPath = try {
    XPath.parse(expression)
} catch (e: IllegalArgumentException) {
    throw InvalidUserDataException("Invalid XPath expression \"$expression\": ${e.message}", e)
}

private fun parseOrThrow(source: String, parse: () -> XmlElement): XmlElement = try {
    parse()
} catch (e: IOException) {
    throw InvalidUserDataException("Cannot read $source: ${e.message}", e)
} catch (e: XMLStreamException) {
    throw InvalidUserDataException("Invalid $source: ${e.message}", e)
}
