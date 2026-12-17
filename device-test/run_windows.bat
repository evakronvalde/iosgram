@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

echo ========================================================
echo   iOSgram - запуск теста устройства (ADB / Wi-Fi)
echo ========================================================
echo.

where py >nul 2>nul
if %errorlevel%==0 (
    py -3 "%~dp0iosgram_device_test.py" %*
    goto :done
)

where python >nul 2>nul
if %errorlevel%==0 (
    python "%~dp0iosgram_device_test.py" %*
    goto :done
)

echo [ОШИБКА] Не найден Python 3!
echo Скачайте его с https://www.python.org/downloads/
echo При установке ОБЯЗАТЕЛЬНО поставьте галочку "Add python.exe to PATH".
echo.

:done
echo.
pause
