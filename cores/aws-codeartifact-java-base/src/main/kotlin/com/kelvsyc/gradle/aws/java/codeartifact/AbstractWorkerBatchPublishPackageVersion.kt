package com.kelvsyc.gradle.aws.java.codeartifact

import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.gradle.workers.WorkerExecutor
import javax.inject.Inject

/**
 * Abstract [AbstractBatchPublishPackageVersion] that uses the Gradle Worker API with a synchronous
 * [CodeArtifactClientBuildService] to publish multiple assets concurrently.
 *
 * Each artifact is submitted as a separate [PublishPackageVersionAction] worker action. Gradle's
 * worker executor manages thread-pool concurrency across submissions. There is no built-in retry support —
 * transient failures fail the worker action immediately.
 *
 * **BYO-service use:** Extend this class and set [service] directly. For a task that declares
 * `service` as a `@ServiceReference`, use [BatchPublishPackageVersion] instead.
 *
 * @see BatchPublishPackageVersion
 * @see AbstractAsyncBatchPublishPackageVersion
 */
@DisableCachingByDefault(because = "Publishing to an external service is not cacheable")
abstract class AbstractWorkerBatchPublishPackageVersion : AbstractBatchPublishPackageVersion() {
    /** Submits this task's work to the Gradle Worker API; available to subclasses. */
    @get:Inject
    protected abstract val workerExecutor: WorkerExecutor

    /**
     * The build service managing the synchronous CodeArtifact client.
     * Set directly for BYO-service usage; [BatchPublishPackageVersion] wires this via `@ServiceReference`.
     */
    @get:Internal
    abstract val service: Property<CodeArtifactClientBuildService>

    @TaskAction
    fun run() {
        val queue = workerExecutor.noIsolation()
        requests.getOrElse(emptyList()).forEach { req ->
            queue.submit(PublishPackageVersionAction::class.java) { configure(this, req) }
        }
    }

    /**
     * Copies this task's [service] and the values of [req] to [params]. Internal: exposed for tests.
     *
     * `unfinished` is only copied when the request sets it, so the action keeps its default otherwise.
     *
     * @param params The parameters of the [PublishPackageVersionAction] submitted for [req].
     * @param req The request, and asset content, of the asset the submitted action publishes.
     */
    internal fun configure(
        params: PublishPackageVersionAction.Parameters,
        req: AbstractBatchPublishPackageVersion.Request,
    ) {
        params.service.set(service)
        params.domain.set(req.request.domain())
        params.domainOwner.set(req.request.domainOwner())
        params.repository.set(req.request.repository())
        params.namespace.set(req.request.namespace())
        params.packageValue.set(req.request.packageValue())
        params.packageVersion.set(req.request.packageVersion())
        params.assetName.set(req.request.assetName())
        params.assetSHA256.set(req.request.assetSHA256())
        params.assetContent.set(req.assetContent)
        if (req.request.unfinished() != null) {
            params.unfinished.set(req.request.unfinished())
        }
    }
}
