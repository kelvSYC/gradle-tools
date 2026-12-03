package com.kelvsyc.gradle.pkl.internal

import org.pkl.core.EvaluatorBuilder
import org.pkl.core.SecurityManager
import org.pkl.core.SecurityManagerException
import org.pkl.core.SecurityManagers
import org.pkl.core.resource.ResourceReader
import java.io.File
import java.net.URI
import java.nio.file.Path
import java.util.Locale
import java.util.Optional
import java.util.regex.Pattern

private const val ENV_SCHEME = "env"
private val HTTP_SCHEMES = setOf("http", "https")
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
    allowedHosts: Set<String>,
): EvaluatorBuilder {
    val builder = EvaluatorBuilder.preconfigured()
    val impliedResourceSchemes = allowedSchemes.flatMap { IMPLIED_RESOURCE_SCHEMES[it].orEmpty() }
    val standard = SecurityManagers.standard(
        schemePatterns(BUILT_IN_MODULE_SCHEMES + allowedSchemes),
        schemePatterns(BUILT_IN_RESOURCE_SCHEMES + allowedSchemes + impliedResourceSchemes),
        SecurityManagers.defaultTrustLevels,
        root.canonicalFile.toPath(),
    )
    return builder
        .setSecurityManager(HostAllowlistSecurityManager(standard, allowedHosts))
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

/**
 * A [SecurityManager] that, after [delegate]'s own checks, limits `http:` and `https:` URIs to [allowedHosts]
 * (compared case-insensitively). Pkl's HTTP client checks every request against the security manager, following each
 * redirect itself, so a redirect to another host is checked too.
 */
internal class HostAllowlistSecurityManager(
    private val delegate: SecurityManager,
    allowedHosts: Set<String>,
) : SecurityManager {
    private val allowedHosts = allowedHosts.map { it.lowercase(Locale.ROOT) }.toSet()

    override fun checkResolveModule(uri: URI) {
        delegate.checkResolveModule(uri)
        checkHost(uri)
    }

    // Every import is also resolved, where the host is checked, after the module allowlist.
    override fun checkImportModule(importingModule: URI, importedModule: URI) =
        delegate.checkImportModule(importingModule, importedModule)

    override fun checkReadResource(uri: URI) {
        delegate.checkReadResource(uri)
        checkHost(uri)
    }

    override fun checkResolveResource(uri: URI) {
        delegate.checkResolveResource(uri)
        checkHost(uri)
    }

    override fun resolveSecurePath(uri: URI, isResource: Boolean): Path = delegate.resolveSecurePath(uri, isResource)

    override fun resolveSecurePath(uri: URI): Path = delegate.resolveSecurePath(uri)

    private fun checkHost(uri: URI) {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme in HTTP_SCHEMES && uri.host?.lowercase(Locale.ROOT) !in allowedHosts) {
            throw SecurityManagerException("Refusing to access $uri: host ${uri.host} is not in allowedHosts")
        }
    }
}
