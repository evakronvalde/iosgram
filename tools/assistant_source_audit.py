#!/usr/bin/env python3
"""Static source-tree & regex verification audit for the iOSgram Assistant module.

Runs locally (no JDK/Android SDK needed) and inside CI via tools/run_phase18_tests.sh.
"""

from __future__ import annotations

import os
import re
import sys
from pathlib import Path

PROJECT_DIR = Path(os.environ.get("IOSGRAM_PROJECT_DIR") or Path(__file__).resolve().parent.parent)
ANDROID_DIR = Path(os.environ.get("IOSGRAM_ANDROID_DIR") or os.environ.get("REPO") or "")
if ANDROID_DIR and (ANDROID_DIR / "TMessagesProj/src/main/java/org/telegram/ui/iosgram/assistant").is_dir():
    IOSGRAM_DIR = ANDROID_DIR / "TMessagesProj/src/main/java/org/telegram/ui/iosgram"
else:
    IOSGRAM_DIR = PROJECT_DIR / "overlay/files/TMessagesProj/src/main/java/org/telegram/ui/iosgram"
ASSISTANT_DIR = IOSGRAM_DIR / "assistant"

FAILURES: list[str] = []


def check(cond: bool, msg: str) -> None:
    if not cond:
        FAILURES.append(msg)


def read(p: Path) -> str:
    return p.read_text(encoding="utf-8")


def check_java_balance(path: Path) -> None:
    """Minimal Java lexer verifying balanced (), [], {} outside strings, chars, and comments."""
    src = read(path)
    stack: list[tuple[str, int]] = []
    pairs = {")": "(", "]": "[", "}": "{"}
    i = 0
    n = len(src)
    line = 1
    while i < n:
        c = src[i]
        nxt = src[i + 1] if i + 1 < n else ""
        if c == "\n":
            line += 1
            i += 1
        elif c == "/" and nxt == "/":
            i += 2
            while i < n and src[i] != "\n":
                i += 1
        elif c == "/" and nxt == "*":
            i += 2
            while i + 1 < n and not (src[i] == "*" and src[i + 1] == "/"):
                if src[i] == "\n":
                    line += 1
                i += 1
            i += 2
        elif c in ('"', "'"):
            q = c
            i += 1
            while i < n:
                ch = src[i]
                if ch == "\\":
                    i += 2
                    continue
                if ch == q:
                    i += 1
                    break
                if ch == "\n":
                    FAILURES.append(f"{path.name}:{line}: unterminated literal {q}")
                    return
                i += 1
        elif c in "([{":
            stack.append((c, line))
            i += 1
        elif c in ")]}":
            if not stack or stack[-1][0] != pairs[c]:
                FAILURES.append(f"{path.name}:{line}: unmatched '{c}'")
                return
            stack.pop()
            i += 1
        else:
            i += 1
    if stack:
        ch, ln = stack[-1]
        FAILURES.append(f"{path.name}:{ln}: unclosed '{ch}'")


