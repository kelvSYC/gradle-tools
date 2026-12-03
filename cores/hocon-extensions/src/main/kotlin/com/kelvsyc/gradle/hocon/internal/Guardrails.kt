package com.kelvsyc.gradle.hocon.internal

import com.typesafe.config.ConfigException
import com.typesafe.config.ConfigFactory
import com.typesafe.config.ConfigIncludeContext
import com.typesafe.config.ConfigIncluder
import com.typesafe.config.ConfigIncluderClasspath
import com.typesafe.config.ConfigIncluderFile
import com.typesafe.config.ConfigIncluderURL
import com.typesafe.config.ConfigObject
import com.typesafe.config.ConfigParseOptions
import com.typesafe.config.ConfigParseable
import com.typesafe.config.ConfigResolver
import com.typesafe.config.ConfigValue
import com.typesafe.config.ConfigValueFactory
import java.io.File
import java.net.URL

/**
 * A [ConfigIncluder] that allows file includes only, each resolved inside [root] (symbolic links followed).
 *
 * `include url(...)` and `include classpath(...)` fail, and a relative include whose file does not exist is missing
 * rather than looked up on the classpath. With a `null` root (a parsed string, which has no directory) every include
 * fails.
 */
internal class ConfinedIncluder(root: File?) :
    ConfigIncluder, ConfigIncluderFile, ConfigIncluderURL, ConfigIncluderClasspath {
    private val root = root?.canonicalFile?.toPath()

    override fun withFallback(fallback: ConfigIncluder): ConfigIncluder = this

    override fun include(context: ConfigIncludeContext, what: String): ConfigObject =
        includeRelative(context, what)

    override fun includeFile(context: ConfigIncludeContext, file: File): ConfigObject =
        if (file.isAbsolute) includeAbsolute(context, file) else includeRelative(context, file.path)

    override fun includeURL(context: ConfigIncludeContext, url: URL): ConfigObject =
        throw ConfigException.Generic("include url(\"$url\") is not allowed; only file includes are")

    override fun includeResources(context: ConfigIncludeContext, what: String): ConfigObject =
        throw ConfigException.Generic("include classpath(\"$what\") is not allowed; only file includes are")

    private fun includeRelative(context: ConfigIncludeContext, what: String): ConfigObject {
        requireRoot(what)
        // Typesafe answers a sibling that does not exist with a classpath resource; that is a missing file here.
        val parseable: ConfigParseable = context.relativeTo(what)
        val file = parseable.origin().filename()?.let(::File)
        return if (file == null) missing(context, what) else parseConfined(context, file) { parseable.parse(it) }
    }

    private fun includeAbsolute(context: ConfigIncludeContext, file: File): ConfigObject {
        requireRoot(file.path)
        return parseConfined(context, file) { ConfigFactory.parseFile(file, it).root() }
    }

    private fun parseConfined(
        context: ConfigIncludeContext,
        file: File,
        parse: (ConfigParseOptions) -> ConfigObject,
    ): ConfigObject {
        if (!file.canonicalFile.toPath().startsWith(root)) {
            throw ConfigException.Generic("include of $file is outside the include root $root")
        }
        return if (file.exists()) parse(context.parseOptions()) else missing(context, file.path)
    }

    private fun requireRoot(what: String) {
        if (root == null) {
            throw ConfigException.Generic("include \"$what\" is not allowed in a parsed string, which has no directory")
        }
    }

    private fun missing(context: ConfigIncludeContext, what: String): ConfigObject {
        if (!context.parseOptions().allowMissing) {
            throw ConfigException.Generic("required include \"$what\" does not exist")
        }
        return ConfigFactory.empty().root()
    }
}

/**
 * A [ConfigResolver] that lets `${VAR}` substitutions read only the environment variables in [allowed].
 *
 * Typesafe consults it only for substitutions the configuration itself does not define. A variable that is not set
 * resolves to nothing, as before; one that is set but not allowed fails, so no value leaks in silently and an optional
 * `${?VAR}` does not silently disappear either.
 */
internal class AllowlistResolver(
    private val allowed: Set<String>,
    private val environment: (String) -> String? = System::getenv,
) : ConfigResolver {
    override fun lookup(path: String): ConfigValue? {
        val value = environment(path) ?: return null
        if (path !in allowed) {
            throw ConfigException.Generic(
                "substitution \${$path} would read environment variable $path, which is not in " +
                    "allowedEnvironmentVariables",
            )
        }
        return ConfigValueFactory.fromAnyRef(value, "environment variable $path")
    }

    override fun withFallback(fallback: ConfigResolver): ConfigResolver = this
}
