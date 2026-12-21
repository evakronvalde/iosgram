@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0restore.ps1"
set "EXITCODE=%ERRORLEVEL%"
pause
exit /b %EXITCODE%
