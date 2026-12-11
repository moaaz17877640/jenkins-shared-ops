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
    environment {
        VAULT_ADDR = 'http://vault:8200'
        VAULT_CREDENTIALS_ID = 'vault-jenkins'
        TRIVY_VAULT_SECRET_PATH = 'secret/data/jenkins/trivy'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }
        stage('Load Vault credentials') {
            steps {
                script {
                    vault.withSecrets(
                        vaultUrl: env.VAULT_ADDR,
                        credentialsId: env.VAULT_CREDENTIALS_ID,
                        engineVersion: 2,
                        secrets: [[
                            path: env.TRIVY_VAULT_SECRET_PATH,
                            secretValues: [[
                                envVar: 'TRIVY_DB_REPOSITORY',
                                vaultKey: 'db_repository'
                            ]]
                        ]]
                    ) {
                        sh 'test -n "$TRIVY_DB_REPOSITORY"'
                    }
                }
            }
        }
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
    }

    post {
        always {
            archiveArtifacts artifacts: 'trivy-report.html', allowEmptyArchive: true
        }
    }
}
