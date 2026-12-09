#!/usr/bin/env python3
"""check_android_api.py — verifies that the Android/AndroidX members a Java file uses exist in the
pinned Telegram Android tree (which vendors its own Components/ImageLoader classes) so a patch cannot
reference an API of a different AndroidX version.

Usage:
  python3 tools/check_android_api.py --android-root /tmp/ref/android \
      --file overlay/files/.../IosgramProfileV2Surface.java

There is no Android SDK in the sandbox; this resolves what it can from the sources:
  * `org.telegram.*` classes and their static members via the class index (java_ast_check.py);
  * `ColorUtils`, `ContextCompat`, `View.*`, `Canvas.*` … against the vendored androidx copies if the
    tree ships them, else the check is reported as "unknown" (not an error).
"""
import argparse
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import java_ast_check as base


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--android-root", required=True)
    ap.add_argument("--file", action="append", default=[])
    args = ap.parse_args()
    if not args.file:
        ap.error("--file is required")
    index, by_simple, _ = base.build_index(args.android_root)
    problems = []
    for f in args.file:
        tree, _ = base.parse_file(f, [])
        if tree is None:
            print("%s: parse failed" % f)
            return 1
        base.check_members(f, tree, index, by_simple, problems)
    for p in problems:
        print("%s:%s: %s" % p)
    print("check_android_api: %d problem(s)" % len(problems))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
