@echo off
chcp 65001 >nul
set PYTHONUTF8=1
python "%~dp0run_diag.py" %*
if errorlevel 1 pause
