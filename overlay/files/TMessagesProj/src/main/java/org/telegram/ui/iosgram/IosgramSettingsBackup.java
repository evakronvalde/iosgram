package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Clean JSON export & import (schema v2, backward-compatible with v1 from 73909) of ALL user-facing
 * local iOSgram preferences:
 * - «iosgram» (all features, tabs, accents, holiday overrides, stats/wrapped flags, material)
 * - «ios_ui» (iOS visual tokens and toggles)
 * - «iosgram_wsproxy» (route, port, pool, MTProto/SOCKS5, CF domains, Worker URL/transport — no private keys/secrets)
 * - «iosgram_music» (local playlist metadata/preferences — no tokens)
 * - «iosgram_music_providers» (enabled sources & priority order — no OAuth tokens/cookies)
 * - «iosgram_custom_strings» (in-app language label overrides)
 * - Safe appearance subset of «mainconfig» (font size, bubble radius, night mode, animations, themes)
 *
 * Never exports sessions, auth keys, custom API hashes, Hidden Chats passphrases, WARP private keys,
 * or encrypted music auth tokens.
 */
public final class IosgramSettingsBackup {

    public static final int SCHEMA_VERSION = 2;
    public static volatile boolean lastImportNeedsRecreate;

    private IosgramSettingsBackup() {
    }

    private static final String[] BLOCKED_PREFIXES = {
        "user_api_", "ws_proxy_secret", "hidden_", "crash_", "warp_private", "warp_priv",
        "warp_conf", "warp_reserved", "warp_client", "worker_secret"
    };

    private static final String[] BLOCKED_SUBSTRINGS = {
        "token", "secret", "password", "passwd", "cookie", "oauth", "private_key",
        "api_hash", "passcode", "auth_key", "session"
    };

    private static final Set<String> SAFE_MAINCONFIG_KEYS = new HashSet<>(Arrays.asList(
        "fons_size", "bubbleRadius", "selectedAutoNightType", "autoNightScheduleByLocation",
        "autoNightBrighnessThreshold", "autoNightStartTime", "autoNightEndTime",
        "autoNightTheme", "autoNightDayTheme", "theme", "nightTheme", "useSystemEmoji",
        "distanceSystemType", "useThreeLinesLayout", "chatBlur", "loopStickers",
        "bigEmoji", "autoplayGifs", "autoplayVideo", "raiseToSpeak", "raiseToListen",
        "directShare", "sendByEnter", "saveToGallery", "customTabs", "sortContactsByName",
        "inappCamera", "roundCamera16to9", "reduceMotion", "fontFamily",
        "smoothKeyboard", "searchMessagesAsListHintShows", "archiveHidden",
        "storiesEnabled", "disableVoiceAudioEffects", "pauseMusicOnRecord", "pauseMusicOnMedia",
        "showMediaCaption", "lite_mode_value", "lite_mode_battery_level"
    ));

    private static boolean isAllowedKey(String key) {
        if (key == null || key.isEmpty()) return false;
        final String low = key.toLowerCase(Locale.ROOT);
        for (String p : BLOCKED_PREFIXES) {
            if (low.startsWith(p)) return false;
        }
        for (String s : BLOCKED_SUBSTRINGS) {
            if (low.contains(s)) return false;
        }
        return true;
    }

