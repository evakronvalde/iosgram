#!/usr/bin/env python3
"""Подключает диагностический комплект IosgramDiag к оверлею iOSgram.

Запуск: python3 tools/diag-kit/install.py [путь/к/репозиторию/iosgram]
"""
import pathlib
import shutil
import sys


def main() -> None:
    kit = pathlib.Path(__file__).resolve().parent
    root = pathlib.Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else kit.parents[1]
    ov = root / "overlay"
    rel = "TMessagesProj/src/main/java/org/telegram/ui/iosgram/"
    dst_dir = ov / "files" / rel
    dst_dir.mkdir(parents=True, exist_ok=True)

    lst = ov / "FILES.txt"
    entries = set(lst.read_text(encoding="utf-8").splitlines())
    add_lines = []
    for name in ("IosgramDiag.java", "IosgramDiagReceiver.java"):
        shutil.copy2(kit / "java" / name, dst_dir / name)
        entry = rel + name
        if entry not in entries:
            add_lines.append(entry)
    if add_lines:
        base = lst.read_text(encoding="utf-8").rstrip("\n")
        lst.write_text(base + "\n" + "\n".join(add_lines) + "\n", encoding="utf-8")

    shutil.copy2(kit / "diag_inject.py", ov / "diag_inject.py")

    apply_sh = root / "tools/apply_overlay.sh"
    sh = apply_sh.read_text(encoding="utf-8")
    if "diag_inject.py" not in sh:
        apply_sh.write_text(sh.rstrip("\n") + '\npython3 "$OV/diag_inject.py" "$REPO"\n', encoding="utf-8")

    print("Готово. Комплект IosgramDiag подключён к overlay/ и tools/apply_overlay.sh.")


if __name__ == "__main__":
    main()
