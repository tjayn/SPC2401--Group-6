@echo off
setlocal

set "ROOT=%~dp0.."
for %%I in ("%ROOT%") do set "ROOT=%%~fI"
pushd "%ROOT%"
if errorlevel 1 exit /b 1

call "%~dp0build.cmd"
if errorlevel 1 goto build_failed

java -cp "target\classes" ke.kyu.grade.evidence.EvidenceGenerator
set "RESULT=%ERRORLEVEL%"
popd
exit /b %RESULT%

:build_failed
set "RESULT=%ERRORLEVEL%"
popd
exit /b %RESULT%
