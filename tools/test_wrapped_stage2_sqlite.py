#!/usr/bin/env python3
"""Execute Wrapped v7 DDL and statically verify Store SQL against real SQLite."""
from pathlib import Path
import hashlib
import json
import re
import sqlite3
import tempfile
from datetime import datetime, timedelta, timezone

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "overlay/files/TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramWrappedStore.java"
TEXT = SOURCE.read_text(encoding="utf-8")
V7_ADDED_TABLES = (
    "activity_events", "ai_manifests", "call_facts", "call_watermarks", "channel_post_facts",
    "channel_post_snapshots", "concept_facts", "daily_saved", "daily_track_listens", "deck_manifests",
    "dialog_intervals", "dirty_ranges", "message_facts", "music_listen_sessions", "pair_phrase_stats",
    "pair_results", "pair_watermarks", "peer_first_seen", "phrase_candidates", "reply_deltas",
    "story_facts", "story_watermarks", "visual_assets", "wrapped_settings",
    "account_time_policy", "local_reaction_facts", "reaction_scan_cursors",
)
# Canonical PRAGMA table_info shape of the real v6 onCreate at c4d0b48 (parent of 46b16d6).
V6_SHAPE_SHA256 = "4507a5e4ff2dd812063c5cdeb1729fa46260cec15cd7621082d7269d259a30f2"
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
        conditional = re.compile(r"\(\s*[^()?]+?\?\s*(" + STRING_RE.pattern + r")\s*:\s*(" + STRING_RE.pattern + r")\s*\)")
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
    assert len(queries) >= 230, f"unexpectedly few static Store queries: {len(queries)}"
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


ADDITIVE_V7_COLUMNS = (
    ("call_facts", "deleted", "INTEGER DEFAULT 0"),
    ("call_facts", "tz_offset_min", "INTEGER DEFAULT 0"),
    ("call_facts", "last_seen_scan", "INTEGER DEFAULT 0"),
    ("call_watermarks", "scan_id", "INTEGER DEFAULT 0"),
    ("message_facts", "last_seen_scan", "INTEGER DEFAULT 0"),
    ("channel_post_facts", "last_seen_scan", "INTEGER DEFAULT 0"),
    ("dialog_watermarks", "scan_id", "INTEGER DEFAULT 0"),
    ("story_facts", "deleted", "INTEGER DEFAULT 0"),
    ("story_facts", "tz_offset_min", "INTEGER DEFAULT 0"),
)


def apply_additive_v7_columns(db: sqlite3.Connection) -> None:
    # Exact ensureV7Schema contract: ALTER existing candidate tables before onCreate reaches indexes.
    for table, column, definition in ADDITIVE_V7_COLUMNS:
        columns = {row[1] for row in db.execute("PRAGMA table_info(" + table + ")")}
        if columns and column not in columns:
            db.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition)


def apply_on_create(db: sqlite3.Connection, ddl: list[str]) -> None:
    for sql in ddl:
        db.execute(sql)


def canonical_schema_shape(db: sqlite3.Connection) -> str:
    shape = {}
    names = db.execute("SELECT name FROM sqlite_master WHERE type='table' "
                       "AND name NOT LIKE 'sqlite_%' ORDER BY name").fetchall()
    for (table,) in names:
        shape[table] = [tuple(row[1:]) for row in db.execute("PRAGMA table_info(" + table + ")")]
    return json.dumps(shape, sort_keys=True, separators=(",", ":"))