def check_invariants() -> None:
    java_files = sorted(ASSISTANT_DIR.glob("*.java"))
    check(len(java_files) >= 30, f"expected >=30 assistant Java files, found {len(java_files)}")
    for jf in java_files:
        check_java_balance(jf)
        src = read(jf)
        check("getContentLengthLong(" not in src, f"{jf.name}: API 24 getContentLengthLong() breaks minSdk 23")
        check("msg_instant" not in src, f"{jf.name}: avoid tiny/missing drawable msg_instant")
        check("Utilities.globalQueue.postRunnable" not in src,
              f"{jf.name}: avoid stalling Utilities.globalQueue.postRunnable (use ASSISTANT_IO_QUEUE / LLM_POOL)")

    # F14: Keystore vault & internal mediaDir
    cfg = read(ASSISTANT_DIR / "IosgramAssistantConfig.java")
    check("IosgramAssistantVault.read" in cfg and "IosgramAssistantVault.write" in cfg,
          "F14: Config must store secrets via IosgramAssistantVault")
    check("getFilesDir(), \"iosgram_assistant\"" in cfg,
          "F14: Config.mediaDir() must use internal files dir")
    vault = read(ASSISTANT_DIR / "IosgramAssistantVault.java")
    check("AndroidKeyStore" in vault and "AES/GCM/NoPadding" in vault,
          "F14: Vault must use AndroidKeyStore AES/GCM/NoPadding")

    # F17: SQLite onUpgrade does not drop table & search escapes wildcards
    store = read(ASSISTANT_DIR / "IosgramAssistantStore.java")
    check("DROP TABLE" not in store, "F17: Store.onUpgrade must not DROP TABLE")
    check("ESCAPE '\\\\'" in store, "F17: Store.search must escape SQL LIKE wildcards")
    check("new java.io.File(m.mediaPath).getName()" in store,
          "F25: exportMarkdown must emit filename only, not absolute storage path")

    # F19: sendWidget uses official caption field and has no unverified Nov 13 2026 date
    widgets = read(ASSISTANT_DIR / "IosgramAssistantWidgets.java")
    guides = read(ASSISTANT_DIR / "IosgramAssistantGuides.java")
    v2 = read(ASSISTANT_DIR / "IosgramAssistantV2Actions.java")
    check('body.put("caption"' in widgets and 'body.put("title"' not in widgets,
          "F19: sendWidget must send 'caption' instead of unsupported 'title'")
    for name, txt in [("Widgets", widgets), ("Guides", guides), ("V2Actions", v2)]:
        check("13 ноября 2026" not in txt and "Nov 13" not in txt,
              f"F19: {name} still contains unverified Nov 13 2026 widget claim")

    # F21: Real token tracking & scoped prompt
    llm = read(ASSISTANT_DIR / "IosgramAssistantLlm.java")
    check("extractGeminiUsage" in llm and "prompt_tokens" in llm,
          "F21: Llm must record real API token usage")
    check("MAX_HISTORY_CHARS" in llm, "F21: Llm must enforce character/token history budget")
    check("buildScopedToolsSection" in llm, "F21: Llm must use scoped system prompt tools")
    cf_m = re.search(r"CallOutcome callCloudflare\(.*?\n    \}", llm, re.S)
    check(cf_m is not None and "postJsonCancellable(" in cf_m.group(0), "F08: callCloudflare must use postJsonCancellable")

    # F22: Friendly 400/413/500 & retry button
    check("code == 413" in llm and "code == 400" in llm and "code == 500" in llm,
          "F22: Llm.parseHttpError must handle 400, 413, and 500")
    eng = read(ASSISTANT_DIR / "IosgramAssistantEngine.java")
    check('"retry_ai"' in eng and 'case "retry_ai":' in v2,
          "F22: AI error card must offer Retry button wired to engine.retryLastAi()")

    # F23: Dynamic model catalog
    sheet = read(ASSISTANT_DIR / "IosgramAssistantSettingsSheet.java")
    check("IosgramAssistantModelCatalog.getModelsForUi" in sheet
          and "IosgramAssistantModelCatalog.fetchModelsAsync" in sheet,
          "F23: SettingsSheet must use IosgramAssistantModelCatalog and expose Refresh")

    # F25: Historical report marker & SendMessageParams wrapper
    rem = read(ASSISTANT_DIR / "IosgramAssistantReminders.java")
    check("buildScheduledSavedParams" in rem, "F25: Reminders must wrap 14-arg SendMessageParams.of")
    check("K_SCHED_KEYS" in rem, "F18: Reminders must deduplicate scheduled countdown milestones")
    hist = PROJECT_DIR / "reports/iosgram-assistant-bot-audit.md"
    if hist.is_file():
        check("[HISTORICAL]" in read(hist)[:200], "F25: old design doc must be marked [HISTORICAL]")

    # F26: Vosk SHA-256 + usable space + no API 24 getContentLengthLong
    vosk = IOSGRAM_DIR / "IosgramVoiceSpeech.java"
    check_java_balance(vosk)
    vsrc = read(vosk)
    check("30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498" in vsrc,
          "F26: missing Vosk EN SHA-256")
    check("961d5ff98a17f4aa6de69864d0aa71fa5bac682301d2b5d17a3f24c5c99a46d4" in vsrc,
          "F26: missing Vosk RU SHA-256")
    check("getUsableSpace()" in vsrc and "SHA-256" in vsrc,
          "F26: Vosk downloader must verify free space and SHA-256")
    check("getContentLengthLong(" not in vsrc,
          "F26: Vosk downloader must not call API 24 getContentLengthLong()")

    # F01 / F10: Dialog detach keeps active AI alive
    dlg = read(ASSISTANT_DIR / "IosgramAssistantDialog.java")
    detach_m = re.search(r"void detach\(ChatActivity chat\)\s*\{(.*?)\n        \}", dlg, re.S)
    check(detach_m is not None and "cancelActiveAi()" not in detach_m.group(1),
          "F10: Dialog.Session.detach must not cancel active AI generation")


