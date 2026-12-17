package org.telegram.ui.iosgram.assistant;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.ActionButton;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.Message;

import java.util.ArrayList;
import java.util.Collections;

/**
 * Local SQLite storage for {@code iOSgram} assistant messages (isolated per Telegram account).
 */
public final class IosgramAssistantStore extends SQLiteOpenHelper {

    private static final String DB_NAME = "iosgram_assistant.db";
    private static final int DB_VERSION = 1;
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
                + "buttons_json TEXT"
                + ")"
        );
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_asst_acc_id ON " + TABLE + " (account, id DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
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

    public synchronized long insert(int account, Message m) {
        if (m == null) return -1L;
        try {
            final long id = getWritableDatabase().insert(TABLE, null, toValues(account, m));
            m.id = id;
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
    }

    public synchronized void ensureWelcome(int account) {
        if (count(account) > 0) return;
        final Message w = Message.bot(IosgramConfig.t(
            "**Привет! Я iOSgram** — твой встроенный локальный ассистент.\n\n"
                + "Работаю прямо на устройстве (без лишнего сервера и только внутри iOSgram). Вот чем уже могу помочь:\n"
                + "- **Треки и музыка:** сменить название и автора (красивый шрифт, лапслок, очистка мусора), **заменить обложку** на твою картинку, достать обложку, найти текст песни и сделать карточку для истории.\n"
                + "- **Картинки и баннеры:** нарезать фото на **баннер из 3, 6 или 9 историй** по точным размерам сетки профиля Telegram (`1080x1920`, видимая плитка `4:5`), сделать стикер `512x512`, круглую аватарку, фильтры и палитру темы.\n"
                + "- **Голос, видео и файлы:** офлайн-расшифровка голосовых и кружков (Vosk), извлечение кадра или аудио из видео, просмотр документов.\n"
                + "- **Настройки iOSgram:** просто напиши, что нужно («как скрыть прочтение», «где удалённые», «лапслок интерфейса»), и я дам кнопку сразу.\n"
                + "- **ИИ-помощь:** саммари, переводы, рерайт, ответы на вопросы и описание фото — с **отдельным выбором провайдера, модели и ключа** (Gemini, Z.AI GLM, OpenRouter, Groq, Cloudflare или свой API).\n\n"
                + "Прикрепи файл через скрепку или отправь любое сообщение из чата через меню **«В iOSgram»**.",
            "**Hi! I'm iOSgram** — your built-in local assistant.\n\n"
                + "I run right on your device (no extra server, exclusive to iOSgram). Here is what I can do:\n"
                + "- **Tracks & music:** restyle title and artist (fancy fonts, lowercase, tag cleanup), **replace the cover** with your picture, extract artwork, fetch lyrics, and render a story card.\n"
                + "- **Images & banners:** slice photos into a **3, 6, or 9-part Telegram story banner** sized to the exact profile grid (`1080x1920`, visible `4:5` tile), make `512x512` stickers, round avatars, filters, and theme palettes.\n"
                + "- **Voice, video & files:** offline voice/video-note transcription (Vosk), extract a video frame or audio track, inspect documents.\n"
                + "- **iOSgram settings:** ask in plain words (like \"hide read receipts\" or \"deleted messages\") for instant toggle and open buttons.\n"
                + "- **AI chat & vision:** summaries, natural translation, rewriting, Q&A, and photo analysis with an **independent provider, model, and API key** (Gemini, Z.AI GLM, OpenRouter, Groq, Cloudflare, or custom API).\n\n"
                + "Attach media using the paperclip or send any message from a chat via **\"Send to iOSgram\"**."
        ));
        w.providerTag = IosgramConfig.t("Локально", "Local");
        w.addRow(
            ActionButton.primary(IosgramConfig.t("Настроить ИИ", "AI Settings"), "open_settings", ""),
            ActionButton.of(IosgramConfig.t("Команды", "Commands"), "send_cmd", "/help")
        );
        w.addRow(
            ActionButton.of(IosgramConfig.t("Диагностика", "Diagnostics"), "send_cmd", "/diag"),
            ActionButton.of(IosgramConfig.t("О баннерах", "Banner sizes"), "send_cmd", "/banner")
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
        return m;
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }
}
