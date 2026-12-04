package com.kelvsyc.gradle.xml

import com.kelvsyc.kotlin.xml.XmlElement
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a [Provider] providing an [XmlElement] tree parsed from an XML file.
 *
 * @param file the XML file to parse
 * @see XmlValueSource
 */
fun ProviderFactory.xmlFile(file: RegularFile): Provider<XmlElement> = of(XmlValueSource::class.java) {
    parameters.inputFile.set(file)
}

/**
 * Returns a [Provider] providing an [XmlElement] tree parsed from an XML file.
 *
 * @param file a provider for the XML file to parse
 * @see XmlValueSource
 */
fun ProviderFactory.xmlFile(file: Provider<RegularFile>): Provider<XmlElement> = of(XmlValueSource::class.java) {
    parameters.inputFile.set(file)
}

/**
 * Returns a [Provider] providing a string value extracted from an XML file using an XPath
 * expression.
 *
 * @param file the XML file to parse
 * @param xpath the XPath expression to evaluate
 * @see XPathValueSource
 */
fun ProviderFactory.xpath(file: RegularFile, xpath: String): Provider<String> =
    of(XPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.xpath.set(xpath)
    }

/**
 * Returns a [Provider] providing a string value extracted from an XML file using an XPath
 * expression.
 *
 * @param file a provider for the XML file to parse
 * @param xpath the XPath expression to evaluate
 * @see XPathValueSource
 */
fun ProviderFactory.xpath(file: Provider<RegularFile>, xpath: String): Provider<String> =
    of(XPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.xpath.set(xpath)
    }

/**
 * Returns a [Provider] providing a string value extracted from an XML file using an XPath
 * expression.
 *
 * @param file the XML file to parse
 * @param xpath a provider for the XPath expression to evaluate
 * @see XPathValueSource
 */
fun ProviderFactory.xpath(file: RegularFile, xpath: Provider<String>): Provider<String> =
    of(XPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.xpath.set(xpath)
    }

/**
 * Returns a [Provider] providing a string value extracted from an XML file using an XPath
 * expression.
 *
 * @param file a provider for the XML file to parse
 * @param xpath a provider for the XPath expression to evaluate
 * @see XPathValueSource
 */
fun ProviderFactory.xpath(file: Provider<RegularFile>, xpath: Provider<String>): Provider<String> =
    of(XPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.xpath.set(xpath)
    }