def check_reminder_regexes() -> None:
    """Validate key RU/EN time/relative patterns against real-world edge phrases."""
    time_pat = re.compile(r"(?:(?:(?<!\w)(?:в|во|at)\s+)(\d{1,2})[:.](\d{2})|(?<!\d)(\d{1,2}):(\d{2})(?!\d))(?:\s*(am|pm))?", re.I | re.U)
    hour_pat = re.compile(r"(?<!\w)(?:в|at)\s+(\d{1,2})(?!\s*[:./-])(?:\s*(утра|дня|вечера|ночи|am|pm))?(?!\w)", re.I | re.U)
    date_num = re.compile(r"(?<!\d)(\d{1,2})[./-](\d{1,2})(?:[./-](\d{2,4}))?(?!\d)")

    # Must match time
    for s, exp in [
        ("напомни в 9:30 купить хлеб", ("9", "30")),
        ("встреча в 18.45", ("18", "45")),
        ("позвони 14:05", ("14", "05")),
        ("call at 7:15 pm", ("7", "15")),
        ("во 20:00", ("20", "00")),
    ]:
        m = time_pat.search(s)
        got = (m.group(1) or m.group(3), m.group(2) or m.group(4)) if m else None
        check(got == exp, f"TIME_PAT({s!r}) = {got}, expected {exp}")

    # Must NOT mistake prices/ratios for time
    for s in ["купить хлеб за 12.50", "версия 3.14", "поддержка 24/7", "слов 12.50", "скидка 50%"]:
        check(time_pat.search(s) is None, f"TIME_PAT falsely matched {s!r}")

    # Hour with Cyrillic day-part (regression: ASCII \b used to break 'утра')
    for s, exp_h, exp_p in [
        ("напомни в 10 утра", "10", "утра"),
        ("в 7 вечера", "7", "вечера"),
        ("в 3 дня", "3", "дня"),
        ("at 8 pm", "8", "pm"),
        ("в 21", "21", None),
    ]:
        m = hour_pat.search(s)
        check(m is not None and m.group(1) == exp_h and m.group(2) == exp_p,
              f"TIME_HOUR_PAT({s!r}) = {m.groups() if m else None}")

    # Must NOT match date or time as bare hour
    for s in ["в 18.45", "в 09:30", "в 5/3", "привет в 12.50"]:
        check(hour_pat.search(s) is None, f"TIME_HOUR_PAT falsely matched {s!r}")

    # Numeric date capture (calendar validity checked in AssistantVerificationTest.java)
    check(date_num.search("5.3 в 9:00").groups()[:2] == ("5", "3"), "DATE_NUM 5.3")
    check(date_num.search("31/12/2026").groups() == ("31", "12", "2026"), "DATE_NUM 31/12/2026")


def check_overlay_manifest_sync() -> None:
    files_txt = PROJECT_DIR / "overlay/FILES.txt"
    files_dir = PROJECT_DIR / "overlay/files"
    if files_txt.is_file() and files_dir.is_dir():
        listed = [ln.strip() for ln in read(files_txt).splitlines() if ln.strip()]
        actual = sorted(
            str(p.relative_to(files_dir)).replace("\\", "/")
            for p in files_dir.rglob("*")
            if p.is_file()
        )
        check(listed == actual, f"overlay/FILES.txt out of sync (listed={len(listed)}, actual={len(actual)})")


def main() -> int:
    check_invariants()
    check_reminder_regexes()
    check_overlay_manifest_sync()
    if FAILURES:
        for f in FAILURES:
            print(f"FAIL: {f}", file=sys.stderr)
        print(f"assistant_source_audit: {len(FAILURES)} failure(s).", file=sys.stderr)
        return 1
    print("assistant_source_audit: ALL checks PASSED.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