def test_sync_generation_and_epoch_fences() -> None:
    fenced = (
        "markSavedYearRebuiltIfComplete", "syncOwnProfileMusic", "commitStoryArchivePage",
        "ensureCallTarget", "commitCallWatermark", "commitFactsMigration", "reconcileOwnChannel",
        "refreshTopPeerBalances", "commitLocalReactionPage", "commitDeltaAndWatermark",
    )
    for name in fenced:
        declaration = re.search(r"\n    private [^\n(]+\b" + re.escape(name) + r"\(", TEXT)
        assert declaration, name
        start = declaration.start()
        next_method = re.search(r"\n    (?:private|public) [^\n]+\(", TEXT[start + 1:])
        end = start + 1 + next_method.start() if next_method else len(TEXT)
        block = TEXT[start:end]
        assert "isSyncWriteAllowedLocked()" in block, f"{name} lacks in-lock sync fence"
        assert block.index("isSyncWriteAllowedLocked()") < block.index("db()"), f"{name} opens DB before fence"
    send = TEXT.split("private Object sendSync(TLObject req", 1)[1].split("private Object sendSyncWithRetry", 1)[0]
    assert "generation != ACCOUNT_GENERATIONS.get(account)" in send
    assert "permit == null || isSyncActive() ? box[0] : null" in send
    assert "l.onSyncFinished(year, added, completed, permit.epoch)" in TEXT
    assert "lastFinishedSyncEpoch" not in TEXT
    assert "activeSyncEpoch" not in TEXT and "activeSyncGeneration" not in TEXT
    assert "runningSyncPermit.compareAndSet(permit, null)" in TEXT
    assert "activeSyncPermit.get() == permit" in TEXT
    progress = TEXT.split("private void emitProgress(", 1)[1].split("private void emitFinished(", 1)[0]
    assert progress.index("synchronized (syncControlLock)") < progress.index("lastState = st;")
    finished = TEXT.split("private void emitFinished(", 1)[1].split("// ---- Date key helpers", 1)[0]
    assert finished.index("canPublishFinishedState(") < finished.index("lastState = st;")
    paused = TEXT.split("public void pauseSync()", 1)[1].split("private SyncPermit currentSyncPermit", 1)[0]
    assert paused.index("synchronized (syncControlLock)") < paused.index("lastState = paused;") < paused.index(
        "final int generation")
    timeout = TEXT.split("private void fenceSyncAfterWorkerTimeout()", 1)[1].split(
        "private boolean isSyncWriteAllowedState", 1)[0]
    assert "synchronized (syncControlLock)" in timeout and "isPermitCurrent(permit)" in timeout

    # Year sync and Duet admission/cancellation share one linearization lock; no caller may bypass the permit.
    start = TEXT.split("boolean authoritativeFacts, AtomicInteger outRunEpoch)", 1)[1].split(
        "private void syncOwnProfileMusic", 1)[0]
    assert start.index("synchronized (syncControlLock)") < start.index("cancelDuet();") < start.index(
        "runningSyncPermit.set(permit)")
    duet = TEXT.split("public boolean syncSharedCode(", 1)[1].split(
        "private SharedCodeRecord collectSharedCodeBlocking", 1)[0]
    assert "synchronized (syncControlLock)" in duet
    assert "canStartDuet(runningSyncPermit.get(), generation" in duet
    assert "public void seedFromLocalCacheBlocking" not in TEXT
    for ui_name in ("IosgramWrappedSheet.java", "IosgramWrappedPeriodSheet.java"):
        ui_text = (SOURCE.parent / ui_name).read_text(encoding="utf-8")
        assert "seedFromLocalCacheBlocking" not in ui_text, ui_name

    # A soft Story refresh cannot invent a resume cursor; every resumed tombstone walk keeps its prefix scan ID.
    story = TEXT.split("private void syncOwnStoriesArchive(", 1)[1].split(
        "private boolean commitStoryArchivePage", 1)[0]
    assert "storyResumeOffset(fullBackfill, wm.done, wm.offsetId, wm.scanId)" in story
    assert "storyWalkScanId(fullWalk, offset, wm.scanId" in story
    story_commit = TEXT.split("private boolean commitStoryArchivePage", 1)[1].split(
        "private boolean isStoryArchiveComplete", 1)[0]
    assert "storyWatermarkDone(done, authoritativeFullWalk)" in story_commit

    # Collector geometry must match ChatActivity.updateVisibleMessages(), including a partially collapsed top view.
    activity_patch = (ROOT / "overlay/patches/0034-wrapped-forward-activity.patch").read_text(encoding="utf-8")
    assert "+            final float clipTop = chatListViewPaddingTop - chatListViewPaddingVisibleOffset;" in activity_patch
    assert "iosgramStopWrappedActivityCollector();" in activity_patch
    assert "ApplicationLoader.mainInterfacePaused" in activity_patch
    assert "RecyclerView.SCROLL_STATE_IDLE" in activity_patch
    assert "!isThreadChat() && !searching" in activity_patch
    assert "!ChatObject.isMonoForum(currentChat)" in activity_patch
    coverage = TEXT.split("private ActivityCoverage loadActivityCoverageLocked", 1)[1].split(
        "// ---- Stage 2: opt-in transient", 1)[0]
    assert "AND observed_at*1000>=? ORDER BY observed_at ASC" in coverage
    assert "String.valueOf(out.collectorIntroducedAtMs)" in coverage
    assert "a.opens * 3L" not in coverage and "a.opens + a.impressions" in coverage

    atlas = (SOURCE.parent / "IosgramWrappedAtlasData.java").read_text(encoding="utf-8")
    assert "final boolean storyGap = !st.storyArchiveComplete;" in atlas
    assert "Calendar.getInstance(policyZone)" in atlas
    assert "f.allTime = st.year <= 0;" in atlas
    assert "fillWatermarkCounts(st, 0);" in TEXT
    watermark_counts = TEXT.split("private void fillWatermarkCounts", 1)[1].split(
        "private YearHighlight loadYearHighlight", 1)[0]
    assert "GROUP BY dialog_id" in watermark_counts
    assert "done_rows=total_rows" in watermark_counts
    assert "WHERE year = ? AND is_own_channel=0" in watermark_counts
    music_reader = TEXT.split("private IosgramWrappedMusic.MusicYearSummary loadMusicSummary", 1)[1].split(
        "private HashMap<String, String> collectUserKnownArtists", 1)[0]
    assert "allTimeDatedPlayerPlaysByDoc" in music_reader
    assert "WHERE source_type=? AND doc_id<>0 GROUP BY doc_id" in music_reader
    assert "RawMusicEvent.lifetimePlayerSnapshot" in music_reader
    assert "datedPlayerPlaysByDoc" not in music_reader
    assert "monthForUnixInYear(le.likedAt, targetYear, musicZone)" in music_reader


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
                  "dirty_ranges", "music_listen_sessions", "daily_track_listens", "daily_saved", "call_facts",
                  "call_watermarks", "story_facts", "story_watermarks"):
        assert db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", (table,)).fetchone(), table


def test_v6_upgrade(ddl: list[str], queries: list[str]) -> None:
    # Reconstruct v6 from its existing tables (all columns unchanged), removing only v7 additions.
    db = sqlite3.connect(":memory:")
    apply_on_create(db, ddl)
    db.execute("ALTER TABLE dialog_watermarks DROP COLUMN scan_id")
    db.execute("ALTER TABLE dialog_watermarks DROP COLUMN facts_offset_mid")
    db.execute("ALTER TABLE dialog_watermarks DROP COLUMN facts_version")
    for table in V7_ADDED_TABLES:
        db.execute("DROP TABLE " + table)
    assert len(V7_ADDED_TABLES) == 27
    assert db.execute("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'").fetchone() == (17,)
    assert hashlib.sha256(canonical_schema_shape(db).encode()).hexdigest() == V6_SHAPE_SHA256, (
        "reconstructed schema drifted from real v6 at c4d0b48")
    db.execute("INSERT INTO dialog_watermarks VALUES(2026,42,0,900,1,1,1000)")
    db.execute("INSERT INTO daily_totals(day_key,year,msg_count) VALUES('2026-05-01',2026,321)")
    upgrade = TEXT.split("if (oldVersion < 7) {", 1)[1].split("onCreate(db);", 1)[0]
    for token in STRING_RE.findall(upgrade):
        sql = java_unquote(token)
        if sql.startswith(("ALTER ", "UPDATE ")):
            db.execute(sql)
    apply_additive_v7_columns(db)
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



def upsert_call(db: sqlite3.Connection, row: tuple, authoritative: bool = False) -> None:
    dialog_id, mid, ts, day, direction, duration, video, reason = row
    offset = 180
    db.execute("INSERT OR IGNORE INTO call_facts(dialog_id,mid,ts_utc,day_key,direction,duration_sec,video,reason,"
               "tz_offset_min,collector_introduced_at,deleted) VALUES(?,?,?,?,?,?,?,?,?,?,0)",
               (*row, offset, 1000))
    db.execute("UPDATE call_facts SET ts_utc=?,day_key=?,direction=?,duration_sec=?,video=?,reason=?,tz_offset_min=?"
               + (",deleted=0" if authoritative else "") + " WHERE dialog_id=? AND mid=?",
               (ts, day, direction, duration, video, reason, offset, dialog_id, mid))


def upsert_story(db: sqlite3.Connection, item: tuple, scan_id: int) -> None:
    story_id, ts, day, kind, views, reactions, forwards, caption_chars, music, privacy, protected = item
    db.execute("INSERT OR IGNORE INTO story_facts(story_id,ts_utc,day_key,kind,views,reactions,forwards,caption_chars,"
               "music_key,privacy,is_archived,is_protected,tz_offset_min,collector_introduced_at,updated_at,deleted) "
               "VALUES(?,?,?,?,?,?,?,?,?,?,1,?,?,?,?,0)", (*item, 180, 1000, scan_id))
    db.execute("UPDATE story_facts SET ts_utc=?,day_key=?,kind=?,views=?,reactions=?,forwards=?,caption_chars=?,"
               "music_key=?,privacy=?,is_archived=1,is_protected=?,tz_offset_min=?,updated_at=?,deleted=0 WHERE story_id=?",
               (*item[1:], 180, scan_id, story_id))


