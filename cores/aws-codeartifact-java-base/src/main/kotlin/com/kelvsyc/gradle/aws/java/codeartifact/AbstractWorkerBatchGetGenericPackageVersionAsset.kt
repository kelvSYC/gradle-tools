package com.kelvsyc.gradle.aws.java.codeartifact

import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.gradle.workers.WorkerExecutor
import javax.inject.Inject

/**
 * Abstract [AbstractBatchGetGenericPackageVersionAsset] that uses the Gradle Worker API with a synchronous
 * [CodeArtifactClientBuildService] to download multiple assets concurrently.
 *
 * Each artifact is submitted as a separate [GetGenericPackageVersionAssetAction] worker action. Gradle's
 * worker executor manages thread-pool concurrency across submissions. There is no built-in retry support —
 * transient failures fail the worker action immediately.
 *
 * **BYO-service use:** Extend this class and set [service] directly. For a task that declares
 * `service` as a `@ServiceReference`, use [BatchGetGenericPackageVersionAsset] instead.
 *
 * @see BatchGetGenericPackageVersionAsset
 * @see AbstractAsyncBatchGetGenericPackageVersionAsset
 */
@DisableCachingByDefault(because = "Downloading from an external service is not cacheable")
abstract class AbstractWorkerBatchGetGenericPackageVersionAsset : AbstractBatchGetGenericPackageVersionAsset() {
    /** Submits this task's work to the Gradle Worker API; available to subclasses. */
    @get:Inject
    protected abstract val workerExecutor: WorkerExecutor

    /**
     * The build service managing the synchronous CodeArtifact client.
     * Set directly for BYO-service usage; [BatchGetGenericPackageVersionAsset] wires this via `@ServiceReference`.
     */
    @get:Internal
    abstract val service: Property<CodeArtifactClientBuildService>

    @TaskAction
    fun run() {
        val queue = workerExecutor.noIsolation()
        requests.getOrElse(emptyList()).forEach { req ->
            queue.submit(GetGenericPackageVersionAssetAction::class.java) { configure(this, req) }
        }
    }

    /**
     * Copies this task's [service] and the values of [req] to [params]. Internal: exposed for tests.
     *
     * @param params The parameters of the [GetGenericPackageVersionAssetAction] submitted for [req].
     * @param req The request, and output file, of the asset the submitted action downloads.
     */
    internal fun configure(
        params: GetGenericPackageVersionAssetAction.Parameters,
        req: AbstractBatchGetGenericPackageVersionAsset.Request,
    ) {
        params.service.set(service)
        params.domain.set(req.request.domain())
        params.domainOwner.set(req.request.domainOwner())
        params.repository.set(req.request.repository())
        params.namespace.set(req.request.namespace())
        params.packageValue.set(req.request.packageValue())
        params.packageVersion.set(req.request.packageVersion())
        params.asset.set(req.request.asset())
        params.outputFile.set(req.outputFile)
    }
}
