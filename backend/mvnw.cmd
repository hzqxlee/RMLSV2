@REM ----------------------------------------------------------------------------
@REM Apache Maven Wrapper startup batch script, version 3.3.2
@REM ----------------------------------------------------------------------------
@echo off
setlocal ENABLEDELAYEDEXPANSION

set ERROR_CODE=0

@REM set local scope for the variables with windows NT shell
if not "%OS%"=="Windows_NT" goto OldNT

@REM Decide how to startup depending on the version of windows
if "%OS%" == "Windows_NT" setlocal ENABLEDELAYEDEXPANSION

@REM Resolve Java from JAVA_HOME when available, otherwise fall back to PATH.
IF DEFINED JAVA_HOME (
    set "JAVA_HOME=%JAVA_HOME:"=%"
    set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
    IF NOT EXIST "!JAVA_EXE!" set "JAVA_EXE=java"
) ELSE (
    set "JAVA_EXE=java"
)

set "WRAPPER_JAR=%~dp0.mvn\wrapper\maven-wrapper.jar"
set "WRAPPER_LAUNCHER=org.apache.maven.wrapper.MavenWrapperMain"

"!JAVA_EXE!" -classpath "!WRAPPER_JAR!" "-Dmaven.multiModuleProjectDirectory=%~dp0." !WRAPPER_LAUNCHER! %*
if ERRORLEVEL 1 goto error
goto end

:error
set ERROR_CODE=1
echo Maven wrapper failed

:end
exit /b %ERROR_CODE%

:OldNT
echo OS not supported
exit /b 1
