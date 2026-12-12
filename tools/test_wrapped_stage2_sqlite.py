#!/usr/bin/env python3
"""Execute Wrapped v7 DDL and statically verify Store SQL against real SQLite."""
from pathlib import Path
import re
import sqlite3

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "overlay/files/TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramWrappedStore.java"
TEXT = SOURCE.read_text(encoding="utf-8")
STRING_RE = re.compile(r'"(?:\\.|[^"\\])*"', re.S)


def java_unquote(token: str) -> str:
    body = token[1:-1]
    # DDL/SQL literals are ASCII; handle Java escapes without corrupting source Unicode.
    body = re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), body)
    return bytes(body, "utf-8").decode("unicode_escape")


def on_create_statements() -> list[str]:
    body = TEXT.split("public void onCreate(SQLiteDatabase db) {", 1)[1].split("@Override", 1)[0]
    statements, current = [], ""
    for match in STRING_RE.finditer(body):
        literal = java_unquote(match.group(0))
        if re.match(r"^(CREATE|PRAGMA)\b", literal):
            if current:
                statements.append(current)
            current = literal
        else:
            current += literal
    if current:
        statements.append(current)
    assert len(statements) >= 40, f"too few DDL statements extracted: {len(statements)}"
    return statements


def call_argument(source: str, open_paren: int) -> str:
    depth, in_string, escaped = 0, False, False
    for i in range(open_paren + 1, len(source)):
        ch = source[i]
        if in_string:
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                in_string = False
            continue
        if ch == '"':
            in_string = True
        elif ch == "(":
            depth += 1
        elif ch == ")":
            if depth == 0:
                return source[open_paren + 1:i]
            depth -= 1
        elif ch == "," and depth == 0:
            return source[open_paren + 1:i]
    raise AssertionError("unterminated SQL call")


def static_store_queries() -> list[str]:
    queries = set()
    for match in re.finditer(r"\.(?:execSQL|rawQuery)\s*\(", TEXT):
        expression = call_argument(TEXT, match.end() - 1).strip()
        conditional = re.compile(r"\(\s*authoritativeFactsRebuild\s*\?\s*(" + STRING_RE.pattern + r")\s*:\s*(" + STRING_RE.pattern + r")\s*\)")
        variants = [expression]
        if conditional.search(expression):
            variants = [conditional.sub(lambda m, i=i: m.group(i + 1), expression) for i in (0, 1)]
        for variant in variants:
            residue = STRING_RE.sub("", variant)
            if re.search(r"[^\s+]", residue):
                continue
            tokens = STRING_RE.findall(variant)
            if tokens:
                sql = "".join(java_unquote(t) for t in tokens).strip()
                if re.match(r"^(SELECT|INSERT|UPDATE|DELETE|CREATE|ALTER|PRAGMA)\b", sql, re.I):
                    queries.add(sql)
    assert len(queries) >= 70, f"unexpectedly few static Store queries: {len(queries)}"
    return sorted(queries)


def explain_all(db: sqlite3.Connection, queries: list[str]) -> None:
    for sql in queries:
        if sql.startswith(("CREATE ", "ALTER ", "PRAGMA ")):
            continue
        count = len(re.findall(r"\?(?!\d)", sql))
        try:
            db.execute("EXPLAIN " + sql, [None] * count)
        except sqlite3.Error as exc:
            raise AssertionError(f"Store SQL does not match v7 schema: {exc}\n{sql}") from exc


def apply_on_create(db: sqlite3.Connection, ddl: list[str]) -> None:
    for sql in ddl:
        db.execute(sql)


def test_fresh_and_static_queries(ddl: list[str], queries: list[str]) -> None:
    db = sqlite3.connect(":memory:")
    apply_on_create(db, ddl)
    explain_all(db, queries)
    db.execute("INSERT INTO dialog_watermarks(year,dialog_id) VALUES(2026,42)")
    row = db.execute("SELECT facts_version,facts_offset_mid FROM dialog_watermarks").fetchone()
    assert row == (2, 0), row
    for table in ("daily_totals", "daily_peers", "peer_balance", "daily_emoji", "daily_stickers", "daily_words",
                  "daily_topics", "daily_artist_mentions", "daily_own_channels", "daily_fav_channels", "year_highlights",
                  "dialog_watermarks", "dialog_intervals", "pair_results", "pair_watermarks", "pair_phrase_stats",
                  "ai_manifests", "deck_manifests", "message_facts", "channel_post_facts", "channel_post_snapshots",
                  "dirty_ranges", "music_listen_sessions", "daily_track_listens"):
        assert db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", (table,)).fetchone(), table


