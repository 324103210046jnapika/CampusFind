// =========================================================================
// CampusFind — Declarative Jenkins CI Pipeline (Windows Environment)
// Academic Target: III B.Tech CSE DevOps Case Study
// =========================================================================

pipeline {
    agent { label 'docker-agent' }

    options {
        skipDefaultCheckout()
        timeout(time: 30, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '10'))
        disableConcurrentBuilds()
    }

    environment {
        JAVA_HOME   = 'C:\\Program Files\\Java\\jdk-21.0.11'
        M2_HOME     = 'C:\\Users\\Jnapikachowdary\\Downloads\\apache-maven-3.9.16'
        DOCKER_BIN  = 'C:\\Program Files\\Docker\\Docker\\resources\\bin'
        PATH        = "${env.M2_HOME}\\bin;${env.JAVA_HOME}\\bin;${env.DOCKER_BIN};${env.PATH}"
        MAVEN_OPTS  = '-Dmaven.repo.local=C:\\Users\\Jnapikachowdary\\.m2\\repository'
        IMAGE_NAME  = 'campusfind'
        IMAGE_TAG   = "${env.BUILD_NUMBER ?: 'latest'}"
    }

    stages {
        // -----------------------------------------------------------------
        // Stage 1: Checkout / Synchronize Source Code
        // Uses skipDefaultCheckout to prevent Jenkins GitSCM ALLOW_LOCAL_CHECKOUT error
        // -----------------------------------------------------------------
        stage('Checkout') {
            steps {
                echo '=== Stage 1: Checking out / Synchronizing source code ==='
                script {
                    def hasRemoteScm = false
                    if (scm && scm.class.name != 'hudson.scm.NullSCM') {
                        try {
                            def scmUrl = scm.userRemoteConfigs[0].url
                            if (scmUrl.startsWith('http://') || scmUrl.startsWith('https://') || scmUrl.startsWith('git@')) {
                                hasRemoteScm = true
                                echo "Checking out from remote repository: ${scmUrl}"
                                checkout scm
                            }
                        } catch (Exception ignored) {
                            hasRemoteScm = false
                        }
                    }

                    if (!hasRemoteScm) {
                        echo 'Local repository detected. Safely synchronizing workspace from D:\\CampusFind...'
                        bat '''
                            @echo off
                            echo Syncing project files to Jenkins workspace: %WORKSPACE%
                            robocopy "D:\\CampusFind" "%WORKSPACE%" /E /XD .git target .idea .vscode agent-workdir /NFL /NDL /NJH /NJS /nc /ns /np
                            if %ERRORLEVEL% LEQ 7 (
                                echo Project files synchronized successfully to workspace.
                                exit /b 0
                            ) else (
                                echo Error during workspace synchronization: %ERRORLEVEL%
                                exit /b %ERRORLEVEL%
                            )
                        '''
                    }
                }
            }
        }

        // -----------------------------------------------------------------
        // Stage 2: Environment & Tool Verification
        // -----------------------------------------------------------------
        stage('Environment Verification') {
            steps {
                echo '=== Stage 2: Verifying Java, Maven, and Docker tools ==='
                bat '''
                    @echo off
                    echo ---------------------------------------------------
                    echo Node Name: %COMPUTERNAME%
                    echo Executing User: %USERNAME%
                    echo Workspace: %WORKSPACE%
                    echo ---------------------------------------------------
                    echo [Java Version]
                    java -version
                    echo ---------------------------------------------------
                    echo [Maven Version]
                    call mvn -version
                    echo ---------------------------------------------------
                    echo [Docker CLI Version]
                    docker --version
                    echo ---------------------------------------------------
                '''
            }
        }

        // -----------------------------------------------------------------
        // Stage 3: Maven Clean Compile
        // -----------------------------------------------------------------
        stage('Compile') {
            steps {
                echo '=== Stage 3: Compiling application source code ==='
                bat 'call mvn clean compile -B'
            }
        }

        // -----------------------------------------------------------------
        // Stage 4: Automated Testing & Quality Gate (All 61 Tests)
        // -----------------------------------------------------------------
        stage('Test & Quality Gate') {
            steps {
                echo '=== Stage 4: Running automated unit, repository, and controller tests ==='
                // Strictly run all 61 tests; fails pipeline immediately if any test fails
                bat 'call mvn test -B'
            }
        }

        // -----------------------------------------------------------------
        // Stage 5: Package Executable JAR Artifact
        // -----------------------------------------------------------------
        stage('Package') {
            steps {
                echo '=== Stage 5: Packaging executable Spring Boot standalone JAR ==='
                // Tests already passed in Stage 4; package creates target/campusfind-*.jar
                bat 'call mvn package -DskipTests -B'
                archiveArtifacts artifacts: 'target/*.jar', fingerprint: true
            }
        }

        // -----------------------------------------------------------------
        // Stage 6: Build Production Docker Image
        // -----------------------------------------------------------------
        stage('Docker Image Build') {
            steps {
                echo "=== Stage 6: Building Docker container image: ${env.IMAGE_NAME}:${env.IMAGE_TAG} ==="
                bat """
                    @echo off
                    echo Verifying Docker daemon accessibility...
                    docker info >nul 2>&1
                    if errorlevel 1 (
                        echo ========================================================
                        echo ERROR: Jenkins cannot communicate with Docker daemon!
                        echo Root Cause:
                        echo   Jenkins is running under Windows Service 'LocalSystem' (Session 0),
                        echo   which cannot access Docker Desktop's user-session pipe (Session 1).
                        echo.
                        echo Required Fix:
                        echo   Configure Jenkins service to Log On as 'Jnapikachowdary':
                        echo   1. Open services.msc -> Right click 'Jenkins' -> Properties.
                        echo   2. On 'Log On' tab, select 'This account', enter credentials for
                        echo      '.\\Jnapikachowdary', and click OK.
                        echo   3. Restart the Jenkins service.
                        echo ========================================================
                        exit /b 1
                    )
                    echo Docker daemon is accessible. Building container image...
                    docker build -t ${env.IMAGE_NAME}:${env.IMAGE_TAG} -t ${env.IMAGE_NAME}:latest .
                    echo ---------------------------------------------------
                    echo Successfully built Docker images:
                    docker images ${env.IMAGE_NAME}
                    echo ---------------------------------------------------
                """
            }
        }
    }

    // ---------------------------------------------------------------------
    // Post Actions: Test Results Archiving & Notifications
    // ---------------------------------------------------------------------
    post {
        always {
            echo '=== Post Action: Archiving JUnit test reports ==='
            script {
                try {
                    if (fileExists('target/surefire-reports')) {
                        junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml'
                    } else {
                        echo 'No surefire test reports found to archive (tests stage was not reached).'
                    }
                } catch (Exception e) {
                    echo "Skipping JUnit test report archiving: ${e.message}"
                }
            }
        }
        success {
            echo '======================================================='
            echo 'SUCCESS: CampusFind CI Pipeline executed successfully!'
            echo "Artifact: target/campusfind-1.0.0-SNAPSHOT.jar"
            echo "Docker Image: ${env.IMAGE_NAME}:${env.IMAGE_TAG}"
            echo '======================================================='
        }
        failure {
            echo '======================================================='
            echo 'FAILURE: CampusFind CI Pipeline failed.'
            echo 'Inspect build console logs and surefire reports for details.'
            echo '======================================================='
        }
    }
}