    public static String exportToJsonString() throws Exception {
        final JSONObject root = new JSONObject();
        root.put("schema", SCHEMA_VERSION);
        root.put("app", IosgramConfig.APP_NAME);
        root.put("stage", IosgramConfig.STAGE);
        root.put("exported_at", System.currentTimeMillis() / 1000L);
        root.put("iosgram", dumpPrefs("iosgram", null));
        root.put("ios_ui", dumpPrefs("ios_ui", null));
        root.put("iosgram_wsproxy", dumpPrefs("iosgram_wsproxy", null));
        root.put("iosgram_music", dumpPrefs("iosgram_music", null));
        root.put("iosgram_music_providers", dumpPrefs("iosgram_music_providers", null));
        root.put("iosgram_custom_strings", dumpPrefs("iosgram_custom_strings", null));
        root.put("themeconfig", dumpPrefs("themeconfig", null));
        root.put("mainconfig_ui", dumpPrefs("mainconfig", SAFE_MAINCONFIG_KEYS));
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
                if (bos.size() > 4 * 1024 * 1024) return false;
            }
            final JSONObject root = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            final int modeBefore = org.telegram.ui.ios.IosUiScale.storedMode(ApplicationLoader.applicationContext);
            final int customPtBefore = org.telegram.ui.ios.IosUiScale.storedCustomPt(ApplicationLoader.applicationContext);
            boolean any = false;
            if (root.has("iosgram")) {
                restorePrefs("iosgram", root.getJSONObject("iosgram"), null);
                any = true;
            }
            if (root.has("ios_ui")) {
                restorePrefs("ios_ui", root.getJSONObject("ios_ui"), null);
                any = true;
            }
            if (root.has("iosgram_wsproxy")) {
                restorePrefs("iosgram_wsproxy", root.getJSONObject("iosgram_wsproxy"), null);
                any = true;
            }
            if (root.has("iosgram_music")) {
                restorePrefs("iosgram_music", root.getJSONObject("iosgram_music"), null);
                any = true;
            }
            if (root.has("iosgram_music_providers")) {
                restorePrefs("iosgram_music_providers", root.getJSONObject("iosgram_music_providers"), null);
                any = true;
            }
            if (root.has("iosgram_custom_strings")) {
                restorePrefs("iosgram_custom_strings", root.getJSONObject("iosgram_custom_strings"), null);
                any = true;
            }
            if (root.has("themeconfig")) {
                restorePrefs("themeconfig", root.getJSONObject("themeconfig"), null);
                any = true;
            }
            if (root.has("mainconfig_ui")) {
                restorePrefs("mainconfig", root.getJSONObject("mainconfig_ui"), SAFE_MAINCONFIG_KEYS);
                any = true;
            }
            if (!any) return false;
            IosgramConfig.reloadCachedPrefs();
            org.telegram.ui.ios.IosStrings.invalidateCache();
            try {
                final SharedPreferences mc = ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                org.telegram.messenger.SharedConfig.fontSize = mc.getInt("fons_size", org.telegram.messenger.SharedConfig.fontSize);
                org.telegram.messenger.SharedConfig.bubbleRadius = mc.getInt("bubbleRadius", org.telegram.messenger.SharedConfig.bubbleRadius);
                org.telegram.messenger.SharedConfig.useThreeLinesLayout = mc.getBoolean("useThreeLinesLayout", org.telegram.messenger.SharedConfig.useThreeLinesLayout);
                org.telegram.messenger.SharedConfig.useSystemEmoji = mc.getBoolean("useSystemEmoji", org.telegram.messenger.SharedConfig.useSystemEmoji);
                org.telegram.messenger.SharedConfig.distanceSystemType = mc.getInt("distanceSystemType", org.telegram.messenger.SharedConfig.distanceSystemType);
                org.telegram.messenger.SharedConfig.directShare = mc.getBoolean("directShare", org.telegram.messenger.SharedConfig.directShare);
                org.telegram.messenger.SharedConfig.inappCamera = mc.getBoolean("inappCamera", org.telegram.messenger.SharedConfig.inappCamera);
                org.telegram.messenger.SharedConfig.pauseMusicOnRecord = mc.getBoolean("pauseMusicOnRecord", org.telegram.messenger.SharedConfig.pauseMusicOnRecord);
                org.telegram.messenger.SharedConfig.pauseMusicOnMedia = mc.getBoolean("pauseMusicOnMedia", org.telegram.messenger.SharedConfig.pauseMusicOnMedia);
                org.telegram.messenger.SharedConfig.saveConfig();
            } catch (Throwable ignore) {
            }
            try {
                final SharedPreferences tc = ApplicationLoader.applicationContext.getSharedPreferences("themeconfig", Context.MODE_PRIVATE);
                final SharedPreferences mc = ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                org.telegram.ui.ActionBar.Theme.selectedAutoNightType = mc.getInt("selectedAutoNightType", org.telegram.ui.ActionBar.Theme.selectedAutoNightType);
                final String dayKey = tc.getString("theme", mc.getString("theme", null));
                final String nightKey = tc.getString("nightTheme", mc.getString("nightTheme", null));
                final boolean useNight = org.telegram.ui.ActionBar.Theme.isCurrentThemeNight();
                final String targetKey = useNight && nightKey != null ? nightKey : dayKey;
                if (targetKey != null && !targetKey.isEmpty()) {
                    final org.telegram.ui.ActionBar.Theme.ThemeInfo ti = org.telegram.ui.ActionBar.Theme.getTheme(targetKey);
                    if (ti != null) {
                        org.telegram.ui.ActionBar.Theme.applyTheme(ti, false, useNight);
                    }
                }
                org.telegram.ui.ActionBar.Theme.checkAutoNightThemeConditions(true);
            } catch (Throwable ignore) {
            }
            try {
                org.telegram.messenger.LocaleController.getInstance().recreateFormatters();
            } catch (Throwable ignore) {
            }
            IosgramHolidayView.invalidateEffectCache();
            final int modeAfter = org.telegram.ui.ios.IosUiScale.storedMode(ApplicationLoader.applicationContext);
            final int customPtAfter = org.telegram.ui.ios.IosUiScale.storedCustomPt(ApplicationLoader.applicationContext);
            lastImportNeedsRecreate = (modeBefore != modeAfter) || (customPtBefore != customPtAfter);
            IosgramLangCustomizer.reload();
            try {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            } catch (Throwable ignore) {
            }
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    private static JSONObject dumpPrefs(String name, Set<String> allowlist) throws Exception {
        final SharedPreferences sp = ApplicationLoader.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE);
        final JSONObject out = new JSONObject();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            final String k = e.getKey();
            if (!isAllowedKey(k)) continue;
            if (allowlist != null && !allowlist.contains(k)) continue;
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

    private static void restorePrefs(String name, JSONObject src, Set<String> allowlist) {
        final SharedPreferences.Editor ed = ApplicationLoader.applicationContext
            .getSharedPreferences(name, Context.MODE_PRIVATE).edit();
        final Iterator<String> keys = src.keys();
        while (keys.hasNext()) {
            final String k = keys.next();
            if (!isAllowedKey(k)) continue;
            if (allowlist != null && !allowlist.contains(k)) continue;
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
