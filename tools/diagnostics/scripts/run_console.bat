@echo off
rem Прогон диагностики в консоли (без графического интерфейса).
rem Аргументы можно передать как есть, например: run_console.bat run --profile сеть
chcp 65001 >nul
setlocal
cd /d "%~dp0.."
set PYTHONUTF8=1
set PYTHONPATH=%CD%
set "PY=python"
where py >nul 2>nul && set "PY=py -3"
if "%~1"=="" (
  %PY% -m iosgram_diag.cli run --open-report
) else (
  %PY% -m iosgram_diag.cli %*
)
if errorlevel 1 (
  echo.
  echo Прогон завершился с замечаниями. Подробности в отчёте и в папке work\runs.
  pause
)
endlocal
