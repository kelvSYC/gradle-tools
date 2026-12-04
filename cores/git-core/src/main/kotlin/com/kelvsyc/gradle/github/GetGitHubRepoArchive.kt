package com.kelvsyc.gradle.github

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.github.actions.GitHubRepoArchiveAction
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.gradle.workers.WorkerExecutor
import javax.inject.Inject

/**
 * Task retrieving the contents of a GitHub repository as an archive, using the GitHub CLI.
 *
 * The implementation of this task delegates to [GitHubRepoArchiveAction].
 */
@DisableCachingByDefault(because = "Downloading from a remote repository is not cacheable")
abstract class GetGitHubRepoArchive @Inject constructor(private val workers: WorkerExecutor) : DefaultTask() {
    /**
     * The underlying GitHub CLI command.
     *
     * @see [GitHubRepoArchiveAction.Parameters.ghCommand]
     */
    @get:Internal
    abstract val ghCommand: Property<String>

    /**
     * The GitHub hostname. Leave blank to use GitHub.com.
     *
     * @see [GitHubRepoArchiveAction.Parameters.hostname]
     */
    @get:Input
    @get:Optional
    abstract val hostname: Property<String>

    /**
     * A reference to the GitHub personal access token. Leave unset to use the CLI's configured credentials.
     * Set to a [CredentialReference.EnvironmentVariable] or [CredentialReference.SystemProperty] pointing to
     * the token — only the lookup name is serialized to the configuration cache, never the token value itself.
     *
     * @see [GitHubRepoArchiveAction.Parameters.token]
     */
    @get:Internal
    abstract val tokenRef: Property<CredentialReference>

    /**
     * The owner of the repository.
     *
     * @see [GitHubRepoArchiveAction.Parameters.owner]
     */
    @get:Input
    abstract val owner: Property<String>

    /**
     * The repository name.
     *
     * @see [GitHubRepoArchiveAction.Parameters.repo]
     */
    @get:Input
    abstract val repo: Property<String>

    /**
     * The commit ref of the remote repo.
     *
     * @see [GitHubRepoArchiveAction.Parameters.ref]
     */
    @get:Input
    abstract val ref: Property<String>

    /**
     * The output file. The file must be of a format recognized by the GitHub API.
     *
     * By default, `zip` and `tar.gz` are supported.
     *
     * @see [GitHubRepoArchiveAction.Parameters.outputFile]
     */
    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun run() {
        val queue = workers.noIsolation()
        queue.submit(GitHubRepoArchiveAction::class.java) { configure(this) }
    }

    /** Copies this task's properties to [params], resolving [tokenRef]. Internal: exposed for tests. */
    internal fun configure(params: GitHubRepoArchiveAction.Parameters) {
        params.ghCommand.set(ghCommand)
        params.hostname.set(hostname)
        tokenRef.orNull?.let { params.token.set(it.resolve()) }
        params.owner.set(owner)
        params.repo.set(repo)
        params.ref.set(ref)
        params.outputFile.set(outputFile)
    }
}
