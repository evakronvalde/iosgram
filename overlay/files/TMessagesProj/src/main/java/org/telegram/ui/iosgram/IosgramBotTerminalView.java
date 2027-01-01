package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_bots;
import org.telegram.tgnet.tl.TL_keyboard;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.Collections;
import org.telegram.tlgen.*;

/**
 * 33f #5 (re-implemented in 33h): a live chat terminal for ordinary bots pinned to the Mini-App tab when the bot has
 * no WebApp. History (messages.getHistory), new/edited messages via NotificationCenter, inline keyboards (callback /
 * url / web-app buttons), the bot's reply keyboard or command list as quick chips, and an iOS pill composer.
 */
@SuppressLint("ViewConstructor")
public class IosgramBotTerminalView extends FrameLayout implements NotificationCenter.NotificationCenterDelegate {

    public interface Delegate {
        /** inline/reply web-app button → the fragment requests a signed URL and mounts BotWebViewContainer */
        void onOpenBotWebApp(TLGen_User bot, String url, boolean simple);
    }

    private final int currentAccount;
    private final TLGen_User bot;
    private final long dialogId;
    private final Delegate delegate;
    private final boolean dark;
    private final int accent;
    private final int textPrimary;
    private final int textSecondary;
    private final int bubbleIn;
    private final int fieldBg;

    private final ScrollView scroll;
    private final LinearLayout list;
    private final LinearLayout chips;
    private final HorizontalScrollView chipsScroll;
    private final EditText input;
    private final TextView emptyHint;
    private final ArrayList<MessageObject> messages = new ArrayList<>();
    private boolean attached;
    private int historyReq;

