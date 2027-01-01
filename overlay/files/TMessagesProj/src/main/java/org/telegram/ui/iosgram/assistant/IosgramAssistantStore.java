package org.telegram.ui.iosgram.assistant;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.ActionButton;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.Message;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

/**
 * Local SQLite storage for {@code iOSgram} assistant messages (isolated per Telegram account).
 */
public final class IosgramAssistantStore extends SQLiteOpenHelper {

    private static final String DB_NAME = "iosgram_assistant.db";
    private static final int DB_VERSION = 2;
    private static final String TABLE = "messages";

    private static volatile IosgramAssistantStore instance;

    public static IosgramAssistantStore get() {
        IosgramAssistantStore s = instance;
        if (s == null) {
            synchronized (IosgramAssistantStore.class) {
                s = instance;
                if (s == null) {
                    s = new IosgramAssistantStore(ApplicationLoader.applicationContext);
                    instance = s;
                }
            }
        }
        return s;
    }

    private IosgramAssistantStore(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS " + TABLE + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "account INTEGER NOT NULL, "
                + "role INTEGER NOT NULL, "
                + "time_ms INTEGER NOT NULL, "
                + "text TEXT NOT NULL, "
                + "quote_title TEXT, "
                + "quote_text TEXT, "
                + "media_type INTEGER NOT NULL DEFAULT 0, "
                + "media_path TEXT, "
                + "media_meta TEXT, "
                + "provider_tag TEXT, "
                + "buttons_json TEXT, "
                + "is_pending INTEGER NOT NULL DEFAULT 0"
                + ")"
        );
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_asst_acc_id ON " + TABLE + " (account, id DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            try {
                db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN is_pending INTEGER NOT NULL DEFAULT 0");
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        // Future schema bumps must add incremental migrations here without dropping user history.
    }

    /** Clears orphaned in-flight placeholders of all media types left over from an unexpected crash or kill. */
    public synchronized int cleanupStalePending(int account) {
        try {
            final ContentValues cv = new ContentValues();
            cv.put("is_pending", 0);
            cv.put("text", IosgramConfig.t("Операция была прервана.", "Operation was interrupted."));
            cv.put("provider_tag", IosgramConfig.t("Прервано", "Interrupted"));
            return getWritableDatabase().update(
                TABLE,
                cv,
                "account=? AND is_pending=1",
                new String[]{String.valueOf(account)}
            );
        } catch (Throwable e) {
            FileLog.e(e);
            return 0;
        }
    }

    public synchronized ArrayList<Message> loadRecent(int account, int limit) {
        final ArrayList<Message> list = new ArrayList<>();
        Cursor c = null;
        try {
            c = getReadableDatabase().query(
                TABLE,
                null,
                "account=?",
                new String[]{String.valueOf(account)},
                null,
                null,
                "id DESC",
                String.valueOf(Math.max(1, limit))
            );
            while (c.moveToNext()) {
                list.add(readRow(c));
            }
            Collections.reverse(list);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return list;
    }

    public synchronized ArrayList<Message> search(int account, String query, int limit) {
        final ArrayList<Message> list = new ArrayList<>();
        if (TextUtils.isEmpty(query)) return list;
        final String escaped = query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        final String like = "%" + escaped + "%";
        Cursor c = null;
        try {
            c = getReadableDatabase().query(
                TABLE,
                null,
                "account=? AND (text LIKE ? ESCAPE '\\' OR quote_text LIKE ? ESCAPE '\\' OR quote_title LIKE ? ESCAPE '\\' OR media_meta LIKE ? ESCAPE '\\')",
                new String[]{String.valueOf(account), like, like, like, like},
                null,
                null,
                "id DESC",
                String.valueOf(Math.max(1, limit))
            );
            while (c.moveToNext()) {
                list.add(readRow(c));
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return list;
    }

    public synchronized String exportMarkdown(int account) {
        final ArrayList<Message> all = loadRecent(account, 2000);
        final SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        final StringBuilder sb = new StringBuilder();
        sb.append("# iOSgram Assistant Export\n\n");
        sb.append("> Note: this file contains plain-text copies of your assistant chat, including any forwarded messages. Media files are referenced by filename only.\n\n");
        for (Message m : all) {
            if (m == null) continue;
            final String who = m.role == IosgramAssistantModels.ROLE_USER ? "User" : "iOSgram";
            sb.append("## ").append(who).append(" (").append(fmt.format(new Date(m.timeMs))).append(")\n");
            if (!TextUtils.isEmpty(m.quoteTitle)) {
                sb.append("> **").append(m.quoteTitle).append("**\n");
            }
            if (!TextUtils.isEmpty(m.quoteText)) {
                sb.append("> ").append(m.quoteText.replace("\n", "\n> ")).append("\n");
            }
            if (!TextUtils.isEmpty(m.text)) {
                sb.append(m.text).append("\n");
            }
            if (!TextUtils.isEmpty(m.mediaPath)) {
                final String fname = new java.io.File(m.mediaPath).getName();
                sb.append("_[Media: ").append(TextUtils.isEmpty(fname) ? m.mediaPath : fname).append("]_\n");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    public synchronized int count(int account) {
        Cursor c = null;
        try {
            c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE + " WHERE account=?",
                new String[]{String.valueOf(account)}
            );
            if (c.moveToFirst()) return c.getInt(0);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return 0;
    }

    public synchronized Message getById(int account, long id) {
        Cursor c = null;
        try {
            c = getReadableDatabase().query(
                TABLE,
                null,
                "account=? AND id=?",
                new String[]{String.valueOf(account), String.valueOf(id)},
                null,
                null,
                null,
                "1"
            );
            if (c.moveToFirst()) return readRow(c);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return null;
    }

    public synchronized Message findLastMedia(int account, int mediaType) {
        Cursor c = null;
        try {
            c = getReadableDatabase().query(
                TABLE,
                null,
                "account=? AND media_type=?",
                new String[]{String.valueOf(account), String.valueOf(mediaType)},
                null,
                null,
                "id DESC",
                "1"
            );
            if (c.moveToFirst()) return readRow(c);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return null;
    }

    public synchronized ArrayList<Message> findRecentMedia(int account, int mediaType, int limit) {
        final ArrayList<Message> out = new ArrayList<>();
        Cursor c = null;
        try {
            c = getReadableDatabase().query(
                TABLE,
                null,
                "account=? AND media_type=?",
                new String[]{String.valueOf(account), String.valueOf(mediaType)},
                null,
                null,
                "id DESC",
                String.valueOf(Math.max(1, limit))
            );
            while (c.moveToNext()) out.add(readRow(c));
            Collections.reverse(out);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return out;
    }

    public synchronized Message findLastForwardedText(int account) {
        Cursor c = null;
        try {
            c = getReadableDatabase().query(
                TABLE,
                null,
                "account=? AND role=? AND media_meta LIKE ?",
                new String[]{String.valueOf(account), String.valueOf(IosgramAssistantModels.ROLE_USER), "%\"fromName\"%"},
                null,
                null,
                "id DESC",
                "1"
            );
            if (c.moveToFirst()) return readRow(c);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return null;
    }

    private final java.util.concurrent.atomic.AtomicLong idSeq = new java.util.concurrent.atomic.AtomicLong(0L);

    /** Allocates a monotonically increasing local message id without blocking on SQLite inserts. */
    public synchronized long allocateId() {
        long cur = idSeq.get();
        if (cur <= 0L) {
            Cursor c = null;
            try {
                c = getReadableDatabase().rawQuery("SELECT MAX(id) FROM " + TABLE, null);
                if (c.moveToFirst()) cur = c.getLong(0);
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (c != null) try { c.close(); } catch (Throwable ignore) {}
            }
            if (cur < 0L) cur = 0L;
            idSeq.set(cur);
        }
        return idSeq.incrementAndGet();
    }

    public synchronized ArrayList<Message> loadBefore(int account, long maxId, int limit) {
        final ArrayList<Message> list = new ArrayList<>();
        if (maxId <= 0L) return list;
        Cursor c = null;
        try {
            c = getReadableDatabase().query(
                TABLE,
                null,
                "account=? AND id<?",
                new String[]{String.valueOf(account), String.valueOf(maxId)},
                null,
                null,
                "id DESC",
                String.valueOf(Math.max(1, limit))
            );
            while (c.moveToNext()) {
                list.add(readRow(c));
            }
            Collections.reverse(list);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignore) {}
        }
        return list;
    }

    public synchronized long insert(int account, Message m) {
        if (m == null) return -1L;
        try {
            final ContentValues cv = toValues(account, m);
            if (m.id > 0L) {
                cv.put("id", m.id);
                long prev;
                do { prev = idSeq.get(); } while (m.id > prev && !idSeq.compareAndSet(prev, m.id));
            }
            final long id = getWritableDatabase().insertWithOnConflict(TABLE, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            if (id > 0L) {
                m.id = id;
                long prev;
                do { prev = idSeq.get(); } while (id > prev && !idSeq.compareAndSet(prev, id));
            }
            return id;
        } catch (Throwable e) {
            FileLog.e(e);
            return -1L;
        }
    }

    public synchronized void update(int account, Message m) {
        if (m == null || m.id <= 0L) return;
        try {
            getWritableDatabase().update(
                TABLE,
                toValues(account, m),
                "account=? AND id=?",
                new String[]{String.valueOf(account), String.valueOf(m.id)}
            );
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public synchronized void delete(int account, long id) {
        try {
            getWritableDatabase().delete(
                TABLE,
                "account=? AND id=?",
                new String[]{String.valueOf(account), String.valueOf(id)}
            );
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public synchronized void clear(int account) {
        try {
            getWritableDatabase().delete(TABLE, "account=?", new String[]{String.valueOf(account)});
        } catch (Throwable e) {
            FileLog.e(e);
        }
        IosgramAssistantConfig.setContextBreakId(account, 0L);
    }

    public synchronized void ensureWelcome(int account) {
        if (count(account) > 0) return;
        final Message w = Message.bot(IosgramConfig.t(
            "**Привет! Я iOSgram** — твой встроенный локальный ассистент.\n\n"
                + "Всё, что можно сделать локально, работает **без ИИ и без траты токенов**:\n"
                + "- **Стикерпаки и эмодзипаки:** статика `512x512` / `100x100`, вырезка фона (ML Kit), обводка, **анимация WebM** из видео/текста/фото и создание паков напрямую (без `@Stickers`).\n"
                + "- **Цитаты и мемы:** «золотые цитаты» и пузыри с реальными аватарками, мемы и демотиваторы со шрифтами (Impact, Times New Roman, Lobster, пиксельный и др.; оригинальные `.ttf` можно импортировать).\n"
                + "- **Посты для канала и HTML-виджеты:** форматирование, опросы, викторины, чеклисты, HD-таблицы, отложенная отправка, генератор и валидатор Telegram HTML-виджетов.\n"
                + "- **Темы Telegram:** полностью чёрно-белые, AMOLED, сепия и любые темы через ИИ с заменой всех ключей `.attheme`.\n"
                + "- **Язык и интерфейс:** редактирование любых из ~10 000+ строк приложения (поиск, замена, стилизация, экспорт и импорт XML/JSON через `/lang`).\n"
                + "- **Треки, видео и фото:** теги/обложки/обрезка/скорость, `song.link`, видео в кружок, баннеры историй `3x1/3x2/3x3`, коллажи, PDF, QR-коды, скачивание по ссылкам.\n"
                + "- **Напоминания и отсчёты:** «напомни завтра в 19:00» и счётчик дней до НГ/ДР через Избранное.\n"
                + "- **Помощь и крашлоги:** пошаговые гайды по API-ключам (вкл. Итоги года), разбор крашлогов, поиск настроек и советы по обходным решениям.\n\n"
                + "Отправь файл, ссылку или перешли сообщение из чата через **«В ассистента»**.",
            "**Hi! I'm iOSgram** — your built-in local assistant.\n\n"
                + "Everything deterministic runs **locally with zero AI tokens**:\n"
                + "- **Sticker & emoji packs:** static `512x512` / `100x100`, ML Kit background removal, outlines, **animated WebM** from video/text/photo, and direct pack creation (no `@Stickers`).\n"
                + "- **Quotes & memes:** golden quotes and Telegram bubbles with real avatars, memes and demotivators with custom fonts (Impact, Times New Roman, Lobster, pixel, and more; genuine `.ttf` files can be imported).\n"
                + "- **Channel posts & HTML widgets:** rich formatting, polls, quizzes, checklists, HD iOS tables, scheduling, plus a Telegram HTML widget builder and validator.\n"
                + "- **Telegram themes:** full monochrome, AMOLED, sepia, or custom AI `.attheme` generator overriding all color keys.\n"
                + "- **Language & strings:** edit any of ~10,000+ app strings (search, replace, style presets, AI rewrite, XML/JSON export and import via `/lang`).\n"
                + "- **Tracks, video & photos:** tags/covers/trim/speed, `song.link`, video-to-round note, `3x1/3x2/3x3` story banners, collages, PDF, QR codes, link downloader.\n"
                + "- **Reminders & countdowns:** natural dates and countdowns to events saved as scheduled messages in Saved Messages.\n"
                + "- **Help & crash logs:** step-by-step API key guides (incl. Year in Review), crash log diagnostics, settings finder, and practical workarounds.\n\n"
                + "Attach a file, paste a link, or forward any message via **\"Send to Assistant\"**."
        ));
        w.providerTag = IosgramConfig.t("Локально", "Local");
        w.addRow(
            ActionButton.of(IosgramConfig.t("Пост в канал", "Channel post"), "send_cmd", "/post"),
            ActionButton.of(IosgramConfig.t("Отсчёт дней", "Countdown"), "send_cmd", "/countdown"),
            ActionButton.of(IosgramConfig.t("Крашлоги", "Crash logs"), "send_cmd", "/crash")
        );
        insert(account, w);
    }

    private static ContentValues toValues(int account, Message m) {
        final ContentValues cv = new ContentValues();
        cv.put("account", account);
        cv.put("role", m.role);
        cv.put("time_ms", m.timeMs);
        cv.put("text", m.text == null ? "" : m.text);
        cv.put("quote_title", m.quoteTitle == null ? "" : m.quoteTitle);
        cv.put("quote_text", m.quoteText == null ? "" : m.quoteText);
        cv.put("media_type", m.mediaType);
        cv.put("media_path", m.mediaPath == null ? "" : m.mediaPath);
        cv.put("media_meta", m.mediaMetaJson == null ? "" : m.mediaMetaJson);
        cv.put("provider_tag", m.providerTag == null ? "" : m.providerTag);
        cv.put("buttons_json", m.buttonsToJson());
        cv.put("is_pending", m.isPending ? 1 : 0);
        return cv;
    }

    private static Message readRow(Cursor c) {
        final Message m = new Message();
        m.id = c.getLong(c.getColumnIndexOrThrow("id"));
        m.role = c.getInt(c.getColumnIndexOrThrow("role"));
        m.timeMs = c.getLong(c.getColumnIndexOrThrow("time_ms"));
        m.text = nonNull(c.getString(c.getColumnIndexOrThrow("text")));
        m.quoteTitle = nonNull(c.getString(c.getColumnIndexOrThrow("quote_title")));
        m.quoteText = nonNull(c.getString(c.getColumnIndexOrThrow("quote_text")));
        m.mediaType = c.getInt(c.getColumnIndexOrThrow("media_type"));
        m.mediaPath = nonNull(c.getString(c.getColumnIndexOrThrow("media_path")));
        m.mediaMetaJson = nonNull(c.getString(c.getColumnIndexOrThrow("media_meta")));
        m.providerTag = nonNull(c.getString(c.getColumnIndexOrThrow("provider_tag")));
        m.buttons = Message.buttonsFromJson(c.getString(c.getColumnIndexOrThrow("buttons_json")));
        final int pIdx = c.getColumnIndex("is_pending");
        m.isPending = pIdx >= 0 && c.getInt(pIdx) != 0;
        return m;
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }
}
