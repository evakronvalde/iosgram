# Проверка/восстановление: инструмент ничего не меняет в настройках телефона. Скрипт снимает наши adb forward
# и сверяет Private DNS с сохранённым при первом запуске значением.
Set-Location $PSScriptRoot
$py = if (Get-Command py -ErrorAction SilentlyContinue) { "py" } else { "python" }
if ($py -eq "py") { & py -3 iosgram_diag.py --mode restore } else { & python iosgram_diag.py --mode restore }
