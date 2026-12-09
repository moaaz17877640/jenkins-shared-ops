@Library('Azzrk-shared@main') _

pipeline {
    agent any
    stages {
        stage('build') {
            steps {
                HelloWorld('echo testing')
            }
        }
    }
}