def test_v6_upgrade(ddl: list[str], queries: list[str]) -> None:
    # Reconstruct v6 from its existing tables (all columns unchanged), removing only v7 additions.
    db = sqlite3.connect(":memory:")
    apply_on_create(db, ddl)
    db.execute("ALTER TABLE dialog_watermarks DROP COLUMN facts_offset_mid")
    db.execute("ALTER TABLE dialog_watermarks DROP COLUMN facts_version")
    for table in ("message_facts", "channel_post_facts", "channel_post_snapshots", "dialog_intervals", "dirty_ranges",
                  "reply_deltas", "peer_first_seen", "concept_facts", "phrase_candidates", "pair_phrase_stats",
                  "call_facts", "story_facts", "activity_events", "wrapped_settings"):
        db.execute("DROP TABLE " + table)
    db.execute("INSERT INTO dialog_watermarks VALUES(2026,42,0,900,1,1,1000)")
    db.execute("INSERT INTO daily_totals(day_key,year,msg_count) VALUES('2026-05-01',2026,321)")
    upgrade = TEXT.split("if (oldVersion < 7) {", 1)[1].split("onCreate(db);", 1)[0]
    for token in STRING_RE.findall(upgrade):
        sql = java_unquote(token)
        if sql.startswith(("ALTER ", "UPDATE ")):
            db.execute(sql)
    apply_on_create(db, ddl)
    assert db.execute("SELECT msg_count FROM daily_totals").fetchone() == (321,), "v6 aggregate lost"
    assert db.execute("SELECT max_mid,facts_version,facts_offset_mid FROM dialog_watermarks").fetchone() == (900, 1, 0)
    explain_all(db, queries)

def test_production_fact_and_playback_transactions(db: sqlite3.Connection) -> None:
    # Exact production message_facts INSERT shape: tombstones are not resurrected by REPLACE.
    db.execute("INSERT OR IGNORE INTO message_facts(dialog_id,mid,ts_utc,tz_offset_min,direction,peer_id,kind,"
               "char_count,word_count,reply_to_mid,thread_id,flags,edit_date,is_protected,fact_version,local_day,deleted) "
               "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,1,?,0)",
               (7, 10, 1767225600, 180, 1, 7, 1, 20, 4, 0, 0, 0, 0, 0, "2026-01-01"))
    db.execute("UPDATE message_facts SET deleted=1 WHERE dialog_id=? AND mid=?", (7, 10))
    db.execute("INSERT OR IGNORE INTO message_facts(dialog_id,mid,ts_utc,tz_offset_min,direction,peer_id,kind,"
               "char_count,word_count,reply_to_mid,thread_id,flags,edit_date,is_protected,fact_version,local_day,deleted) "
               "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,1,?,0)",
               (7, 10, 1767225600, 180, 1, 7, 1, 20, 4, 0, 0, 0, 0, 0, "2026-01-01"))
    assert db.execute("SELECT deleted FROM message_facts").fetchone() == (1,)

    # Exact two-step compatible qualified-play writer; replaying the same event adds zero deltas.
    session = "0:30000:1"
    for _ in range(2):
        listened_old = db.execute("SELECT listened_ms FROM music_listen_sessions WHERE session_id=?", (session,)).fetchone()
        old = listened_old[0] if listened_old else 0
        delta = max(0, 30_000 - old)
        play = 0 if listened_old else 1
        db.execute("INSERT OR IGNORE INTO music_listen_sessions(session_id,track_key,doc_id,title,artist,duration_sec,"
                   "playback_origin,qualified_at,updated_at,listened_ms,play_recorded,last_listen_day) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                   (session, "77|song|artist", 77, "Song", "Artist", 180, "PLAYER", 1000, 2000, 30_000, 1, "2026-01-01"))
        db.execute("INSERT OR IGNORE INTO daily_track_listens(day_key,year,track_key,doc_id,plays,listened_ms) VALUES(?,?,?,?,0,0)",
                   ("2026-01-01", 2026, "77|song|artist", 77))
        db.execute("UPDATE daily_track_listens SET plays=plays+?,listened_ms=listened_ms+? WHERE day_key=? AND track_key=?",
                   (play, delta, "2026-01-01", "77|song|artist"))
    assert db.execute("SELECT plays,listened_ms FROM daily_track_listens").fetchone() == (1, 30_000)

    # Snapshot keeps the observation closest to +24h and records actual age.
    for age, captured, views in ((87_000, 100, 10), (86_500, 200, 20), (86_700, 300, 30)):
        db.execute("INSERT OR IGNORE INTO channel_post_snapshots(dialog_id,mid,bucket,captured_at,age_sec,views,forwards,reactions,comments) "
                   "VALUES(?,?,?,?,?,?,?,?,?)", (-100, 5, "24h", captured, age, views, 1, 2, 3))
        db.execute("UPDATE channel_post_snapshots SET captured_at=?,age_sec=?,views=?,forwards=?,reactions=?,comments=? "
                   "WHERE dialog_id=? AND mid=? AND bucket=? AND ABS(age_sec-?)>ABS(?-?)",
                   (captured, age, views, 1, 2, 3, -100, 5, "24h", 86_400, age, 86_400))
    assert db.execute("SELECT captured_at,age_sec,views FROM channel_post_snapshots").fetchone() == (200, 86_500, 20)


if __name__ == "__main__":
    ddl_statements = on_create_statements()
    static_queries = static_store_queries()
    test_fresh_and_static_queries(ddl_statements, static_queries)
    test_v6_upgrade(ddl_statements, static_queries)
    fixture_db = sqlite3.connect(":memory:")
    apply_on_create(fixture_db, ddl_statements)
    test_production_fact_and_playback_transactions(fixture_db)
    print(f"Wrapped SQLite v7: OK ({len(ddl_statements)} DDL, {len(static_queries)} static Store queries, v6→v7 + fixtures)")
