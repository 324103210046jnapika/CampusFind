// =========================================================================
// CampusFind — Declarative Jenkins CI Pipeline (Windows Environment)
// Academic Target: III B.Tech CSE DevOps Case Study
// =========================================================================

pipeline {
    agent any

    options {
        timeout(time: 30, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '10'))
        disableConcurrentBuilds()
    }

    environment {
        JAVA_HOME   = 'C:\\Program Files\\Java\\jdk-21.0.11'
        M2_HOME     = 'C:\\Users\\Jnapikachowdary\\Downloads\\apache-maven-3.9.16'
        DOCKER_BIN  = 'C:\\Program Files\\Docker\\Docker\\resources\\bin'
        PATH        = "${env.M2_HOME}\\bin;${env.JAVA_HOME}\\bin;${env.DOCKER_BIN};${env.PATH}"
        IMAGE_NAME  = 'campusfind'
        IMAGE_TAG   = "${env.BUILD_NUMBER ?: 'latest'}"
    }

    stages {
        // -----------------------------------------------------------------
        // Stage 1: Checkout Source Code
        // -----------------------------------------------------------------
        stage('Checkout') {
            steps {
                echo '=== Stage 1: Checking out source code ==='
                checkout scm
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
                        echo   Jenkins is running as Windows Service 'LocalSystem' (Session 0),
                        echo   while Docker Desktop is running in user desktop session (Session 1).
                        echo.
                        echo Solution 1 (Recommended):
                        echo   Change Jenkins service Log On to your user account:
                        echo   services.msc -> Jenkins -> Properties -> Log On -> This account
                        echo.
                        echo Solution 2:
                        echo   In Docker Desktop Settings -> General:
                        echo   Check 'Expose daemon on tcp://localhost:2375 without TLS'
                        echo   and set DOCKER_HOST=tcp://127.0.0.1:2375 in Jenkinsfile environment.
                        echo ========================================================
                        exit /b 1
                    )
                    echo Docker daemon is accessible. Building container image...
                    docker build -t %IMAGE_NAME%:%IMAGE_TAG% -t %IMAGE_NAME%:latest .
                    echo ---------------------------------------------------
                    echo Successfully built Docker images:
                    docker images %IMAGE_NAME%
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
            junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml'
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