def test_candidate_v7_additive_upgrade(ddl: list[str], queries: list[str]) -> None:
    # The first Stage 2 candidate already had user_version=7 without these additive columns/tables.
    db = sqlite3.connect(":memory:")
    apply_on_create(db, ddl)
    db.execute("INSERT INTO call_facts(dialog_id,mid,ts_utc,day_key,direction,collector_introduced_at) "
               "VALUES(7,1,100,'2026-01-01',1,50)")
    db.execute("INSERT INTO story_facts(story_id,ts_utc,day_key,kind,collector_introduced_at,updated_at) "
               "VALUES(9,100,'2026-01-01',1,50,60)")
    db.execute("DROP INDEX idx_calls_day")
    db.execute("DROP INDEX idx_stories_day")
    for table, column, _definition in ADDITIVE_V7_COLUMNS:
        if table in ("call_watermarks", "dialog_watermarks", "message_facts", "channel_post_facts",
                     "call_facts", "story_facts"):
            db.execute("ALTER TABLE " + table + " DROP COLUMN " + column)
    for table in ("daily_saved", "call_watermarks", "story_watermarks",
                  "account_time_policy", "local_reaction_facts", "reaction_scan_cursors"):
        db.execute("DROP TABLE " + table)
    apply_additive_v7_columns(db)
    apply_on_create(db, ddl)
    for table in ("call_facts", "story_facts"):
        assert db.execute("SELECT deleted,tz_offset_min FROM " + table).fetchone() == (0, 0)
    assert db.execute("SELECT COUNT(*) FROM account_time_policy").fetchone() == (0,)
    explain_all(db, queries)


