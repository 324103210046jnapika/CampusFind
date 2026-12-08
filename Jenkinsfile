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
                    env.WORKSPACE_CLEANUP_SAFE = 'false'

                    if (!isSafeWorkspacePath(env.WORKSPACE)) {
                        error("Unsafe Jenkins WORKSPACE '${env.WORKSPACE}' rejected. Use an absolute Windows drive-rooted workspace outside D:\\CampusFind (not a drive-relative path, UNC/device path, drive root, project directory/descendant, or ancestor).")
                    }
                    if (!isWorkspaceNonAlias(env.WORKSPACE)) {
                        error("Unsafe Jenkins WORKSPACE '${env.WORKSPACE}' rejected: reparse point / filesystem alias detected or workspace could not be verified.")
                    }

                    // Defense-in-depth path validation and stale sensitive/agent-runtime file cleanup inside %WORKSPACE%
                    bat '''
                        @echo off
                        setlocal EnableDelayedExpansion
                        if "%WORKSPACE%"=="" (
                            echo ERROR: WORKSPACE environment variable is not set.
                            exit /b 1
                        )
                        set "RAW_WS=%WORKSPACE%"
                        if "!RAW_WS:~0,2!"=="\\\\" (
                            echo ERROR: UNC and device namespace workspace paths are not permitted: !RAW_WS!
                            exit /b 1
                        )
                        if "!RAW_WS:~0,2!"=="//" (
                            echo ERROR: UNC and device namespace workspace paths are not permitted: !RAW_WS!
                            exit /b 1
                        )
                        set "VALID_DRIVE="
                        for %%L in (A B C D E F G H I J K L M N O P Q R S T U V W X Y Z) do (
                            if /I "!RAW_WS:~0,1!"=="%%L" set "VALID_DRIVE=1"
                        )
                        if not defined VALID_DRIVE (
                            echo ERROR: Jenkins WORKSPACE must start with a drive letter A-Z: !RAW_WS!
                            exit /b 1
                        )
                        if not "!RAW_WS:~1,2!"==":\\" (
                            if not "!RAW_WS:~1,2!"==":/" (
                                echo ERROR: Jenkins WORKSPACE must be an absolute drive-rooted path, not drive-relative or relative: !RAW_WS!
                                exit /b 1
                            )
                        )
                        for %%I in ("%WORKSPACE%") do set "NORM_WS=%%~fI"
                        set "NORM_WS=!NORM_WS:/=\\!"
                        :strip_ws_slash
                        if "!NORM_WS:~-1!"=="\\" (
                            set "NORM_WS=!NORM_WS:~0,-1!"
                            goto :strip_ws_slash
                        )
                        if "!NORM_WS!"=="" (
                            echo ERROR: Normalized WORKSPACE path is empty.
                            exit /b 1
                        )
                        if "!NORM_WS:~1!"==":" (
                            echo ERROR: Jenkins WORKSPACE must not point to a drive root: !NORM_WS!\\
                            exit /b 1
                        )
                        if /I "!NORM_WS!"=="D:\\CampusFind" (
                            echo ERROR: Jenkins WORKSPACE must not point directly to D:\\CampusFind.
                            exit /b 1
                        )
                        if /I "!NORM_WS:~0,14!"=="D:\\CampusFind\\" (
                            echo ERROR: Jenkins WORKSPACE must not reside inside D:\\CampusFind: !NORM_WS!
                            exit /b 1
                        )
                        set "ANC_CHK=D:\\CampusFind"
                        :check_ancestors
                        for %%P in ("!ANC_CHK!\\..") do set "ANC_PARENT=%%~fP"
                        if "!ANC_PARENT:~-1!"=="\\" set "ANC_PARENT=!ANC_PARENT:~0,-1!"
                        if /I "!NORM_WS!"=="!ANC_PARENT!" (
                            echo ERROR: Jenkins WORKSPACE must not be an ancestor directory of D:\\CampusFind: !NORM_WS!
                            exit /b 1
                        )
                        if /I not "!ANC_PARENT!"=="!ANC_CHK!" (
                            set "ANC_CHK=!ANC_PARENT!"
                            goto :check_ancestors
                        )
                        set "WORKSPACE_CHECK_TARGET=!NORM_WS!"
                        powershell -NoProfile -NonInteractive -Command "$ErrorActionPreference = 'Stop'; $cur = $env:WORKSPACE_CHECK_TARGET; if ([string]::IsNullOrWhiteSpace($cur)) { exit 1 }; while ($cur -and ($cur.Length -gt 3)) { if (Test-Path -LiteralPath $cur) { $item = Get-Item -LiteralPath $cur -Force; if (($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) { Write-Error ('Reparse point detected at ' + $cur); exit 1 } }; $parent = Split-Path -Parent $cur; if ([string]::IsNullOrWhiteSpace($parent) -or ($parent -eq $cur)) { break }; $cur = $parent }; exit 0"
                        if errorlevel 1 (
                            echo ERROR: Reparse point / filesystem alias check failed for workspace: !NORM_WS!
                            exit /b 1
                        )
                        echo Cleaning any stale sensitive files from Jenkins workspace: %WORKSPACE%
                        for /F "delims=" %%F in ('dir /S /B /A-D "%WORKSPACE%\\.env*" 2^>nul') do (
                            if /I not "%%~nxF"==".env.example" del /F /Q /A "%%~fF" >nul 2>&1
                        )
                        del /F /Q /S /A "%WORKSPACE%\\*.pem" >nul 2>&1
                        del /F /Q /S /A "%WORKSPACE%\\*.key" >nul 2>&1
                        del /F /Q /S /A "%WORKSPACE%\\*.p12" >nul 2>&1
                        del /F /Q /S /A "%WORKSPACE%\\*.pfx" >nul 2>&1
                        del /F /Q /S /A "%WORKSPACE%\\*.jks" >nul 2>&1
                        del /F /Q /S /A "%WORKSPACE%\\*.keystore" >nul 2>&1
                        del /F /Q /S /A "%WORKSPACE%\\agent.jar" >nul 2>&1
                        for /F "delims=" %%D in ('dir /S /B /AD "%WORKSPACE%" 2^>nul') do (
                            if /I "%%~nxD"=="agent-workdir" (
                                if /I not "%%~fD"=="!NORM_WS!" if exist "%%~fD" rmdir /S /Q "%%~fD" >nul 2>&1
                            )
                        )
                        exit /b 0
                    '''

                    // Mark workspace safe for post-build cleanup only after validation succeeds
                    env.WORKSPACE_CLEANUP_SAFE = 'true'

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
                            setlocal EnableDelayedExpansion
                            echo Syncing project files to Jenkins workspace - excluding secrets and runtime artifacts: %WORKSPACE%
                            robocopy "D:\\CampusFind" "%WORKSPACE%" /E /XD .git target .idea .vscode .settings .github agent-workdir uploads postgres-data pgdata h2-data logs /XF .env .env.* *.pem *.key *.p12 *.pfx *.jks *.keystore agent.jar *.log *.db *.sqlite /NFL /NDL /NJH /NJS /nc /ns /np
                            set "ROBO_EC=!ERRORLEVEL!"
                            if !ROBO_EC! GTR 7 (
                                echo Error during workspace synchronization - Robocopy exit code: !ROBO_EC!.
                                exit /b !ROBO_EC!
                            )
                            if exist "D:\\CampusFind\\.env.example" (
                                robocopy "D:\\CampusFind" "%WORKSPACE%" .env.example /NFL /NDL /NJH /NJS /nc /ns /np
                                set "TPL_EC=!ERRORLEVEL!"
                                if !TPL_EC! GTR 7 (
                                    echo Error copying .env.example template - Robocopy exit code: !TPL_EC!.
                                    exit /b !TPL_EC!
                                )
                            )
                            echo Project files synchronized successfully to workspace - Robocopy exit code: !ROBO_EC!.
                            exit /b 0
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
                    docker info
                    set DOCKER_EC=%ERRORLEVEL%
                    if %DOCKER_EC% NEQ 0 (
                        echo ========================================================
                        echo ERROR: Docker daemon is not accessible on this build agent.
                        echo Please ensure Docker Desktop is running in your user session.
                        echo ========================================================
                        exit /b %DOCKER_EC%
                    )
                    echo ---------------------------------------------------
                    echo Docker daemon is accessible. Building container image...
                    echo ---------------------------------------------------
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
                if (env.WORKSPACE_CLEANUP_SAFE == 'true' && isSafeWorkspacePath(env.WORKSPACE) && isWorkspaceNonAlias(env.WORKSPACE)) {
                    echo "=== Post Action: Cleaning Jenkins workspace (${env.WORKSPACE}) ==="
                    cleanWs()
                } else {
                    echo "WARNING: Skipping post-build workspace cleanup because workspace validation did not pass or did not run (WORKSPACE='${env.WORKSPACE}', WORKSPACE_CLEANUP_SAFE='${env.WORKSPACE_CLEANUP_SAFE}')."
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

def normalizeWindowsPath(String rawPath) {
    if (rawPath == null) {
        return ''
    }
    def trimmed = rawPath.trim().replace('/', '\\')
    if (trimmed.isEmpty()) {
        return ''
    }
    def drivePrefix = ''
    def rest = trimmed
    if (trimmed.length() >= 2 && trimmed.substring(1, 2) == ':') {
        drivePrefix = trimmed.substring(0, 2).toUpperCase(java.util.Locale.ROOT)
        rest = trimmed.substring(2)
    }
    def parts = []
    for (part in rest.split('\\\\')) {
        if (part == null || part.isEmpty() || part == '.') {
            continue
        }
        if (part == '..') {
            if (!parts.isEmpty()) {
                parts.remove(parts.size() - 1)
            }
        } else {
            parts.add(part)
        }
    }
    if (!drivePrefix.isEmpty()) {
        return parts.isEmpty() ? drivePrefix : "${drivePrefix}\\${parts.join('\\')}"
    }
    return parts.join('\\')
}

def isSafeWorkspacePath(String rawWorkspace) {
    if (rawWorkspace == null) {
        return false
    }
    def rawTrimmed = rawWorkspace.trim()
    // Reject empty, UNC (\\server\share), and device namespace (\\?\, \\.\) paths before normalization
    if (rawTrimmed.length() < 3 || rawTrimmed.startsWith('\\\\') || rawTrimmed.startsWith('//')) {
        return false
    }
    def firstChar = rawTrimmed.substring(0, 1)
    boolean isAsciiDrive = (firstChar >= 'A' && firstChar <= 'Z') || (firstChar >= 'a' && firstChar <= 'z')
    def thirdChar = rawTrimmed.substring(2, 3)
    // Require exact ^[A-Za-z]:[\\/].* to reject drive-relative paths (e.g. D:temp, C:workspace) and relative paths
    if (!isAsciiDrive || rawTrimmed.substring(1, 2) != ':' || (thirdChar != '\\' && thirdChar != '/')) {
        return false
    }
    def normalized = normalizeWindowsPath(rawTrimmed)
    if (normalized.isEmpty()) {
        return false
    }
    // Reject bare drive roots (C:, D:, C:\, D:\)
    if (normalized.length() < 3 || normalized.substring(1, 2) != ':' || normalized.substring(2, 3) != '\\') {
        return false
    }
    def lowerWs = normalized.toLowerCase(java.util.Locale.ROOT)
    def lowerProject = 'd:\\campusfind'
    if (lowerWs == lowerProject || lowerWs.startsWith(lowerProject + '\\')) {
        return false
    }
    if (lowerProject.startsWith(lowerWs + '\\')) {
        return false
    }
    return true
}

def isWorkspaceNonAlias(String rawWorkspace) {
    if (!isSafeWorkspacePath(rawWorkspace)) {
        return false
    }
    def normalized = normalizeWindowsPath(rawWorkspace)
    withEnv(["WORKSPACE_CHECK_TARGET=${normalized}"]) {
        int rc = bat(
            returnStatus: true,
            script: '''
                @echo off
                powershell -NoProfile -NonInteractive -Command "$ErrorActionPreference = 'Stop'; $cur = $env:WORKSPACE_CHECK_TARGET; if ([string]::IsNullOrWhiteSpace($cur)) { exit 1 }; while ($cur -and ($cur.Length -gt 3)) { if (Test-Path -LiteralPath $cur) { $item = Get-Item -LiteralPath $cur -Force; if (($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) { Write-Error ('Reparse point detected at ' + $cur); exit 1 } }; $parent = Split-Path -Parent $cur; if ([string]::IsNullOrWhiteSpace($parent) -or ($parent -eq $cur)) { break }; $cur = $parent }; exit 0"
            '''
        )
        return rc == 0
    }
}
