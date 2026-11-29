@echo off
setlocal
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
    echo Java 17 or newer is required. Check JAVA_HOME and PATH.
    pause
    exit /b 1
)
if not exist "target\cams-jdbc.jar" (
    call mvn -B -ntp package
    if errorlevel 1 (
        echo Build failed. Check JDK, Maven and network access.
        pause
        exit /b 1
    )
)
java -jar "target\cams-jdbc.jar" %*
set "cams_exit_code=%errorlevel%"
if "%~1"=="" pause
exit /b %cams_exit_code%
