@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

set "PY="
where py >nul 2>nul
if not errorlevel 1 py -3 --version >nul 2>nul
if not errorlevel 1 set "PY=py -3"
if defined PY goto :python_found
where python >nul 2>nul
if not errorlevel 1 python --version >nul 2>nul
if not errorlevel 1 set "PY=python"
if not defined PY goto :no_python
:python_found
%PY% -u iosgram_diag.py --mode gh-test
set "EXITCODE=%ERRORLEVEL%"
pause
exit /b %EXITCODE%

:no_python
echo Python не найден. Установи его с https://www.python.org/downloads/ и при установке включи Add python.exe to PATH.
pause
exit /b 1
