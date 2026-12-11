package com.kelvsyc.gradle.google.cloud.secretmanager

import com.google.api.gax.rpc.ApiException
import com.google.cloud.secretmanager.v1.ListSecretsRequest
import com.google.cloud.secretmanager.v1.ProjectName
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import java.io.IOException

/**
 * [ValueSource] implementation providing a list of secret resource names within a GCP project.
 *
 * Pagination is handled internally via the high-level paged API.
 *
 * Each entry is the fully-qualified resource name in the form `projects/{project}/secrets/{secret}`.
 *
 * A project with no secrets gives an empty list, never an absent value. A failure of the request fails with a
 * [GradleException] naming the project. See
 * [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md).
 */
abstract class ListSecretsValueSource : ValueSource<List<String>, ListSecretsValueSource.Parameters> {
    /**
     * Parameters for [ListSecretsValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service managing the Secret Manager client. */
        @get:Internal
        val service: Property<SecretManagerServiceClientBuildService>

        /** GCP project ID. */
        val projectId: Property<String>
    }

    override fun obtain(): List<String> {
        val parent = ProjectName.of(parameters.projectId.get()).toString()
        val request = ListSecretsRequest.newBuilder().apply {
            this.parent = parent
        }.build()
        return try {
            parameters.service.get().getClient().listSecrets(request).iterateAll().map { it.name }
        } catch (e: ApiException) {
            throw listingFailed(e)
        } catch (e: IOException) {
            throw listingFailed(e)
        }
    }

    private fun listingFailed(e: Exception) = GradleException(
        "Google Secret Manager secrets of project '${parameters.projectId.get()}' could not be listed: ${e.message}",
        e,
    )
}
