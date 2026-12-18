# gradle-tools

A composite build of Gradle plugins and Kotlin libraries for cloud service integration, build
tooling, and plugin development. Published to GitHub Packages under the group `com.kelvsyc.gradle`.

## Component types

Every published component lives under `cores/` and falls into one of three categories:

### Cores

Standalone Gradle plugins that solve a specific build problem. Apply them directly in your
`build.gradle.kts`:

| Component | Plugin ID | Description | Minimum Gradle |
|-----------|-----------|-------------|--------------|
| `dokka-dash` | `com.kelvsyc.gradle.dokka-dash` | Packages Dokka HTML output into Dash docset bundles | 8.14 |
| `git-core` | `com.kelvsyc.gradle.git-core` | Git archival tasks and JGit extensions for remote repositories | 8.14 |
| `jfrog-cli-core` | `com.kelvsyc.gradle.jfrog-cli-core` | Gradle tasks wrapping the JFrog CLI | 8.14 |
| `credentials-core` | `com.kelvsyc.gradle.credentials-core` | Declared credential chains: the first link that holds the credential wins, with guards, conditions and diagnostics | 8.14 |
| `onepassword-cli-core` | `com.kelvsyc.gradle.onepassword-cli-core` | 1Password secrets and items as lazy providers through the op CLI, batched into one op call per build | 8.14 |
| `karakum-core` | `com.kelvsyc.gradle.karakum-core` | Karakum TypeScript → Kotlin external-declaration codegen, with automatic Kotlin/JS and KMP source-set wiring | 8.14 |
| `aws-lambda-jvm-plugin` | `com.kelvsyc.gradle.aws-lambda-jvm` (and `.runtime`, `.fat-package`, `.thin-package`, `.layered`) | Composable JVM Lambda packaging plugins: fat-JAR and thin-JAR deployment ZIPs | 8.14 |
| `aws-lambda-jvm-deploy-plugin` | `com.kelvsyc.gradle.aws-lambda-jvm.deploy`, `.layered-deploy`, `.upload` | Wires the `aws-lambda-jvm-plugin` deployment ZIP to an AWS Lambda upload task | 8.14 |
| `ant-bridge` | `com.kelvsyc.gradle.ant-bridge` | Configuration-cache-safe bridge for legacy Ant usage past Gradle 10: Ant property loading as a `ValueSource`, Ant calls in tasks via the Worker API | 8.14 |
| `jdbc` | `com.kelvsyc.gradle.jdbc` | Task-time SQL with JDBC drivers loaded from a dependency configuration in an isolated class loader; `RunSqlScripts`, bases for your own tasks, and lazy reads with `jdbc.query { }` | 8.14 |

All plugin IDs are prefixed with `com.kelvsyc.gradle.`. A core's plugin IDs are not derived from its directory name; each is declared in the core's `gradlePlugin` block.

### Extensions

Kotlin libraries to add as dependencies when writing your own Gradle plugins or build logic.
All are published under the group `com.kelvsyc.gradle`.

#### Client extensions

The shared client infrastructure is provided by **`clients-base`**
(`com.kelvsyc.gradle:clients-base`). End users typically do not depend on this library
directly; it is pulled in as a dependency by the service-specific client extensions.

**AWS** client extensions come in **Java SDK** and **Kotlin SDK** variants with mirrored APIs,
since the two AWS SDKs are distinct libraries:

| AWS Service | Java | Kotlin | Minimum Gradle (Java / Kotlin) |
|-------------|------|--------|--------------|
| AppConfig | `aws-appconfig-java-base` | `aws-appconfig-kotlin-base` | 8.14 / 9.0¹ |
| S3 | `aws-s3-java-base` | `aws-s3-kotlin-base` | 8.14 / 9.0¹ |
| SQS | `aws-sqs-java-base` | `aws-sqs-kotlin-base` | 8.14 / 9.0¹ |
| SNS | `aws-sns-java-base` | `aws-sns-kotlin-base` | 8.14 / 9.0¹ |
| SES | `aws-ses-java-base` | `aws-ses-kotlin-base` | 8.14 / 9.0¹ |
| Secrets Manager | `aws-secrets-manager-java-base` | `aws-secrets-manager-kotlin-base` | 8.14 / 9.0¹ |
| CodeArtifact | `aws-codeartifact-java-base` | `aws-codeartifact-kotlin-base` | 8.14 / 9.0¹ |
| ECR | `aws-ecr-java-base` | `aws-ecr-kotlin-base` | 8.14 / 9.0¹ |
| IMDS | `aws-imds-java-base` | `aws-imds-kotlin-base` | 8.14 / 9.0¹ |
| KMS | `aws-kms-java-base` | `aws-kms-kotlin-base` | 8.14 / 9.0¹ |
| Lambda | `aws-lambda-java-base` | `aws-lambda-kotlin-base` | 8.14 / 9.0¹ |
| SSM Parameter Store | `aws-ssm-java-base` | `aws-ssm-kotlin-base` | 8.14 / 9.0¹ |
| STS | `aws-sts-java-base` | `aws-sts-kotlin-base` | 8.14 / 9.0¹ |

**Other** client extensions:

| Component | Description | Minimum Gradle |
|-----------|-------------|--------------|
| `google-cloud-artifact-registry-base` | GCP Artifact Registry | 9.0¹ |
| `google-cloud-functions-base` | GCP Cloud Functions (Gen 2) | 8.14 |
| `google-cloud-run-base` | GCP Cloud Run Services and Jobs | 8.14 |
| `google-cloud-storage-base` | GCP Cloud Storage | 8.14 |
| `google-cloud-secret-manager-base` | GCP Secret Manager | 8.14 |
| `google-cloud-pubsub-base` | GCP Pub/Sub | 8.14 |
| `hashicorp-vault-base` | HashiCorp Vault KV and dynamic credentials | 8.14 |
| `google-cloud-kms-base` | GCP Cloud KMS | 8.14 |
| `azure-app-configuration-base` | Read and write Azure App Configuration key-values, feature flags, and snapshots | 8.14 |
| `azure-blob-storage-base` | Azure Blob Storage | 8.14 |
| `azure-container-apps-base` | Container Apps environments, apps, revisions, and jobs (create/update/delete, revision activation, job execution start/stop) | 8.14 |
| `azure-container-registry-base` | Azure Container Registry | 8.14 |
| `azure-functions-base` | Deploy, invoke, and configure Azure Function Apps (zip deploy, run-from-package, HTTP invocation, app settings) | 8.14 |
| `azure-key-vault-base` | Azure Key Vault | 8.14 |
| `azure-managed-identity-base` | Azure Managed Identity / IMDS | 8.14 |
| `azure-service-bus-base` | Azure Service Bus | 8.14 |
| `artifactory-base` | JFrog Artifactory | 8.14 |
| `nexus-base` | Sonatype Nexus Repository Manager 3 | 8.14 |
| `bitbucket-cloud-base` | Bitbucket Cloud REST API | 8.14 |
| `bitbucket-data-center-base` | Bitbucket Data Center REST API | 8.14 |
| `gitea-base` | Gitea/Forgejo REST API | 8.14 |

#### Utility extensions