def test_saved_separation_backup_rebuild_and_readers(db_path: Path) -> None:
    db = sqlite3.connect(str(db_path))
    db.execute("PRAGMA journal_mode=WAL")
    apply_on_create(db, on_create_statements())
    # Legacy day = 100 genuine DMs + 221 Saved items. Subtracting Saved peers cannot recover words/hours/streaks.
    db.execute("INSERT INTO daily_totals(day_key,year,msg_count,words,hours_csv) VALUES('2026-05-01',2026,321,900,'0,0,0,0,0,0,0,0,321,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0')")
    db.execute("INSERT INTO daily_totals(day_key,year,msg_count) VALUES('2025-05-01',2025,50)")
    db.execute("INSERT INTO daily_peers(day_key,year,dialog_id,is_group,msg_count) VALUES('2026-05-01',2026,99,0,221)")
    db.execute("INSERT INTO daily_peers(day_key,year,dialog_id,is_group,msg_count) VALUES('2026-05-01',2026,42,0,100)")
    db.execute("INSERT INTO daily_peers(day_key,year,dialog_id,is_group,msg_count) VALUES('2025-05-01',2025,42,0,50)")
    for year, dialog, own in ((2026, 99, 0), (2026, 42, 0), (2026, -100, 1), (2025, 42, 0)):
        db.execute("INSERT INTO dialog_watermarks(year,dialog_id,is_own_channel,max_mid,min_mid,backfill_done,facts_version) "
                   "VALUES(?,?,?,500,1,1,2)", (year, dialog, own))
    db.execute("INSERT INTO message_facts(dialog_id,mid,ts_utc,tz_offset_min,direction,peer_id,kind,local_day,deleted) "
               "VALUES(42,10,100,180,1,42,1,'2026-05-01',1)")
    db.execute("INSERT INTO music_listen_sessions(session_id,track_key,playback_origin,qualified_at,updated_at,listened_ms,play_recorded) "
               "VALUES('s1','track','PLAYER',1000,1000,30000,1)")
    db.execute("INSERT INTO daily_track_listens(day_key,year,track_key,plays,listened_ms) VALUES('2026-05-01',2026,'track',1,30000)")
    for source in (1, 4):
        db.execute("INSERT INTO daily_music(day_key,year,source_type,track_key,cnt) VALUES('2026-05-01',2026,?,'track',1)", (source,))
    db.commit()
    assert db.execute("SELECT 1 FROM daily_peers WHERE dialog_id=99").fetchone(), "fixture must be contaminated"

    # Same consistency contract as copySQLiteBackup: flush WAL before copying the main file, then verify bytes/hash.
    db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    raw = db_path.read_bytes()
    assert raw[:16] == b"SQLite format 3\x00"
    backup = Path(str(db_path) + ".pre-saved-v7.bak")
    backup.write_bytes(raw)
    assert hashlib.sha256(backup.read_bytes()).hexdigest() == hashlib.sha256(raw).hexdigest()

    years = [2026]
    derived = ("daily_totals", "daily_saved", "daily_peers", "peer_balance", "daily_emoji", "daily_stickers",
               "daily_words", "daily_topics", "daily_artist_mentions", "profile_music_cache", "daily_own_channels",
               "daily_fav_channels", "year_highlights", "dialog_watermarks", "dialog_intervals", "pair_results",
               "pair_watermarks", "pair_phrase_stats", "call_watermarks")
    with db:
        for year in years:
            for table in derived:
                db.execute("DELETE FROM " + table + " WHERE year=?", (year,))
            db.execute("DELETE FROM daily_music WHERE year=? AND source_type<>?", (year, 1))
            db.execute("DELETE FROM concept_facts WHERE day_key LIKE ?", (f"{year}-%",))
            db.execute("DELETE FROM call_facts WHERE day_key LIKE ?", (f"{year}-%",))
        db.execute("INSERT OR REPLACE INTO sync_meta(k,v) VALUES('saved_separation_v1','rebuilding')")
        db.execute("INSERT OR REPLACE INTO sync_meta(k,v) VALUES('saved_rebuild_pending','2026')")
    assert db.execute("SELECT msg_count FROM daily_totals WHERE year=2025").fetchone() == (50,)
    assert db.execute("SELECT COUNT(*) FROM daily_totals WHERE year=2026").fetchone() == (0,)
    assert db.execute("SELECT deleted FROM message_facts WHERE dialog_id=42 AND mid=10").fetchone() == (1,)
    assert db.execute("SELECT listened_ms FROM music_listen_sessions WHERE session_id='s1'").fetchone() == (30_000,)
    assert db.execute("SELECT plays,listened_ms FROM daily_track_listens").fetchone() == (1, 30_000)
    assert db.execute("SELECT source_type FROM daily_music").fetchall() == [(1,)]

    # Resumable authoritative rebuild writes separate streams with the exact production Saved UPSERT shape.
    with db:
        db.execute("INSERT OR IGNORE INTO daily_saved(day_key,year,item_count,forwards_count,media_count,chars,words) "
                   "VALUES(?,?,0,0,0,0,0)", ("2026-05-01", 2026))
        db.execute("UPDATE daily_saved SET item_count=item_count+?,forwards_count=forwards_count+?,"
                   "media_count=media_count+?,chars=chars+?,words=words+? WHERE day_key=?",
                   (221, 200, 9, 1200, 210, "2026-05-01"))
        db.execute("INSERT INTO daily_totals(day_key,year,msg_count,words) VALUES('2026-05-01',2026,100,400)")
        db.execute("INSERT INTO daily_peers(day_key,year,dialog_id,is_group,msg_count) VALUES('2026-05-01',2026,42,0,100)")
        for dialog, own in ((99, 0), (42, 0), (-100, 1)):
            db.execute("INSERT INTO dialog_watermarks(year,dialog_id,is_own_channel,max_mid,min_mid,backfill_done,facts_version) "
                       "VALUES(2026,?,?,500,1,1,2)", (dialog, own))
    assert db.execute("SELECT SUM(msg_count) FROM daily_totals WHERE year=2026").fetchone() == (100,)
    assert db.execute("SELECT item_count,forwards_count,media_count FROM daily_saved").fetchone() == (221, 200, 9)
    assert db.execute("SELECT COUNT(*) FROM daily_peers WHERE dialog_id=99").fetchone() == (0,)
    coverage = db.execute("SELECT COUNT(*),COALESCE(SUM(CASE WHEN backfill_done=1 AND facts_version>=2 THEN 1 ELSE 0 END),0) "
                          "FROM dialog_watermarks WHERE year=? AND is_own_channel=0 AND dialog_id<>?", (2026, 99)).fetchone()
    assert coverage == (1, 1), coverage
    for year, dialog, done, version in ((2025, 77, 0, 2), (2024, 88, 1, 1)):
        db.execute("INSERT INTO dialog_watermarks(year,dialog_id,is_own_channel,max_mid,min_mid,backfill_done,facts_version) "
                   "VALUES(?,?,0,500,1,?,?)", (year, dialog, done, version))
    all_time_coverage_sql = (
        "SELECT COUNT(*),COALESCE(SUM(CASE WHEN done_rows=total_rows THEN 1 ELSE 0 END),0) FROM ("
        "SELECT dialog_id,COUNT(*) AS total_rows,"
        "SUM(CASE WHEN backfill_done=1 AND facts_version>=2 THEN 1 ELSE 0 END) AS done_rows "
        "FROM dialog_watermarks WHERE is_own_channel=0 AND dialog_id<>? GROUP BY dialog_id)")
    all_time_coverage = db.execute(all_time_coverage_sql, (99,)).fetchone()
    assert all_time_coverage == (3, 1), all_time_coverage
    db.execute("UPDATE dialog_watermarks SET backfill_done=1 WHERE year=2025 AND dialog_id=77")
    db.execute("UPDATE dialog_watermarks SET facts_version=2 WHERE year=2024 AND dialog_id=88")
    assert db.execute(all_time_coverage_sql, (99,)).fetchone() == (3, 3)
    for day, year, plays in (("2025-03-01", 2025, 4), ("2026-03-01", 2026, 2)):
        db.execute("INSERT INTO daily_music(day_key,year,source_type,track_key,doc_id,cnt) VALUES(?,?,1,'lifetime-doc',77,?)",
                   (day, year, plays))
    dated_all_years = db.execute("SELECT SUM(cnt) FROM daily_music WHERE source_type=? AND doc_id<>0 GROUP BY doc_id",
                                 (1,)).fetchone()[0]
    assert 10 - dated_all_years == 4, "lifetime residual must subtract past-year as well as current-year dated plays"
    years_out = db.execute(
        "SELECT DISTINCT year FROM daily_totals WHERE msg_count > 0 AND year > 2012 "
        "UNION SELECT DISTINCT year FROM daily_own_channels WHERE post_count > 0 AND year > 2012 "
        "UNION SELECT DISTINCT year FROM daily_saved WHERE item_count > 0 AND year > 2012 "
        "UNION SELECT DISTINCT CAST(substr(day_key,1,4) AS INTEGER) FROM call_facts WHERE deleted=0 "
        "UNION SELECT DISTINCT CAST(substr(day_key,1,4) AS INTEGER) FROM story_facts WHERE deleted=0 ORDER BY 1 DESC").fetchall()
    assert years_out == [(2026,), (2025,)], years_out
    db.close()
    rollback = sqlite3.connect(str(backup))
    assert rollback.execute("SELECT msg_count FROM daily_totals WHERE day_key='2026-05-01'").fetchone() == (321,)
    assert rollback.execute("SELECT msg_count FROM daily_peers WHERE dialog_id=99").fetchone() == (221,)
    rollback.close()


