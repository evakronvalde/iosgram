package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * 32a E4: Clean JSON export & import of user-facing iOSgram preferences («iosgram» + «ios_ui»).
 * Never exports sensitive secrets, sessions, custom API hashes, or Hidden Chats passphrases.
 */
public final class IosgramSettingsBackup {

    private IosgramSettingsBackup() {
    }

    private static final String[] BLOCKED_PREFIXES = {
        "user_api_", "ws_proxy_secret", "hidden_", "crash_"
    };

    private static boolean isAllowedKey(String key) {
        if (key == null || key.isEmpty()) return false;
        for (String p : BLOCKED_PREFIXES) {
            if (key.startsWith(p)) return false;
        }
        return true;
    }

    public static String exportToJsonString() throws Exception {
        final JSONObject root = new JSONObject();
        root.put("app", IosgramConfig.APP_NAME);
        root.put("stage", IosgramConfig.STAGE);
        root.put("exported_at", System.currentTimeMillis() / 1000L);
        root.put("iosgram", dumpPrefs("iosgram"));
        root.put("ios_ui", dumpPrefs("ios_ui"));
        return root.toString(2);
    }

    public static boolean writeToUri(Context context, Uri uri) {
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) return false;
            out.write(exportToJsonString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    public static boolean importFromUri(Context context, Uri uri) {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) return false;
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            final byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) >= 0) {
                bos.write(buf, 0, r);
                if (bos.size() > 2 * 1024 * 1024) return false;
            }
            final JSONObject root = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            if (root.has("iosgram")) {
                restorePrefs("iosgram", root.getJSONObject("iosgram"));
            }
            if (root.has("ios_ui")) {
                restorePrefs("ios_ui", root.getJSONObject("ios_ui"));
            }
            IosgramConfig.reloadCachedPrefs();
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    private static JSONObject dumpPrefs(String name) throws Exception {
        final SharedPreferences sp = ApplicationLoader.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE);
        final JSONObject out = new JSONObject();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            final String k = e.getKey();
            if (!isAllowedKey(k)) continue;
            final Object v = e.getValue();
            if (v instanceof Boolean) out.put(k, new JSONObject().put("t", "b").put("v", v));
            else if (v instanceof Integer) out.put(k, new JSONObject().put("t", "i").put("v", v));
            else if (v instanceof Long) out.put(k, new JSONObject().put("t", "l").put("v", v));
            else if (v instanceof Float) out.put(k, new JSONObject().put("t", "f").put("v", ((Float) v).doubleValue()));
            else if (v instanceof String) out.put(k, new JSONObject().put("t", "s").put("v", v));
            else if (v instanceof Set) {
                final JSONArray arr = new JSONArray();
                for (Object item : (Set<?>) v) {
                    if (item != null) arr.put(String.valueOf(item));
                }
                out.put(k, new JSONObject().put("t", "set").put("v", arr));
            }
        }
        return out;
    }

    private static void restorePrefs(String name, JSONObject src) {
        final SharedPreferences.Editor ed = ApplicationLoader.applicationContext
            .getSharedPreferences(name, Context.MODE_PRIVATE).edit();
        final Iterator<String> keys = src.keys();
        while (keys.hasNext()) {
            final String k = keys.next();
            if (!isAllowedKey(k)) continue;
            final JSONObject entry = src.optJSONObject(k);
            if (entry == null) continue;
            final String type = entry.optString("t", "");
            switch (type) {
                case "b": ed.putBoolean(k, entry.optBoolean("v")); break;
                case "i": ed.putInt(k, entry.optInt("v")); break;
                case "l": ed.putLong(k, entry.optLong("v")); break;
                case "f": ed.putFloat(k, (float) entry.optDouble("v")); break;
                case "s": ed.putString(k, entry.optString("v")); break;
                case "set": {
                    final JSONArray arr = entry.optJSONArray("v");
                    if (arr != null) {
                        final HashSet<String> set = new HashSet<>();
                        for (int i = 0; i < arr.length(); i++) set.add(arr.optString(i));
                        ed.putStringSet(k, set);
                    }
                    break;
                }
            }
        }
        ed.commit();
    }
}
