//  ============================================================================
//  Jenkinsfile  -  SSCRM delivery pipeline (Final Project)
//
//  GitHub Actions (.github/workflows/ci.yml) checks every push and pull request
//  in the cloud.  THIS pipeline runs on my Windows workstation, next to Docker
//  Desktop, and takes a commit all the way to production:
//
//      Checkout -> Build & Unit Tests -> Package -> Container Image -> Security Scan
//        -> Deploy Staging -> Verify Staging -> Approval -> Deploy + Verify Production
//                                                            (automatic rollback if it fails)
//
//  "Build with Parameters" also offers ACTION = rollback-prod / rollback-staging,
//  which puts the last healthy build back without building anything.
//  ============================================================================

//  Runs one of the PowerShell scripts in scripts\ (Jenkins on Windows uses "bat").
def ps(String script) {
    bat "powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\\${script}"
}

pipeline {

    agent any

    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()          //  Two deploys at once would fight over the same containers.
        buildDiscarder(logRotator(numToKeepStr: '30'))
    }

    parameters {
        choice(name: 'ACTION', choices: ['release', 'rollback-prod', 'rollback-staging'],
               description: 'release = build, test, scan, deploy to staging, then production.  rollback-* = put the last healthy build back.')
        string(name: 'ROLLBACK_TAG', defaultValue: '',
               description: 'Rollback only: a specific build (like b12-9f8e7d6).  Blank = the previous healthy build.')
        booleanParam(name: 'AUTO_PROMOTE', defaultValue: false,
               description: 'Release only: skip the manual approval before production.')
    }

    stages {

        stage('Checkout') {
            steps {
                checkout scm
                script {
                    //  The image tag = Jenkins build number + short commit ID, like b14-a1b2c3d.
                    //  Readable for people, traceable to the exact commit.
                    def sha = bat(returnStdout: true, script: '@git rev-parse --short=7 HEAD').trim()
                    env.IMAGE_TAG = "b${env.BUILD_NUMBER}-${sha}"
                    currentBuild.displayName = params.ACTION == 'release' ? "#${env.BUILD_NUMBER} ${env.IMAGE_TAG}" : "#${env.BUILD_NUMBER} ${params.ACTION}"
                }
            }
        }

        // ------------------------------------------------------------------ RELEASE

        stage('Build & Unit Tests') {
            when { expression { params.ACTION == 'release' } }
            steps {
                bat 'mvn -B clean test'
            }
            post {
                always { junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml' }
            }
        }

        stage('Package') {
            when { expression { params.ACTION == 'release' } }
            steps {
                bat 'mvn -B package -DskipTests'
                archiveArtifacts artifacts: 'target/*.jar', fingerprint: true
            }
        }

        stage('Container Image') {
            when { expression { params.ACTION == 'release' } }
            steps { ps "build-image.ps1 -Tag ${env.IMAGE_TAG}" }
        }

        stage('Security Scan') {
            when { expression { params.ACTION == 'release' } }
            steps { ps "security-scan.ps1 -Tag ${env.IMAGE_TAG}" }
            post {
                always { archiveArtifacts artifacts: 'reports/*.txt', allowEmptyArchive: true }
            }
        }

        stage('Deploy Staging') {
            when { expression { params.ACTION == 'release' } }
            steps { ps "deploy.ps1 -Env staging -Tag ${env.IMAGE_TAG}" }
        }

        stage('Verify Staging') {
            when { expression { params.ACTION == 'release' } }
            steps { ps "smoke-test.ps1 -Env staging -ExpectVersion ${env.IMAGE_TAG}" }
        }

        stage('Approval') {
            when { expression { params.ACTION == 'release' && !params.AUTO_PROMOTE } }
            steps {
                timeout(time: 30, unit: 'MINUTES') {
                    input message: "Staging is healthy on http://localhost:8081.  Promote ${env.IMAGE_TAG} to PRODUCTION?",
                          ok: 'Promote'
                }
            }
        }

        stage('Deploy + Verify Production') {
            when { expression { params.ACTION == 'release' } }
            steps {
                //  The SAME image that passed staging.  Nothing is rebuilt.
                ps "deploy.ps1 -Env prod -Tag ${env.IMAGE_TAG}"
                ps "smoke-test.ps1 -Env prod -ExpectVersion ${env.IMAGE_TAG}"
            }
            post {
                //  Production failed its check: put the previous healthy build back automatically.
                failure {
                    echo "Production check failed for ${env.IMAGE_TAG}. Rolling back automatically."
                    ps 'rollback.ps1 -Env prod'
                }
            }
        }

        // ------------------------------------------------------------------ ROLLBACK

        stage('Rollback') {
            when { expression { params.ACTION.startsWith('rollback') } }
            steps {
                script {
                    def target = params.ACTION == 'rollback-prod' ? 'prod' : 'staging'
                    def tag = params.ROLLBACK_TAG?.trim() ? " -Tag ${params.ROLLBACK_TAG.trim()}" : ''
                    ps "rollback.ps1 -Env ${target}${tag}"
                }
            }
        }
    }

    post {
        always {
            ps 'status.ps1'          //  End every run with the same picture: what runs where, and is it healthy.
        }
    }
}
