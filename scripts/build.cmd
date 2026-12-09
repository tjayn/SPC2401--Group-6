@echo off
setlocal EnableDelayedExpansion

set "ROOT=%~dp0.."
for %%I in ("%ROOT%") do set "ROOT=%%~fI"
set "SOURCE_ROOT=%ROOT%\src\main\java"
set "CLASSES=%ROOT%\target\classes"
if not exist "%CLASSES%" mkdir "%CLASSES%"

set "SOURCES="
for /R "%SOURCE_ROOT%" %%F in (*.java) do set SOURCES=!SOURCES! "%%F"
if not defined SOURCES (
    echo No Java sources found under "%SOURCE_ROOT%".
    exit /b 1
)

javac --release 11 -d "%CLASSES%" %SOURCES%
exit /b %ERRORLEVEL%
