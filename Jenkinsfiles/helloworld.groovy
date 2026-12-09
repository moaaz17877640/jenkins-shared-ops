@Library('Azzrk-shared@master') _

pipeline {
    agent any
    stages {
        stage('build') {
            steps {
                HelloWorld('testing')
            }
        }
    }
}