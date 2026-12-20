@echo off
rem Графический интерфейс диагностического комплекса iOSGram.
chcp 65001 >nul
setlocal
cd /d "%~dp0.."
set PYTHONUTF8=1
set PYTHONPATH=%CD%
set "PY=python"
where py >nul 2>nul && set "PY=py -3"
%PY% -m iosgram_diag.cli gui
if errorlevel 1 (
  echo.
  echo Не удалось открыть графический интерфейс.
  echo Проверьте, что Python 3.10 или новее установлен и пункт "Add python.exe to PATH" был отмечен.
  echo Подробная инструкция: docs\УСТАНОВКА.md
  pause
)
endlocal