def test_call_and_story_tombstones_and_coverage() -> None:
    db = sqlite3.connect(":memory:")
    apply_on_create(db, on_create_statements())
    rows = [
        (7, 1, 100, "2026-01-01", 0, 0, 0, "missed"),
        (7, 2, 200, "2026-01-02", 1, 1200, 1, "hangup"),
        (8, 3, 300, "2026-01-03", 0, 90, 0, "hangup"),
        (8, 4, 400, "2026-01-04", 1, 9999, 0, "disconnect"),
    ]
    for row in rows:
        upsert_call(db, row)
    db.execute("UPDATE call_facts SET deleted=1 WHERE dialog_id=8 AND mid=4")
    upsert_call(db, (8, 4, 400, "2026-01-04", 1, 10_000, 0, "disconnect"), authoritative=False)
    assert db.execute("SELECT deleted FROM call_facts WHERE dialog_id=8 AND mid=4").fetchone() == (1,)
    aggregate = db.execute("SELECT COALESCE(SUM(CASE WHEN duration_sec>0 THEN 1 ELSE 0 END),0),"
                           "COALESCE(SUM(CASE WHEN duration_sec=0 AND reason IN ('missed','busy') THEN 1 ELSE 0 END),0),"
                           "COALESCE(SUM(CASE WHEN duration_sec>0 AND video=1 THEN 1 ELSE 0 END),0),"
                           "COALESCE(SUM(duration_sec),0),COALESCE(MAX(duration_sec),0) FROM call_facts "
                           "WHERE deleted=0 AND day_key>=? AND day_key<=?", ("2026-01-01", "2026-12-31")).fetchone()
    assert aggregate == (2, 1, 1, 1290, 1200), aggregate
    upsert_call(db, (8, 4, 400, "2026-01-04", 1, 30, 0, "disconnect"), authoritative=True)
    assert db.execute("SELECT deleted,duration_sec FROM call_facts WHERE dialog_id=8 AND mid=4").fetchone() == (0, 30)

    # Interrupted archive walk: no absent-ID deletion until the same scan reaches its lower bound.
    old = [
        (1, 100, "2026-02-01", 1, 10, 1, 0, 0, "", "public", 0),
        (2, 200, "2026-02-02", 2, 20, 2, 1, 0, "", "contacts", 0),
        (3, 300, "2026-02-03", 1, 30, 3, 0, 0, "", "public", 0),
        (9, 100, "2025-02-01", 1, 99, 0, 0, 0, "", "public", 0),
    ]
    for item in old:
        upsert_story(db, item, 1000)
    upsert_story(db, (3, 300, "2026-02-03", 1, 35, 4, 0, 0, "", "public", 0), 5000)
    assert db.execute("SELECT deleted FROM story_facts WHERE story_id=1").fetchone() == (0,)
    upsert_story(db, (2, 200, "2026-02-02", 2, 25, 3, 1, 0, "", "contacts", 0), 5000)
    db.execute("UPDATE story_facts SET deleted=1,updated_at=? WHERE is_archived=1 AND deleted=0 "
               "AND day_key>=? AND day_key<=? AND updated_at<?", (5100, "2026-01-01", "2026-12-31", 5000))
    assert db.execute("SELECT deleted FROM story_facts WHERE story_id=1").fetchone() == (1,)
    assert db.execute("SELECT deleted FROM story_facts WHERE story_id=3").fetchone() == (0,), \
        "resumed suffix tombstone must preserve the newest prefix from the same scan"
    assert db.execute("SELECT deleted FROM story_facts WHERE story_id=9").fetchone() == (0,), "other year must survive"
    # Soft newest-page refresh is never authoritative for unseen older IDs.
    upsert_story(db, (2, 200, "2026-02-02", 2, 28, 3, 1, 0, "", "contacts", 0), 6000)
    assert db.execute("SELECT deleted,views FROM story_facts WHERE story_id=3").fetchone() == (0, 35)
    # Protected media keeps only aggregate metadata and a stable music reference, never caption text/media blobs.
    upsert_story(db, (4, 400, "2026-02-04", 2, 40, 5, 2, 0, "doc:77", "close_friends", 1), 6000)
    columns = {r[1] for r in db.execute("PRAGMA table_info(story_facts)")}
    assert "caption" not in columns and "media" not in columns and "caption_chars" in columns
    stories = db.execute("SELECT COUNT(*),COALESCE(SUM(views),0),"
                         "COALESCE(SUM(CASE WHEN kind=1 THEN 1 ELSE 0 END),0),"
                         "COALESCE(SUM(CASE WHEN kind=2 THEN 1 ELSE 0 END),0),"
                         "COALESCE(SUM(CASE WHEN music_key<>'' THEN 1 ELSE 0 END),0) FROM story_facts "
                         "WHERE deleted=0 AND is_archived=1 AND day_key>=? AND day_key<=?",
                         ("2026-01-01", "2026-12-31")).fetchone()
    assert stories == (3, 103, 1, 2, 1), stories
    db.execute("INSERT INTO story_watermarks(year,offset_id,backfill_done) VALUES(2026,91,1)")
    done, offset = db.execute("SELECT backfill_done,offset_id FROM story_watermarks WHERE year=2026").fetchone()
    assert (done, offset) == (1, 91) and not (done == 1 and offset == 0), "done=1 cannot hide interrupted Story offset"


def test_forward_only_activity_coverage_and_wipe() -> None:
    db = sqlite3.connect(":memory:")
    apply_on_create(db, on_create_statements())
    zone = timezone(timedelta(hours=3))
    start = int(datetime(2026, 1, 1, tzinfo=zone).timestamp())
    end = int(datetime(2026, 12, 31, 23, 59, 59, tzinfo=zone).timestamp())
    introduced_dt = datetime(2026, 3, 1, 12, tzinfo=zone)
    introduced_ms = int(introduced_dt.timestamp() * 1000)
    db.execute("INSERT INTO sync_meta(k,v) VALUES('activity_collector_introduced_ms',?)", (str(introduced_ms),))

    def commit(event_type: str, channel: int, post: int, observed: int, introduced: int = introduced_ms) -> bool:
        window = 60 if event_type == "channel_open" else 600
        duplicate = db.execute(
            "SELECT 1 FROM activity_events WHERE event_type=? AND channel_id=? AND post_id=? "
            "AND observed_at>=? AND observed_at<=? LIMIT 1",
            (event_type, channel, post if event_type == "post_impression" else 0,
             max(0, observed - window), observed + window)).fetchone()
        if duplicate:
            return False
        db.execute("INSERT INTO activity_events(event_type,channel_id,post_id,observed_at,source,collector_introduced_at) "
                   "VALUES(?,?,?,?,?,?)", (event_type, channel, post if event_type == "post_impression" else 0,
                                           observed, "chat_foreground_v1", introduced))
        return True

    # A pre-collector/cache row cannot acquire a legitimate observation date by carrying the new collector tag.
    pre_ts = int(datetime(2026, 2, 15, 12, tzinfo=zone).timestamp())
    db.execute("INSERT INTO activity_events(event_type,channel_id,post_id,observed_at,source,collector_introduced_at) "
               "VALUES('channel_open',100,0,?,'chat_foreground_v1',?)", (pre_ts, introduced_ms))
    # Even a forged older per-row tag cannot move an event behind the account-wide collector introduction date.
    db.execute("INSERT INTO activity_events(event_type,channel_id,post_id,observed_at,source,collector_introduced_at) "
               "VALUES('channel_open',999,0,?,'chat_foreground_v1',?)", (pre_ts, pre_ts * 1000))
    # Fourteen distinct observed days and >20 real events meet the separate forward-only threshold.
    for day in range(14):
        ts = int((introduced_dt + timedelta(days=day)).timestamp())
        assert commit("channel_open", 100 + day % 2, 0, ts)
        assert commit("post_impression", 100 + day % 2, day + 1, ts + 2)
    duplicate_ts = int(introduced_dt.timestamp())
    assert not commit("channel_open", 100, 0, duplicate_ts + 30)
    assert not commit("post_impression", 100, 1, duplicate_ts + 120)
    assert commit("post_impression", 100, 1, duplicate_ts + 603)
    rows = db.execute("SELECT event_type,channel_id,observed_at FROM activity_events "
                      "WHERE observed_at>=? AND observed_at<=? AND observed_at*1000>=collector_introduced_at "
                      "AND observed_at*1000>=? ORDER BY observed_at ASC LIMIT ?",
                      (start, end, introduced_ms, 200001)).fetchall()
    assert all(r[1] != 999 for r in rows), "global collector date must fence forged per-row tags"
    days = {datetime.fromtimestamp(r[2], zone).strftime("%Y-%m-%d") for r in rows}
    opens = sum(r[0] == "channel_open" for r in rows)
    impressions = sum(r[0] == "post_impression" for r in rows)
    assert (len(days), opens, impressions) == (14, 14, 15), (len(days), opens, impressions)
    assert len(days) >= 14 and opens + impressions >= 20

    other_year = int(datetime(2025, 12, 30, 12, tzinfo=zone).timestamp())
    db.execute("INSERT INTO activity_events(event_type,channel_id,post_id,observed_at,source,collector_introduced_at) "
               "VALUES('channel_open',100,0,?,'chat_foreground_v1',?)", (other_year, introduced_ms - 90 * 86_400_000))
    db.execute("DELETE FROM activity_events WHERE observed_at>=? AND observed_at<=?", (start, end))
    assert db.execute("SELECT COUNT(*) FROM activity_events WHERE observed_at BETWEEN ? AND ?", (start, end)).fetchone() == (0,)
    assert db.execute("SELECT observed_at FROM activity_events").fetchall() == [(other_year,)]


