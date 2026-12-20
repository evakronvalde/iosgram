@echo off
rem Проверка компьютера: Python, ADB, диск, Git. Ничего не меняет.
chcp 65001 >nul
setlocal
cd /d "%~dp0.."
set PYTHONUTF8=1
set PYTHONPATH=%CD%
set "PY=python"
where py >nul 2>nul && set "PY=py -3"
%PY% -m iosgram_diag.cli doctor
echo.
pause
endlocal
