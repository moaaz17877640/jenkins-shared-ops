package org.dcube.build

class InjectEnvfile implements Serializable {
    static void setupEnv(def script, String envName, Map<String, String> files) {
        if (envName == null || !(envName ==~ /[A-Za-z0-9_-]+/)) {
            throw new IllegalArgumentException('envName must contain only letters, numbers, underscores, and hyphens')
        }
        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException('At least one environment file is required')
        }

        List<Map<String, String>> bindings = []
        List<String> copyCommands = []
        files.eachWithIndex { String name, String credentialId, int index ->
            if (!(name ==~ /[A-Za-z0-9_-]+/)) {
                throw new IllegalArgumentException("Invalid environment file name: ${name}")
            }
            if (credentialId == null || credentialId.trim().isEmpty()) {
                throw new IllegalArgumentException("A file credential ID is required for ${name}")
            }

            String sourceVariable = "ENV_SOURCE_${index}"
            bindings << [
                '$class': 'FileBinding',
                credentialsId: credentialId,
                variable: sourceVariable
            ]
            copyCommands << "cp \"\$${sourceVariable}\" \".envs/.\$ENV_NAME/.${name}\""
        }

        script.withEnv(["ENV_NAME=${envName}"]) {
            script.withCredentials(bindings) {
                script.sh """
                    set -eu
                    cd "\$WORKSPACE"
                    mkdir -p ".envs/.\$ENV_NAME"
                    ${copyCommands.join('\n                    ')}
                """
            }
        }
    }
}
