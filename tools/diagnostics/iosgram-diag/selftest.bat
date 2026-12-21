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
echo [1/2] Проверяю пакет cryptography. Первая установка может занять 1-2 минуты...
%PY% -m pip install --user cryptography
if errorlevel 1 goto :pip_failed
echo.
echo [2/2] Запускаю самопроверку. Обычно это занимает 1-2 минуты; экран может временно не обновляться.
%PY% -u iosgram_diag.py --mode selftest
set "EXITCODE=%ERRORLEVEL%"
echo.
pause
exit /b %EXITCODE%

:pip_failed
echo.
echo Не удалось установить cryptography. Проверь подключение к интернету и повтори запуск.
echo Без этого пакета проверка MTProto работать не будет.
pause
exit /b 1

:no_python
echo Python не найден. Установи его с https://www.python.org/downloads/ и при установке включи Add python.exe to PATH.
pause
exit /b 1
