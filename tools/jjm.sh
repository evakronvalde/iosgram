#!/usr/bin/env bash
# jjm.sh <rel path under org/telegram, e.g. ui/ThemeActivity.java> [--show] — method-level 33e-vs-ours delta for one file
python3 ~/tg-ios2android/tools/jj_sig.py ~/.cache/jadx33e_nc/sources ~/.cache/jadxours/sources "org/telegram/$1" $2 2>/dev/null
