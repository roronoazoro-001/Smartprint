@echo off
setlocal
cd /d "%~dp0"

if exist "C:\Program Files\JetBrains\PyCharm 2026.1.2\jbr\bin\java.exe" (
    if "%JAVA_HOME%"=="" set "JAVA_HOME=C:\Program Files\JetBrains\PyCharm 2026.1.2\jbr"
)

set "MVN_CMD="
if exist "%LOCALAPPDATA%\maven\apache-maven-3.9.9\bin\mvn.cmd" (
    set "MVN_CMD=%LOCALAPPDATA%\maven\apache-maven-3.9.9\bin\mvn.cmd"
) else (
    where mvn >nul 2>&1
    if not errorlevel 1 set "MVN_CMD=mvn"
)

if "%MVN_CMD%"=="" (
    echo Maven was not found. Install Maven or open the project with the configured Maven environment.
    pause
    exit /b 1
)

set "MAVEN_OPTS=-Djava.net.preferIPv4Stack=true --enable-native-access=ALL-UNNAMED"
echo Launching SMARTPRINT - Smart Office Print Queue Manager...

call "%MVN_CMD%" -q exec:java
if errorlevel 1 (
    echo.
    echo SMARTPRINT exited with an error. Review the message above.
    pause
    exit /b 1
)

endlocal
