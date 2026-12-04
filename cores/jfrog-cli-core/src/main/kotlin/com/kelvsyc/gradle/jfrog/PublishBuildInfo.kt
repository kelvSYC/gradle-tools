package com.kelvsyc.gradle.jfrog

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.jfrog.actions.PublishBuildInfoAction
import org.gradle.api.DefaultTask
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.gradle.workers.WorkerExecutor
import javax.inject.Inject

/**
 * Task publishing accumulated local build info to Artifactory, using the JFrog CLI.
 *
 * This task runs `jf rt build-publish` and requires a server connection. Build info is typically
 * accumulated beforehand by [AddGitInfoToBuild] and [CollectBuildEnvironment].
 *
 * The implementation of this task delegates to [PublishBuildInfoAction].
 */
@DisableCachingByDefault(because = "Publishing to Artifactory is not cacheable")
abstract class PublishBuildInfo @Inject constructor(private val workers: WorkerExecutor) : DefaultTask() {
    /**
     * The underlying JFrog CLI command.
     *
     * @see [PublishBuildInfoAction.Parameters.jfCommand]
     */
    @get:Internal
    abstract val jfCommand: Property<String>

    /**
     * The Artifactory server URL.
     *
     * @see [PublishBuildInfoAction.Parameters.serverUrl]
     */
    @get:Input
    abstract val serverUrl: Property<String>

    /**
     * A reference to the JFrog access token for authentication. Set to a [CredentialReference.EnvironmentVariable]
     * or [CredentialReference.SystemProperty] pointing to the token — only the lookup name is serialized to the
     * configuration cache, never the token value itself.
     *
     * @see [PublishBuildInfoAction.Parameters.accessToken]
     */
    @get:Internal
    abstract val accessTokenRef: Property<CredentialReference>

    /**
     * The build name.
     *
     * @see [PublishBuildInfoAction.Parameters.buildName]
     */
    @get:Input
    abstract val buildName: Property<String>

    /**
     * The build number.
     *
     * @see [PublishBuildInfoAction.Parameters.buildNumber]
     */
    @get:Input
    abstract val buildNumber: Property<String>

    /**
     * Additional environment variable name patterns to exclude from the published build info.
     *
     * @see [PublishBuildInfoAction.Parameters.envExcludePatterns]
     */
    @get:Input
    @get:Optional
    abstract val envExcludePatterns: ListProperty<String>

    @TaskAction
    fun run() {
        workers.noIsolation().submit(PublishBuildInfoAction::class.java) { configure(this) }
    }

    /** Copies this task's properties to [params], resolving [accessTokenRef]. Internal: exposed for tests. */
    internal fun configure(params: PublishBuildInfoAction.Parameters) {
        params.jfCommand.set(jfCommand)
        params.serverUrl.set(serverUrl)
        params.accessToken.set(accessTokenRef.get().resolve())
        params.buildName.set(buildName)
        params.buildNumber.set(buildNumber)
        params.envExcludePatterns.set(envExcludePatterns)
    }
}
