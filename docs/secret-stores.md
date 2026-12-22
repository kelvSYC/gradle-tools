# Secret stores: the read contract

The cores that read secrets from a store follow one contract for what a read returns: `aws-secrets-manager-java-base`,
`aws-secrets-manager-kotlin-base`, `aws-ssm-java-base`, `aws-ssm-kotlin-base`, `azure-key-vault-base`,
`google-cloud-secret-manager-base`, `hashicorp-vault-base`, `hashicorp-vault-extensions` and `onepassword-cli-core`.
A new store core follows it too.

The contract lets a build tell "this store does not have the secret" apart from "this store could not be read". Only
the first is absent; everything else fails the build, so a wrong permission, name or credential is never mistaken for a
missing secret.

What a value holds is the user's business: a read hands over the string the store holds, and JSON fields, encodings
and the like are extracted by the build (`provider.map { … }`). Versions are parameters of the read, as each core
documents.

## Single-value reads

| Outcome | Result |
|---|---|
| Found, with a string value | The value, exactly as stored |
| The store says the secret (or the requested version or stage) does not exist | Absent (a value source's provider has no value; a service method returns `null`), logged at info level with the store and the name |
| Anything else: access denied, a secret the store reports as disabled or pending deletion with an error other than its "does not exist" answer, throttling, network, missing credentials, a value the read cannot represent as a string | Fails the build, naming the store, the secret and the version, with the original exception as the cause |

Access denied is always an error, never absent. AWS and Google answer "access denied" rather than "not found" when the
caller may not learn whether a secret exists.

"Does not exist" is each store's own answer:

| Store | Absent on |
|---|---|
| AWS Secrets Manager (Java, Kotlin, and the Java caching client) | `ResourceNotFoundException` (secret, version ID or stage) |
| AWS SSM Parameter Store (Java, Kotlin) | `ParameterNotFound`, `ParameterVersionNotFound` |
| Azure Key Vault | `ResourceNotFoundException` (HTTP 404) |
| Google Secret Manager | `NOT_FOUND` |
| HashiCorp Vault KV | HTTP 404 for the path; a key not present at an existing path |
| 1Password | An item, or a field within an existing item, that does not exist. A vault that does not exist is an error: a service account without access to a vault gets the same answer |

Where a store's read answers a soft-deleted secret with its "not found" (Vault KV v2 soft-deleted or destroyed versions,
Azure Key Vault soft-deleted secrets), that is absent. Where it answers with a different error (AWS Secrets Manager's
`InvalidRequestException` for a secret scheduled for deletion, Google's `FAILED_PRECONDITION` for a disabled or
destroyed version), that is an error.

An AWS secret stored as binary (no `SecretString`) is an error, not absent. A Google Secret Manager payload that is not
valid UTF-8 is an error.

## Multi-value reads

Batch reads, reads by path and listings:

| Outcome | Result |
|---|---|
| Nothing matched (an empty path, an empty project) | An empty map or list, never absent |
| A requested secret does not exist (batch) | Left out of the map |
| Any per-secret error other than "does not exist", or a binary secret | Fails the build, naming every failed secret |
| Any error of the request itself | Fails the build |

## Errors

- A core fails with a `GradleException` (or its own subclass, such as `OnePasswordException`) whose message names the
  store, the secret, parameter or path, and the version when one was requested, with the original exception as the
  cause.
- A message never contains a secret value.
- Every failure to reach or read the store fails this way, including network errors and missing or invalid
  credentials, whether the SDK reports them as its own exception type or as an I/O exception. Exceptions unrelated to
  reading the store (programming errors such as an unset required parameter) propagate unchanged.

## Chain links

A store core offers a link for credential chains (`credentials-core`) over its single-value read: a `CredentialLink`
whose `value` is the store's value source, so the store's "does not exist" answer is "not found" and the chain moves
on, and whose guard decides, without reading a secret, whether the link applies on this machine. The guard is a value
source evaluated during execution that reads the build service's parameters (`service.get().parameters`) and answers
from them with `GuardEnvironment`. A store with no credential mode configured fails the build there; a credential that
is configured but not present on this machine (an unset variable, a missing file, an undefined AWS profile) skips the
link. A credential file that exists but cannot be read is broken, not missing, and fails the build. Reasons and descriptions never contain a secret value.

| Core | Link | Guard |
|---|---|---|
| `aws-secrets-manager-java-base`, `aws-secrets-manager-kotlin-base` | `providers.secretsManagerLink(service, secretName)` | `awsCredentialGuard` (`aws-java-extensions`, `aws-kotlin-extensions`) |
| `aws-ssm-java-base`, `aws-ssm-kotlin-base` | `providers.ssmParameterLink(service, parameterName)` | `awsCredentialGuard` |
| `azure-key-vault-base` | `providers.keyVaultSecretLink(service, secretName)` | `azureCredentialGuard` (`azure-extensions`) |
| `google-cloud-secret-manager-base` | `providers.secretManagerLink(service, projectId, secretId)` | `gcpCredentialGuard` (`google-cloud-extensions`) |
| `hashicorp-vault-base` | `providers.kvSecretLink(service, path, key)` | `vaultCredentialGuard` (`hashicorp-vault-extensions`) |
| `onepassword-cli-core` | `onePassword.source(reference)` | `op` found, token or Connect configured, or not on CI |

Each guard's rules by credential mode are in its extensions core's README ("Credential Chain Guards"). A new store
core adds its link the same way, with a guard in the core that owns its credential parameters.
