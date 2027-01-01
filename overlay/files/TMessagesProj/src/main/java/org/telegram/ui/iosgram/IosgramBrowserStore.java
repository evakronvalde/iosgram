package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight local persistence for built-in browser bookmarks, reading list, history, and text zoom.
 * Stored in {@link IosgramConfig#prefs()} as capped JSON arrays (max 100 entries per list).
 */
final class IosgramBrowserStore {

    private static final String KEY_BOOKMARKS = "browser_bookmarks_v1";
    private static final String KEY_READING = "browser_reading_list_v1";
    private static final String KEY_HISTORY = "browser_history_v1";
    private static final String KEY_TEXT_ZOOM = "browser_text_zoom_v1";
    private static final String KEY_SEARCH_ENGINE = "browser_search_engine_v1";
    private static final int MAX_ITEMS = 100;

    static final String[] SEARCH_ENGINE_NAMES = {"Google", "DuckDuckGo", "Yandex", "Brave", "Startpage"};
    private static final String[] SEARCH_ENGINE_URLS = {
        "https://www.google.com/search?q=",
        "https://duckduckgo.com/?q=",
        "https://yandex.ru/search/?text=",
        "https://search.brave.com/search?q=",
        "https://www.startpage.com/sp/search?query="
    };

    static final class Entry {
        final String url;
        final String title;
        final long time;

        Entry(String url, String title, long time) {
            this.url = url;
            this.title = title;
            this.time = time;
        }

        String displayTitle() {
            if (!TextUtils.isEmpty(title)) {
                return title;
            }
            return hostOf(url);
        }

        String host() {
            return hostOf(url);
        }
    }

    private IosgramBrowserStore() {
    }

    static boolean isStorableUrl(String url) {
        if (TextUtils.isEmpty(url)) {
            return false;
        }
        final String lower = url.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    static String hostOf(String url) {
        if (TextUtils.isEmpty(url)) {
            return "";
        }
        try {
            String host = Uri.parse(url).getHost();
            if (!TextUtils.isEmpty(host)) {
                if (host.startsWith("www.")) {
                    host = host.substring(4);
                }
                return host;
            }
        } catch (Throwable ignore) {
        }
        return url;
    }

    private static SharedPreferences prefs() {
        return IosgramConfig.prefs();
    }

    private static List<Entry> load(String key) {
        final ArrayList<Entry> out = new ArrayList<>();
        try {
            final String raw = prefs().getString(key, null);
            if (TextUtils.isEmpty(raw)) {
                return out;
            }
            final JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                final JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                final String url = obj.optString("u", "");
                if (!isStorableUrl(url)) continue;
                final String title = obj.optString("t", "");
                final long time = obj.optLong("ts", 0L);
                out.add(new Entry(url, title, time));
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return out;
    }

    private static void save(String key, List<Entry> list) {
        try {
            final JSONArray arr = new JSONArray();
            final int limit = Math.min(list.size(), MAX_ITEMS);
            for (int i = 0; i < limit; i++) {
                final Entry e = list.get(i);
                if (!isStorableUrl(e.url)) continue;
                final JSONObject obj = new JSONObject();
                obj.put("u", e.url);
                obj.put("t", e.title != null ? e.title : "");
                obj.put("ts", e.time);
                arr.put(obj);
            }
            prefs().edit().putString(key, arr.toString()).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static boolean contains(String key, String url) {
        if (!isStorableUrl(url)) return false;
        final List<Entry> list = load(key);
        for (int i = 0; i < list.size(); i++) {
            if (url.equals(list.get(i).url)) {
                return true;
            }
        }
        return false;
    }

    private static void prependUnique(String key, String url, String title) {
        if (!isStorableUrl(url)) return;
        final List<Entry> list = load(key);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (url.equals(list.get(i).url)) {
                if (TextUtils.isEmpty(title)) {
                    title = list.get(i).title;
                }
                list.remove(i);
            }
        }
        list.add(0, new Entry(url, title != null ? title.trim() : "", System.currentTimeMillis()));
        if (list.size() > MAX_ITEMS) {
            list.subList(MAX_ITEMS, list.size()).clear();
        }
        save(key, list);
    }

    private static void remove(String key, String url) {
        if (TextUtils.isEmpty(url)) return;
        final List<Entry> list = load(key);
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (url.equals(list.get(i).url)) {
                list.remove(i);
                changed = true;
            }
        }
        if (changed) {
            save(key, list);
        }
    }

    static List<Entry> getBookmarks() {
        return load(KEY_BOOKMARKS);
    }

    static boolean isBookmarked(String url) {
        return contains(KEY_BOOKMARKS, url);
    }

    static boolean toggleBookmark(String url, String title) {
        if (!isStorableUrl(url)) return false;
        if (isBookmarked(url)) {
            remove(KEY_BOOKMARKS, url);
            return false;
        }
        prependUnique(KEY_BOOKMARKS, url, title);
        return true;
    }

    static void removeBookmark(String url) {
        remove(KEY_BOOKMARKS, url);
    }

    static List<Entry> getReadingList() {
        return load(KEY_READING);
    }

    static boolean isInReadingList(String url) {
        return contains(KEY_READING, url);
    }

    static boolean toggleReadingList(String url, String title) {
        if (!isStorableUrl(url)) return false;
        if (isInReadingList(url)) {
            remove(KEY_READING, url);
            return false;
        }
        prependUnique(KEY_READING, url, title);
        return true;
    }

    static void removeReadingList(String url) {
        remove(KEY_READING, url);
    }

    static List<Entry> getHistory() {
        return load(KEY_HISTORY);
    }

    static void recordHistory(String url, String title) {
        prependUnique(KEY_HISTORY, url, title);
    }

    static void removeHistory(String url) {
        remove(KEY_HISTORY, url);
    }

    static void clearHistory() {
        try {
            prefs().edit().remove(KEY_HISTORY).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    static int getPageZoom() {
        try {
            final int z = prefs().getInt(KEY_TEXT_ZOOM, 100);
            return Math.max(75, Math.min(150, z));
        } catch (Throwable ignore) {
            return 100;
        }
    }

    static void setPageZoom(int zoom) {
        final int clamped = Math.max(75, Math.min(150, zoom));
        try {
            prefs().edit().putInt(KEY_TEXT_ZOOM, clamped).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    static int getSearchEngine() {
        try {
            final int idx = prefs().getInt(KEY_SEARCH_ENGINE, 0);
            return idx >= 0 && idx < SEARCH_ENGINE_URLS.length ? idx : 0;
        } catch (Throwable ignore) {
            return 0;
        }
    }

    static void setSearchEngine(int index) {
        final int clamped = index >= 0 && index < SEARCH_ENGINE_URLS.length ? index : 0;
        try {
            prefs().edit().putInt(KEY_SEARCH_ENGINE, clamped).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    static String searchEngineName() {
        return SEARCH_ENGINE_NAMES[getSearchEngine()];
    }

    static String searchUrl(String query) {
        return SEARCH_ENGINE_URLS[getSearchEngine()] + Uri.encode(query == null ? "" : query);
    }

    static List<Entry> matchSuggestions(String query, int limit) {
        final ArrayList<Entry> out = new ArrayList<>();
        if (limit <= 0) return out;
        final String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        final java.util.HashSet<String> seen = new java.util.HashSet<>();
        final String[] keys = {KEY_BOOKMARKS, KEY_READING, KEY_HISTORY};
        for (String key : keys) {
            final List<Entry> list = load(key);
            for (int i = 0; i < list.size() && out.size() < limit; i++) {
                final Entry e = list.get(i);
                if (!seen.add(e.url)) continue;
                if (q.isEmpty()
                    || e.url.toLowerCase(Locale.ROOT).contains(q)
                    || (e.title != null && e.title.toLowerCase(Locale.ROOT).contains(q))) {
                    out.add(e);
                }
            }
            if (out.size() >= limit) break;
        }
        return out;
    }
}
