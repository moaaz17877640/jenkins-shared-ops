def call(Map options = [:], Closure body) {
    withSecrets(options, body)
}

def withSecrets(Map options = [:], Closure body) {
    if (!options.vaultUrl) {
        error 'vaultUrl is required'
    }
    if (!options.credentialsId) {
        error 'credentialsId is required'
    }
    if (!options.secrets) {
        error 'At least one Vault secret is required'
    }

    def configuration = [
        vaultUrl: options.vaultUrl,
        vaultCredentialId: options.credentialsId,
        engineVersion: options.engineVersion ?: 2,
        timeout: options.timeout ?: 60
    ]

    withVault(configuration: configuration, vaultSecrets: options.secrets) {
        body()
    }
}