**`gradle-extensions`** is the foundation for writing Gradle plugins in this suite. Add it as
a dependency when building plugins or custom build logic:

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:gradle-extensions")
}
```

| Library | Description | Minimum Gradle |
|---------|-------------|--------------|
| `aws-java-extensions` | Config-cache-safe BuildService base class, `AwsBuildServiceParams`, and credential adapters for the AWS SDK for Java | 8.14 |
| `aws-kotlin-extensions` | Base client info interface and credential extensions for the AWS SDK for Kotlin | 9.0¹ |
| `google-cloud-extensions` | Config-cache-safe BuildService base class and `GcpBuildServiceParams` for the Google Cloud SDK | 8.14 |
| `hashicorp-vault-extensions` | Config-cache-safe BuildService base for HashiCorp Vault with token renewal and lease tracking | 8.14 |
| `azure-extensions` | Config-cache-safe BuildService base class and `AzureBuildServiceParams` for the Azure SDK | 8.14 |

#### Configuration file formats

These libraries read configuration files into the build lazily, through a `ValueSource`, so they are configuration-cache
safe. They share one contract:

- A missing file is absent, so `orElse(...)` supplies a default.
- A file that is present but malformed or unreadable fails the build.
- A path or key that does not resolve, or holds a value of the wrong type, is absent.
- A file is parsed once; every value read from it is a lazy `map` on that result.
- A value is stored in the configuration cache only if it is read during configuration; for secrets, follow
  [Sensitive values](docs/sensitive-values.md).
- A format that can reach beyond its file is confined: HOCON includes and Pkl imports and reads stay under a root
  directory, nothing is fetched from the network or the classpath unless the build script allows it, and environment
  variables are read only from an allowlist named in the build script.

| Format | Library | Read a file | Read a string | Read a value | Minimum Gradle |
|--------|---------|-------------|---------------|--------------|----------------|
| dotenv | `dotenv-extensions` (dotenv-java) | `dotenvFile` | — | `getting` (`gradle-extensions`) | 8.14 |
| HOCON | `hocon-extensions` (Typesafe Config) | `hoconFile` | `parseHocon()` | `stringAt`, `intAt`, … | 8.14 |
| JSON | `moshi-extensions` (Moshi) | `jsonFile`, `jsonPath` | `parseJson()` | JSON path | 8.14 |
| Pkl | `pkl-extensions` (pkl-core) | `pklPath` | — | Pkl path | 8.14 |
| properties | `gradle-extensions` | `propertiesFile` | — | `java.util.Properties` | 8.14 |
| TOML | `toml-extensions` (tomlj) | `tomlFile` | `parseToml()` | `stringAt`, `intAt`, … | 8.14 |
| XML | `xml-extensions` | `xmlFile`, `xpath` | `parseXml()` | XPath | 8.14 |
| YAML | `snakeyaml-extensions` (SnakeYAML Engine) | `yamlFile` | `parseYaml()` | `stringAt`, `intAt`, … | 8.14 |

## Minimum Gradle

Every component publishes its minimum Gradle version as `org.gradle.plugin.api-version`, so an older Gradle
rejects it at dependency resolution with a clear message. There are two tiers: `8.14` and `9.0`.

¹ The 9.0 tier (the AWS SDK for Kotlin components and `google-cloud-artifact-registry-base`) supports build scripts
from Gradle 9.0. Kotlin-source build logic, such as `kotlin-dsl` convention plugins, needs Gradle 9.4, because the
AWS SDK ships Kotlin 2.4 metadata that the Kotlin 2.2 compiler in Gradle 9.0 to 9.3 cannot read. That minimum follows
the Kotlin version the AWS SDK is built with, so SDK upgrades can raise it.

## Installation

Components are published to GitHub Packages. Add the repository to your `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        maven {
            url = uri("https://maven.pkg.github.com/kelvSYC/gradle-tools")
            credentials {
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_ACTOR")).get()
                password = providers.gradleProperty("gpr.key")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN")).get()
            }
        }
    }
}
```

Components publish the versions of their dependencies. A published BOM and version catalog are available from the
`metadata/` build for aligning versions across multiple components.

Every component, the BOM and the catalog are released together under one version. The released versions and their
notes (breaking changes first) are listed on the
[GitHub Releases](https://github.com/kelvSYC/gradle-tools/releases) page. While the version is 0.x, a minor release
may break compatibility and a patch release does not. `-SNAPSHOT` versions of the next release are published from
every commit to `main`.

## Building from source

```bash
./gradlew :build          # Build all components
./gradlew :check          # Tests, compat tests, detekt and verifications
./gradlew :check -Pcheck.shard=1/4  # One of four shards of :check, balanced by the heavy-unit weights in build.gradle.kts
./gradlew :test           # Run tests
./gradlew :detekt         # Lint
```

Single component:

```bash
./gradlew :<component>:build
```

Requires JDK 21+ (the Gradle daemon is pinned to JDK 21).

The shared build conventions ([gradle-build-conventions](https://github.com/kelvSYC/gradle-build-conventions)) and
kotlin-tools are resolved from GitHub Packages when the build is configured, so every Gradle invocation needs
credentials with `read:packages`: the `gpr.user`/`gpr.key` Gradle properties (for example in
`~/.gradle/gradle.properties`), else the `GITHUB_ACTOR`/`GITHUB_TOKEN` environment variables.

## License

Apache-2.0. See [LICENSE](LICENSE) for details.
