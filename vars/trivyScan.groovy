def setupTrivyFiles() {
    def tplContent = libraryResource "org/dcube/trivy/html.tpl"
    writeFile file: "${WORKSPACE}/html.tpl", text: tplContent

    def trivyConfigContent = libraryResource "org/dcube/trivy/trivy.yml"
    writeFile file: "${WORKSPACE}/trivy.yml", text: trivyConfigContent
}

def runTrivyCommand(String command) {
    sh(script: command, returnStatus: true)
}

def kaniko() {
    script {
        setupTrivyFiles()

        def command = "trivy image --config ${WORKSPACE}/trivy.yml --template '@${WORKSPACE}/html.tpl' -o ${WORKSPACE}/trivy-report.html --input ${WORKSPACE}/${BUILD_NUMBER}.tar"

        def exitCode = runTrivyCommand(command)

        if (exitCode != 0) {
            error "Trivy scan found vulnerabilities"
        } else {
            echo "Trivy scan completed successfully with no critical vulnerabilities."
        }

        return exitCode
    }
}

def docker(String imageName, String imageTag) {
    setupTrivyFiles()

    withEnv(["TRIVY_IMAGE_REFERENCE=${imageName}:${imageTag}"]) {
        def exitCode = sh(
            script: '''
                trivy image \
                    --config "$WORKSPACE/trivy.yml" \
                    --template "@$WORKSPACE/html.tpl" \
                    -o "$WORKSPACE/trivy-report.html" \
                    "$TRIVY_IMAGE_REFERENCE"
            ''',
            returnStatus: true
        )

        if (exitCode != 0) {
            error "Trivy scan failed for Docker image ${imageName}:${imageTag} with exit code ${exitCode}"
        }

        echo "Trivy scan completed successfully for Docker image ${imageName}:${imageTag}."
        return exitCode
    }
}