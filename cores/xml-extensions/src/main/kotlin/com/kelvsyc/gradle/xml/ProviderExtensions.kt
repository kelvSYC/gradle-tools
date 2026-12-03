package com.kelvsyc.gradle.xml

import com.kelvsyc.kotlin.xml.XmlElement
import com.kelvsyc.gradle.xml.internal.parseXmlOrThrow
import org.gradle.api.provider.Provider

/**
 * Returns a [Provider] that lazily parses this string provider's value as an [XmlElement] tree.
 *
 * Absent if this provider is absent. Querying the result fails with an [org.gradle.api.InvalidUserDataException] if
 * the string is not valid XML.
 */
fun Provider<String>.parseXml(): Provider<XmlElement> = map { parseXmlOrThrow(it) }
