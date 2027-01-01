package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * Stage 33b (New Req #1):
 * Bot-command style fast search slash-tags (/admin, /owner, /muted, /unread, /mentions, /pinned,
 * /archived, /secret, /bots, /premium, /verified, /forum, /noforwards, /drafts).
 *
 * - Typing "/" or "/ad" pops up a floating bot-command autocomplete list above/below the search field.
 * - Works BOTH standalone ("/admin" -> all chats where you are admin) AND combined with a text query ("/admin новости").
 */
public final class IosgramSearchTags {

    private IosgramSearchTags() {
    }

    public static final class TagDef {
        public final String canonical;   // e.g. "/admin"
        public final String[] aliases;   // e.g. {"/admin", "/админ"}
        public final String ruDesc;
        public final String enDesc;

        TagDef(String canonical, String ruDesc, String enDesc, String... aliases) {
            this.canonical = canonical;
            this.ruDesc = ruDesc;
            this.enDesc = enDesc;
            this.aliases = aliases;
        }

        public String desc() {
            return IosgramConfig.isRussian() ? ruDesc : enDesc;
        }
    }

    public static final TagDef[] ALL_TAGS = {
        new TagDef("/admin", "Чаты и каналы, где вы админ", "Groups & channels where you are admin", "/admin", "/админ"),
        new TagDef("/owner", "Чаты и каналы, где вы владелец", "Groups & channels you own/created", "/owner", "/creator", "/владелец"),
        new TagDef("/unread", "Непрочитанные чаты", "Chats with unread messages", "/unread", "/непрочитанные"),
        new TagDef("/mentions", "Непрочитанные @упоминания и реакции", "Unread @mentions & reactions", "/mentions", "/упоминания"),
        new TagDef("/muted", "Чаты без уведомлений (в муте)", "Muted chats", "/muted", "/мут", "/тихие"),
        new TagDef("/unmuted", "Чаты со звуком уведомлений", "Unmuted chats", "/unmuted", "/звук"),
        new TagDef("/pinned", "Закреплённые чаты", "Pinned chats", "/pinned", "/закреп"),
        new TagDef("/archived", "Чаты в Архиве", "Archived chats", "/archived", "/архив"),
        new TagDef("/drafts", "Чаты с черновиками", "Chats with unsent drafts", "/drafts", "/черновики"),
        new TagDef("/forum", "Группы с темами (форумы)", "Supergroups with forum topics", "/forum", "/форум", "/темы"),
        new TagDef("/bots", "Боты и мини-приложения", "Bots & mini apps", "/bots", "/боты"),
        new TagDef("/premium", "Собеседники с Telegram Premium", "Contacts with Telegram Premium", "/premium", "/премиум"),
        new TagDef("/verified", "Верифицированные (с галочкой)", "Verified chats, channels & bots", "/verified", "/галочка"),
        new TagDef("/secret", "Секретные чаты (E2EE)", "Secret encrypted chats", "/secret", "/секретные"),
        new TagDef("/noforwards", "Чаты с запретом копирования/пересылки", "Chats with saving/forwarding restricted", "/noforwards", "/защита"),
    };

    public static final class ParsedQuery {
        public final TagDef tag;
        public final String remainder; // may be "" when standalone "/admin"

        ParsedQuery(TagDef tag, String remainder) {
            this.tag = tag;
            this.remainder = remainder;
        }
    }

    /**
     * Parses a search query starting with "/" into {TagDef, optional remainder}.
     * Returns null if query doesn't start with a complete known tag.
     */
    public static ParsedQuery parse(String rawQuery) {
        if (TextUtils.isEmpty(rawQuery)) return null;
        final String trimmed = rawQuery.trim();
        if (!trimmed.startsWith("/")) return null;
        final int sp = trimmed.indexOf(' ');
        final String token = (sp >= 0 ? trimmed.substring(0, sp) : trimmed).toLowerCase(Locale.ROOT);
        final String rem = sp >= 0 ? trimmed.substring(sp + 1).trim() : "";
        for (TagDef def : ALL_TAGS) {
            for (String al : def.aliases) {
                if (al.equals(token)) {
                    return new ParsedQuery(def, rem);
                }
            }
        }
        return null;
    }

    /**
     * Returns matching command suggestions when user is currently typing a "/" tag token (before space, or partial).
     */
    public static ArrayList<TagDef> suggestCommands(String rawText) {
        final ArrayList<TagDef> out = new ArrayList<>();
        if (rawText == null) return out;
        final String trimmedLeading = rawText.replaceFirst("^\\s+", "");
        if (!trimmedLeading.startsWith("/")) return out;
        // Hide suggestions once user typed "/validtag " with trailing space (tag already chosen!)
        if (trimmedLeading.indexOf(' ') >= 0) return out;

        final String prefix = trimmedLeading.toLowerCase(Locale.ROOT);
        // If exact match with no other prefix matches? Still nice to hide only after space, or show matching ones so user can tap!
        for (TagDef def : ALL_TAGS) {
            boolean match = false;
            for (String al : def.aliases) {
                if (al.startsWith(prefix)) {
                    match = true;
                    break;
                }
            }
            if (!match && "/".equals(prefix)) match = true;
            if (match) out.add(def);
        }
        return out;
    }

    /**
     * Collects all dialogs (from allDialogs +dialogs_dict) matching the given TagDef and optional text remainder.
     */
    public static ArrayList<Object> searchMatchingDialogs(int currentAccount, ParsedQuery pq) {
        final ArrayList<Object> results = new ArrayList<>();
        if (pq == null || pq.tag == null) return results;

        final MessagesController mc = MessagesController.getInstance(currentAccount);
        final ArrayList<TLGen_Dialog> all = mc.getAllDialogs();
        if (all == null) return results;

        final String qLower = pq.remainder != null ? pq.remainder.toLowerCase(Locale.ROOT) : "";
        for (int i = 0; i < all.size(); i++) {
            final TLGen_Dialog d = all.get(i);
            if (d == null || IosgramHiddenChats.isHidden(currentAccount, d.id)) continue;
            if (!matchesDialog(currentAccount, mc, d, pq.tag)) continue;

            final Object peerObj = resolvePeerObject(mc, d.id);
            if (peerObj == null) continue;

            if (!qLower.isEmpty() && !matchesPeerTitle(peerObj, qLower)) {
                continue;
            }
            results.add(peerObj);
        }
        return results;
    }

    private static Object resolvePeerObject(MessagesController mc, long dialogId) {
        if (DialogObject.isEncryptedDialog(dialogId)) {
            return mc.getEncryptedChat(DialogObject.getEncryptedChatId(dialogId));
        } else if (DialogObject.isUserDialog(dialogId)) {
            return mc.getUser(dialogId);
        } else {
            return mc.getChat(-dialogId);
        }
    }

    private static boolean matchesPeerTitle(Object peerObj, String qLower) {
        if (peerObj instanceof TLGen_User) {
            final TLGen_User u = (TLGen_User) peerObj;
            final String name = UserObject.getUserName(u);
            final String un = UserObject.getPublicUsername(u);
            return (name != null && name.toLowerCase(Locale.ROOT).contains(qLower))
                || (un != null && un.toLowerCase(Locale.ROOT).contains(qLower));
        } else if (peerObj instanceof TLGen_Chat) {
            final TLGen_Chat c = (TLGen_Chat) peerObj;
            final String un = ChatObject.getPublicUsername(c);
            return (c.title != null && c.title.toLowerCase(Locale.ROOT).contains(qLower))
                || (un != null && un.toLowerCase(Locale.ROOT).contains(qLower));
        } else if (peerObj instanceof TLRPC.EncryptedChat) {
            final TLRPC.EncryptedChat ec = (TLRPC.EncryptedChat) peerObj;
            final TLGen_User u = MessagesController.getInstance(org.telegram.messenger.UserConfig.selectedAccount).getUser(ec.user_id);
            return u != null && UserObject.getUserName(u).toLowerCase(Locale.ROOT).contains(qLower);
        }
        return false;
    }

    private static boolean matchesDialog(int account, MessagesController mc, TLGen_Dialog d, TagDef tag) {
        final long did = d.id;
        final TLGen_Chat chat = DialogObject.isChatDialog(did) ? mc.getChat(-did) : null;
        final TLGen_User user = DialogObject.isUserDialog(did) ? mc.getUser(did) : null;

        switch (tag.canonical) {
            case "/admin":
                return chat != null && (ChatObject.hasAdminRights(chat) || chat.creator);
            case "/owner":
                return chat != null && chat.creator;
            case "/unread":
                return d.unread_count > 0 || d.unread_mark;
            case "/mentions":
                return d.unread_mentions_count > 0 || d.unread_reactions_count > 0;
            case "/muted":
                return mc.isDialogMuted(did, 0);
            case "/unmuted":
                return !mc.isDialogMuted(did, 0);
            case "/pinned":
                return d.pinned;
            case "/archived":
                return d.folder_id == 1;
            case "/drafts":
                return MediaDataController.getInstance(account).getDraft(did, 0) != null;
            case "/forum":
                return chat != null && ChatObject.isForum(chat);
            case "/bots":
                return user != null && user.bot;
            case "/premium":
                return user != null && user.premium;
            case "/verified":
                return (chat != null && chat.verified) || (user != null && user.verified);
            case "/secret":
                return DialogObject.isEncryptedDialog(did);
            case "/noforwards":
                return (chat != null && chat.noforwards);
            default:
                return false;
        }
    }

    /**
     * Bot-command style floating popup list bound to any search EditText!
     * Pops up right below/above the search bar when typing "/" commands; tapping inserts "/tag ".
     */
    public static final class CommandPopupController {
        private final EditText editText;
        private PopupWindow popupWindow;
        private LinearLayout listContainer;

        /** 33d: only one command popup on screen — a popup of another (hidden) field no longer stays hanging */
        private static CommandPopupController sActive;

        public CommandPopupController(EditText editText) {
            this.editText = editText;
        }

        public EditText getEditText() {
            return editText;
        }

        private Runnable pendingRetry;

        public void onTextChanged(CharSequence s) {
            if (editText == null) {
                dismiss();
                return;
            }
            if (pendingRetry != null) {
                editText.removeCallbacks(pendingRetry);
                pendingRetry = null;
            }
            final String raw = s != null ? s.toString() : "";
            final ArrayList<TagDef> suggestions = suggestCommands(raw);
            if (suggestions.isEmpty()) {
                dismiss();
                return;
            }
            // Phase 8 #3c: on the very first search open / keystroke, editText may still be attaching/laying out/focusing
            if (!editText.isAttachedToWindow() || !editText.isShown() || !editText.hasFocus() || editText.getWidth() <= 0) {
                pendingRetry = () -> {
                    pendingRetry = null;
                    if (editText == null || !editText.isAttachedToWindow() || !editText.isShown()) {
                        return;
                    }
                    final Editable cur = editText.getText();
                    final ArrayList<TagDef> retry = suggestCommands(cur != null ? cur.toString() : "");
                    if (!retry.isEmpty() && (editText.hasFocus() || (cur != null && cur.length() > 0 && cur.charAt(0) == '/'))) {
                        showOrUpdate(retry);
                    }
                };
                editText.postDelayed(pendingRetry, 60);
                return;
            }
            showOrUpdate(suggestions);
        }

        private void showOrUpdate(ArrayList<TagDef> suggestions) {
            final Context context = editText.getContext();
            final boolean dark = Theme.isCurrentThemeDark();

            if (popupWindow == null) {
                final FrameLayout outer = new FrameLayout(context);
                outer.setPadding(dp(10), dp(6), dp(10), dp(8));

                final ScrollView scroll = new ScrollView(context);
                scroll.setVerticalScrollBarEnabled(false);
                final GradientDrawable cardBg = new GradientDrawable();
                cardBg.setCornerRadius(dp(18));
                cardBg.setColor(dark ? 0xF2252528 : 0xF7FFFFFF);
                cardBg.setStroke(dp(0.8f), dark ? 0x33FFFFFF : 0x1E000000);
                scroll.setBackground(cardBg);
                scroll.setElevation(dp(8));

                listContainer = new LinearLayout(context);
                listContainer.setOrientation(LinearLayout.VERTICAL);
                listContainer.setPadding(0, dp(4), 0, dp(4));
                scroll.addView(listContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                outer.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                popupWindow = new PopupWindow(outer, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, false);
                popupWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                popupWindow.setOutsideTouchable(true);
                popupWindow.setInputMethodMode(PopupWindow.INPUT_METHOD_NEEDED);
            }

            listContainer.removeAllViews();
            final int maxRows = Math.min(8, suggestions.size());
            for (int i = 0; i < suggestions.size(); i++) {
                final TagDef def = suggestions.get(i);
                final LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(10), dp(16), dp(10));
                row.setBackground(Theme.getSelectorDrawable(false));

                final TextView cmdTv = new TextView(context);
                cmdTv.setTypeface(IosFonts.semibold());
                cmdTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
                cmdTv.setTextColor(IosColors.accent());
                cmdTv.setText(def.canonical);
                cmdTv.setMinWidth(dp(96));
                row.addView(cmdTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 10, 0));

                final TextView descTv = new TextView(context);
                descTv.setTypeface(IosFonts.regular());
                descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
                descTv.setTextColor(dark ? 0xCCEBEBF5 : 0xCC3C3C43);
                descTv.setSingleLine(true);
                descTv.setEllipsize(TextUtils.TruncateAt.END);
                descTv.setText(def.desc());
                row.addView(descTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

                row.setOnClickListener(v -> {
                    try { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
                    final String insert = def.canonical + " ";
                    editText.setText(insert);
                    final Editable ed = editText.getText();
                    if (ed != null) editText.setSelection(ed.length());
                    dismiss();
                });
                listContainer.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                if (i < suggestions.size() - 1) {
                    final View div = new View(context);
                    div.setBackgroundColor(dark ? 0x1FFFFFFF : 0x14000000);
                    listContainer.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 0, 0, 0));
                }
            }

            final int maxH = dp(maxRows * 42 + 22);
            popupWindow.setHeight(Math.min(maxH, dp(290)));

            if (!popupWindow.isShowing()) {
                if (sActive != null && sActive != this) {
                    sActive.dismiss();
                }
                sActive = this;
                try {
                    final int[] loc = new int[2];
                    editText.getLocationInWindow(loc);
                    final boolean inBottomHalf = loc[1] > AndroidUtilities.displaySize.y / 2;
                    if (inBottomHalf) {
                        final int popH = Math.min(maxH, dp(260));
                        popupWindow.showAtLocation(editText, Gravity.TOP | Gravity.LEFT, 0, Math.max(dp(48), loc[1] - popH - dp(8)));
                    } else {
                        popupWindow.showAsDropDown(editText, 0, dp(4));
                    }
                } catch (Throwable ignore) {
                }
            } else {
                popupWindow.update();
            }
        }

        public void dismiss() {
            if (pendingRetry != null && editText != null) {
                editText.removeCallbacks(pendingRetry);
                pendingRetry = null;
            }
            if (sActive == this) {
                sActive = null;
            }
            if (popupWindow != null && popupWindow.isShowing()) {
                try { popupWindow.dismiss(); } catch (Throwable ignore) {}
            }
        }
    }
}
