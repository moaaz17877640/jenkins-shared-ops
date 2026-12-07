@Library('jenkins-shared-library@master') _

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

    stages {
        stage('Checkout') {
            steps {
                checkout scm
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
