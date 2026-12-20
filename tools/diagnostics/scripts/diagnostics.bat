@echo off
rem Единая точка входа диагностического комплекса iOSGram.
rem Без аргументов — меню на русском. С аргументами — обычные команды, например:
rem   diagnostics.bat run --profile сеть
rem   diagnostics.bat report --run work\runs\2026-12-20_12-00-00
chcp 65001 >nul
setlocal
cd /d "%~dp0.."
set PYTHONUTF8=1
set PYTHONPATH=%CD%
set "PY=python"
where py >nul 2>nul && set "PY=py -3"

if "%~1"=="" goto menu

%PY% -m iosgram_diag.cli %*
set "RC=%ERRORLEVEL%"
echo.
if not "%RC%"=="0" echo Код завершения: %RC%
pause
endlocal & exit /b %RC%

:menu
%PY% -m iosgram_diag.cli menu
set "RC=%ERRORLEVEL%"
if not "%RC%"=="0" (
  echo.
  echo Код завершения: %RC%
  pause
)
endlocal & exit /b %RC%
