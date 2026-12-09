@echo off
setlocal

set "ROOT=%~dp0.."
for %%I in ("%ROOT%") do set "ROOT=%%~fI"
call "%~dp0build.cmd"
if errorlevel 1 exit /b %ERRORLEVEL%

if not defined GRADE_REGISTRY_HOST set "GRADE_REGISTRY_HOST=localhost"
if not defined GRADE_REGISTRY_PORT set "GRADE_REGISTRY_PORT=1099"
if not defined GRADE_NOTIFIER_THREADS set "GRADE_NOTIFIER_THREADS=20"

java "-Dgrade.registry.host=%GRADE_REGISTRY_HOST%" "-Dgrade.registry.port=%GRADE_REGISTRY_PORT%" "-Dgrade.notifier.threads=%GRADE_NOTIFIER_THREADS%" -cp "%ROOT%\target\classes" ke.kyu.grade.server.GradeServer
exit /b %ERRORLEVEL%
