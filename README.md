# Jenkins Shared Library

Reusable Jenkins Pipeline steps and example Jenkinsfiles for common build,
infrastructure, and security-scanning tasks.

## Repository layout

| Path | Purpose |
| --- | --- |
| `vars/` | Pipeline global variables and reusable steps |
| `src/` | Groovy classes used by the shared library |
| `resources/` | Configuration files and templates loaded by library steps |
| `Jenkinsfiles/` | Example declarative pipelines |

## Create a shared library from scratch

A Jenkins shared library is normally a Git repository containing Groovy source
files. Jenkins loads the source when a pipeline runs; you do not normally
compile it into a JAR or install it as a Jenkins plugin.

### 1. Create the standard directories

Start a new Git repository with this layout:

```text
my-jenkins-library/
├── vars/
│   └── hello.groovy
├── src/
│   └── com/example/
└── resources/
    └── com/example/
```

The directory names are significant. `vars/` exposes pipeline steps, `src/`
contains Groovy classes, and `resources/` contains files that steps can load.
This repository already follows that layout.

### 2. Add a pipeline step in `vars/`

Create `vars/hello.groovy`:

```groovy
def call(String name = 'World') {
    echo "Hello, ${name}"
}
```

The filename becomes the step name, without `.groovy`. A `call` method makes
the step callable directly as `hello('Jenkins')`. Jenkins Pipeline steps such
as `echo`, `sh`, `error`, `writeFile`, and `libraryResource` are available in
this global-variable script.

For a step that takes several named options, use a map:

```groovy
def call(Map options = [:]) {
    if (!options.url || !options.branch) {
        error 'Both url and branch are required'
    }

    checkout(
        scmGit(
            branches: [[name: options.branch]],
            userRemoteConfigs: [[url: options.url]]
        )
    )
}
```

That step can be called with named arguments:

```groovy
checkoutSource(url: 'https://example.com/app.git', branch: 'main')
```

Save the example as `vars/checkoutSource.groovy` so Jenkins exposes it as
`checkoutSource(...)`.

### 3. Add reusable methods or helper classes

A `vars` file can also expose named methods without a `call` method. For
example, `vars/maven.groovy` exposes `maven.build()` and `maven.test()`, while
`vars/trivyScan.groovy` exposes `trivyScan.kaniko()` and
`trivyScan.docker(image, tag)`.

Put reusable Groovy classes in `src/` with a package matching their directory:

```groovy
package com.example

class ImageReference implements Serializable {
    String format(String image, String tag) {
        "${image}:${tag}"
    }
}
```

Import and use a class from a `vars` file when useful. Keep Jenkins Pipeline
steps in the `vars` step where possible, and keep `src` classes focused on
ordinary Groovy logic. Serializable classes are safer when their state may
cross Jenkins Pipeline pauses.

### 4. Add shared configuration or templates

Put a file such as `resources/com/example/tool.yml` under `resources/`, then
load it in a step using the path relative to that directory:

```groovy
def config = libraryResource('com/example/tool.yml')
writeFile file: "${WORKSPACE}/tool.yml", text: config
```

This repository uses that pattern for the Trivy, Checkov, Hadolint, and email
templates under `resources/org/dcube/`.

### 5. Push the library and register it in Jenkins

Commit and push the repository to a Git server Jenkins can access. Then
register it under **Manage Jenkins → System → Global Pipeline Libraries**:

1. Choose **Add** and set a library name, such as `my-jenkins-library`.
2. Set the default version to a branch or tag, such as `main`.
3. Configure the Git SCM URL and credentials if needed.
4. Save the configuration.

To load the library explicitly, add this at the top of a Jenkinsfile:

```groovy
@Library('my-jenkins-library@main') _
```

The name must match Jenkins' configured library name. The version after `@`
selects the branch or tag. If Jenkins is configured to load the library
implicitly, the annotation is optional.

### 6. Call the step from a Jenkinsfile

Declarative Pipeline example:

```groovy
@Library('my-jenkins-library@main') _

pipeline {
    agent any
    stages {
        stage('Greeting') {
            steps {
                hello('Jenkins')
            }
        }
    }
}
```

