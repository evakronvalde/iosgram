package org.telegram.ui.iosgram;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * #88 F8.2 + 32a D5: the earlier texts of edited messages, captured from the local database right before an edit update
 * replaces them. Stored per account as JSON with atomic temp-file + rename writes so crashes never corrupt history.
 */
public final class IosgramEditHistory {

    private IosgramEditHistory() {
    }

    private static volatile int enabledCache = -1;

    public static boolean enabled() {
        int c = enabledCache;
        if (c < 0) {
            c = IosgramConfig.prefs().getBoolean("keep_edits", false) ? 1 : 0;
            enabledCache = c;
            if (c == 1) warmAllAsync();
        }
        return c == 1;
    }

    public static void setEnabled(boolean value) {
        enabledCache = value ? 1 : 0;
        IosgramConfig.prefs().edit().putBoolean("keep_edits", value).apply();
        if (value) warmAllAsync();
    }

    private static void warmAllAsync() {
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            for (int a = 0; a < data.length; a++) {
                if (UserConfig.getInstance(a).isClientActivated() && data[a] == null && file(a).exists()) {
                    synchronized (lock) {
                        load(a);
                    }
                }
            }
        });
    }

    public static final class Version {
        public final int date;
        public final String text;

        Version(int date, String text) {
            this.date = date;
            this.text = text;
        }
    }

    private static final Object lock = new Object();
    private static final JSONObject[] data = new JSONObject[UserConfig.MAX_ACCOUNT_COUNT];

    private static File file(int account) {
        final File dir = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_edits");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return new File(dir, account + ".json");
    }

    private static JSONObject load(int account) {
        if (data[account] != null) return data[account];
        JSONObject o = new JSONObject();
        final File f = file(account);
        if (f.exists()) {
            try (FileInputStream in = new FileInputStream(f)) {
                final byte[] b = new byte[(int) f.length()];
                int off = 0;
                while (off < b.length) {
                    final int r = in.read(b, off, b.length - off);
                    if (r < 0) break;
                    off += r;
                }
                o = new JSONObject(new String(b, 0, off, StandardCharsets.UTF_8));
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        data[account] = o;
        return o;
    }

    private static String key(long dialogId, int msgId) {
        return dialogId + "_" + msgId;
    }

    /** Called from the update thread with the version that is about to be replaced. */
    public static void add(int account, long dialogId, int msgId, int date, String text) {
        if (account < 0 || account >= data.length || msgId <= 0 || text == null) return;
        final String json;
        synchronized (lock) {
            try {
                final JSONObject o = load(account);
                JSONArray arr = o.optJSONArray(key(dialogId, msgId));
                if (arr == null) {
                    arr = new JSONArray();
                    o.put(key(dialogId, msgId), arr);
                }
                if (arr.length() > 0 && TextUtils.equals(arr.getJSONArray(arr.length() - 1).optString(1), text)) {
                    return;
                }
                arr.put(new JSONArray().put(date).put(text));
                json = o.toString();
            } catch (Throwable e) {
                FileLog.e(e);
                return;
            }
        }
        Utilities.globalQueue.postRunnable(() -> {
            synchronized (lock) {
                final File target = file(account);
                final File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                    out.getFD().sync();
                } catch (Throwable e) {
                    FileLog.e(e);
                    return;
                }
                if (!tmp.renameTo(target)) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                    //noinspection ResultOfMethodCallIgnored
                    tmp.renameTo(target);
                }
            }
        });
    }

    public static ArrayList<Version> get(MessageObject mo) {
        final ArrayList<Version> result = new ArrayList<>();
        if (mo == null || mo.getId() <= 0) return result;
        final int account = mo.currentAccount;
        if (account < 0 || account >= data.length) return result;
        synchronized (lock) {
            final JSONArray arr = load(account).optJSONArray(key(mo.getDialogId(), mo.getId()));
            if (arr == null) return result;
            for (int i = 0; i < arr.length(); i++) {
                final JSONArray v = arr.optJSONArray(i);
                if (v != null) result.add(new Version(v.optInt(0), v.optString(1)));
            }
        }
        return result;
    }

    public static boolean has(MessageObject mo) {
        return mo != null && mo.isEdited() && !get(mo).isEmpty();
    }

    public static boolean hasDataForAccount(int account) {
        return account >= 0 && account < data.length && file(account).exists();
    }

    public static void clearForAccount(int account) {
        if (account < 0 || account >= data.length) return;
        synchronized (lock) {
            data[account] = null;
            //noinspection ResultOfMethodCallIgnored
            file(account).delete();
        }
    }

    public static void clear() {
        synchronized (lock) {
            for (int a = 0; a < data.length; a++) {
                data[a] = null;
                //noinspection ResultOfMethodCallIgnored
                file(a).delete();
            }
        }
    }
}