def test_authoritative_message_call_and_channel_walks() -> None:
    db = sqlite3.connect(":memory:")
    apply_on_create(db, on_create_statements())

    def message(dialog, mid, day, scan, deleted=0):
        ts = 1767225600 + mid * 60
        db.execute("INSERT OR IGNORE INTO message_facts(dialog_id,mid,ts_utc,tz_offset_min,direction,peer_id,kind,"
                   "char_count,word_count,reply_to_mid,thread_id,flags,edit_date,is_protected,fact_version,local_day,last_seen_scan,deleted) "
                   "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,1,?,?,?)",
                   (dialog, mid, ts, 180, 1, dialog, 1, 20, 4, 0, 0, 0, 0, 0, day, scan, deleted))
        db.execute("UPDATE message_facts SET ts_utc=?,tz_offset_min=?,direction=?,peer_id=?,kind=?,char_count=?,word_count=?,"
                   "reply_to_mid=?,thread_id=?,flags=?,edit_date=?,is_protected=?,local_day=?,"
                   "last_seen_scan=CASE WHEN ?>0 THEN ? ELSE last_seen_scan END"
                   + (",deleted=0" if scan > 0 else "") + " WHERE dialog_id=? AND mid=?",
                   (ts, 180, 1, dialog, 1, 20, 4, 0, 0, 0, 0, 0, day, scan, scan, dialog, mid))

    def message_commit(dialog, max_mid, done, scan, top_message=500):
        with db:
            db.execute("INSERT OR IGNORE INTO dialog_watermarks(year,dialog_id,is_own_channel,max_mid,min_mid,backfill_done,facts_version) "
                       "VALUES(2026,?,0,1,1,0,2)", (dialog,))
            db.execute("UPDATE dialog_watermarks SET max_mid=MAX(max_mid,?),min_mid=?,backfill_done=MAX(backfill_done,?),"
                       "scan_id=CASE WHEN ?!=0 THEN 0 WHEN ?>0 THEN ? ELSE scan_id END,last_sync_ts=1 WHERE year=2026 AND dialog_id=?",
                       (max_mid, 1 if done else max_mid, int(done), int(done), scan, scan, dialog))
            if done and scan > 0:
                covered_max = 2**31 - 1 if top_message <= 0 else max(1, max_mid)
                db.execute("UPDATE message_facts SET deleted=1 WHERE dialog_id=? "
                           "AND local_day>='2026-01-01' AND local_day<='2026-12-31' "
                           "AND mid BETWEEN 1 AND ? AND last_seen_scan<>?", (dialog, covered_max, scan))

    # Old authoritative snapshot: 10 was deleted remotely, 20 survives, 30 had a stale local tombstone.
    for mid, deleted in ((10, 0), (20, 0), (30, 1)):
        message(42, mid, "2026-01-02", 100, deleted)
    message(42, 40, "2025-12-31", 100)
    message(99, 10, "2026-01-02", 100)
    message(42, 20, "2026-01-02", 500)
    message_commit(42, 400, False, 500)
    assert db.execute("SELECT deleted FROM message_facts WHERE dialog_id=42 AND mid=10").fetchone() == (0,), \
        "partial scan must not tombstone unseen IDs"
    # A live handler can append above the walk anchor before its terminal page commits.
    message(42, 600, "2026-01-03", 0)
    message(42, 20, "2026-01-02", 500)
    message(42, 30, "2026-01-02", 500)
    message_commit(42, 500, True, 500)
    states = {r[0]: r[1] for r in db.execute("SELECT mid,deleted FROM message_facts WHERE dialog_id=42")}
    assert states == {10: 1, 20: 0, 30: 0, 40: 0, 600: 0}, states
    assert db.execute("SELECT deleted FROM message_facts WHERE dialog_id=99 AND mid=10").fetchone() == (0,)
    assert db.execute("SELECT scan_id,backfill_done FROM dialog_watermarks WHERE dialog_id=42").fetchone() == (0, 1)
    # A fully empty server dialog is proof that all old in-year facts are gone.
    message(43, 70, "2026-02-01", 100)
    message_commit(43, 1, True, 500, top_message=0)
    assert db.execute("SELECT deleted FROM message_facts WHERE dialog_id=43").fetchone() == (1,)
    # Persistent sequence remains monotonic even if wall time moves backwards.
    db.execute("INSERT OR REPLACE INTO sync_meta(k,v) VALUES('last_authoritative_scan_id','9000')")
    previous = int(db.execute("SELECT v FROM sync_meta WHERE k='last_authoritative_scan_id'").fetchone()[0])
    next_scan = max(8000, previous + 1)
    db.execute("INSERT OR REPLACE INTO sync_meta(k,v) VALUES('last_authoritative_scan_id',?)", (str(next_scan),))
    assert next_scan == 9001

    # Calls use the same resumable scan protocol and protect calls newer than the anchor.
    for mid, day in ((10, "2026-01-01"), (20, "2026-01-02"), (40, "2025-12-30")):
        upsert_call(db, (7, mid, 100 + mid, day, 1, 30, 0, "hangup"))
    db.execute("UPDATE call_facts SET last_seen_scan=100")
    db.execute("INSERT INTO call_watermarks(year,dialog_id,max_mid,offset_mid,checked_top,backfill_done,scan_id) "
               "VALUES(2026,7,400,300,0,0,500)")
    assert db.execute("SELECT deleted FROM call_facts WHERE dialog_id=7 AND mid=10").fetchone() == (0,)
    upsert_call(db, (7, 600, 700, "2026-01-04", 1, 15, 0, "hangup"))  # concurrent live event
    db.execute("UPDATE call_facts SET last_seen_scan=500,deleted=0 WHERE dialog_id=7 AND mid=20")
    db.execute("UPDATE call_facts SET deleted=1 WHERE dialog_id=? AND day_key>=? AND day_key<=? "
               "AND mid BETWEEN 1 AND ? AND last_seen_scan<>?", (7, "2026-01-01", "2026-12-31", 500, 500))
    call_states = {r[0]: r[1] for r in db.execute("SELECT mid,deleted FROM call_facts WHERE dialog_id=7")}
    assert call_states == {10: 1, 20: 0, 40: 0, 600: 0}, call_states
    upsert_call(db, (8, 5, 100, "2026-01-01", 0, 0, 0, "missed"))
    db.execute("UPDATE call_facts SET deleted=1 WHERE dialog_id=? AND day_key>=? AND day_key<=? "
               "AND mid BETWEEN 1 AND ? AND last_seen_scan<>?", (8, "2026-01-01", "2026-12-31", 2**31 - 1, 500))
    assert db.execute("SELECT deleted FROM call_facts WHERE dialog_id=8").fetchone() == (1,)

    # Channel completion tombstones unseen posts and replaces derived days from live facts, never deltas.
    def post(mid, day, views, scan, deleted=0):
        db.execute("INSERT OR IGNORE INTO channel_post_facts(dialog_id,mid,ts_utc,day_key,hour,tz_offset_min,kind,"
                   "views,forwards,reactions,comments,chars,words,media,poll,text,reactions_csv,is_protected,"
                   "collector_introduced_at,updated_at,deleted,last_seen_scan) VALUES(-100,?,?,?,12,180,1,?,2,3,4,20,4,0,0,'','',0,1,1,?,?)",
                   (mid, 1767225600 + mid * 60, day, views, deleted, scan))
        db.execute("UPDATE channel_post_facts SET views=?,last_seen_scan=CASE WHEN ?>0 THEN ? ELSE last_seen_scan END"
                   + (",deleted=0 " if scan > 0 else " ") + "WHERE dialog_id=-100 AND mid=?",
                   (views, scan, scan, mid))

    for mid, day, views, deleted in ((10, "2026-01-01", 100, 0), (20, "2026-01-02", 200, 0),
                                     (30, "2026-01-02", 300, 1)):
        post(mid, day, views, 100, deleted)
    db.execute("INSERT INTO daily_own_channels(day_key,year,dialog_id,title,post_count,views_sum) "
               "VALUES('2026-01-01',2026,-100,'Own',99,99999)")
    post(20, "2026-01-02", 210, 500)
    assert db.execute("SELECT post_count FROM daily_own_channels").fetchone() == (99,), "partial channel scan changed aggregates"
    post(600, "2026-01-03", 600, 0)
    post(20, "2026-01-02", 220, 500)
    post(30, "2026-01-02", 330, 500)

    def finish_channel():
        with db:
            db.execute("UPDATE channel_post_facts SET deleted=1,updated_at=2 WHERE dialog_id=-100 "
                       "AND day_key>='2026-01-01' AND day_key<='2026-12-31' "
                       "AND mid BETWEEN 1 AND 500 AND last_seen_scan<>500")
            days = {}
            for day, mid, views in db.execute("SELECT day_key,mid,views FROM channel_post_facts "
                                               "WHERE dialog_id=-100 AND deleted=0 "
                                               "AND day_key BETWEEN '2026-01-01' AND '2026-12-31' ORDER BY day_key,mid"):
                count, total = days.get(day, (0, 0))
                days[day] = (count + 1, total + max(0, views))
            db.execute("DELETE FROM daily_own_channels WHERE year=2026 AND dialog_id=-100")
            for day, (count, views) in days.items():
                db.execute("INSERT INTO daily_own_channels(day_key,year,dialog_id,title,post_count,views_sum) "
                           "VALUES(?,2026,-100,'Own',?,?)", (day, count, views))

    finish_channel()
    finish_channel()  # replay after crash before coordinator completion must stay exact
    post_states = {r[0]: r[1] for r in db.execute("SELECT mid,deleted FROM channel_post_facts")}
    assert post_states == {10: 1, 20: 0, 30: 0, 600: 0}, post_states
    assert db.execute("SELECT day_key,post_count,views_sum FROM daily_own_channels ORDER BY day_key").fetchall() == [
        ("2026-01-02", 2, 550), ("2026-01-03", 1, 600)]
    db.close()


