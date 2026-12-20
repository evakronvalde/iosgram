@echo off
rem Автотесты комплекса без телефона: проверяют разбор данных, отчёт, безопасность.
chcp 65001 >nul
setlocal
cd /d "%~dp0.."
set PYTHONUTF8=1
set PYTHONPATH=%CD%
set "PY=python"
where py >nul 2>nul && set "PY=py -3"
%PY% -m iosgram_diag.cli selftest
echo.
pause
endlocal
