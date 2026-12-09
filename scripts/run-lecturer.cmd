@echo off
setlocal

set "ROOT=%~dp0.."
for %%I in ("%ROOT%") do set "ROOT=%%~fI"
call "%~dp0build.cmd"
if errorlevel 1 exit /b %ERRORLEVEL%

if not defined GRADE_REGISTRY_HOST set "GRADE_REGISTRY_HOST=localhost"
if not defined GRADE_REGISTRY_PORT set "GRADE_REGISTRY_PORT=1099"

java "-Dgrade.registry.host=%GRADE_REGISTRY_HOST%" "-Dgrade.registry.port=%GRADE_REGISTRY_PORT%" -cp "%ROOT%\target\classes" ke.kyu.grade.client.LecturerClient %*
exit /b %ERRORLEVEL%
