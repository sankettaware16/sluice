@echo off
REM Sluice — Open Source Security Testing Suite
REM Launch script for Windows

setlocal

set "SLUICE_HOME=%~dp0.."

REM Find Java
if defined JAVA_HOME (
    set "JAVA=%JAVA_HOME%\bin\java.exe"
) else (
    set "JAVA=java"
)

REM Build classpath
set "CP=%SLUICE_HOME%\sluice-app\target\sluice-app-0.1.0-SNAPSHOT.jar;%SLUICE_HOME%\sluice-app\target\dependency\*"

"%JAVA%" -Xmx2g --add-opens java.desktop/javax.swing=ALL-UNNAMED -cp "%CP%" dev.sluice.app.Sluice %*

endlocal
