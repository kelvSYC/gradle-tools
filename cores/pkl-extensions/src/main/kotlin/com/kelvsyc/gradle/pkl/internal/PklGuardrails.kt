package com.kelvsyc.gradle.pkl.internal

import org.pkl.core.EvaluatorBuilder
import org.pkl.core.SecurityManagerException
import org.pkl.core.resource.ResourceReader
import java.io.File
import java.net.URI
import java.util.Optional
import java.util.regex.Pattern

private const val ENV_SCHEME = "env"
private val BUILT_IN_MODULE_SCHEMES = listOf("pkl", "file")
private val BUILT_IN_RESOURCE_SCHEMES = listOf("file", ENV_SCHEME)

// Pkl downloads a package's metadata and archive through https: resource reads.
private val IMPLIED_RESOURCE_SCHEMES = mapOf("package" to listOf("https"))

/**
 * Returns an [EvaluatorBuilder] confined to [root]: modules only from `pkl:` and `file:`, resources only from `file:`
 * and `env:`, plus [allowedSchemes] for both (`package` also allowing the `https:` reads Pkl downloads packages with);
 * `file:` URIs inside [root] only; environment variables only from
 * [allowedEnvironmentVariables]; no external (system) properties.
 */
internal fun confinedEvaluator(
    root: File,
    allowedEnvironmentVariables: Set<String>,
    allowedSchemes: Set<String>,
): EvaluatorBuilder {
    val builder = EvaluatorBuilder.preconfigured()
    return builder
        .setAllowedModules(schemePatterns(BUILT_IN_MODULE_SCHEMES + allowedSchemes))
        .setAllowedResources(
            schemePatterns(
                BUILT_IN_RESOURCE_SCHEMES + allowedSchemes + allowedSchemes.flatMap { IMPLIED_RESOURCE_SCHEMES[it].orEmpty() },
            ),
        )
        .setRootDir(root.canonicalFile.toPath())
        .setEnvironmentVariables(emptyMap())
        .setExternalProperties(emptyMap())
        .setResourceReaders(
            builder.resourceReaders.filter { it.uriScheme != ENV_SCHEME } +
                AllowlistEnvironmentReader(allowedEnvironmentVariables),
        )
}

private fun schemePatterns(schemes: Collection<String>): List<Pattern> =
    schemes.distinct().map { Pattern.compile("^" + Pattern.quote(it) + ":") }

/**
 * An `env:` [ResourceReader] that reads only the variables in [allowed]. A variable that is not set reads as missing,
 * so `read?` gives `null`; one that is set but not allowed fails, so no value leaks in silently and a `read?` does not
 * silently fall back either.
 */
internal class AllowlistEnvironmentReader(
    private val allowed: Set<String>,
    private val environment: (String) -> String? = System::getenv,
) : ResourceReader {
    override fun getUriScheme(): String = ENV_SCHEME

    override fun isGlobbable(): Boolean = false

    override fun hasHierarchicalUris(): Boolean = false

    override fun read(uri: URI): Optional<Any> {
        val name = uri.schemeSpecificPart
        val value = environment(name)
        if (value != null && name !in allowed) {
            throw SecurityManagerException(
                "read(\"env:$name\") would read environment variable $name, which is not in allowedEnvironmentVariables",
            )
        }
        return Optional.ofNullable(value)
    }
}
