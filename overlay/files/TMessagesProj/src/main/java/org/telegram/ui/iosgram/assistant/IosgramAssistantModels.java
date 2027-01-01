package org.telegram.ui.iosgram.assistant;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.MessageObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Data models for the local {@code iOSgram} assistant chat.
 */
public final class IosgramAssistantModels {

    private IosgramAssistantModels() {
    }

    public static final int ROLE_USER = 0;
    public static final int ROLE_BOT = 1;

    public static final int MEDIA_NONE = 0;
    public static final int MEDIA_IMAGE = 1;
    public static final int MEDIA_AUDIO = 2;
    public static final int MEDIA_VOICE = 3;
    public static final int MEDIA_VIDEO = 4;
    public static final int MEDIA_FILE = 5;
    public static final int MEDIA_BANNER_GRID = 6;
    public static final int MEDIA_STICKER = 7;
    public static final int MEDIA_ROUND = 8;
    public static final int MEDIA_WIDGET = 9;
    public static final int MEDIA_THEME = 10;

    public static final int BTN_DEFAULT = 0;
    public static final int BTN_PRIMARY = 1;
    public static final int BTN_DANGER = 2;

    public static final class ActionButton {
        public final String label;
        public final String action;
        public final String payload;
        public final int style;

        public ActionButton(String label, String action, String payload, int style) {
            this.label = label == null ? "" : label;
            this.action = action == null ? "" : action;
            this.payload = payload == null ? "" : payload;
            this.style = style;
        }

        public static ActionButton of(String label, String action, String payload) {
            return new ActionButton(label, action, payload, BTN_DEFAULT);
        }

        public static ActionButton primary(String label, String action, String payload) {
            return new ActionButton(label, action, payload, BTN_PRIMARY);
        }

        public static ActionButton danger(String label, String action, String payload) {
            return new ActionButton(label, action, payload, BTN_DANGER);
        }

        public JSONObject toJson() {
            final JSONObject o = new JSONObject();
            try {
                o.put("l", label);
                o.put("a", action);
                if (!payload.isEmpty()) o.put("p", payload);
                if (style != BTN_DEFAULT) o.put("s", style);
            } catch (Throwable ignore) {
            }
            return o;
        }

        public static ActionButton fromJson(JSONObject o) {
            if (o == null) return null;
            return new ActionButton(
                o.optString("l", ""),
                o.optString("a", ""),
                o.optString("p", ""),
                o.optInt("s", BTN_DEFAULT)
            );
        }
    }

    public static final class Message {
        public long id;
        public int role;
        public long timeMs;
        public String text = "";
        public String quoteTitle = "";
        public String quoteText = "";
        public boolean quoteExpanded;
        public int mediaType = MEDIA_NONE;
        public String mediaPath = "";
        public String mediaMetaJson = "";
        public String providerTag = "";
        public boolean isPending;
        public ArrayList<ArrayList<ActionButton>> buttons = new ArrayList<>();

        public Message() {
            this.timeMs = System.currentTimeMillis();
        }

        public static Message user(String text) {
            final Message m = new Message();
            m.role = ROLE_USER;
            m.text = text == null ? "" : text;
            return m;
        }

        public static Message bot(String text) {
            final Message m = new Message();
            m.role = ROLE_BOT;
            m.text = text == null ? "" : text;
            return m;
        }

        public static Message pending(String text) {
            final Message m = bot(text);
            m.isPending = true;
            return m;
        }

        public JSONObject meta() {
            if (TextUtils.isEmpty(mediaMetaJson)) return new JSONObject();
            try {
                return new JSONObject(mediaMetaJson);
            } catch (Throwable ignore) {
                return new JSONObject();
            }
        }

        public void setMeta(JSONObject o) {
            this.mediaMetaJson = o == null ? "" : o.toString();
        }

        public Message copyForDb() {
            final Message c = new Message();
            c.id = this.id;
            c.role = this.role;
            c.timeMs = this.timeMs;
            c.text = this.text;
            c.quoteTitle = this.quoteTitle;
            c.quoteText = this.quoteText;
            c.quoteExpanded = this.quoteExpanded;
            c.mediaType = this.mediaType;
            c.mediaPath = this.mediaPath;
            c.mediaMetaJson = this.mediaMetaJson;
            c.providerTag = this.providerTag;
            c.isPending = this.isPending;
            c.buttons = new ArrayList<>();
            if (this.buttons != null) {
                for (ArrayList<ActionButton> row : this.buttons) {
                    c.buttons.add(row == null ? new ArrayList<>() : new ArrayList<>(row));
                }
            }
            return c;
        }

        public Message addRow(ActionButton... row) {
            if (row == null || row.length == 0) return this;
            final ArrayList<ActionButton> list = new ArrayList<>();
            for (ActionButton b : row) {
                if (b != null) list.add(b);
            }
            if (!list.isEmpty()) buttons.add(list);
            return this;
        }

        public String buttonsToJson() {
            if (buttons == null || buttons.isEmpty()) return "";
            final JSONArray rows = new JSONArray();
            for (ArrayList<ActionButton> row : buttons) {
                if (row == null || row.isEmpty()) continue;
                final JSONArray r = new JSONArray();
                for (ActionButton b : row) {
                    if (b != null) r.put(b.toJson());
                }
                if (r.length() > 0) rows.put(r);
            }
            return rows.length() == 0 ? "" : rows.toString();
        }

        public static ArrayList<ArrayList<ActionButton>> buttonsFromJson(String raw) {
            final ArrayList<ArrayList<ActionButton>> out = new ArrayList<>();
            if (TextUtils.isEmpty(raw)) return out;
            try {
                final JSONArray rows = new JSONArray(raw);
                for (int i = 0; i < rows.length(); i++) {
                    final JSONArray r = rows.optJSONArray(i);
                    if (r == null) continue;
                    final ArrayList<ActionButton> row = new ArrayList<>();
                    for (int j = 0; j < r.length(); j++) {
                        final ActionButton b = ActionButton.fromJson(r.optJSONObject(j));
                        if (b != null) row.add(b);
                    }
                    if (!row.isEmpty()) out.add(row);
                }
            } catch (Throwable ignore) {
            }
            return out;
        }
    }

    public static final class AttachmentDraft {
        public int mediaType;
        public String path;
        public String displayName;
        public String metaJson;

        public AttachmentDraft(int mediaType, String path, String displayName, String metaJson) {
            this.mediaType = mediaType;
            this.path = path == null ? "" : path;
            this.displayName = displayName == null ? "" : displayName;
            this.metaJson = metaJson == null ? "" : metaJson;
        }
    }

    public static final class IncomingPayload {
        public final ArrayList<MessageObject> messages = new ArrayList<>();
        public final long sourceDialogId;
        public final String sourceTitle;

        public IncomingPayload(List<MessageObject> list, long sourceDialogId, String sourceTitle) {
            if (list != null) {
                for (MessageObject m : list) {
                    if (m != null) this.messages.add(m);
                }
            }
            this.sourceDialogId = sourceDialogId;
            this.sourceTitle = sourceTitle == null ? "" : sourceTitle;
        }
    }

    public static JSONObject json(Object... kv) {
        final JSONObject o = new JSONObject();
        if (kv == null) return o;
        try {
            for (int i = 0; i + 1 < kv.length; i += 2) {
                final String k = String.valueOf(kv[i]);
                final Object v = kv[i + 1];
                if (v != null) o.put(k, v);
            }
        } catch (Throwable ignore) {
        }
        return o;
    }

    public static String jstr(Object... kv) {
        return json(kv).toString();
    }
}