Use `script { ... }` when a Declarative Pipeline step needs imperative Groovy
logic or method-style calls:

```groovy
stage('Build') {
    steps {
        script {
            maven.build()
        }
    }
}
```

For Scripted Pipeline, call the same step inside a `node` block:

```groovy
node {
    hello('Jenkins')
}
```

Commit changes to the library branch or tag selected by `@Library`, then run
the consuming Jenkins job to load and exercise the updated step. Jenkins
compiles and loads the library as part of the pipeline run.

## Requirements

Install the tools used by a step on its Jenkins agent or in the container where
that step runs:

- Git for source checkout
- Maven for Maven builds and tests
- Kaniko for image builds and pushes
- Snyk CLI for dependency and container scans
- Trivy for image scans
- HashiCorp Vault with the Jenkins HashiCorp Vault plugin for pipeline secrets
- Checkov for infrastructure-as-code scans
- Hadolint for Dockerfile linting
- Terraform and TFLint for Terraform workflows

The sample pipelines use the Jenkins Pipeline and Git plugins. The Kubernetes
agent examples also require the Kubernetes plugin. Email steps require the
Email Extension plugin; Kaniko push and `injectEnvfile` require the Credentials
Binding plugin.

## Configure the checked-in examples

The Maven and Trivy examples load `jenkins-shared-library@main`; the
HelloWorld example loads `Azzrk-shared@main`. Change these annotations to the
library name and version configured in Jenkins. Alternatively, configure the
library to load implicitly.

The `HelloWorld` pipeline step runs the supplied command with Jenkins `sh`
directly. It does not depend on the separate `src/org/dcube/build/HelloWorld`
helper, which imports `org.dcube.IStepExecutor` and
`org.dcube.ioc.ContextRegistry`; those types are not included in this repository.

## Example pipelines

- [`Jenkinsfiles/trivy.groovy`](Jenkinsfiles/trivy.groovy) checks out the
  pipeline's SCM, scans dependencies with Snyk, builds and pushes the image
  with Kaniko, scans the published image with Snyk and Trivy, and archives the
  Trivy HTML report. The checked-out repository must have a root `Dockerfile`;
  set the `IMAGE_REPOSITORY` build parameter to the registry path without a
  tag. The pipeline uses the build number as the image tag.
- [`Jenkinsfiles/mvn.groovy`](Jenkinsfiles/mvn.groovy) checks out a Maven
  project and runs the shared Maven build step on a Kubernetes agent.
- [`Jenkinsfiles/helloworld.groovy`](Jenkinsfiles/helloworld.groovy) shows
  calling the `HelloWorld` step.

## GitHub Actions validation

The `.github/workflows/validate.yml` workflow runs on pushes and pull requests.
It checks the syntax of JSON files and parses Groovy syntax in the Jenkinsfiles
and shared-library source files.

## Trivy image scanning

The reusable Trivy steps are in `vars/trivyScan.groovy`. Both create
`trivy.yml` and `html.tpl` in the workspace and write an HTML report to
`$WORKSPACE/trivy-report.html`.

The bundled configuration in `resources/org/dcube/trivy/trivy.yml`:

- Scans for vulnerabilities and secrets in OS packages and libraries.
- Reports `CRITICAL` severity and sets Trivy's exit code to `1` when findings
  meet the configured failure threshold.
- Ignores vulnerabilities without a fix and skips selected system directories.

### Build an archive with Kaniko, then scan it

```groovy
stage('Build image archive') {
    steps {
        container('kaniko') {
            script {
                kaniko.build()
            }
        }
    }
}

stage('Scan image archive') {
    steps {
        container('trivy') {
            script {
                trivyScan.kaniko()
            }
        }
    }
}
```

`kaniko.build()` expects `$WORKSPACE/Dockerfile` and creates
`$WORKSPACE/$BUILD_NUMBER.tar`. `trivyScan.kaniko()` scans that archive. The
scan step fails the build if Trivy returns a nonzero exit code. The example
pipeline archives the HTML report in its `post { always { ... } }` section.

### Scan an existing image

Use this when the image is already available to Trivy in the agent environment:

```groovy
stage('Scan image') {
    steps {
        container('trivy') {
            script {
                trivyScan.docker('nginx', '1.27')
            }
        }
    }
}
```

