package com.kelvsyc.gradle.xml.internal

import com.kelvsyc.kotlin.xml.XPath
import com.kelvsyc.kotlin.xml.XmlElement
import com.kelvsyc.kotlin.xml.parseXml
import org.gradle.api.InvalidUserDataException
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamException

/**
 * Parses [file] as XML: `null` if it does not exist, [InvalidUserDataException] if it cannot be read or parsed.
 */
internal fun readXmlFile(file: File): XmlElement? {
    if (!file.exists()) return null
    return parseOrThrow("XML file ${file.absolutePath}") {
        file.inputStream().use(::requireSingleRoot)
        file.inputStream().use { it.parseXml() }
    }
}

/**
 * Parses [text] as XML, throwing [InvalidUserDataException] if it is not valid XML.
 */
internal fun parseXmlOrThrow(text: String): XmlElement = parseOrThrow("XML string") {
    requireSingleRoot(text.byteInputStream())
    text.parseXml()
}

// kotlin-tools' parseXml stops at the end of the root element; read the whole document first, with the same secure
// settings (no DTDs, no external entities), so content after the root element fails as StAX reports it.
private fun requireSingleRoot(input: InputStream) {
    val reader = secureFactory().createXMLStreamReader(input)
    try {
        while (reader.hasNext()) reader.next()
    } finally {
        reader.close()
    }
}

private fun secureFactory(): XMLInputFactory = XMLInputFactory.newInstance().apply {
    setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
    setProperty(XMLInputFactory.SUPPORT_DTD, false)
}

/**
 * Parses an XPath [expression], throwing [InvalidUserDataException] if it is malformed.
 */
internal fun parseXPathOrThrow(expression: String): XPath = try {
    XPath.parse(expression)
} catch (e: IllegalArgumentException) {
    throw invalidXPath(expression, e)
} catch (e: StringIndexOutOfBoundsException) {
    // kotlin-tools 0.8.0's XPath.parse throws this for some malformed expressions ("a["), not IllegalArgumentException.
    throw invalidXPath(expression, e)
}

private fun invalidXPath(expression: String, cause: RuntimeException) =
    InvalidUserDataException("Invalid XPath expression \"$expression\": ${cause.message}", cause)

// kotlin-tools reports a document without a root element as IllegalStateException.
private fun parseOrThrow(source: String, parse: () -> XmlElement): XmlElement = try {
    parse()
} catch (e: IOException) {
    throw InvalidUserDataException("Cannot read $source: ${e.message}", e)
} catch (e: XMLStreamException) {
    throw InvalidUserDataException("Invalid $source: ${e.message}", e)
} catch (e: IllegalStateException) {
    throw InvalidUserDataException("Invalid $source: ${e.message}", e)
}
