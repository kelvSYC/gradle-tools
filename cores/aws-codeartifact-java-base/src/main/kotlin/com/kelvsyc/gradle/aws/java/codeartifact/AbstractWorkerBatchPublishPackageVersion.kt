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
            queue.submit(PublishPackageVersionAction::class.java) {
                this.service.set(this@AbstractWorkerBatchPublishPackageVersion.service)
                this.domain.set(req.request.domain())
                this.domainOwner.set(req.request.domainOwner())
                this.repository.set(req.request.repository())
                this.namespace.set(req.request.namespace())
                this.packageValue.set(req.request.packageValue())
                this.packageVersion.set(req.request.packageVersion())
                this.assetName.set(req.request.assetName())
                this.assetSHA256.set(req.request.assetSHA256())
                this.assetContent.set(req.assetContent)
                if (req.request.unfinished() != null) {
                    this.unfinished.set(req.request.unfinished())
                }
            }
        }
    }
}