The image name and tag are combined as `nginx:1.27`. The scan writes the same
`trivy-report.html` report and fails the build on a nonzero Trivy exit code.

## Snyk scanning

The reusable Snyk steps are in `vars/snykScan.groovy`:

```groovy
snykScan.dependencies()
snykScan.container('docker.io/my-org/my-app:123')
```

The dependency scan uses `snyk test --all-projects`; both scan types fail the
build when high or critical vulnerabilities are found. Container scans use the
image reference supplied to the step and the checked-out root `Dockerfile`.

The Trivy pipeline example runs Snyk CLI from the `snyk/snyk` container. Configure
the Jenkins HashiCorp Vault plugin and store these KV v2 secrets:

| Vault path | Keys | Purpose |
| --- | --- | --- |
| `secret/jenkins/snyk` | `token` | Snyk API token |
| `secret/jenkins/registry` | `username`, `password` | Kaniko push and private-registry scans |
| `secret/jenkins/trivy` | `db_repository` | Existing Trivy setting |

Set `VAULT_ADDR` and `VAULT_CREDENTIALS_ID` in the example for your Jenkins
environment. `vault-jenkins` is the Jenkins credential used by the Vault
plugin; registry credentials themselves are fetched from Vault, not Jenkins.
The image is pushed before its Snyk and Trivy container scans run.

## Available steps

| Step | Usage | Description |
| --- | --- | --- |
| `gitCheckout` | `gitCheckout(url: 'https://example.com/repo.git', branch: 'main')` | Checks out a Git branch. |
| `maven` | `maven.build()` / `maven.test()` | Runs `mvn clean install -DskipTests` or `mvn test`. |
| `kaniko` | `kaniko.build()` / `kaniko.push(registry, tag, credentialsId)` / `kaniko.pushFromVault(image)` | Builds a local archive or pushes an image using Jenkins or Vault credentials. |
| `snykScan` | `snykScan.dependencies()` / `snykScan.container(image)` | Scans repository dependencies or a registry image for high and critical vulnerabilities. |
| `trivyScan` | `trivyScan.kaniko()` / `trivyScan.docker(image, tag)` | Scans a Kaniko archive or an existing image. |
| `checkovScan` | `checkovScan(directory)` | Scans an infrastructure-as-code directory with the bundled Checkov config. |
| `hadoLint` | `hadoLint()` | Lints `$WORKSPACE/Dockerfile` with the bundled Hadolint config. |
| `tfLint` | `tfLint(directory)` | Runs TFLint for a Terraform directory. |
| `terraform` | `terraform.init(...)`, `.plan(...)`, `.apply(...)`, `.destroy(...)` | Runs Terraform commands for a directory. |
| `emailNotification` | `emailNotification('team@example.com')` | Emails the current Jenkins build status. |
| `trivyNotification` | `trivyNotification(reportPath, 'team@example.com')` | Emails the build status and attaches the report when the build is not successful. |
| `injectEnvfile` | `injectEnvfile.setupEnv('dev', [api: 'api-file-credential'])` | Copies any number of Jenkins file credentials into `.envs/.dev`. |
| `vault` | `vault.withSecrets(vaultUrl: ..., credentialsId: ..., secrets: [...]) { ... }` | Fetches Vault secrets into environment variables inside a pipeline block. |
| `HelloWorld` | `HelloWorld('echo hello')` | Executes the supplied shell command through Jenkins `sh`. |

## Usage examples

### Prepare application environment files

Pass a map from destination filename (without the leading dot) to Jenkins
**Secret file credential ID**. This supports any number of files:

```groovy
script {
    injectEnvfile.setupEnv('dev', [
        api: 'dev-api-env',
        db: 'dev-db-env'
    ])
}
```

This binds the credentials for the duration of the step and copies them to
`.envs/.dev/.api` and `.envs/.dev/.db`. Add or remove map entries for the files
needed by a pipeline. The environment name and destination filenames may
contain letters, numbers, underscores, and hyphens. To make the library
available to all jobs, configure it to load implicitly in Jenkins; otherwise
add `@Library` to each pipeline.

