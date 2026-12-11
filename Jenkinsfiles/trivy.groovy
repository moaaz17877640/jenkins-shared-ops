@Library('jenkins-shared-library@main') _

pipeline {
    agent {
        kubernetes {
            yaml '''
                apiVersion: v1
                kind: Pod
                spec:
                  containers:
                  - name: kaniko
                    image: gcr.io/kaniko-project/executor:debug
                    command:
                    - /busybox/cat
                    tty: true
                  - name: snyk
                    image: snyk/snyk
                    command:
                    - /bin/sh
                    - -c
                    - cat
                    tty: true
                  - name: trivy
                    image: aquasec/trivy:0.58.1
                    command:
                    - /bin/sh
                    - -c
                    - cat
                    tty: true
            '''
        }
    }

    parameters {
        string(
            name: 'IMAGE_REPOSITORY',
            defaultValue: '',
            description: 'Registry image repository without a tag, e.g. docker.io/my-org/my-app'
        )
    }

    environment {
        VAULT_ADDR = 'http://vault:8200'
        VAULT_CREDENTIALS_ID = 'vault-jenkins'
        REGISTRY_VAULT_SECRET_PATH = 'secret/jenkins/registry'
        SNYK_VAULT_SECRET_PATH = 'secret/jenkins/snyk'
        TRIVY_VAULT_SECRET_PATH = 'secret/jenkins/trivy'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }
        stage('Snyk dependency scan') {
            steps {
                script {
                    vault.withSecrets(
                        vaultUrl: env.VAULT_ADDR,
                        credentialsId: env.VAULT_CREDENTIALS_ID,
                        engineVersion: 2,
                        secrets: [[
                            path: env.SNYK_VAULT_SECRET_PATH,
                            secretValues: [[
                                envVar: 'SNYK_TOKEN',
                                vaultKey: 'token'
                            ]]
                        ]]
                    ) {
                        container('snyk') {
                            snykScan.dependencies()
                        }
                    }
                }
            }
        }
        stage('Build and push image') {
            steps {
                script {
                    if (!params.IMAGE_REPOSITORY?.trim()) {
                        error 'Set the IMAGE_REPOSITORY pipeline parameter before running this job'
                    }

                    def imageReference = "${params.IMAGE_REPOSITORY.trim()}:${env.BUILD_NUMBER}"
                    vault.withSecrets(
                        vaultUrl: env.VAULT_ADDR,
                        credentialsId: env.VAULT_CREDENTIALS_ID,
                        engineVersion: 2,
                        secrets: [[
                            path: env.REGISTRY_VAULT_SECRET_PATH,
                            secretValues: [
                                [envVar: 'REGISTRY_USERNAME', vaultKey: 'username'],
                                [envVar: 'REGISTRY_PASSWORD', vaultKey: 'password']
                            ]
                        ]]
                    ) {
                        container('kaniko') {
                            kaniko.pushFromVault(imageReference)
                        }
                    }
                }
            }
        }
        stage('Snyk container scan') {
            steps {
                script {
                    def imageReference = "${params.IMAGE_REPOSITORY.trim()}:${env.BUILD_NUMBER}"
                    vault.withSecrets(
                        vaultUrl: env.VAULT_ADDR,
                        credentialsId: env.VAULT_CREDENTIALS_ID,
                        engineVersion: 2,
                        secrets: [
                            [
                                path: env.SNYK_VAULT_SECRET_PATH,
                                secretValues: [[
                                    envVar: 'SNYK_TOKEN',
                                    vaultKey: 'token'
                                ]]
                            ],
                            [
                                path: env.REGISTRY_VAULT_SECRET_PATH,
                                secretValues: [
                                    [envVar: 'SNYK_REGISTRY_USERNAME', vaultKey: 'username'],
                                    [envVar: 'SNYK_REGISTRY_PASSWORD', vaultKey: 'password']
                                ]
                            ]
                        ]
                    ) {
                        container('snyk') {
                            snykScan.container(imageReference)
                        }
                    }
                }
            }
        }
        stage('Trivy container scan') {
            steps {
                script {
                    def imageName = params.IMAGE_REPOSITORY.trim()
                    vault.withSecrets(
                        vaultUrl: env.VAULT_ADDR,
                        credentialsId: env.VAULT_CREDENTIALS_ID,
                        engineVersion: 2,
                        secrets: [
                            [
                                path: env.TRIVY_VAULT_SECRET_PATH,
                                secretValues: [[
                                    envVar: 'TRIVY_DB_REPOSITORY',
                                    vaultKey: 'db_repository'
                                ]]
                            ],
                            [
                                path: env.REGISTRY_VAULT_SECRET_PATH,
                                secretValues: [
                                    [envVar: 'TRIVY_USERNAME', vaultKey: 'username'],
                                    [envVar: 'TRIVY_PASSWORD', vaultKey: 'password']
                                ]
                            ]
                        ]
                    ) {
                        container('trivy') {
                            trivyScan.docker(imageName, env.BUILD_NUMBER)
                        }
                    }
                }
            }
        }
    }

    post {
        always {
            archiveArtifacts artifacts: 'trivy-report.html', allowEmptyArchive: true
        }
    }
}
