package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;

/**
 * Local per-account journal of Star Gifts sent anonymously by the current user.
 *
 * <p>Telegram's server strips {@code from_id} (and hides the sender's note from non-recipients)
 * when fetching {@code payments.getSavedStarGifts} on someone else's profile, so only gifts
 * recorded locally on send — or when opening the outgoing {@code TL_messageActionStarGift}
 * service message in the recipient's chat — can be attributed back to the sender locally.
 * Other users and the recipient continue to see the gift strictly as anonymous.
 */
public final class IosgramSentAnonGifts {
    private static final String PREFS_NAME = "iosgram_sent_anon_gifts";
    private static final String KEY_ENTRIES = "entries_v1";
    private static final int MAX_ENTRIES = 500;
    private static final int DEDUP_WINDOW_SEC = 120;
    private static final int MATCH_WINDOW_SEC = 360;

    public static final class Entry {
        public final int account;
        public final long peerId;
        public final long giftId;
        public final int dateSec;
        public final String message;

        Entry(int account, long peerId, long giftId, int dateSec, String message) {
            this.account = account;
            this.peerId = peerId;
            this.giftId = giftId;
            this.dateSec = dateSec;
            this.message = message != null ? message : "";
        }
    }

    private IosgramSentAnonGifts() {
    }

    private static SharedPreferences prefs() {
        final Context ctx = ApplicationLoader.applicationContext;
        return ctx != null ? ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) : null;
    }

    public static synchronized void record(int account, long peerId, long giftId, int dateSec, String message) {
        if (peerId == 0L || giftId == 0L || dateSec <= 0) {
            return;
        }
        final SharedPreferences sp = prefs();
        if (sp == null) {
            return;
        }
        try {
            final JSONArray arr = new JSONArray(sp.getString(KEY_ENTRIES, "[]"));
            final String cleanMsg = message != null ? message : "";
            for (int i = arr.length() - 1; i >= 0; i--) {
                final JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (o.optInt("a", -1) == account
                        && o.optLong("p", 0L) == peerId
                        && o.optLong("g", 0L) == giftId
                        && Math.abs(o.optInt("d", 0) - dateSec) <= DEDUP_WINDOW_SEC) {
                    if (!TextUtils.isEmpty(cleanMsg) && TextUtils.isEmpty(o.optString("m", ""))) {
                        o.put("m", cleanMsg);
                        o.put("d", dateSec);
                        sp.edit().putString(KEY_ENTRIES, arr.toString()).apply();
                    }
                    return;
                }
            }
            final JSONObject entry = new JSONObject();
            entry.put("a", account);
            entry.put("p", peerId);
            entry.put("g", giftId);
            entry.put("d", dateSec);
            if (!TextUtils.isEmpty(cleanMsg)) {
                entry.put("m", cleanMsg);
            }
            arr.put(entry);
            final JSONArray trimmed;
            if (arr.length() > MAX_ENTRIES) {
                trimmed = new JSONArray();
                for (int i = arr.length() - MAX_ENTRIES; i < arr.length(); i++) {
                    trimmed.put(arr.opt(i));
                }
            } else {
                trimmed = arr;
            }
            sp.edit().putString(KEY_ENTRIES, trimmed.toString()).apply();
        } catch (Throwable ignore) {
        }
    }

    public static synchronized Entry find(int account, long peerId, long giftId, int dateSec) {
        if (peerId == 0L || giftId == 0L || dateSec <= 0) {
            return null;
        }
        final SharedPreferences sp = prefs();
        if (sp == null) {
            return null;
        }
        try {
            final JSONArray arr = new JSONArray(sp.getString(KEY_ENTRIES, "[]"));
            Entry best = null;
            int bestDiff = Integer.MAX_VALUE;
            for (int i = arr.length() - 1; i >= 0; i--) {
                final JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (o.optInt("a", -1) != account) continue;
                if (o.optLong("p", 0L) != peerId) continue;
                if (o.optLong("g", 0L) != giftId) continue;
                final int d = o.optInt("d", 0);
                final int diff = Math.abs(d - dateSec);
                if (diff <= MATCH_WINDOW_SEC && diff < bestDiff) {
                    bestDiff = diff;
                    best = new Entry(account, peerId, giftId, d, o.optString("m", ""));
                }
            }
            return best;
        } catch (Throwable ignore) {
            return null;
        }
    }
}