    public IosgramBotTerminalView(Context context, int currentAccount, TLGen_User bot, int topPad, int bottomPad, Delegate delegate) {
        super(context);
        this.currentAccount = currentAccount;
        this.bot = bot;
        this.dialogId = bot.id;
        this.delegate = delegate;
        dark = Theme.isCurrentThemeDark();
        accent = Theme.getColor(Theme.key_featuredStickers_addButton);
        textPrimary = dark ? 0xFFFFFFFF : 0xFF000000;
        textSecondary = dark ? 0xFF8E8E93 : 0xFF8A8A8E;
        bubbleIn = dark ? 0xFF262628 : 0xFFE9E9EB;
        fieldBg = dark ? 0xFF1C1C1E : 0xFFF2F2F7;
        setBackgroundColor(dark ? 0xFF000000 : 0xFFFFFFFF);

        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(10), topPad + dp(8), dp(10), dp(10));
        scroll.addView(list, new ScrollView.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        emptyHint = new TextView(context);
        emptyHint.setTextColor(textSecondary);
        emptyHint.setGravity(Gravity.CENTER);
        emptyHint.setTypeface(IosFonts.regular());
        emptyHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        emptyHint.setPadding(dp(24), dp(40), dp(24), dp(16));
        emptyHint.setText(IosgramConfig.t("Загрузка чата с ", "Loading chat with ") + UserObject.getUserName(bot) + "…");
        list.addView(emptyHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final LinearLayout bottom = new LinearLayout(context);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(dark ? 0xF0000000 : 0xF0FFFFFF);
        bottom.setPadding(0, dp(6), 0, bottomPad + dp(8));

        chipsScroll = new HorizontalScrollView(context);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(context);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(dp(10), 0, dp(10), 0);
        chipsScroll.addView(chips);
        bottom.addView(chipsScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 34, 0, 0, 0, 6));

        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), 0, dp(10), 0);
        input = new EditText(context);
        input.setHint(IosgramConfig.t("Сообщение", "Message"));
        input.setHintTextColor(textSecondary);
        input.setTextColor(textPrimary);
        input.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        input.setTypeface(IosFonts.regular());
        input.setMaxLines(4);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(dp(14), dp(8), dp(14), dp(8));
        final GradientDrawable inBg = new GradientDrawable();
        inBg.setColor(fieldBg);
        inBg.setCornerRadius(dp(18));
        inBg.setStroke(Math.max(1, dp(0.5f)), dark ? 0x33FFFFFF : 0x22000000);
        input.setBackground(inBg);
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                sendInput();
                return true;
            }
            return false;
        });
        row.addView(input, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        final TextView send = new TextView(context);
        send.setText("↑");
        send.setTextColor(0xFFFFFFFF);
        send.setGravity(Gravity.CENTER);
        send.setTypeface(IosFonts.semibold());
        send.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
        final GradientDrawable sBg = new GradientDrawable();
        sBg.setShape(GradientDrawable.OVAL);
        sBg.setColor(accent);
        send.setBackground(sBg);
        send.setOnClickListener(v -> sendInput());
        row.addView(send, LayoutHelper.createLinear(34, 34, Gravity.BOTTOM, 8, 0, 0, 1));
        bottom.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        addView(bottom, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
        bottom.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            final int h = b - t;
            if (scroll.getPaddingBottom() != h) {
                scroll.setPadding(0, 0, 0, h);
                scrollToEnd();
            }
        });
        rebuildChips();
        loadHistory();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.didReceiveNewMessages);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.replaceMessagesObjects);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagesDeleted);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.didReceiveNewMessages);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.replaceMessagesObjects);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagesDeleted);
        if (historyReq != 0) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(historyReq, true);
            historyReq = 0;
        }
    }

    /* --------------------------------------------------------------------------------------------- data */

    private void loadHistory() {
        final MessagesController mc = MessagesController.getInstance(currentAccount);
        final TLMethod_messages_getHistory req = new TLMethod_messages_getHistory();
        req.peer = mc.getInputPeer(dialogId);
        req.limit = 40;
        historyReq = ConnectionsManager.getInstance(currentAccount).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            historyReq = 0;
            if (res instanceof TLGen_messages_Messages) {
                final TLGen_messages_Messages r = (TLGen_messages_Messages) res;
                mc.putUsers(r.users, false);
                mc.putChats(r.chats, false);
                messages.clear();
                for (TLRPC.Message m : r.messages) {
                    messages.add(new MessageObject(currentAccount, m, false, false));
                }
                Collections.reverse(messages);
                rebuildList();
            } else {
                emptyHint.setText(err != null && err.text != null ? err.text : IosgramConfig.t("Не удалось загрузить чат", "Could not load the chat"));
            }
        }));
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (account != currentAccount || !attached) return;
        if (id == NotificationCenter.didReceiveNewMessages) {
            if (args.length > 2 && args[2] instanceof Boolean && (Boolean) args[2]) return; // scheduled
            if (!(args[0] instanceof Long) || (Long) args[0] != dialogId) return;
            @SuppressWarnings("unchecked") final ArrayList<MessageObject> arr = (ArrayList<MessageObject>) args[1];
            boolean changed = false;
            for (MessageObject m : arr) {
                if (indexOf(m.getId()) < 0) {
                    messages.add(m);
                    changed = true;
                }
            }
            if (changed) rebuildList();
        } else if (id == NotificationCenter.replaceMessagesObjects) {
            if (!(args[0] instanceof Long) || (Long) args[0] != dialogId) return;
            @SuppressWarnings("unchecked") final ArrayList<MessageObject> arr = (ArrayList<MessageObject>) args[1];
            boolean changed = false;
            for (MessageObject m : arr) {
                final int i = indexOf(m.getId());
                if (i >= 0) {
                    messages.set(i, m);
                    changed = true;
                }
            }
            if (changed) rebuildList();
        } else if (id == NotificationCenter.messagesDeleted) {
            @SuppressWarnings("unchecked") final ArrayList<Integer> ids = (ArrayList<Integer>) args[0];
            final long channelId = args.length > 1 && args[1] instanceof Long ? (Long) args[1] : 0;
            if (channelId != 0) return;
            boolean changed = false;
            for (int i = messages.size() - 1; i >= 0; i--) {
                if (ids.contains(messages.get(i).getId())) {
                    messages.remove(i);
                    changed = true;
                }
            }
            if (changed) rebuildList();
        }
    }

    private int indexOf(int msgId) {
        for (int i = 0; i < messages.size(); i++) {
            final MessageObject m = messages.get(i);
            if (m.getId() == msgId || msgId < 0 && m.getId() == msgId) return i;
        }
        return -1;
    }

    /* --------------------------------------------------------------------------------------------- UI */

    private void rebuildList() {
        list.removeAllViews();
        // drop local "sending" copies once the server copy arrived (same random text, id < 0 → id > 0)
        if (messages.isEmpty()) {
            emptyHint.setText(IosgramConfig.t("Это начало чата с ботом. Нажмите «Старт» или отправьте команду.",
                "This is the beginning of the chat with the bot. Tap “Start” or send a command."));
            list.addView(emptyHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        for (int i = 0; i < messages.size(); i++) {
            list.addView(makeMessageView(messages.get(i)), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));
        }
        rebuildChips();
        scrollToEnd();
    }

    private void scrollToEnd() {
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private View makeMessageView(MessageObject mo) {
        final Context ctx = getContext();
        final boolean out = mo.isOut();
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(out ? Gravity.END : Gravity.START);

        final TextView bubble = new TextView(ctx);
        CharSequence text = mo.messageText;
        if (TextUtils.isEmpty(text) && mo.caption != null) text = mo.caption;
        if (TextUtils.isEmpty(text)) text = IosgramConfig.t("[вложение]", "[attachment]");
        if (mo.isPhoto()) text = "🖼 " + text;
        else if (mo.isVideo()) text = "🎬 " + text;
        else if (mo.isMusic() || mo.isVoice()) text = "🎵 " + text;
        else if (mo.getDocument() != null && !mo.isSticker() && !mo.isAnimatedSticker()) text = "📄 " + text;
        bubble.setText(text);
        bubble.setTextIsSelectable(true);
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        bubble.setTypeface(IosFonts.regular());
        bubble.setTextColor(out ? 0xFFFFFFFF : textPrimary);
        bubble.setLinkTextColor(out ? 0xFFFFFFFF : accent);
        bubble.setPadding(dp(12), dp(7), dp(12), dp(8));
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(out ? accent : bubbleIn);
        bg.setCornerRadius(dp(18));
        bubble.setBackground(bg);
        bubble.setMaxWidth((int) (AndroidUtilities.displaySize.x * 0.78f));
        col.addView(bubble, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, out ? Gravity.END : Gravity.START));

        final TLRPC.ReplyMarkup markup = mo.messageOwner == null ? null : mo.messageOwner.reply_markup;
        if (markup instanceof TLRPC.TL_replyInlineMarkup) {
            final LinearLayout kb = new LinearLayout(ctx);
            kb.setOrientation(LinearLayout.VERTICAL);
            for (TL_keyboard.KeyboardInlineButtonRow r : ((TLRPC.TL_replyInlineMarkup) markup).rows) {
                final LinearLayout rowView = new LinearLayout(ctx);
                rowView.setOrientation(LinearLayout.HORIZONTAL);
                for (TL_keyboard.KeyboardInlineButton b : r.buttons) {
                    final TextView bt = makeChip(b.text, true);
                    bt.setOnClickListener(v -> onInlineButton(mo, b));
                    rowView.addView(bt, LayoutHelper.createLinear(0, 36, 1f, 2, 2, 2, 2));
                }
                kb.addView(rowView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
            col.addView(kb, LayoutHelper.createLinear((int) (AndroidUtilities.displaySize.x * 0.78f / AndroidUtilities.density), LayoutHelper.WRAP_CONTENT, out ? Gravity.END : Gravity.START, 0, 3, 0, 0));
        }
        return col;
    }

    private TextView makeChip(String text, boolean filled) {
        final TextView t = new TextView(getContext());
        t.setText(text);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(IosFonts.medium());
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        t.setTextColor(accent);
        t.setPadding(dp(12), 0, dp(12), 0);
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(filled ? (accent & 0x00FFFFFF) | 0x1F000000 : fieldBg);
        bg.setCornerRadius(dp(filled ? 12 : 17));
        t.setBackground(bg);
        return t;
    }

    /** reply keyboard of the newest bot message wins; otherwise the bot's command list; otherwise /start /help /settings */
    private void rebuildChips() {
        chips.removeAllViews();
        TLRPC.TL_replyKeyboardMarkup kb = null;
        for (int i = messages.size() - 1; i >= 0; i--) {
            final MessageObject m = messages.get(i);
            if (m.isOut() || m.messageOwner == null) continue;
            if (m.messageOwner.reply_markup instanceof TLRPC.TL_replyKeyboardMarkup) kb = (TLRPC.TL_replyKeyboardMarkup) m.messageOwner.reply_markup;
            break;
        }
        if (kb != null) {
            for (TLGen_KeyboardButtonRow r : kb.rows) {
                for (TL_keyboard.KeyboardButton b : r.buttons) {
                    final TextView c = makeChip(b.text, false);
                    c.setOnClickListener(v -> {
                        if (b.type instanceof TL_keyboard.TL_buttonTypeSimpleWebView && delegate != null) {
                            delegate.onOpenBotWebApp(bot, ((TL_keyboard.TL_buttonTypeSimpleWebView) b.type).url, true);
                        } else {
                            send(b.text);
                        }
                    });
                    chips.addView(c, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, 6, 0));
                }
            }
            return;
        }
        final ArrayList<String> cmds = new ArrayList<>();
        final TLGen_UserFull full = MessagesController.getInstance(currentAccount).getUserFull(bot.id);
        if (full != null && full.bot_info instanceof TLGen_BotInfo) {
            for (TLGen_BotCommand c : full.bot_info.commands) {
                if (c != null && !TextUtils.isEmpty(c.command)) cmds.add("/" + c.command);
                if (cmds.size() >= 12) break;
            }
        }
        if (cmds.isEmpty()) {
            Collections.addAll(cmds, "/start", "/help", "/settings");
        } else if (!cmds.contains("/start")) {
            cmds.add(0, "/start");
        }
        for (String c : cmds) {
            final TextView chip = makeChip(c, false);
            chip.setOnClickListener(v -> send(c));
            chips.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, 6, 0));
        }
    }

    private void sendInput() {
        final String t = input.getText() == null ? "" : input.getText().toString().trim();
        if (t.isEmpty()) return;
        input.setText("");
        send(t);
    }

    private void send(String text) {
        SendMessagesHelper.getInstance(currentAccount).sendMessage(SendMessagesHelper.SendMessageParams.of(text, dialogId));
    }

    private void onInlineButton(MessageObject mo, TL_keyboard.KeyboardInlineButton b) {
        final TL_keyboard.InlineButtonType type = b.type;
        if (type instanceof TL_keyboard.TL_inlineButtonTypeUrl) {
            Browser.openUrl(getContext(), ((TL_keyboard.TL_inlineButtonTypeUrl) type).url);
        } else if (type instanceof TL_keyboard.TL_inlineButtonTypeUrlAuth) {
            Browser.openUrl(getContext(), ((TL_keyboard.TL_inlineButtonTypeUrlAuth) type).url);
        } else if (type instanceof TL_keyboard.TL_inlineButtonTypeWebView) {
            if (delegate != null) delegate.onOpenBotWebApp(bot, ((TL_keyboard.TL_inlineButtonTypeWebView) type).url, false);
        } else if (type instanceof TL_keyboard.TL_inlineButtonTypeCallback) {
            final TL_keyboard.TL_inlineButtonTypeCallback cb = (TL_keyboard.TL_inlineButtonTypeCallback) type;
            final TLMethod_messages_getBotCallbackAnswer req = new TLMethod_messages_getBotCallbackAnswer();
            req.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
            req.msg_id = mo.getId();
            req.data = cb.data;
            ConnectionsManager.getInstance(currentAccount).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (!(res instanceof TLGen_messages_BotCallbackAnswer)) return;
                final TLGen_messages_BotCallbackAnswer a = (TLGen_messages_BotCallbackAnswer) res;
                if (!TextUtils.isEmpty(a.url)) {
                    Browser.openUrl(getContext(), a.url);
                } else if (!TextUtils.isEmpty(a.message)) {
                    BulletinFactory.of(this, null).createSimpleBulletin(org.telegram.messenger.R.raw.info, a.message).show();
                }
            }));
        } else {
            BulletinFactory.of(this, null).createSimpleBulletin(org.telegram.messenger.R.raw.info,
                IosgramConfig.t("Эта кнопка доступна в обычном чате с ботом", "This button works in the regular bot chat")).show();
        }
    }
}