def test_reaction_keyset_and_account_timezone_policy() -> None:
    assert "ORDER BY date ASC, mid ASC, uid ASC LIMIT 1000" in TEXT
    assert "date > %d AND date <= %d LIMIT 4000" not in TEXT
    db = sqlite3.connect(":memory:")
    apply_on_create(db, on_create_statements())
    db.execute("CREATE TABLE messages_v2(uid INTEGER, mid INTEGER, date INTEGER, data BLOB, PRIMARY KEY(uid,mid))")
    min_date, max_date = 1767225600, 1798761599
    rows, seen = [], set()
    i = 0
    while len(rows) < 4505:
        row = (-100 - (i % 7), 1000 + (i % 1300), min_date + 3600 + (i // 997) * 60)
        key = (row[0], row[1])
        if key not in seen:
            seen.add(key)
            rows.append(row)
        i += 1
    db.executemany("INSERT INTO messages_v2(uid,mid,date,data) VALUES(?,?,?,NULL)", reversed(rows))
    db.execute("INSERT INTO daily_fav_channels(day_key,year,channel_id,title,fwd_cnt,comment_cnt,reaction_cnt) "
               "VALUES('2026-01-01',2026,100,'Legacy',9,4,777)")
    sql = ("SELECT uid, date, data, mid FROM messages_v2 WHERE uid < 0 AND mid > 0 "
           "AND date >= ? AND date <= ? AND (date > ? OR (date = ? "
           "AND (mid > ? OR (mid = ? AND uid > ?)))) "
           "ORDER BY date ASC, mid ASC, uid ASC LIMIT 1000")

    def read_page(cursor):
        date, mid, uid, _ = cursor
        return db.execute(sql, (min_date, max_date, date, date, mid, mid, uid)).fetchall()

    def commit_page(page, cursor, full_scan_ms=0):
        now = 2_000_000_000_000
        with db:
            for uid, dt, _data, mid in page:
                db.execute("INSERT OR IGNORE INTO local_reaction_facts"
                           "(dialog_id,mid,channel_id,ts_utc,day_key,year,tz_offset_min,selected,updated_at) "
                           "VALUES(?,?,?,?,?,?,?,1,?)",
                           (uid, mid, -uid, dt, "2026-01-01", 2026, 180, now))
                db.execute("UPDATE local_reaction_facts SET channel_id=?,ts_utc=?,day_key=?,year=?,"
                           "tz_offset_min=?,selected=1,updated_at=? WHERE dialog_id=? AND mid=?",
                           (-uid, dt, "2026-01-01", 2026, 180, now, uid, mid))
            if full_scan_ms:
                db.execute("UPDATE daily_fav_channels SET reaction_cnt=0 WHERE day_key>=? AND day_key<=?",
                           ("2026-01-01", "2026-12-31"))
                for channel, day, count in db.execute(
                        "SELECT channel_id,day_key,COUNT(*) FROM local_reaction_facts "
                        "WHERE year=? AND selected=1 GROUP BY channel_id,day_key", (2026,)).fetchall():
                    db.execute("INSERT OR IGNORE INTO daily_fav_channels"
                               "(day_key,year,channel_id,title,fwd_cnt,comment_cnt,reaction_cnt) "
                               "VALUES(?,?,?,'',0,0,0)", (day, 2026, channel))
                    db.execute("UPDATE daily_fav_channels SET reaction_cnt=? WHERE day_key=? AND channel_id=?",
                               (count, day, channel))
            encoded = "v2|%d|%d|%d|%d" % cursor
            db.execute("INSERT OR REPLACE INTO reaction_scan_cursors(year,cursor,last_full_scan_ms,updated_at) "
                       "VALUES(?,?,COALESCE((SELECT last_full_scan_ms FROM reaction_scan_cursors WHERE year=?),0),?)",
                       (2026, encoded, 2026, now))
            if full_scan_ms:
                db.execute("UPDATE reaction_scan_cursors SET last_full_scan_ms=? WHERE year=?",
                           (full_scan_ms, 2026))

    start = (min_date - 1, 2**31 - 1, 2**63 - 1, 0)
    # Crash before the first facts+cursor transaction: no checkpoint escapes the unread tail.
    first_uncommitted = read_page(start)
    assert len(first_uncommitted) == 1000
    assert db.execute("SELECT COUNT(*) FROM reaction_scan_cursors").fetchone() == (0,)
    cursor, visited, pages = start, [], 0
    while True:
        page = read_page(cursor)
        pages += 1
        if not page:
            cursor = (cursor[0], cursor[1], cursor[2], 1)
            commit_page([], cursor, 2_000_000_000_000)
            break
        visited.extend((r[0], r[3]) for r in page)
        last = page[-1]
        complete = len(page) < 1000 and not db.execute(
            "SELECT 1 FROM messages_v2 WHERE uid < 0 AND mid > 0 AND date >= ? AND date <= ? "
            "AND (date > ? OR (date = ? AND (mid > ? OR (mid = ? AND uid > ?)))) LIMIT 1",
            (min_date, max_date, last[1], last[1], last[3], last[3], last[0])).fetchone()
        cursor = (last[1], last[3], last[0], int(complete))
        commit_page(page, cursor, 2_000_000_000_000 if complete else 0)
        if complete:
            break
    assert pages >= 5 and len(visited) == len(set(visited)) == 4505
    assert set(visited) == seen
    assert db.execute("SELECT SUM(reaction_cnt) FROM daily_fav_channels WHERE year=2026").fetchone() == (4505,)
    assert db.execute("SELECT fwd_cnt,comment_cnt,reaction_cnt FROM daily_fav_channels "
                      "WHERE channel_id=100").fetchone()[:2] == (9, 4)
    assert db.execute("SELECT fwd_cnt,comment_cnt,reaction_cnt FROM daily_fav_channels "
                      "WHERE channel_id=100").fetchone()[2] != 777
    # Replay and removal are fact-based, never additive duplicates.
    commit_page(first_uncommitted, (first_uncommitted[-1][1], first_uncommitted[-1][3],
                                    first_uncommitted[-1][0], 0))
    assert db.execute("SELECT COUNT(*) FROM local_reaction_facts WHERE selected=1").fetchone() == (4505,)
    victim = first_uncommitted[0]
    db.execute("UPDATE local_reaction_facts SET selected=0 WHERE dialog_id=? AND mid=?", (victim[0], victim[3]))
    assert db.execute("SELECT selected FROM local_reaction_facts WHERE dialog_id=? AND mid=?",
                      (victim[0], victim[3])).fetchone() == (0,)

    # One singleton lock governs every year's contiguous bounds; per-fact UTC+offset remains intact.
    db.execute("INSERT INTO account_time_policy(id,zone_id,policy,assumed,mismatch,locked_at,updated_at) "
               "VALUES(1,'Europe/Moscow','locked_device',0,0,1,1)")
    try:
        db.execute("INSERT INTO account_time_policy(id,zone_id,policy,locked_at,updated_at) "
                   "VALUES(2,'America/New_York','locked_device',1,1)")
        raise AssertionError("second account timezone scale must be rejected")
    except sqlite3.IntegrityError:
        pass
    assert db.execute("SELECT zone_id,policy,assumed FROM account_time_policy WHERE id=1").fetchone() == (
        "Europe/Moscow", "locked_device", 0)
    ts = 1767227400  # UTC instant is authoritative even when local_day/offset represent it differently.
    db.execute("INSERT INTO message_facts(dialog_id,mid,ts_utc,tz_offset_min,direction,peer_id,kind,local_day,deleted) "
               "VALUES(42,99,?,180,1,42,1,'2026-01-01',1)", (ts,))
    assert db.execute("SELECT ts_utc,local_day,tz_offset_min,deleted FROM message_facts WHERE dialog_id=42").fetchone() == (
        ts, "2026-01-01", 180, 1)



if __name__ == "__main__":
    ddl_statements = on_create_statements()
    static_queries = static_store_queries()
    test_sync_generation_and_epoch_fences()
    test_fresh_and_static_queries(ddl_statements, static_queries)
    test_v6_upgrade(ddl_statements, static_queries)
    test_candidate_v7_additive_upgrade(ddl_statements, static_queries)
    with tempfile.TemporaryDirectory(prefix="wrapped-v7-migration-") as tmp:
        test_saved_separation_backup_rebuild_and_readers(Path(tmp) / "wrapped_u0.db")
    test_call_and_story_tombstones_and_coverage()
    test_forward_only_activity_coverage_and_wipe()
    test_authoritative_message_call_and_channel_walks()
    test_reaction_keyset_and_account_timezone_policy()
    fixture_db = sqlite3.connect(":memory:")
    apply_on_create(fixture_db, ddl_statements)
    test_production_fact_and_playback_transactions(fixture_db)
    print(f"Wrapped SQLite v7: OK ({len(ddl_statements)} DDL, {len(static_queries)} static Store queries, real-v6/candidate-v7 + Saved/scan-tombstone/call/Story/activity/reaction/timezone fixtures)")
