#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if command -v python3 >/dev/null 2>&1; then
  exec python3 ./iosgram_device_test.py "$@"
elif command -v python >/dev/null 2>&1; then
  exec python ./iosgram_device_test.py "$@"
else
  echo "Не найден Python 3. Установите python3 и повторите запуск." >&2
  exit 1
fi