### Fetch secrets from HashiCorp Vault

Install and configure the Jenkins HashiCorp Vault plugin, then provide it with
a Jenkins credential that can authenticate to Vault. The credential may use a
Vault token or another supported authentication method:

```groovy
vault.withSecrets(
    vaultUrl: 'http://vault:8200',
    credentialsId: 'vault-jenkins',
    engineVersion: 2,
    secrets: [[
        path: 'secret/jenkins/trivy',
        secretValues: [[
            envVar: 'TRIVY_DB_REPOSITORY',
            vaultKey: 'db_repository'
        ]]
    ]]
) {
    sh 'test -n "$TRIVY_DB_REPOSITORY"'
}
```

The secret is available only inside the block. Keep secret values in
environment variables and avoid writing them to workspace files or build logs.

### Read a file, convert it to JSON, and store it in Vault

`vault.withSecrets` reads secrets from Vault; it does not write them. To store
workspace file contents, wrap the text in a JSON object, serialize it, and use
the Vault CLI with a KV v2 mount. This works for text files regardless of their
extension. The example expects the Vault CLI installed on a Unix agent and a
Jenkins **Secret text** credential containing a Vault token:

```groovy
import groovy.json.JsonOutput

def fileName = 'config.txt'
def fileContents = readFile(file: fileName)
def payload = [fileName: fileName, content: fileContents]
writeFile file: '.vault-payload.json', text: JsonOutput.toJson(payload)
try {
    withCredentials([string(credentialsId: 'vault-token', variable: 'VAULT_TOKEN')]) {
        sh 'vault kv put -mount=secret jenkins/my-app @.vault-payload.json'
    }
} finally {
    sh 'rm -f .vault-payload.json'
}
```

Set `VAULT_ADDR` in the Jenkins agent environment. The command writes the
`fileName` and `content` fields to `secret/jenkins/my-app` (with `secret` as
the KV v2 mount). `JsonOutput` escapes quotes and newlines in the file content.
For a binary file, use `readFile` with `encoding: 'Base64'` and include
`contentEncoding: 'base64'` in the payload to identify the encoded content. Use
a narrowly scoped Vault token, and do not archive or print the temporary
payload file; it contains the file's contents while the command runs.

### Checkout and build with Maven

```groovy
gitCheckout(
    url: 'https://github.com/example/my-service.git',
    branch: 'main'
)

maven.build()
maven.test()
```

The Maven build command uses `/root/.m2/repository` as its local repository and
skips tests; `maven.test()` runs the tests separately. Ensure the agent has
Maven installed and that the configured repository path is writable.

### Scan and lint infrastructure or Dockerfiles

```groovy
checkovScan('terraform')
tfLint('terraform')
hadoLint()
```

Checkov and Hadolint use the configs under `resources/org/dcube/`. Hadolint
expects the Dockerfile at the workspace root.

### Terraform workflow

```groovy
terraform.init('terraform', 'state-bucket', 'service/terraform.tfstate', 'us-east-1')
terraform.plan('terraform')
terraform.apply('terraform')
```

`terraform.init` configures an S3 backend using the supplied bucket, key, and
region. `terraform.apply` and `terraform.destroy` use `-auto-approve`; review
plans and protect these stages with appropriate Jenkins approvals and access
controls before using them on real infrastructure.

### Email build status

```groovy
emailNotification('team@example.com')
```

This requires the Jenkins Email Extension plugin and working SMTP configuration.
The Trivy email helper is:

```groovy
trivyNotification(
    "${WORKSPACE}/trivy-report.html",
    'team@example.com'
)
```

## Notes

- Pipeline steps invoke external command-line tools on the active Jenkins agent
  or container; installing the shared library does not install those tools.
- Workspace files such as the Kaniko archive and Trivy report must be available
  to the containers that use them. The Kubernetes plugin normally mounts the
  same workspace volume into each pipeline container.
- `kaniko.push` uses the supplied Jenkins username/password credential ID and
  is currently configured for Docker Hub authentication. Adapt it if pushing
  to another registry.
- The examples are starting points. Adjust agent images, tool versions,
  repository URLs, credential IDs, and library versions to match your Jenkins
  environment.
