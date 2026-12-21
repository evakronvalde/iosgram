#!/usr/bin/env bash
cd "$(dirname "$0")"; python3 -m pip install --user --quiet cryptography 2>/dev/null; python3 iosgram_diag.py "$@"
