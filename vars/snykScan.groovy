def dependencies() {
    runSnykCommand('snyk test --all-projects --severity-threshold=high', 'dependency')
}

def container(String imageReference) {
    if (!imageReference?.trim()) {
        error 'A container image reference is required for the Snyk scan'
    }

    withEnv(["SNYK_IMAGE_REFERENCE=${imageReference}"]) {
        runSnykCommand(
            'snyk container test "$SNYK_IMAGE_REFERENCE" --file="$WORKSPACE/Dockerfile" --severity-threshold=high',
            'container'
        )
    }
}

def runSnykCommand(String command, String scanType) {
    def exitCode = sh(script: command, returnStatus: true)

    if (exitCode != 0) {
        error "Snyk ${scanType} scan failed with exit code ${exitCode}"
    }

    echo "Snyk ${scanType} scan completed with no high or critical vulnerabilities."
}
