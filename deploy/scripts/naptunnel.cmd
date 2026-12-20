@echo off
setlocal

set "SCRIPT_DIR=%~dp0"
set "JAR_PATH="

if exist "%USERPROFILE%\.naptunnel\naptunnel-cli.jar" (
    set "JAR_PATH=%USERPROFILE%\.naptunnel\naptunnel-cli.jar"
) else if exist "%SCRIPT_DIR%naptunnel-cli.jar" (
    set "JAR_PATH=%SCRIPT_DIR%naptunnel-cli.jar"
) else if exist "%SCRIPT_DIR%..\..\tunnel-cli\target\naptunnel-cli.jar" (
    set "JAR_PATH=%SCRIPT_DIR%..\..\tunnel-cli\target\naptunnel-cli.jar"
) else (
    echo Error: naptunnel-cli.jar not found. Build with 'mvn package' or run install-cli.ps1. 1>&2
    exit /b 1
)

if defined JAVA_HOME (
    "%JAVA_HOME%\bin\java.exe" -jar "%JAR_PATH%" %*
) else (
    java -jar "%JAR_PATH%" %*
)
exit /b %ERRORLEVEL%
