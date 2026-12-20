@echo off
rem Сопряжение по Wi-Fi (Android 11+): нужны адрес с экрана "Сопряжение по коду" и код.
chcp 65001 >nul
setlocal
cd /d "%~dp0.."
set PYTHONUTF8=1
set PYTHONPATH=%CD%
set "PY=python"
where py >nul 2>nul && set "PY=py -3"
echo На телефоне: Параметры разработчика -^> Беспроводная отладка -^> Сопряжение по коду.
echo.
echo 1. В окне "Сопряжение по коду" показан адрес с портом сопряжения и шестизначный код.
echo 2. В окне "Беспроводная отладка" показан адрес для подключения (обычно IP:5555).
echo.
set /p ADDR=Адрес сопряжения (пример 192.168.1.5:37123): 
set /p CODE=Код из шести цифр: 
set /p CONNECT=Адрес для подключения (пример 192.168.1.5:5555): 
%PY% -m iosgram_diag.cli pair --addr "%ADDR%" --code "%CODE%" --connect "%CONNECT%"
echo.
echo Если сопряжение прошло, укажите устройство в мастере настройки (start_gui.bat).
pause
endlocal
