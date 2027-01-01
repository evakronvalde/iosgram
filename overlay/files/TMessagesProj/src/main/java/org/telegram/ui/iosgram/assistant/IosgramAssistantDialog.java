package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_bots;
import org.telegram.tgnet.tl.TL_keyboard;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.poll.PollSendParams;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stories.recorder.StoryEntry;
import org.telegram.ui.Stories.recorder.StoryRecorder;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.ActionButton;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.AttachmentDraft;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.IncomingPayload;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.Message;

import java.io.File;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Integrates the built-in local {@code iOSgram} assistant directly as a native Telegram bot dialog.
 *
 * <p>All synthetic objects (user, full user, bot info, dialog entry, and preview message) live
 * strictly in memory so nothing is ever sent to MTProto or persisted into {@code cache4.db}.
 * Message history remains in {@link IosgramAssistantStore} ({@code iosgram_assistant.db}).
 */
public final class IosgramAssistantDialog {

    /** Synthetic positive user dialog ID (bits 61..63 clear so {@code DialogObject.isUserDialog} is true). */
    public static final long BOT_USER_ID = 9_000_000_777_001L;

    /** Offset applied to local SQLite message IDs so they never collide with real Telegram message IDs. */
    public static final int MSG_ID_OFFSET = 1_900_000_000;

    /** Synthetic preview message ID shown in the chat list when no chat messages exist yet. */
    private static final int PREVIEW_MSG_ID = MSG_ID_OFFSET - 1;

    /** Synthetic message ID carrying the persistent reply keyboard markup. */
    private static final int KEYBOARD_MSG_ID = MSG_ID_OFFSET - 2;

    /** Dedicated queue for light assistant IO (thumbnails, previews, metadata, DB cleanup). */
    static final DispatchQueue ASSISTANT_IO_QUEUE = new DispatchQueue("iosgram_assistant_io");

    /** Separate queue for heavy transcodes/slicing/video-sticker encoding so light IO never stalls. */
    static final DispatchQueue ASSISTANT_HEAVY_QUEUE = new DispatchQueue("iosgram_assistant_heavy");

    /** Dedicated FIFO queue for assistant SQLite writes so the UI thread never blocks on disk IO. */
    static final DispatchQueue ASSISTANT_DB_QUEUE = new DispatchQueue("iosgram_assistant_db");

    /** Activity result code for assistant file picker invoked from {@link ChatActivity}. */
    public static final int REQ_PICK_FILES = 9412;

    private static final String CB_PREFIX = "iga:";

    private static final Session[] SESSIONS = new Session[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Set<Long> GENERATING_BANNERS = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Long> GENERATING_AUDIO_THUMBS = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Long> GENERATING_VIDEO_THUMBS = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final ConcurrentHashMap<String, TLRPC.PhotoSize> AUDIO_THUMB_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, TLRPC.PhotoSize> VIDEO_THUMB_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, int[]> VIDEO_INFO_CACHE = new ConcurrentHashMap<>();

    /** Pre-builds a Telegram PhotoSize thumbnail and probes [width, height, durationSec] for a local video off the UI thread. */
    static int[] prewarmVideoThumb(String videoPath) {
        if (TextUtils.isEmpty(videoPath) || "null".equals(videoPath)) return null;
        final int[] cachedInfo = VIDEO_INFO_CACHE.get(videoPath);
        if (cachedInfo != null && VIDEO_THUMB_CACHE.containsKey(videoPath)) return cachedInfo;
        final File vf = new File(videoPath);
        if (!vf.isFile() || vf.length() <= 0L) return null;
        MediaMetadataRetriever mmr = null;
        Bitmap frame = null;
        int w = 0, h = 0, durSec = 0;
        try {
            mmr = new MediaMetadataRetriever();
            mmr.setDataSource(videoPath);
            final String ws = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            final String hs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            final String ds = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            final String rs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if (!TextUtils.isEmpty(ws)) w = Integer.parseInt(ws.trim());
            if (!TextUtils.isEmpty(hs)) h = Integer.parseInt(hs.trim());
            if (!TextUtils.isEmpty(ds)) durSec = (int) Math.max(1L, Math.round(Long.parseLong(ds.trim()) / 1000.0));
            final int rot = !TextUtils.isEmpty(rs) ? Integer.parseInt(rs.trim()) : 0;
            if ((rot == 90 || rot == 270) && w > 0 && h > 0) {
                final int tmp = w; w = h; h = tmp;
            }
            if (!VIDEO_THUMB_CACHE.containsKey(videoPath)) {
                frame = mmr.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (frame == null) frame = mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (frame != null) {
                    if (w <= 0) w = frame.getWidth();
                    if (h <= 0) h = frame.getHeight();
                    final TLRPC.PhotoSize thumb = ImageLoader.scaleAndSaveImage(frame, 640f, 640f, 84, false);
                    if (thumb != null) VIDEO_THUMB_CACHE.put(videoPath, thumb);
                }
            }
        } catch (Throwable ignore) {
        } finally {
            if (frame != null) try { frame.recycle(); } catch (Throwable ignore) {}
            if (mmr != null) try { mmr.release(); } catch (Throwable ignore) {}
        }
        if (w <= 0) w = 720;
        if (h <= 0) h = 1280;
        final int[] info = new int[]{w, h, durSec};
        VIDEO_INFO_CACHE.put(videoPath, info);
        return info;
    }

    /** Pre-builds a Telegram PhotoSize thumbnail for a local audio cover off the UI thread. */
    static boolean prewarmAudioThumb(String coverPath) {
        if (TextUtils.isEmpty(coverPath) || "null".equals(coverPath)) return false;
        if (AUDIO_THUMB_CACHE.containsKey(coverPath)) return true;
        final File cf = new File(coverPath);
        if (!cf.isFile() || cf.length() <= 0L) return false;
        final Bitmap bmp = IosgramAssistantMedia.decodeScaled(coverPath, 240);
        if (bmp == null) return false;
        try {
            final TLRPC.PhotoSize thumb = ImageLoader.scaleAndSaveImage(bmp, 240f, 240f, 86, false);
            if (thumb != null) {
                AUDIO_THUMB_CACHE.put(coverPath, thumb);
                return true;
            }
        } catch (Throwable ignore) {
        } finally {
            bmp.recycle();
        }
        return false;
    }
    private static boolean introScheduledThisProcess;
    private static long globalRevision = 1L;

    private IosgramAssistantDialog() {
    }

    public static boolean isAssistant(long dialogId) {
        return dialogId == BOT_USER_ID;
    }

    public static boolean isAssistantUsername(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        while (s.startsWith("@")) s = s.substring(1);
        s = s.toLowerCase(Locale.US);
        return IosgramAssistantConfig.BOT_HANDLE.equals(s) || "iosgram_local".equals(s);
    }

    public static boolean matchesSearchQuery(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        if (s.isEmpty()) return false;
        final boolean explicitAt = s.startsWith("@");
        if (explicitAt) s = s.substring(1).trim();
        if (s.isEmpty()) return false;
        final String q = s.toLowerCase(Locale.ROOT);
        final String handle = IosgramAssistantConfig.BOT_HANDLE;
        if (handle.startsWith(q)) {
            return explicitAt || q.length() >= 2;
        }
        if ("iosgram_local".startsWith(q) && q.length() >= handle.length()) {
            return true;
        }
        if (explicitAt) {
            return false;
        }
        if (q.length() >= 2 && ("иосграм".startsWith(q) || "ассистент".startsWith(q) || "assistant".startsWith(q))) {
            return true;
        }
        final String botName = IosgramAssistantConfig.botName();
        return q.length() >= 3 && botName != null && botName.toLowerCase(Locale.ROOT).contains(q);
    }

    public static TLRPC.User getBotUser(int account) {
        final int acc = safeAccount(account);
        if (!UserConfig.getInstance(acc).isClientActivated()) return null;
        final Session s = session(acc);
        s.ensureRegisteredInMemory();
        return s.botUser;
    }

    public static int toTgId(long localId) {
        if (localId <= 0L) return PREVIEW_MSG_ID;
        final long clamped = Math.min(localId, Integer.MAX_VALUE - MSG_ID_OFFSET - 1L);
        return MSG_ID_OFFSET + (int) clamped;
    }

    public static long toLocalId(int tgId) {
        return tgId >= MSG_ID_OFFSET ? (long) (tgId - MSG_ID_OFFSET) : -1L;
    }

    private static int safeAccount(int account) {
        return (account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT) ? account : UserConfig.selectedAccount;
    }

    private static synchronized Session session(int account) {
        final int acc = safeAccount(account);
        Session s = SESSIONS[acc];
        if (s == null) {
            s = new Session(acc);
            SESSIONS[acc] = s;
        }
        return s;
    }

    /** Creates a native {@link ChatActivity} bound to the local assistant bot user. */
    public static ChatActivity createFragment(int account) {
        final int acc = safeAccount(account);
        if (!IosgramAssistantConfig.showInDialogs()) {
            IosgramAssistantConfig.setShowInDialogs(true);
            bumpRevision();
        }
        ensureRegistered(acc);
        final Bundle args = new Bundle();
        args.putLong("user_id", BOT_USER_ID);
        return new ChatActivity(args);
    }

    /** Opens the native assistant dialog from any fragment (or consumes pending payloads if already open). */
    public static void open(BaseFragment from) {
        if (from == null) return;
        AndroidUtilities.runOnUIThread(() -> {
            final int acc = safeAccount(from.getCurrentAccount());
            final Session s = session(acc);
            final ChatActivity active = s.activeChat.get();
            if (from instanceof ChatActivity && ((ChatActivity) from).getDialogId() == BOT_USER_ID) {
                s.attach((ChatActivity) from);
                s.consumePendingFromBridge();
                return;
            }
            if (active != null && active == LaunchActivity.getSafeLastFragment() && !active.isFinished) {
                s.consumePendingFromBridge();
                return;
            }
            if (from.getParentLayout() == null) return;
            from.presentFragment(createFragment(acc));
        });
    }

    /** Toggles whether the assistant appears in the main chat list across all activated accounts. */
    public static void setVisibleInDialogs(boolean visible) {
        IosgramAssistantConfig.setShowInDialogs(visible);
        bumpRevision();
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (!UserConfig.getInstance(a).isClientActivated()) continue;
            final MessagesController mc = MessagesController.getInstance(a);
            if (visible) {
                ensureRegistered(a);
            } else {
                final Session s = SESSIONS[a];
                if (s != null) s.clearDialogCache();
                mc.dialogs_dict.remove(BOT_USER_ID);
                mc.dialogMessage.remove(BOT_USER_ID);
            }
            NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    private static void bumpRevision() {
        globalRevision++;
    }

    /** Registers the synthetic bot user, full user, dialog, and preview message in memory only. */
    public static void ensureRegistered(int account) {
        final int acc = safeAccount(account);
        if (!UserConfig.getInstance(acc).isClientActivated()) return;
        session(acc).ensureRegisteredInMemory();
    }

    /**
     * Returns a shallow cached copy of {@code base} with the assistant dialog inserted when enabled,
     * never mutating {@code base} or touching {@code MessagesController.allDialogs}.
     */
    public static ArrayList<TLRPC.Dialog> withAssistant(int account, ArrayList<TLRPC.Dialog> base) {
        if (!IosgramAssistantConfig.showInDialogs() || base == null) {
            return base;
        }
        return session(account).withAssistant(base);
    }

    /** Shows a one-time, unobtrusive welcome bottom sheet on first launch introducing the assistant. */
    public static void maybeShowIntroSheet(DialogsActivity fragment) {
        if (fragment == null || fragment.isFinished || introScheduledThisProcess) return;
        if (IosgramAssistantConfig.isIntroShown() || !IosgramAssistantConfig.showInDialogs()) return;
        if (!IosgramAssistantConfig.isDialogUnread()) {
            IosgramAssistantConfig.setIntroShown(true);
            return;
        }
        final int acc = safeAccount(fragment.getCurrentAccount());
        if (!UserConfig.getInstance(acc).isClientActivated()) return;
        if (IosgramAssistantStore.get().count(acc) > 0) {
            IosgramAssistantConfig.setIntroShown(true);
            return;
        }
        introScheduledThisProcess = true;
        final WeakReference<DialogsActivity> ref = new WeakReference<>(fragment);
        AndroidUtilities.runOnUIThread(() -> {
            final DialogsActivity dlg = ref.get();
            if (dlg == null || dlg.isFinished || dlg.getParentLayout() == null) return;
            final Activity act = dlg.getParentActivity();
            if (act == null || act.isFinishing() || act.isDestroyed()) return;
            if (LaunchActivity.getSafeLastFragment() != dlg) {
                introScheduledThisProcess = false;
                return;
            }
            if (IosgramAssistantConfig.isIntroShown()) return;
            IosgramAssistantConfig.setIntroShown(true);
            showIntroSheetNow(dlg, act, acc);
        }, 700);
    }

    private static void showIntroSheetNow(DialogsActivity dlg, Context ctx, int account) {
        final Theme.ResourcesProvider rp = dlg.getResourceProvider();
        final boolean dark = IosColors.isDark();
        final int accent = IosColors.accent();
        final int fg = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp);
        final int sub = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp);
        final int cardBg = Theme.getColor(Theme.key_dialogBackground, rp);
        final int accentFg = ColorUtils.calculateLuminance(accent) > 0.56 ? 0xFF0B0B0D : Color.WHITE;

        final BottomSheet[] sheetHolder = new BottomSheet[1];
        final ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);

        final LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));

        // Banner card (1024:640) with animated cat mascot badge
        final FrameLayout hero = new FrameLayout(ctx);
        final ImageView banner = new ImageView(ctx) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int w = MeasureSpec.getSize(widthMeasureSpec);
                final int h = w > 0 ? Math.round(w * 640f / 1024f) : dp(176);
                super.onMeasure(
                    MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
                );
            }
        };
        banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
        banner.setImageDrawable(IosgramAssistantProfileActivity.makeBannerPlaceholder());
        if (Build.VERSION.SDK_INT >= 21) {
            banner.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(18));
                }
            });
            banner.setClipToOutline(true);
        }
        IosgramAssistantProfileActivity.loadBannerAsync(ctx, bmp -> {
            if (bmp != null && !bmp.isRecycled()) {
                banner.setImageBitmap(bmp);
            }
        });
        hero.addView(banner, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        root.addView(hero, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

        // Title & subtitle
        final TextView title = new TextView(ctx);
        title.setText(IosgramConfig.t("Знакомься — iOSgram Ассистент", "Meet iOSgram Assistant"));
        title.setTextColor(fg);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        final TextView desc = new TextView(ctx);
        desc.setText(IosgramConfig.t(
            "Он уже закреплён в списке чатов как обычный бот — с твоей темой, обоями и меню команд.",
            "It is already pinned in your chat list like a regular bot, with your theme, wallpaper, and command menu."
        ));
        desc.setTextColor(sub);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        desc.setGravity(Gravity.CENTER_HORIZONTAL);
        desc.setLineSpacing(dp(2), 1f);
        root.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 6, 0, 6, 16));

        // Feature rows
        final int[][] icons = {
            {R.drawable.msg_customize},
            {R.drawable.msg_photos},
            {R.drawable.msg_forward}
        };
        final String[] rows = {
            IosgramConfig.t("Темы, шрифты и перевод любой строки интерфейса (/lang, /theme)", "Themes, fonts, and editing any UI string (/lang, /theme)"),
            IosgramConfig.t("Фото, баннеры историй 3x1, стикеры, треки, видео и виджеты", "Photos, 3x1 story banners, stickers, tracks, video, and widgets"),
            IosgramConfig.t("Пересылай сообщения из любых чатов — ИИ подключается по желанию", "Forward messages from any chat — optional AI in /settings")
        };
        for (int i = 0; i < rows.length; i++) {
            final LinearLayout line = new LinearLayout(ctx);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            final FrameLayout iconWrap = new FrameLayout(ctx);
            final GradientDrawable iwBg = new GradientDrawable();
            iwBg.setShape(GradientDrawable.OVAL);
            iwBg.setColor(ColorUtils.setAlphaComponent(accent, dark ? 44 : 28));
            iconWrap.setBackground(iwBg);
            final ImageView iv = new ImageView(ctx);
            final Drawable dr = ContextCompat.getDrawable(ctx, icons[i][0]);
            if (dr != null) {
                final Drawable m = dr.mutate();
                m.setColorFilter(new PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN));
                iv.setImageDrawable(m);
            }
            iconWrap.addView(iv, LayoutHelper.createFrame(20, 20, Gravity.CENTER));
            line.addView(iconWrap, LayoutHelper.createLinear(36, 36, 0, 0, 12, 0));

            final TextView tv = new TextView(ctx);
            tv.setText(rows[i]);
            tv.setTextColor(fg);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            tv.setLineSpacing(dp(1.5f), 1f);
            line.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
            root.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, i == rows.length - 1 ? 20 : 12));
        }

        // Primary CTA button
        final TextView openBtn = new TextView(ctx);
        openBtn.setText(IosgramConfig.t("Открыть чат", "Open chat"));
        openBtn.setTextColor(accentFg);
        openBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        openBtn.setTypeface(AndroidUtilities.bold());
        openBtn.setGravity(Gravity.CENTER);
        openBtn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(14), accent, ColorUtils.blendARGB(accent, Color.BLACK, 0.14f)));
        openBtn.setOnClickListener(v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            if (!dlg.isFinished && dlg.getParentLayout() != null) {
                dlg.presentFragment(createFragment(account));
            }
        });
        root.addView(openBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 0, 0, 8));

        // Secondary dismiss button
        final TextView laterBtn = new TextView(ctx);
        laterBtn.setText(IosgramConfig.t("Позже", "Later"));
        laterBtn.setTextColor(accent);
        laterBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
        laterBtn.setTypeface(AndroidUtilities.bold());
        laterBtn.setGravity(Gravity.CENTER);
        laterBtn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(14), Color.TRANSPARENT, ColorUtils.setAlphaComponent(accent, 22)));
        laterBtn.setOnClickListener(v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
        });
        root.addView(laterBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42));

        scroll.addView(root, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        try {
            final BottomSheet sheet = new BottomSheet.Builder(ctx, false, rp)
                .setCustomView(scroll)
                .setApplyTopPadding(false)
                .setApplyBottomPadding(false)
                .create();
            sheet.fixNavigationBar(cardBg);
            sheetHolder[0] = sheet;
            sheet.show();
        } catch (Throwable t) {
            FileLog.e("iosgram_assistant intro sheet failed", t);
        }
    }

    // ---- ChatActivity lifecycle hooks ----

    public static void attachChat(ChatActivity chat) {
        if (chat == null) return;
        session(chat.getCurrentAccount()).attach(chat);
    }

    public static void onChatResume(ChatActivity chat) {
        if (chat == null) return;
        session(chat.getCurrentAccount()).onResume(chat);
    }

    public static void detachChat(ChatActivity chat) {
        if (chat == null) return;
        session(chat.getCurrentAccount()).detach(chat);
    }

    public static boolean onActivityResult(ChatActivity chat, int requestCode, int resultCode, Intent data) {
        if (chat == null || requestCode != REQ_PICK_FILES) return false;
        session(chat.getCurrentAccount()).onActivityResult(chat, resultCode, data);
        return true;
    }

    public static final int MENU_PROFILE = 910;
    public static final int MENU_SETTINGS = 911;
    public static final int MENU_SEARCH = 912;
    public static final int MENU_NEW_CONTEXT = 913;
    public static final int MENU_API_KEYS = 914;
    public static final int MENU_CRASH = 915;
    public static final int MENU_DIAG = 916;
    public static final int MENU_EXPORT = 917;
    public static final int MENU_HELP = 918;
    public static final int MENU_CLEAR = 919;
    public static final int MENU_HIDE = 920;
    public static final int MENU_PROXY = 921;

    public static void populateChatMenu(
        ActionBarMenuItem headerItem,
        int redColor,
        Utilities.Callback<ActionBarMenuItem.Item> trackRed
    ) {
        if (headerItem == null) return;
        headerItem.lazilyAddSubItem(MENU_PROFILE, R.drawable.msg_bot, IosgramConfig.t("О боте", "Bot Info"));
        headerItem.lazilyAddSubItem(MENU_SETTINGS, R.drawable.msg_settings, IosgramConfig.t("Настройки ИИ", "AI Settings"));
        headerItem.lazilyAddSubItem(MENU_PROXY, R.drawable.msg_info, IosgramConfig.t("Прокси / WARP", "Proxy / WARP"));
        headerItem.lazilyAddSubItem(MENU_SEARCH, R.drawable.msg_search, IosgramConfig.t("Поиск по истории", "Search history"));
        headerItem.lazilyAddSubItem(MENU_NEW_CONTEXT, R.drawable.msg_add, IosgramConfig.t("Новый контекст ИИ", "New AI context"));
        headerItem.lazilyAddColoredGap();
        headerItem.lazilyAddSubItem(MENU_API_KEYS, R.drawable.msg_link, IosgramConfig.t("Гайд по API-ключам", "API Key Guide"));
        headerItem.lazilyAddSubItem(MENU_CRASH, R.drawable.msg_info, IosgramConfig.t("Крашлоги", "Crash logs"));
        headerItem.lazilyAddSubItem(MENU_DIAG, R.drawable.msg_info, IosgramConfig.t("Диагностика", "Diagnostics"));
        headerItem.lazilyAddSubItem(MENU_EXPORT, R.drawable.msg_share, IosgramConfig.t("Экспорт истории (.md)", "Export history (.md)"));
        headerItem.lazilyAddSubItem(MENU_HELP, R.drawable.msg_help, IosgramConfig.t("Список команд", "Commands"));
        headerItem.lazilyAddColoredGap();
        headerItem.lazilyAddSubItem(MENU_CLEAR, R.drawable.msg_clear, IosgramConfig.t("Очистить чат", "Clear chat"));
        final ActionBarMenuItem.Item hideItem = headerItem.lazilyAddSubItem(MENU_HIDE, R.drawable.msg_delete, IosgramConfig.t("Скрыть чат", "Hide chat"));
        if (trackRed != null) {
            trackRed.run(hideItem);
        }
        hideItem.setColors(redColor, redColor);
    }

    public static boolean handleChatMenuClick(ChatActivity chat, int id) {
        if (chat == null) return false;
        switch (id) {
            case MENU_PROFILE:
                openProfile(chat, false);
                return true;
            case MENU_SETTINGS:
                openSettings(chat);
                return true;
            case MENU_PROXY:
                runCommand(chat, "/proxy");
                return true;
            case MENU_SEARCH:
                runCommand(chat, "/search");
                return true;
            case MENU_NEW_CONTEXT:
                runCommand(chat, "/new");
                return true;
            case MENU_API_KEYS:
                runCommand(chat, "/keys");
                return true;
            case MENU_CRASH:
                runCommand(chat, "/crash");
                return true;
            case MENU_DIAG:
                runCommand(chat, "/diag");
                return true;
            case MENU_EXPORT:
                runCommand(chat, "/export");
                return true;
            case MENU_HELP:
                runCommand(chat, "/help");
                return true;
            case MENU_CLEAR:
                confirmClear(chat);
                return true;
            case MENU_HIDE:
                confirmHide(chat);
                return true;
            default:
                return false;
        }
    }

    public static void runCommand(ChatActivity chat, String cmd) {
        if (chat == null || TextUtils.isEmpty(cmd)) return;
        final Session s = session(chat.getCurrentAccount());
        s.attach(chat);
        s.ensureMessagesLoaded();
        s.engine.handleAction("send_cmd", cmd);
    }

    public static void confirmClear(ChatActivity chat) {
        if (chat == null || chat.getParentActivity() == null) return;
        final Session s = session(chat.getCurrentAccount());
        s.attach(chat);
        new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
            .setTitle(IosgramConfig.t("Очистить историю?", "Clear chat history?"))
            .setMessage(IosgramConfig.t(
                "Все сообщения в локальном чате ассистента будут удалены.",
                "All messages in the local assistant chat will be deleted."
            ))
            .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
            .setPositiveButton(IosgramConfig.t("Очистить", "Clear"), (d, w) -> {
                s.clearMessages();
                if (chat.getParentActivity() != null) {
                    BulletinFactory.of(chat).createSimpleBulletin(
                        R.raw.info,
                        IosgramConfig.t("История чата очищена", "Chat history cleared")
                    ).show();
                }
            })
            .show();
    }

    public static void confirmHide(ChatActivity chat) {
        if (chat == null || chat.getParentActivity() == null) return;
        final Session s = session(chat.getCurrentAccount());
        s.attach(chat);
        new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
            .setTitle(IosgramConfig.t("Скрыть чат?", "Hide chat?"))
            .setMessage(IosgramConfig.t(
                "Чат исчезнет из списка диалогов. Вернуть его можно в настройках iOSgram.",
                "The chat will be hidden from your dialog list. You can reopen it anytime from iOSgram settings."
            ))
            .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
            .setPositiveButton(IosgramConfig.t("Скрыть", "Hide"), (d, w) -> s.onDeleteDialog(false))
            .show();
    }

    public static void showMoreMenu(
        BaseFragment fragment,
        View anchor,
        Runnable onSettings,
        Utilities.Callback<String> onCommand,
        Runnable onClear,
        Runnable onHide
    ) {
        if (fragment == null || anchor == null) return;
        final ItemOptions opts = ItemOptions.makeOptions(fragment, anchor);
        if (onSettings != null) {
            opts.add(R.drawable.msg_settings, IosgramConfig.t("Настройки ИИ", "AI Settings"), onSettings);
        }
        if (onCommand != null) {
            opts.add(R.drawable.msg_add, IosgramConfig.t("Новый контекст ИИ", "New AI context"), () -> onCommand.run("/new"));
            opts.add(R.drawable.msg_link, IosgramConfig.t("Гайд по API-ключам", "API Key Guide"), () -> onCommand.run("/keys"));
            opts.addGap();
            opts.add(R.drawable.msg_info, IosgramConfig.t("Крашлоги", "Crash logs"), () -> onCommand.run("/crash"));
            opts.add(R.drawable.msg_info, IosgramConfig.t("Диагностика", "Diagnostics"), () -> onCommand.run("/diag"));
            opts.add(R.drawable.msg_info, IosgramConfig.t("Прокси / WARP", "Proxy / WARP"), () -> onCommand.run("/proxy"));
            opts.add(R.drawable.msg_share, IosgramConfig.t("Экспорт истории (.md)", "Export history (.md)"), () -> onCommand.run("/export"));
            opts.add(R.drawable.msg_help, IosgramConfig.t("Список команд", "Commands"), () -> onCommand.run("/help"));
        }
        if (onClear != null || onHide != null) {
            opts.addGap();
            if (onClear != null) {
                opts.add(R.drawable.msg_clear, IosgramConfig.t("Очистить чат", "Clear chat"), onClear);
            }
            if (onHide != null) {
                opts.add(R.drawable.msg_delete, IosgramConfig.t("Скрыть чат", "Hide chat"), true, onHide);
            }
        }
        opts.show();
    }

    public static void openProfile(ChatActivity chat, boolean removeLast) {
        if (chat == null) return;
        session(chat.getCurrentAccount()).openProfile(chat, removeLast);
    }

    public static void openSettings(ChatActivity chat) {
        if (chat == null) return;
        final Session s = session(chat.getCurrentAccount());
        s.attach(chat);
        s.openSettings();
    }

    // ---- MessagesController / MediaDataController hooks ----

    public static void loadUserInfo(int account, int classGuid, Utilities.Callback<TLRPC.UserFull> callback) {
        final Session s = session(account);
        s.ensureRegisteredInMemory();
        final TLRPC.UserFull full = s.userFull;
        AndroidUtilities.runOnUIThread(() -> {
            if (callback != null) {
                callback.run(full);
            }
            NotificationCenter.getInstance(s.account).postNotificationName(NotificationCenter.userInfoDidLoad, BOT_USER_ID, full);
        });
    }

    public static void loadBotInfo(int account, int classGuid, Utilities.Callback<TL_bots.BotInfo> callback) {
        final Session s = session(account);
        s.ensureRegisteredInMemory();
        final TL_bots.BotInfo info = s.botInfo;
        AndroidUtilities.runOnUIThread(() -> {
            if (callback != null) {
                callback.run(info);
            }
            NotificationCenter.getInstance(s.account).postNotificationName(NotificationCenter.botInfoDidLoad, info, classGuid, BOT_USER_ID);
        });
    }

    public static void loadBotKeyboard(int account, MessagesStorage.TopicKey topicKey) {
        if (topicKey == null) return;
        final int acc = safeAccount(account);
        AndroidUtilities.runOnUIThread(() -> {
            final TLRPC.TL_message kbMsg = buildKeyboardMessage();
            NotificationCenter.getInstance(acc).postNotificationName(NotificationCenter.botKeyboardDidLoad, kbMsg, topicKey);
        });
    }

    private static void postBotKeyboard(int account) {
        loadBotKeyboard(account, MessagesStorage.TopicKey.of(BOT_USER_ID, 0L));
    }

    /** Styles an EditText inside assistant AlertDialogs/sheets so text, hint, cursor and border stay readable on both dark and light glass. */
    static EditText styleEditText(Context ctx, EditText et, String hint, boolean multiline, Theme.ResourcesProvider rp) {
        final boolean dark = rp != null ? rp.isDark() : IosColors.isDark();
        final int fg = dark ? 0xFFFFFFFF : 0xFF111114;
        final int hintColor = dark ? 0x8CEBEBF5 : 0x733C3C43;
        final int fill = dark ? 0x24FFFFFF : 0x10000000;
        final int stroke = dark ? 0x26FFFFFF : 0x18000000;
        final int accent = IosColors.accent();
        et.setHint(hint == null ? "" : hint);
        et.setTextColor(fg);
        et.setHintTextColor(hintColor);
        et.setHighlightColor(Theme.multAlpha(accent, 0.30f));
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        final android.graphics.Typeface reg = org.telegram.ui.ios.IosFonts.regular();
        if (reg != null) et.setTypeface(reg);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(fill);
        bg.setStroke(Math.max(1, dp(0.5f)), stroke);
        et.setBackground(bg);
        if (multiline) {
            et.setSingleLine(false);
            et.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            et.setGravity(Gravity.TOP | Gravity.START);
        } else {
            et.setSingleLine(true);
            et.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            et.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                final GradientDrawable cursor = new GradientDrawable();
                cursor.setSize(Math.max(2, dp(2)), dp(18));
                cursor.setCornerRadius(dp(1));
                cursor.setColor(accent);
                et.setTextCursorDrawable(cursor);
            } catch (Throwable ignore) {
            }
        }
        return et;
    }

    private static TL_keyboard.TL_keyboardButton makeReplyBtn(String text, boolean primary) {
        final TL_keyboard.TL_keyboardButton btn = new TL_keyboard.TL_keyboardButton();
        btn.text = text;
        btn.type = new TL_keyboard.TL_buttonTypeDefault();
        if (primary) {
            final TL_keyboard.KeyboardButtonStyle st = new TL_keyboard.KeyboardButtonStyle();
            st.bg_primary = true;
            st.flags |= TLObject.FLAG_0;
            btn.style = st;
        }
        return btn;
    }

    private static TLRPC.TL_message buildKeyboardMessage() {
        final TLRPC.TL_replyKeyboardMarkup markup = new TLRPC.TL_replyKeyboardMarkup();
        markup.resize = true;
        markup.is_persistent = false;
        markup.single_use = false;
        markup.flags = TLObject.FLAG_0;

        final boolean needAi = !IosgramAssistantConfig.hasAnyAiConfigured();

        final TL_keyboard.KeyboardButtonRow r1 = new TL_keyboard.KeyboardButtonRow();
        r1.buttons.add(makeReplyBtn(IosgramConfig.t("Настроить ИИ", "AI Settings"), needAi));
        r1.buttons.add(makeReplyBtn(IosgramConfig.t("Прокси", "Proxy"), false));
        r1.buttons.add(makeReplyBtn(IosgramConfig.t("Помощь", "Help"), false));
        markup.rows.add(r1);

        final TL_keyboard.KeyboardButtonRow r2 = new TL_keyboard.KeyboardButtonRow();
        r2.buttons.add(makeReplyBtn(IosgramConfig.t("Прикрепить", "Attach"), false));
        r2.buttons.add(makeReplyBtn(IosgramConfig.t("Диагностика", "Diagnostics"), false));
        r2.buttons.add(makeReplyBtn(IosgramConfig.t("Темы", "Themes"), false));
        markup.rows.add(r2);

        final TL_keyboard.KeyboardButtonRow r3 = new TL_keyboard.KeyboardButtonRow();
        r3.buttons.add(makeReplyBtn(IosgramConfig.t("Стикерпак", "Stickers"), false));
        r3.buttons.add(makeReplyBtn(IosgramConfig.t("API-ключи", "API Keys"), false));
        r3.buttons.add(makeReplyBtn(IosgramConfig.t("Новый контекст", "New context"), false));
        markup.rows.add(r3);

        final TLRPC.TL_message tl = new TLRPC.TL_message();
        tl.id = KEYBOARD_MSG_ID;
        tl.dialog_id = BOT_USER_ID;
        tl.out = false;
        tl.date = (int) (System.currentTimeMillis() / 1000L);
        tl.peer_id = userPeer(BOT_USER_ID);
        tl.from_id = userPeer(BOT_USER_ID);
        tl.message = "";
        tl.reply_markup = markup;
        tl.flags = TLRPC.MESSAGE_FLAG_HAS_FROM_ID | TLRPC.MESSAGE_FLAG_HAS_MARKUP;
        return tl;
    }

    /** Handles a tap on the assistant's persistent reply keyboard without posting clutter into the chat. */
    public static boolean onReplyKeyboardClick(int account, String rawText) {
        if (TextUtils.isEmpty(rawText)) return false;
        final String t = rawText.trim();
        final Session s = session(account);
        if (t.equals("Настроить ИИ") || t.equals("AI Settings")) {
            s.openSettings();
            return true;
        }
        if (t.equals("Прикрепить") || t.equals("Attach")) {
            final ChatActivity chat = s.activeChat.get();
            if (chat != null && !chat.isFinished) {
                chat.openAttachMenu();
            }
            return true;
        }
        final String cmd;
        if (t.equals("Прокси") || t.equals("Proxy")) cmd = "/proxy";
        else if (t.equals("Помощь") || t.equals("Help")) cmd = "/help";
        else if (t.equals("Диагностика") || t.equals("Diagnostics")) cmd = "/diag";
        else if (t.equals("Темы") || t.equals("Themes")) cmd = "/theme";
        else if (t.equals("Стикерпак") || t.equals("Stickers")) cmd = "/sticker";
        else if (t.equals("API-ключи") || t.equals("API Keys")) cmd = "/keys";
        else if (t.equals("Новый контекст") || t.equals("New context")) cmd = "/new";
        else return false;

        s.ensureMessagesLoaded();
        s.engine.handleAction("send_cmd", cmd);
        return true;
    }

    /** Shows a native-styled context menu tailored to messages inside the assistant dialog. */
    public static boolean showMessageMenu(ChatActivity chat, View anchor, MessageObject tgMsg) {
        if (chat == null || anchor == null || tgMsg == null) return false;
        final Session s = session(chat.getCurrentAccount());
        s.attach(chat);
        s.ensureMessagesLoaded();

        final long localId = toLocalId(tgMsg.getId());
        Message found = null;
        if (localId > 0L) {
            for (int i = s.messages.size() - 1; i >= 0; i--) {
                if (s.messages.get(i).id == localId) {
                    found = s.messages.get(i);
                    break;
                }
            }
            if (found == null) {
                found = IosgramAssistantStore.get().getById(s.account, localId);
            }
        }
        final Message msg = found;
        final String rawText = msg != null && msg.text != null
            ? msg.text.trim()
            : (tgMsg.messageText != null ? tgMsg.messageText.toString().trim() : "");
        final String plainText = rawText.isEmpty() ? "" : IosgramAssistantMarkdown.toTelegramEntities(rawText).text.trim();
        final boolean isBanner = msg != null && msg.mediaType == IosgramAssistantModels.MEDIA_BANNER_GRID;
        final File bannerFile = isBanner ? bannerPreviewFile(msg.id) : null;
        final String mediaPath = isBanner
            ? (bannerFile != null && bannerFile.exists() ? bannerFile.getAbsolutePath() : "")
            : (msg != null && !TextUtils.isEmpty(msg.mediaPath) ? msg.mediaPath : "");
        final int mediaType = isBanner
            ? IosgramAssistantModels.MEDIA_IMAGE
            : (msg != null ? msg.mediaType : IosgramAssistantModels.MEDIA_NONE);
        final boolean hasFile = mediaType != IosgramAssistantModels.MEDIA_NONE
            && !TextUtils.isEmpty(mediaPath) && new File(mediaPath).exists();
        final boolean isPending = msg != null && msg.isPending;
        final boolean isUser = msg != null ? (msg.role == IosgramAssistantModels.ROLE_USER) : tgMsg.isOutOwner();

        final ItemOptions opts = ItemOptions.makeOptions(chat, anchor);
        int count = 0;

        if (!plainText.isEmpty() && !isPending) {
            opts.add(R.drawable.msg_copy, IosgramConfig.t("Копировать", "Copy"), () -> s.copyText(plainText));
            count++;
            if (msg != null && msg.id > 0L) {
                opts.add(R.drawable.msg_edit, IosgramConfig.t("Оформить как пост", "Format as post"),
                    () -> s.engine.handleAction("open_post", rawText));
                opts.add(R.drawable.msg_openin, IosgramConfig.t("Открыть как статью", "Open as article"),
                    () -> s.engine.handleAction("show_html_msg", IosgramAssistantModels.jstr("id", msg.id)));
                count += 2;
            }
            if (!hasFile) {
                opts.add(R.drawable.msg_forward, IosgramConfig.t("Отправить в чат", "Send to chat"),
                    () -> s.shareToChat(rawText, "", IosgramAssistantModels.MEDIA_NONE, ""));
                count++;
            }
        }

        if (hasFile) {
            if (count > 0) opts.addGap();
            final String displayName = msg != null ? msg.meta().optString("name", new File(mediaPath).getName()) : new File(mediaPath).getName();
            final String metaJson = msg != null ? msg.mediaMetaJson : "";
            opts.add(R.drawable.msg_forward, IosgramConfig.t("Отправить в чат", "Send to chat"),
                () -> s.shareToChat("", mediaPath, mediaType, metaJson));
            opts.add(R.drawable.msg_download, IosgramConfig.t("Сохранить на устройство", "Save to device"),
                () -> s.saveFileToDevice(mediaPath, mediaType, displayName));
            count += 2;

            if (msg != null && msg.id > 0L) {
                final String idJson = IosgramAssistantModels.jstr("id", msg.id);
                if (msg.mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                    opts.add(R.drawable.msg_edit, IosgramConfig.t("Редактировать теги", "Edit tags"),
                        () -> s.engine.handleAction("track_edit", idJson));
                    opts.add(R.drawable.msg_text_outlined, IosgramConfig.t("В лапслок", "Lowercase"),
                        () -> s.engine.handleAction("track_case", IosgramAssistantModels.jstr("id", msg.id, "m", IosgramAssistantFonts.CASE_LOWER)));
                    opts.add(R.drawable.msg_text_outlined, IosgramConfig.t("Шрифты", "Fonts"),
                        () -> s.engine.handleAction("track_font_picker", idJson));
                    if (msg.meta().optLong("docId", 0L) != 0L) {
                        opts.add(R.drawable.msg_add, IosgramConfig.t("Применить в «Моей музыке»", "Apply in My Music"),
                            () -> s.engine.handleAction("track_apply_lib", idJson));
                    }
                    count += 3;
                } else if (msg.mediaType == IosgramAssistantModels.MEDIA_IMAGE) {
                    opts.add(R.drawable.msg_photos, IosgramConfig.t("Баннер историй 3x1", "Story banner 3x1"),
                        () -> s.engine.handleAction("img_banner", IosgramAssistantModels.jstr("id", msg.id, "c", 3, "r", 1)));
                    opts.add(R.drawable.msg_sticker, IosgramConfig.t("В стикер 512x512", "To 512x512 sticker"),
                        () -> s.engine.handleAction("img_op", IosgramAssistantModels.jstr("id", msg.id, "op", "sticker")));
                    final Message lastAudio = s.engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_AUDIO);
                    if (lastAudio != null) {
                        opts.add(R.drawable.msg_edit, IosgramConfig.t("На обложку трека", "Set as track cover"),
                            () -> s.engine.handleAction("track_cover", IosgramAssistantModels.jstr("a", lastAudio.id, "i", msg.id)));
                    }
                    count += 2;
                }
            }
        }

        if (isUser && !rawText.isEmpty() && !hasFile) {
            opts.add(R.drawable.msg_retry, IosgramConfig.t("Повторить запрос", "Repeat"),
                () -> s.engine.handleUserSend(rawText, null));
            count++;
        }

        if (isPending) {
            opts.add(R.drawable.msg_clear, IosgramConfig.t("Остановить генерацию", "Stop generation"),
                () -> s.engine.handleAction("cancel_ai", ""));
            count++;
        }

        if (msg != null && msg.id > 0L) {
            if (count > 0) opts.addGap();
            opts.add(R.drawable.msg_delete, IosgramConfig.t("Удалить", "Delete"), true,
                () -> s.deleteMessage(msg.id));
            count++;
        }

        if (count == 0) return false;
        opts.show();
        return true;
    }

    public static void loadMessages(int account, int count, int maxId, int loadType, int classGuid, int loadIndex, int mode) {
        session(account).loadMessages(count, maxId, loadType, classGuid, loadIndex, mode);
    }

    public static void onBotStart(int account, String startParam) {
        session(account).onBotStart(startParam);
    }

    public static void onMarkRead(int account) {
        session(account).onMarkRead();
    }

    public static void onToggleUnread(int account) {
        session(account).onToggleUnread();
    }

    public static void onDeleteMessages(int account, ArrayList<Integer> tgIds) {
        session(account).onDeleteMessages(tgIds);
    }

    public static void onDeleteDialog(int account, boolean onlyHistory) {
        session(account).onDeleteDialog(onlyHistory);
    }

    public static boolean onPinDialog(int account, boolean pin) {
        return session(account).onPinDialog(pin);
    }

    // ---- SendMessagesHelper hooks ----

    public static void onCallbackClick(int account, MessageObject messageObject, TL_keyboard.KeyboardButtonProto button) {
        if (messageObject == null || button == null) return;
        session(account).onCallbackClick(messageObject, button);
    }

    public static void onUserSendParams(int account, SendMessagesHelper.SendMessageParams params) {
        if (params == null) return;
        session(account).onUserSendParams(params);
    }

    public static void onForwardMessages(int account, ArrayList<MessageObject> messages) {
        if (messages == null || messages.isEmpty()) return;
        session(account).onForwardMessages(messages);
    }

    public static void onPrepareSendingMedia(AccountInstance ai, ArrayList<SendMessagesHelper.SendingMediaInfo> media) {
        if (ai == null || media == null || media.isEmpty()) return;
        session(ai.getCurrentAccount()).onPrepareSendingMedia(media);
    }

    public static void onPrepareSendingDocuments(AccountInstance ai, ArrayList<String> paths, ArrayList<String> originalPaths, ArrayList<Uri> uris, String caption, String mime) {
        if (ai == null) return;
        session(ai.getCurrentAccount()).onPrepareSendingDocuments(paths, originalPaths, uris, caption, mime);
    }

    public static void onPrepareSendingVideo(AccountInstance ai, String videoPath, VideoEditedInfo info, CharSequence caption) {
        if (ai == null || TextUtils.isEmpty(videoPath)) return;
        session(ai.getCurrentAccount()).onPrepareSendingVideo(videoPath, info, caption);
    }

    public static void onPrepareSendingAudioDocuments(AccountInstance ai, ArrayList<MessageObject> messageObjects, CharSequence caption) {
        if (ai == null || messageObjects == null || messageObjects.isEmpty()) return;
        session(ai.getCurrentAccount()).onPrepareSendingAudioDocuments(messageObjects, caption);
    }

    // ---- Per-account session ----

    private static final class Session implements IosgramAssistantEngine.Host, NotificationCenter.NotificationCenterDelegate {
        final int account;
        final ArrayList<Message> messages = new ArrayList<>();
        final HashMap<String, ArrayList<Utilities.Callback<File>>> pendingDownloads = new HashMap<>();
        final IosgramAssistantEngine engine;

        WeakReference<ChatActivity> activeChat = new WeakReference<>(null);
        boolean messagesLoaded;
        boolean observingDownloads;
        String pendingPickAction = "";
        String pendingPickPayload = "";
        long revision = 1L;
        String registeredLangTag = "";

        TLRPC.TL_user botUser;
        TL_bots.TL_botInfo botInfo;
        TLRPC.TL_userFull userFull;
        TLRPC.TL_dialog dialog;
        MessageObject previewMessage;

        // Zero-allocation cache for withAssistant() validated across the entire list so updates to any
        // middle/new/old chat (including when pinned chats or Archive sit at index 0) never stay stale.
        ArrayList<TLRPC.Dialog> cachedBaseRef;
        int cachedInsertIdx = -1;
        long cachedRevision = -1L;
        ArrayList<TLRPC.Dialog> cachedResult;

        Session(int account) {
            this.account = account;
            this.engine = new IosgramAssistantEngine(this);
        }

        void clearDialogCache() {
            cachedBaseRef = null;
            cachedInsertIdx = -1;
            cachedResult = null;
        }

        void ensureObservingDownloads() {
            if (!observingDownloads) {
                observingDownloads = true;
                final NotificationCenter nc = NotificationCenter.getInstance(account);
                nc.addObserver(this, NotificationCenter.fileLoaded);
                nc.addObserver(this, NotificationCenter.fileLoadFailed);
            }
        }

        void maybeStopObservingDownloads() {
            if (observingDownloads && activeChat.get() == null && pendingDownloads.isEmpty()) {
                observingDownloads = false;
                final NotificationCenter nc = NotificationCenter.getInstance(account);
                nc.removeObserver(this, NotificationCenter.fileLoaded);
                nc.removeObserver(this, NotificationCenter.fileLoadFailed);
            }
        }

        void attach(ChatActivity chat) {
            ensureRegisteredInMemory();
            activeChat = new WeakReference<>(chat);
            ensureObservingDownloads();
            ASSISTANT_IO_QUEUE.postRunnable(IosgramAssistantConfig::pruneMediaDirIfNeeded);
        }

        void detach(ChatActivity chat) {
            if (activeChat.get() == chat) {
                activeChat = new WeakReference<>(null);
                // Keep in-flight AI generation alive: Session persists updates to SQLite and refreshes UI on return.
                maybeStopObservingDownloads();
            }
        }

        void onResume(ChatActivity chat) {
            attach(chat);
            IosgramAssistantConfig.setIntroShown(true);
            onMarkRead();
            ensureMessagesLoaded();
            if (!messages.isEmpty()) {
                engine.maybePostMorningCard();
            }
            consumePendingFromBridge();
        }

        void consumePendingFromBridge() {
            final IncomingPayload payload = IosgramAssistantBridge.consumePendingPayload(account);
            final String prompt = IosgramAssistantBridge.consumePendingPrompt(account);
            if (payload != null) {
                ensureMessagesLoaded();
                engine.handleIncomingPayload(payload);
            }
            if (!TextUtils.isEmpty(prompt)) {
                ensureMessagesLoaded();
                engine.handleUserSend(prompt, null);
            }
        }

        void ensureMessagesLoaded() {
            if (messagesLoaded) return;
            try {
                IosgramAssistantStore.get().cleanupStalePending(account);
                final List<Message> loaded = IosgramAssistantStore.get().loadRecent(account, 200);
                messages.clear();
                messages.addAll(loaded);
                messagesLoaded = true;
                rebuildPreviewAndDialog();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }

        synchronized void ensureRegisteredInMemory() {
            final MessagesController mc = MessagesController.getInstance(account);
            final String langTag = IosgramConfig.t("ru", "en");
            final boolean langChanged = !langTag.equals(registeredLangTag);

            if (botUser == null || langChanged) {
                registeredLangTag = langTag;
                final TLRPC.TL_user u = new TLRPC.TL_user();
                u.id = BOT_USER_ID;
                u.bot = true;
                u.bot_chat_history = true;
                u.bot_info_version = 1;
                u.first_name = IosgramAssistantConfig.botName();
                u.username = IosgramAssistantConfig.BOT_HANDLE;
                u.access_hash = 1L;
                u.flags = TLObject.FLAG_0 | TLObject.FLAG_1 | TLObject.FLAG_3 | TLObject.FLAG_14 | TLObject.FLAG_15;
                botUser = u;
                botInfo = buildBotInfo();

                final TLRPC.TL_userFull full = new TLRPC.TL_userFull();
                full.id = BOT_USER_ID;
                full.about = IosgramAssistantConfig.botDescription();
                full.bot_info = botInfo;
                full.flags = TLObject.FLAG_1 | TLObject.FLAG_14;
                userFull = full;
            }

            if (mc.getUser(BOT_USER_ID) != botUser) {
                mc.putUser(botUser, true, true);
            }
            if (mc.getUserFull(BOT_USER_ID) != userFull) {
                mc.putFullUserInMemory(BOT_USER_ID, userFull);
            }

            if (!IosgramAssistantConfig.showInDialogs()) {
                return;
            }

            if (dialog == null || previewMessage == null || langChanged) {
                if (!messagesLoaded) {
                    final ArrayList<Message> last = IosgramAssistantStore.get().loadRecent(account, 1);
                    rebuildPreviewFromMessage(last.isEmpty() ? null : last.get(last.size() - 1));
                } else {
                    rebuildPreviewAndDialog();
                }
            }

            if (mc.dialogs_dict.get(BOT_USER_ID) != dialog) {
                mc.dialogs_dict.put(BOT_USER_ID, dialog);
            }
            final ArrayList<MessageObject> curList = mc.dialogMessage.get(BOT_USER_ID);
            if (curList == null || curList.isEmpty() || curList.get(0) != previewMessage) {
                final ArrayList<MessageObject> wrap = new ArrayList<>(1);
                wrap.add(previewMessage);
                mc.dialogMessage.put(BOT_USER_ID, wrap);
            }
        }

        private void rebuildPreviewAndDialog() {
            final Message last = messages.isEmpty() ? null : messages.get(messages.size() - 1);
            rebuildPreviewFromMessage(last);
        }

        private void rebuildPreviewFromMessage(Message last) {
            final MessageObject mo;
            final int date;
            final int topId;
            if (last != null) {
                mo = toMessageObject(account, last);
                date = mo.messageOwner.date;
                topId = mo.getId();
            } else {
                final TLRPC.TL_message tl = new TLRPC.TL_message();
                tl.id = PREVIEW_MSG_ID;
                tl.dialog_id = BOT_USER_ID;
                tl.out = false;
                tl.date = (int) (System.currentTimeMillis() / 1000L);
                tl.peer_id = userPeer(BOT_USER_ID);
                tl.from_id = userPeer(BOT_USER_ID);
                tl.flags = TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
                tl.message = IosgramConfig.t(
                    "Темы, медиа, перевод, стикеры и ИИ — нажми, чтобы начать",
                    "Themes, media, translation, stickers, and AI — tap to start"
                );
                tl.unread = IosgramAssistantConfig.isDialogUnread();
                mo = new MessageObject(account, tl, false, false);
                date = tl.date;
                topId = tl.id;
            }
            previewMessage = mo;

            final TLRPC.TL_dialog d = dialog != null ? dialog : new TLRPC.TL_dialog();
            d.id = BOT_USER_ID;
            d.peer = userPeer(BOT_USER_ID);
            d.folder_id = 0;
            d.pinned = IosgramAssistantConfig.isDialogPinned();
            d.pinnedNum = d.pinned ? (Integer.MAX_VALUE / 2) : 0;
            d.top_message = topId;
            d.last_message_date = date;
            final boolean unread = IosgramAssistantConfig.isDialogUnread();
            d.unread_count = unread ? 1 : 0;
            d.unread_mark = false;
            d.read_inbox_max_id = unread ? 0 : topId;
            d.read_outbox_max_id = topId;
            if (d.notify_settings == null) {
                d.notify_settings = new TLRPC.TL_peerNotifySettings();
            }
            dialog = d;

            if (IosgramAssistantConfig.showInDialogs() && UserConfig.getInstance(account).isClientActivated()) {
                final MessagesController mc = MessagesController.getInstance(account);
                mc.dialogs_dict.put(BOT_USER_ID, d);
                final ArrayList<MessageObject> wrap = new ArrayList<>(1);
                wrap.add(mo);
                mc.dialogMessage.put(BOT_USER_ID, wrap);
            }
            revision++;
            clearDialogCache();
        }

        ArrayList<TLRPC.Dialog> withAssistant(ArrayList<TLRPC.Dialog> base) {
            ensureRegisteredInMemory();
            final TLRPC.Dialog d = dialog;
            if (d == null) return base;

            final int sz = base.size();
            final long rev = revision + (globalRevision << 20);

            // Compute exact target insertion slot while scanning, and reuse cachedResult only if
            // every single reference and the assistant's own sorted position match.
            int targetIdx = -1;
            int cleanCount = 0;
            for (int i = 0; i < sz; i++) {
                final TLRPC.Dialog item = base.get(i);
                if (item != null && item.id == BOT_USER_ID) {
                    continue;
                }
                if (targetIdx < 0 && item != null && !(item instanceof TLRPC.TL_dialogFolder)) {
                    if (d.pinned || (!item.pinned && item.last_message_date <= d.last_message_date)) {
                        targetIdx = cleanCount;
                    }
                }
                cleanCount++;
            }
            if (targetIdx < 0) {
                targetIdx = cleanCount;
            }

            if (cachedBaseRef == base && cachedRevision == rev && cachedInsertIdx == targetIdx
                && cachedResult != null && cachedResult.size() == cleanCount + 1
                && cachedResult.get(targetIdx) == d) {
                boolean same = true;
                int outPos = 0;
                for (int i = 0; i < sz; i++) {
                    final TLRPC.Dialog item = base.get(i);
                    if (item != null && item.id == BOT_USER_ID) {
                        continue;
                    }
                    if (outPos == targetIdx) outPos++;
                    if (cachedResult.get(outPos) != item) {
                        same = false;
                        break;
                    }
                    outPos++;
                }
                if (same) {
                    return cachedResult;
                }
            }

            final ArrayList<TLRPC.Dialog> out = new ArrayList<>(cleanCount + 1);
            int insertedAt = -1;
            for (int i = 0; i < sz; i++) {
                final TLRPC.Dialog item = base.get(i);
                if (item != null && item.id == BOT_USER_ID) {
                    continue;
                }
                if (insertedAt < 0 && out.size() == targetIdx) {
                    out.add(d);
                    insertedAt = targetIdx;
                }
                out.add(item);
            }
            if (insertedAt < 0) {
                insertedAt = out.size();
                out.add(d);
            }

            cachedBaseRef = base;
            cachedInsertIdx = insertedAt;
            cachedRevision = rev;
            cachedResult = out;
            return out;
        }

        void loadMessages(int count, int maxId, int loadType, int classGuid, int loadIndex, int mode) {
            ensureRegisteredInMemory();
            ensureMessagesLoaded();
            final ArrayList<MessageObject> objects = new ArrayList<>();
            int lastMsgId = 0;
            int lastDate = 0;
            if (mode == ChatActivity.MODE_DEFAULT && maxId == 0) {
                for (int i = messages.size() - 1; i >= 0; i--) {
                    final Message msg = messages.get(i);
                    final MessageObject mo = toMessageObject(account, msg);
                    if (msg.mediaType == IosgramAssistantModels.MEDIA_BANNER_GRID) {
                        scheduleBannerPreview(account, msg, this);
                    } else if (msg.mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                        scheduleAudioThumb(account, msg);
                    } else if (msg.mediaType == IosgramAssistantModels.MEDIA_VIDEO || msg.mediaType == IosgramAssistantModels.MEDIA_ROUND) {
                        scheduleVideoThumb(account, msg);
                    }
                    objects.add(mo);
                    if (lastMsgId == 0) {
                        lastMsgId = mo.getId();
                        lastDate = mo.messageOwner.date;
                    }
                }
            } else if (mode == ChatActivity.MODE_DEFAULT && maxId != 0) {
                final long olderThanLocal = toLocalId(maxId);
                final int pageSize = Math.max(1, Math.min(count > 0 ? count : 50, 100));
                if (olderThanLocal > 0L) {
                    final int acc = account;
                    ASSISTANT_DB_QUEUE.postRunnable(() -> {
                        final ArrayList<Message> older = IosgramAssistantStore.get().loadBefore(acc, olderThanLocal, pageSize);
                        AndroidUtilities.runOnUIThread(() -> {
                            final ArrayList<MessageObject> olderObjs = new ArrayList<>(older.size());
                            int lId = 0;
                            int lDate = 0;
                            for (int i = older.size() - 1; i >= 0; i--) {
                                final Message om = older.get(i);
                                final MessageObject mo = toMessageObject(acc, om);
                                olderObjs.add(mo);
                                if (lId == 0) {
                                    lId = mo.getId();
                                    lDate = mo.messageOwner.date;
                                }
                            }
                            final boolean isEnd = older.size() < pageSize;
                            NotificationCenter.getInstance(acc).postNotificationName(
                                NotificationCenter.messagesDidLoad,
                                BOT_USER_ID, olderObjs.size(), olderObjs, false,
                                0, lId, 0, lDate,
                                loadType, isEnd, classGuid, loadIndex, maxId, 0, mode
                            );
                        });
                    });
                    return;
                }
            }
            final int finalLastId = lastMsgId;
            final int finalLastDate = lastDate;
            final int finalCount = objects.size();
            AndroidUtilities.runOnUIThread(() -> {
                final NotificationCenter nc = NotificationCenter.getInstance(account);
                nc.postNotificationName(
                    NotificationCenter.messagesDidLoad,
                    BOT_USER_ID, finalCount, objects, false,
                    0, finalLastId, 0, finalLastDate,
                    loadType, true, classGuid, loadIndex, maxId, 0, mode
                );
                if (botInfo != null) {
                    nc.postNotificationName(NotificationCenter.botInfoDidLoad, botInfo, classGuid, BOT_USER_ID);
                }
                if (userFull != null) {
                    nc.postNotificationName(NotificationCenter.userInfoDidLoad, BOT_USER_ID, userFull);
                }
                if (mode == ChatActivity.MODE_DEFAULT && maxId == 0 && !objects.isEmpty()) {
                    nc.postNotificationName(NotificationCenter.botKeyboardDidLoad, buildKeyboardMessage(), MessagesStorage.TopicKey.of(BOT_USER_ID, 0L));
                }
            });
        }

        void onBotStart(String startParam) {
            AndroidUtilities.runOnUIThread(() -> {
                ensureRegisteredInMemory();
                ensureMessagesLoaded();
                IosgramAssistantConfig.setIntroShown(true);
                IosgramAssistantConfig.setDialogUnread(false);
                if (!messages.isEmpty()) {
                    if (!TextUtils.isEmpty(startParam)) {
                        engine.handleUserSend("/start " + startParam, null);
                    }
                    return;
                }
                IosgramAssistantStore.get().ensureWelcome(account);
                final ArrayList<Message> loaded = IosgramAssistantStore.get().loadRecent(account, 200);
                messages.clear();
                messages.addAll(loaded);
                rebuildPreviewAndDialog();
                if (!messages.isEmpty()) {
                    final ArrayList<MessageObject> arr = new ArrayList<>(messages.size());
                    for (int i = 0; i < messages.size(); i++) {
                        arr.add(toMessageObject(account, messages.get(i)));
                    }
                    NotificationCenter.getInstance(account).postNotificationName(
                        NotificationCenter.didReceiveNewMessages, BOT_USER_ID, arr, false, ChatActivity.MODE_DEFAULT
                    );
                }
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
                postBotKeyboard(account);
            });
        }

        void onMarkRead() {
            if (!IosgramAssistantConfig.isDialogUnread() && (dialog == null || (dialog.unread_count == 0 && !dialog.unread_mark))) {
                return;
            }
            IosgramAssistantConfig.setDialogUnread(false);
            if (dialog != null) {
                dialog.unread_count = 0;
                dialog.unread_mark = false;
                dialog.read_inbox_max_id = dialog.top_message;
                revision++;
                clearDialogCache();
            }
            AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getInstance(account).postNotificationName(
                    NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_READ_DIALOG_MESSAGE
                )
            );
        }

        void onToggleUnread() {
            final boolean next = !IosgramAssistantConfig.isDialogUnread();
            IosgramAssistantConfig.setDialogUnread(next);
            if (dialog != null) {
                dialog.unread_count = next ? 1 : 0;
                dialog.unread_mark = false;
                dialog.read_inbox_max_id = next ? 0 : dialog.top_message;
                revision++;
                clearDialogCache();
            }
            AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getInstance(account).postNotificationName(
                    NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_READ_DIALOG_MESSAGE
                )
            );
        }

        void onDeleteMessages(ArrayList<Integer> tgIds) {
            if (tgIds == null || tgIds.isEmpty()) return;
            AndroidUtilities.runOnUIThread(() -> {
                ensureMessagesLoaded();
                final ArrayList<Integer> removed = new ArrayList<>();
                final ArrayList<String> filesToDelete = new ArrayList<>();
                for (Integer tid : tgIds) {
                    if (tid == null) continue;
                    final long lid = toLocalId(tid);
                    if (lid <= 0L) continue;
                    final int acc = account;
                    ASSISTANT_DB_QUEUE.postRunnable(() -> IosgramAssistantStore.get().delete(acc, lid));
                    for (int i = messages.size() - 1; i >= 0; i--) {
                        if (messages.get(i).id == lid) {
                            final String mp = messages.get(i).mediaPath;
                            if (!TextUtils.isEmpty(mp)) filesToDelete.add(mp);
                            messages.remove(i);
                            break;
                        }
                    }
                    removed.add(tid);
                }
                if (!filesToDelete.isEmpty()) {
                    ASSISTANT_IO_QUEUE.postRunnable(() -> {
                        for (String p : filesToDelete) IosgramAssistantConfig.deleteOwnedMediaFile(p);
                    });
                }
                if (removed.isEmpty()) return;
                rebuildPreviewAndDialog();
                final NotificationCenter nc = NotificationCenter.getInstance(account);
                nc.postNotificationName(NotificationCenter.messagesDeleted, removed, 0L, false);
                nc.postNotificationName(NotificationCenter.dialogsNeedReload);
            });
        }

        void onDeleteDialog(boolean onlyHistory) {
            AndroidUtilities.runOnUIThread(() -> {
                if (onlyHistory) {
                    clearMessages();
                } else {
                    setVisibleInDialogs(false);
                    final ChatActivity chat = activeChat.get();
                    if (chat != null && !chat.isFinished) {
                        chat.finishFragment();
                    }
                }
            });
        }

        boolean onPinDialog(boolean pin) {
            IosgramAssistantConfig.setDialogPinned(pin);
            if (dialog != null) {
                dialog.pinned = pin;
                dialog.pinnedNum = pin ? (Integer.MAX_VALUE / 2) : 0;
                revision++;
                clearDialogCache();
            }
            AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload)
            );
            return true;
        }

        void onCallbackClick(MessageObject messageObject, TL_keyboard.KeyboardButtonProto button) {
            final byte[] raw = button.getData();
            if (raw == null || raw.length == 0) return;
            final String token = new String(raw, StandardCharsets.UTF_8);
            if (!token.startsWith(CB_PREFIX)) return;
            final String[] parts = token.substring(CB_PREFIX.length()).split(":");
            if (parts.length != 3) return;
            final long localId;
            final int rowIdx;
            final int colIdx;
            try {
                localId = Long.parseLong(parts[0]);
                rowIdx = Integer.parseInt(parts[1]);
                colIdx = Integer.parseInt(parts[2]);
            } catch (NumberFormatException e) {
                return;
            }
            AndroidUtilities.runOnUIThread(() -> {
                ensureMessagesLoaded();
                Message found = null;
                for (int i = messages.size() - 1; i >= 0; i--) {
                    if (messages.get(i).id == localId) {
                        found = messages.get(i);
                        break;
                    }
                }
                if (found == null) {
                    found = IosgramAssistantStore.get().getById(account, localId);
                }
                if (found == null || found.buttons == null || rowIdx < 0 || rowIdx >= found.buttons.size()) return;
                final ArrayList<ActionButton> row = found.buttons.get(rowIdx);
                if (row == null || colIdx < 0 || colIdx >= row.size()) return;
                final ActionButton btn = row.get(colIdx);
                if (btn == null || TextUtils.isEmpty(btn.action)) return;
                engine.handleAction(btn.action, btn.payload);
            });
        }

        void onUserSendParams(SendMessagesHelper.SendMessageParams params) {
            final String text = !TextUtils.isEmpty(params.message) ? params.message
                : (!TextUtils.isEmpty(params.caption) ? params.caption : "");
            final String trimmed = text.trim();
            final String path = params.path;
            final TLRPC.TL_document doc = params.document;
            final TLRPC.TL_photo photo = params.photo;
            final VideoEditedInfo vei = params.videoEditedInfo;

            AndroidUtilities.runOnUIThread(() -> {
                ensureMessagesLoaded();
                if (TextUtils.isEmpty(path) && doc == null && photo == null) {
                    if ("/start".equalsIgnoreCase(trimmed) && messages.isEmpty()) {
                        onBotStart("");
                        return;
                    }
                    if (!trimmed.isEmpty()) {
                        if (onReplyKeyboardClick(account, trimmed)) {
                            return;
                        }
                        engine.handleUserSend(trimmed, null);
                    }
                    return;
                }
                ASSISTANT_IO_QUEUE.postRunnable(() -> {
                    final ArrayList<AttachmentDraft> drafts = new ArrayList<>();
                    final AttachmentDraft d = importFromParams(path, doc, photo, vei);
                    if (d != null) drafts.add(d);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (drafts.isEmpty() && doc != null && doc.id != 0L) {
                            final TLRPC.TL_message tmp = new TLRPC.TL_message();
                            tmp.id = -1;
                            tmp.dialog_id = BOT_USER_ID;
                            tmp.message = trimmed;
                            final TLRPC.TL_messageMediaDocument mm = new TLRPC.TL_messageMediaDocument();
                            mm.document = doc;
                            mm.flags = 1;
                            tmp.media = mm;
                            tmp.flags = TLRPC.MESSAGE_FLAG_HAS_MEDIA;
                            final MessageObject mo = new MessageObject(account, tmp, false, false);
                            engine.handleIncomingPayload(new IncomingPayload(new ArrayList<>(Collections.singletonList(mo)), 0L, ""));
                            return;
                        }
                        if (drafts.isEmpty() && trimmed.isEmpty()) return;
                        engine.handleUserSend(trimmed, drafts);
                    });
                });
            });
        }

        private AttachmentDraft importFromParams(String path, TLRPC.TL_document doc, TLRPC.TL_photo photo, VideoEditedInfo vei) {
            File src = !TextUtils.isEmpty(path) ? new File(path) : null;
            if ((src == null || !src.exists()) && doc != null) {
                src = FileLoader.getInstance(account).getPathToAttach(doc, true);
            }
            if ((src == null || !src.exists()) && photo != null && !photo.sizes.isEmpty()) {
                final TLRPC.PhotoSize best = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 2560);
                if (best != null) src = FileLoader.getInstance(account).getPathToAttach(best, true);
            }
            if (src == null || !src.exists()) return null;

            String name = src.getName();
            String mime = doc != null ? doc.mime_type : "";
            int mediaType = IosgramAssistantMedia.classifyMediaType(mime, IosgramAssistantMedia.extensionOf(name));
            String metaJson = "";
            if (doc != null) {
                boolean isVoice = false;
                boolean isRound = false;
                boolean isSticker = false;
                String title = "";
                String performer = "";
                int dur = 0;
                for (int i = 0; i < doc.attributes.size(); i++) {
                    final TLRPC.DocumentAttribute a = doc.attributes.get(i);
                    if (a instanceof TLRPC.TL_documentAttributeFilename && !TextUtils.isEmpty(a.file_name)) {
                        name = a.file_name;
                    } else if (a instanceof TLRPC.TL_documentAttributeAudio) {
                        isVoice = a.voice;
                        title = a.title != null ? a.title : "";
                        performer = a.performer != null ? a.performer : "";
                        dur = (int) Math.round(a.duration);
                    } else if (a instanceof TLRPC.TL_documentAttributeVideo) {
                        isRound = a.round_message;
                        dur = (int) Math.round(a.duration);
                    } else if (a instanceof TLRPC.TL_documentAttributeSticker) {
                        isSticker = true;
                    }
                }
                if (isVoice) {
                    mediaType = IosgramAssistantModels.MEDIA_VOICE;
                } else if (isRound) {
                    mediaType = IosgramAssistantModels.MEDIA_ROUND;
                } else if (isSticker) {
                    mediaType = IosgramAssistantModels.MEDIA_STICKER;
                } else if (!TextUtils.isEmpty(title) || !TextUtils.isEmpty(performer) || mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                    mediaType = IosgramAssistantModels.MEDIA_AUDIO;
                    metaJson = IosgramAssistantEngine.buildTrackMetaJson(
                        title, performer, "", dur, "", doc.id, false,
                        IosgramAssistantMedia.extensionOf(src.getAbsolutePath()));
                }
            } else if (photo != null) {
                mediaType = IosgramAssistantModels.MEDIA_IMAGE;
            } else if (vei != null && vei.roundVideo) {
                mediaType = IosgramAssistantModels.MEDIA_ROUND;
            }
            return new AttachmentDraft(mediaType, src.getAbsolutePath(), name, metaJson);
        }

        void onForwardMessages(ArrayList<MessageObject> list) {
            final ArrayList<MessageObject> copy = new ArrayList<>(list);
            AndroidUtilities.runOnUIThread(() -> {
                ensureRegisteredInMemory();
                ensureObservingDownloads();
                ensureMessagesLoaded();
                engine.handleIncomingPayload(new IncomingPayload(copy, 0L, ""));
            });
        }

        void onPrepareSendingMedia(ArrayList<SendMessagesHelper.SendingMediaInfo> media) {
            final ArrayList<SendMessagesHelper.SendingMediaInfo> copy = new ArrayList<>(media);
            final Context ctx = ApplicationLoader.applicationContext;
            ASSISTANT_IO_QUEUE.postRunnable(() -> {
                final ArrayList<AttachmentDraft> drafts = new ArrayList<>();
                String caption = "";
                for (int i = 0; i < copy.size(); i++) {
                    final SendMessagesHelper.SendingMediaInfo info = copy.get(i);
                    if (info == null) continue;
                    if (TextUtils.isEmpty(caption) && !TextUtils.isEmpty(info.caption)) {
                        caption = info.caption;
                    }
                    final String p = !TextUtils.isEmpty(info.paintPath) ? info.paintPath
                        : (!TextUtils.isEmpty(info.path) ? info.path : info.imagePath);
                    if (!TextUtils.isEmpty(p) && new File(p).exists()) {
                        final File f = new File(p);
                        final int mt = info.isVideo ? IosgramAssistantModels.MEDIA_VIDEO
                            : IosgramAssistantMedia.classifyMediaType("", IosgramAssistantMedia.extensionOf(f.getName()));
                        drafts.add(new AttachmentDraft(mt, f.getAbsolutePath(), f.getName(), ""));
                    } else if (info.uri != null && ctx != null) {
                        final IosgramAssistantMedia.CopiedUri cu = IosgramAssistantMedia.copyFromUri(ctx, info.uri);
                        if (cu != null && cu.file != null && cu.file.exists()) {
                            drafts.add(new AttachmentDraft(cu.mediaType, cu.file.getAbsolutePath(), cu.displayName, ""));
                        }
                    }
                }
                final String finalCap = caption.trim();
                AndroidUtilities.runOnUIThread(() -> {
                    if (drafts.isEmpty() && finalCap.isEmpty()) return;
                    ensureMessagesLoaded();
                    engine.handleUserSend(finalCap, drafts);
                });
            });
        }

        void onPrepareSendingDocuments(ArrayList<String> paths, ArrayList<String> originalPaths, ArrayList<Uri> uris, String caption, String mime) {
            final ArrayList<String> pCopy = paths != null ? new ArrayList<>(paths) : null;
            final ArrayList<Uri> uCopy = uris != null ? new ArrayList<>(uris) : null;
            final Context ctx = ApplicationLoader.applicationContext;
            ASSISTANT_IO_QUEUE.postRunnable(() -> {
                final ArrayList<AttachmentDraft> drafts = new ArrayList<>();
                if (pCopy != null) {
                    for (int i = 0; i < pCopy.size(); i++) {
                        final String p = pCopy.get(i);
                        if (TextUtils.isEmpty(p)) continue;
                        final File f = new File(p);
                        if (!f.exists()) continue;
                        final int mt = IosgramAssistantMedia.classifyMediaType(mime, IosgramAssistantMedia.extensionOf(f.getName()));
                        drafts.add(new AttachmentDraft(mt, f.getAbsolutePath(), f.getName(), ""));
                    }
                }
                if (uCopy != null && ctx != null) {
                    for (int i = 0; i < uCopy.size(); i++) {
                        final Uri u = uCopy.get(i);
                        if (u == null) continue;
                        final IosgramAssistantMedia.CopiedUri cu = IosgramAssistantMedia.copyFromUri(ctx, u);
                        if (cu != null && cu.file != null && cu.file.exists()) {
                            drafts.add(new AttachmentDraft(cu.mediaType, cu.file.getAbsolutePath(), cu.displayName, ""));
                        }
                    }
                }
                final String finalCap = caption == null ? "" : caption.trim();
                AndroidUtilities.runOnUIThread(() -> {
                    if (drafts.isEmpty() && finalCap.isEmpty()) return;
                    ensureMessagesLoaded();
                    engine.handleUserSend(finalCap, drafts);
                });
            });
        }

        void onPrepareSendingVideo(String videoPath, VideoEditedInfo info, CharSequence caption) {
            final File f = new File(videoPath);
            final String cap = caption == null ? "" : caption.toString().trim();
            final boolean isRound = info != null && info.roundVideo;
            AndroidUtilities.runOnUIThread(() -> {
                if (!f.exists() && cap.isEmpty()) return;
                ensureMessagesLoaded();
                final ArrayList<AttachmentDraft> drafts = new ArrayList<>();
                if (f.exists()) {
                    drafts.add(new AttachmentDraft(
                        isRound ? IosgramAssistantModels.MEDIA_ROUND : IosgramAssistantModels.MEDIA_VIDEO,
                        f.getAbsolutePath(), f.getName(), ""
                    ));
                }
                engine.handleUserSend(cap, drafts);
            });
        }

        void onPrepareSendingAudioDocuments(ArrayList<MessageObject> list, CharSequence caption) {
            final ArrayList<MessageObject> copy = new ArrayList<>(list);
            final String cap = caption == null ? "" : caption.toString().trim();
            ASSISTANT_IO_QUEUE.postRunnable(() -> {
                final ArrayList<AttachmentDraft> drafts = new ArrayList<>();
                final ArrayList<MessageObject> remoteMissing = new ArrayList<>();
                for (int i = 0; i < copy.size(); i++) {
                    final MessageObject mo = copy.get(i);
                    if (mo == null || mo.messageOwner == null) continue;
                    final String p = mo.messageOwner.attachPath;
                    final TLRPC.Document doc = mo.getDocument();
                    final AttachmentDraft d = importFromParams(p, doc instanceof TLRPC.TL_document ? (TLRPC.TL_document) doc : null, null, null);
                    if (d != null) {
                        drafts.add(d);
                    } else if (doc != null && doc.id != 0L) {
                        remoteMissing.add(mo);
                    }
                }
                AndroidUtilities.runOnUIThread(() -> {
                    ensureMessagesLoaded();
                    if (!drafts.isEmpty() || (remoteMissing.isEmpty() && !cap.isEmpty())) {
                        engine.handleUserSend(cap, drafts);
                    }
                    if (!remoteMissing.isEmpty()) {
                        ensureObservingDownloads();
                        engine.handleIncomingPayload(new IncomingPayload(remoteMissing, 0L, ""));
                    }
                });
            });
        }

        void onActivityResult(ChatActivity chat, int resultCode, Intent data) {
            final String act = pendingPickAction;
            final String pay = pendingPickPayload;
            pendingPickAction = "";
            pendingPickPayload = "";
            if (resultCode != Activity.RESULT_OK || data == null) return;
            final Context ctx = chat.getParentActivity();
            if (ctx == null) return;
            final ArrayList<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) {
                final ClipData cd = data.getClipData();
                for (int i = 0; i < Math.min(8, cd.getItemCount()); i++) {
                    final Uri u = cd.getItemAt(i).getUri();
                    if (u != null) uris.add(u);
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            if (uris.isEmpty()) return;
            ASSISTANT_IO_QUEUE.postRunnable(() -> {
                final ArrayList<AttachmentDraft> imported = new ArrayList<>();
                for (Uri u : uris) {
                    final IosgramAssistantMedia.CopiedUri cu = IosgramAssistantMedia.copyFromUri(ctx, u);
                    if (cu != null && cu.file != null && cu.file.exists()) {
                        imported.add(new AttachmentDraft(cu.mediaType, cu.file.getAbsolutePath(), cu.displayName, ""));
                    }
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (imported.isEmpty()) {
                        showToast(IosgramConfig.t("Не удалось прочитать файл", "Could not read file"));
                        return;
                    }
                    ensureMessagesLoaded();
                    if (!TextUtils.isEmpty(act)) {
                        engine.onPickedFileForAction(act, pay, imported.get(0));
                    } else {
                        engine.handleUserSend("", imported);
                    }
                });
            });
        }

        void openProfile(ChatActivity chat, boolean removeLast) {
            attach(chat);
            chat.presentFragment(new IosgramAssistantProfileActivity(
                this::refreshHeader,
                this::clearMessages,
                cmd -> {
                    if (TextUtils.isEmpty(cmd)) return;
                    ensureMessagesLoaded();
                    engine.handleAction("send_cmd", cmd);
                },
                () -> onDeleteDialog(false)
            ), removeLast);
        }

        // ---- NotificationCenter (file download completion) ----

        @Override
        public void didReceivedNotification(int id, int acc, Object... args) {
            if (acc != account || args == null || args.length == 0) return;
            final String fileName = args[0] instanceof String ? (String) args[0] : null;
            if (TextUtils.isEmpty(fileName)) return;
            final ArrayList<Utilities.Callback<File>> cbs = pendingDownloads.remove(fileName);
            if (cbs == null || cbs.isEmpty()) {
                maybeStopObservingDownloads();
                return;
            }
            final File loaded = (id == NotificationCenter.fileLoaded && args.length > 1 && args[1] instanceof File)
                ? (File) args[1] : null;
            final File result = (loaded != null && loaded.exists() && loaded.length() > 0L) ? loaded : null;
            for (int i = 0; i < cbs.size(); i++) {
                try { cbs.get(i).run(result); } catch (Throwable ignore) {}
            }
            maybeStopObservingDownloads();
        }

        // ---- IosgramAssistantEngine.Host ----

        @Override public int getAccount() { return account; }
        @Override public BaseFragment getFragment() { return activeChat.get(); }
        @Override public List<Message> getMessages() { return new ArrayList<>(messages); }

        private long lastPendingDbWriteMs;

        @Override
        public void addMessage(Message m) {
            if (m == null) return;
            ensureMessagesLoaded();
            if (m.id <= 0L) {
                m.id = IosgramAssistantStore.get().allocateId();
            }
            final Message snap = m.copyForDb();
            final int acc = account;
            ASSISTANT_DB_QUEUE.postRunnable(() -> IosgramAssistantStore.get().insert(acc, snap));
            messages.add(m);
            final MessageObject mo = toMessageObject(account, m);
            if (m.mediaType == IosgramAssistantModels.MEDIA_BANNER_GRID) {
                scheduleBannerPreview(account, m, this);
            } else if (m.mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                scheduleAudioThumb(account, m);
            } else if (m.mediaType == IosgramAssistantModels.MEDIA_VIDEO || m.mediaType == IosgramAssistantModels.MEDIA_ROUND) {
                scheduleVideoThumb(account, m);
            }
            rebuildPreviewAndDialog();
            final ArrayList<MessageObject> arr = new ArrayList<>(1);
            arr.add(mo);
            final NotificationCenter nc = NotificationCenter.getInstance(account);
            nc.postNotificationName(NotificationCenter.didReceiveNewMessages, BOT_USER_ID, arr, false, ChatActivity.MODE_DEFAULT);
            nc.postNotificationName(NotificationCenter.dialogsNeedReload);
        }

        @Override
        public void updateMessage(Message m) {
            if (m == null) return;
            ensureMessagesLoaded();
            // Do not resurrect stale background updates for messages removed by clearMessages().
            boolean exists = false;
            boolean isLast = false;
            for (int i = messages.size() - 1; i >= 0; i--) {
                if (messages.get(i).id == m.id) {
                    messages.set(i, m);
                    exists = true;
                    isLast = (i == messages.size() - 1);
                    break;
                }
            }
            if (!exists) return;
            final long now = System.currentTimeMillis();
            final boolean persistNow = !m.isPending || (now - lastPendingDbWriteMs >= 1500L);
            if (persistNow) {
                lastPendingDbWriteMs = now;
                final Message snap = m.copyForDb();
                final int acc = account;
                ASSISTANT_DB_QUEUE.postRunnable(() -> IosgramAssistantStore.get().update(acc, snap));
            }
            final MessageObject mo = toMessageObject(account, m);
            if (m.mediaType == IosgramAssistantModels.MEDIA_BANNER_GRID) {
                scheduleBannerPreview(account, m, this);
            } else if (m.mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                scheduleAudioThumb(account, m);
            } else if (m.mediaType == IosgramAssistantModels.MEDIA_VIDEO || m.mediaType == IosgramAssistantModels.MEDIA_ROUND) {
                scheduleVideoThumb(account, m);
            }
            if (isLast && persistNow) {
                rebuildPreviewAndDialog();
            }
            final ArrayList<MessageObject> arr = new ArrayList<>(1);
            arr.add(mo);
            final NotificationCenter nc = NotificationCenter.getInstance(account);
            nc.postNotificationName(NotificationCenter.replaceMessagesObjects, BOT_USER_ID, arr);
            if (isLast && persistNow) {
                nc.postNotificationName(NotificationCenter.dialogsNeedReload);
            }
        }

        @Override
        public void deleteMessage(long id) {
            final ArrayList<Integer> list = new ArrayList<>(1);
            list.add(toTgId(id));
            onDeleteMessages(list);
        }

        @Override
        public void clearMessages() {
            engine.cancelActiveAi();
            engine.clearLastAiContext();
            final ArrayList<String> filesToDelete = new ArrayList<>();
            for (Message m : messages) {
                if (m != null && !TextUtils.isEmpty(m.mediaPath)) {
                    filesToDelete.add(m.mediaPath);
                }
            }
            final int acc = account;
            ASSISTANT_DB_QUEUE.postRunnable(() -> IosgramAssistantStore.get().clear(acc));
            if (!filesToDelete.isEmpty()) {
                ASSISTANT_IO_QUEUE.postRunnable(() -> {
                    for (String p : filesToDelete) IosgramAssistantConfig.deleteOwnedMediaFile(p);
                });
            }
            messages.clear();
            messagesLoaded = true;
            rebuildPreviewAndDialog();
            final NotificationCenter nc = NotificationCenter.getInstance(account);
            nc.postNotificationName(NotificationCenter.removeAllMessagesFromDialog, BOT_USER_ID, false, null);
            nc.postNotificationName(NotificationCenter.dialogsNeedReload);
            AndroidUtilities.runOnUIThread(() -> postBotKeyboard(account));
        }

        @Override
        public void refreshHeader() {
            registeredLangTag = "";
            ensureRegisteredInMemory();
            final NotificationCenter nc = NotificationCenter.getInstance(account);
            nc.postNotificationName(
                NotificationCenter.updateInterfaces,
                MessagesController.UPDATE_MASK_NAME | MessagesController.UPDATE_MASK_STATUS
            );
            nc.postNotificationName(NotificationCenter.dialogsNeedReload);
            postBotKeyboard(account);
        }

        @Override
        public void openSettings() {
            final ChatActivity chat = activeChat.get();
            final Context ctx = chat != null ? chat.getParentActivity() : null;
            if (ctx == null) return;
            IosgramAssistantSettingsSheet.show(ctx, this::refreshHeader, this::clearMessages);
        }

        @Override
        public void openFilePicker(String mime, String pendingAction, String pendingPayload) {
            final ChatActivity chat = activeChat.get();
            if (chat == null || chat.isFinished) {
                showToast(IosgramConfig.t("Откройте чат с ассистентом", "Open the assistant chat"));
                return;
            }
            if (TextUtils.isEmpty(pendingAction)) {
                pendingPickAction = "";
                pendingPickPayload = "";
                chat.openAttachMenu();
                return;
            }
            pendingPickAction = pendingAction;
            pendingPickPayload = pendingPayload == null ? "" : pendingPayload;
            final String effMime = TextUtils.isEmpty(mime) ? "*/*" : mime;
            final String title = effMime.startsWith("image/")
                ? IosgramConfig.t("Выбрать изображение", "Choose image")
                : (effMime.startsWith("audio/")
                    ? IosgramConfig.t("Выбрать аудио", "Choose audio")
                    : IosgramConfig.t("Выбрать файл", "Choose file"));
            try {
                final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType(effMime);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                chat.startActivityForResult(Intent.createChooser(intent, title), REQ_PICK_FILES);
            } catch (Throwable e) {
                try {
                    final Intent fallback = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    fallback.addCategory(Intent.CATEGORY_OPENABLE);
                    fallback.setType(effMime);
                    chat.startActivityForResult(fallback, REQ_PICK_FILES);
                } catch (Throwable e2) {
                    FileLog.e(e2);
                    showToast(IosgramConfig.t("Не удалось открыть выбор файла", "Could not open file picker"));
                }
            }
        }

        @Override
        public void saveFileToDevice(String path, int mediaType, String displayName) {
            final ChatActivity chat = activeChat.get();
            final Context ctx = chat != null ? chat.getParentActivity() : null;
            if (ctx == null || TextUtils.isEmpty(path)) return;
            if (!IosgramAssistantConfig.isAllowedLocalMediaPath(path)) {
                showToast(IosgramConfig.t("Недопустимый путь к файлу", "Invalid file path"));
                return;
            }
            final int type = mediaType == IosgramAssistantModels.MEDIA_IMAGE ? 0
                : (mediaType == IosgramAssistantModels.MEDIA_VIDEO ? 1
                : (mediaType == IosgramAssistantModels.MEDIA_AUDIO ? 3 : 2));
            MediaController.saveFile(path, ctx, type, displayName, guessMime(path, mediaType),
                uri -> AndroidUtilities.runOnUIThread(() ->
                    showToast(IosgramConfig.t("Сохранено на устройство", "Saved to device"))
                ));
        }

        @Override
        public void saveFilesBatch(List<String> paths, List<String> names, int mediaType) {
            final ChatActivity chat = activeChat.get();
            final Context ctx = chat != null ? chat.getParentActivity() : null;
            if (ctx == null || paths == null || paths.isEmpty()) return;
            final int type = mediaType == IosgramAssistantModels.MEDIA_IMAGE ? 0 : 2;
            int saved = 0;
            for (int i = 0; i < paths.size(); i++) {
                final String p = paths.get(i);
                if (!IosgramAssistantConfig.isAllowedLocalMediaPath(p)) continue;
                final String n = (names != null && i < names.size()) ? names.get(i) : new File(p).getName();
                MediaController.saveFile(p, ctx, type, n, guessMime(p, mediaType));
                saved++;
            }
            showToast(IosgramConfig.t("Сохранено файлов: ", "Saved files: ") + saved);
        }

        @Override
        public void shareToChat(String text, String path, int mediaType, String metaJson) {
            final ChatActivity chat = activeChat.get();
            if (chat == null) {
                showToast(IosgramConfig.t("Открой чат ассистента ещё раз", "Please reopen the assistant chat"));
                return;
            }
            if (!TextUtils.isEmpty(path) && !IosgramAssistantConfig.isAllowedLocalMediaPath(path)) {
                showToast(IosgramConfig.t("Недопустимый путь к файлу", "Invalid file path"));
                return;
            }
            final Bundle args = new Bundle();
            args.putBoolean("onlySelect", true);
            args.putInt("dialogsType", 0);
            args.putBoolean("canSelectTopics", true);
            final DialogsActivity dialogs = new DialogsActivity(args);
            dialogs.setDelegate((fragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
                if (dids == null || dids.isEmpty()) return true;
                final AccountInstance ai = AccountInstance.getInstance(account);
                JSONObject meta = new JSONObject();
                try { if (!TextUtils.isEmpty(metaJson)) meta = new JSONObject(metaJson); } catch (Throwable ignore) {}
                final boolean effNotify = !meta.optBoolean("silent", false) && notify;
                final int effSched = meta.optInt("schedule", 0) > 0 ? meta.optInt("schedule") : scheduleDate;
                final boolean forceDraft = meta.optBoolean("draft", false);
                final String rawCaption = !TextUtils.isEmpty(text) && (mediaType == IosgramAssistantModels.MEDIA_IMAGE)
                    ? text : (message == null ? "" : message.toString());
                final IosgramAssistantMarkdown.TelegramParsed parsedCap = IosgramAssistantMarkdown.toTelegramEntities(rawCaption);
                final IosgramAssistantMarkdown.TelegramParsed parsedText = IosgramAssistantMarkdown.toTelegramEntities(text);

                for (MessagesStorage.TopicKey key : dids) {
                    final MessageObject topMsg = key.topicId != 0 ? makeTopicMessage(account, key.dialogId, (int) key.topicId) : null;
                    if (mediaType == IosgramAssistantModels.MEDIA_NONE || TextUtils.isEmpty(path)) {
                        if (forceDraft || (!meta.has("silent") && !meta.has("schedule"))) {
                            MediaDataController.getInstance(account).saveDraft(
                                key.dialogId, (int) key.topicId, parsedText.text, parsedText.entities, null, false, 0
                            );
                        } else {
                            final SendMessagesHelper.SendMessageParams sp = SendMessagesHelper.SendMessageParams.of(
                                parsedText.text, key.dialogId, null, topMsg, null, true, parsedText.entities, null, null,
                                effNotify, effSched, 0, null, false
                            );
                            ai.getSendMessagesHelper().sendMessage(sp);
                        }
                    } else if (mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                        sendAudioToDialog(ai, key.dialogId, path, metaJson, parsedCap.text, effNotify, effSched);
                    } else if (mediaType == IosgramAssistantModels.MEDIA_ROUND) {
                        sendRoundVideoToDialog(ai, key.dialogId, topMsg, path, effNotify, effSched);
                    } else if (mediaType == IosgramAssistantModels.MEDIA_STICKER) {
                        final String mime = path.toLowerCase(Locale.US).endsWith(".webm") ? "video/webm" : "image/webp";
                        SendMessagesHelper.prepareSendingDocument(ai, path, path, null, "", mime,
                            key.dialogId, null, topMsg, null, null, null, effNotify, effSched, null, null, false);
                    } else if (mediaType == IosgramAssistantModels.MEDIA_IMAGE) {
                        final boolean asDoc = meta.optBoolean("asDoc", false);
                        if (asDoc) {
                            SendMessagesHelper.prepareSendingDocument(ai, path, path, null, parsedCap.text, guessMime(path, mediaType),
                                key.dialogId, null, topMsg, null, null, null, effNotify, effSched, null, null, false);
                        } else {
                            SendMessagesHelper.prepareSendingPhoto(ai, path, null, key.dialogId, null, topMsg, null,
                                parsedCap.text, parsedCap.entities, null, null, 0, null, effNotify, effSched, 0, null);
                        }
                    } else {
                        SendMessagesHelper.prepareSendingDocument(ai, path, path, null, parsedCap.text, guessMime(path, mediaType),
                            key.dialogId, null, topMsg, null, null, null, effNotify, effSched, null, null, false);
                    }
                }
                fragment.finishFragment();
                final boolean savedDraft = (mediaType == IosgramAssistantModels.MEDIA_NONE || TextUtils.isEmpty(path))
                    && (forceDraft || (!meta.has("silent") && !meta.has("schedule")));
                showToast(savedDraft
                    ? IosgramConfig.t("Текст добавлен в черновик чата", "Saved as draft in chat")
                    : IosgramConfig.t("Отправлено в выбранный чат", "Sent to selected chat"));
                return true;
            });
            chat.presentFragment(dialogs);
        }

        @Override
        public void shareBannerBatch(List<String> paths, boolean asDocument) {
            final ChatActivity chat = activeChat.get();
            if (chat == null || paths == null || paths.isEmpty()) return;
            final Bundle args = new Bundle();
            args.putBoolean("onlySelect", true);
            args.putInt("dialogsType", 0);
            args.putBoolean("canSelectTopics", true);
            final DialogsActivity dialogs = new DialogsActivity(args);
            dialogs.setDelegate((fragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
                if (dids == null || dids.isEmpty()) return true;
                final AccountInstance ai = AccountInstance.getInstance(account);
                for (MessagesStorage.TopicKey key : dids) {
                    final MessageObject topMsg = key.topicId != 0 ? makeTopicMessage(account, key.dialogId, (int) key.topicId) : null;
                    for (int i = 0; i < paths.size(); i++) {
                        final String p = paths.get(i);
                        final String cap = (i + 1) + "/" + paths.size();
                        if (asDocument) {
                            SendMessagesHelper.prepareSendingDocument(ai, p, p, null, cap, "image/jpeg",
                                key.dialogId, null, topMsg, null, null, null, notify, scheduleDate, null, null, false);
                        } else {
                            SendMessagesHelper.prepareSendingPhoto(ai, p, null, key.dialogId, null, topMsg, null,
                                cap, null, null, null, 0, null, notify, scheduleDate, 0, null);
                        }
                    }
                }
                fragment.finishFragment();
                showToast(IosgramConfig.t("Отправлено частей: ", "Sent tiles: ") + paths.size());
                return true;
            });
            chat.presentFragment(dialogs);
        }

        @Override
        public void sharePoll(PollSendParams params, boolean silent, int scheduleDate) {
            final ChatActivity chat = activeChat.get();
            if (chat == null || params == null) return;
            final Bundle args = new Bundle();
            args.putBoolean("onlySelect", true);
            args.putInt("dialogsType", 0);
            args.putBoolean("canSelectTopics", true);
            final DialogsActivity dialogs = new DialogsActivity(args);
            dialogs.setDelegate((fragment, dids, message, param, notify, sched, repeat, topicsFragment) -> {
                if (dids == null || dids.isEmpty()) return true;
                final AccountInstance ai = AccountInstance.getInstance(account);
                final int effSched = scheduleDate > 0 ? scheduleDate : sched;
                for (MessagesStorage.TopicKey key : dids) {
                    final MessageObject topMsg = key.topicId != 0 ? makeTopicMessage(account, key.dialogId, (int) key.topicId) : null;
                    SendMessagesHelper.prepareSendingPoll(ai, params, key.dialogId, null, topMsg, null, null,
                        !silent && notify, effSched, null, 0L, 0L, null);
                }
                fragment.finishFragment();
                showToast(IosgramConfig.t("Опрос отправлен", "Poll sent"));
                return true;
            });
            chat.presentFragment(dialogs);
        }

        @Override
        public void shareTodo(TLRPC.TodoList todo, boolean silent, int scheduleDate) {
            final ChatActivity chat = activeChat.get();
            if (chat == null || todo == null) return;
            final Bundle args = new Bundle();
            args.putBoolean("onlySelect", true);
            args.putInt("dialogsType", 0);
            args.putBoolean("canSelectTopics", true);
            final DialogsActivity dialogs = new DialogsActivity(args);
            dialogs.setDelegate((fragment, dids, message, param, notify, sched, repeat, topicsFragment) -> {
                if (dids == null || dids.isEmpty()) return true;
                final AccountInstance ai = AccountInstance.getInstance(account);
                final int effSched = scheduleDate > 0 ? scheduleDate : sched;
                for (MessagesStorage.TopicKey key : dids) {
                    final MessageObject topMsg = key.topicId != 0 ? makeTopicMessage(account, key.dialogId, (int) key.topicId) : null;
                    final SendMessagesHelper.SendMessageParams p = SendMessagesHelper.SendMessageParams.of(
                        (TLRPC.TL_messageMediaPoll) null, key.dialogId, null, topMsg, null, null, !silent && notify, effSched, 0
                    );
                    final TLRPC.TL_messageMediaToDo mediaTodo = new TLRPC.TL_messageMediaToDo();
                    mediaTodo.todo = todo;
                    p.todo = mediaTodo;
                    ai.getSendMessagesHelper().sendMessage(p);
                }
                fragment.finishFragment();
                showToast(IosgramConfig.t("Чеклист отправлен", "Checklist sent"));
                return true;
            });
            chat.presentFragment(dialogs);
        }

        @Override
        public void openStoryEditor(String imagePath) {
            final ChatActivity chat = activeChat.get();
            final Activity act = chat != null ? chat.getParentActivity() : null;
            if (act == null || TextUtils.isEmpty(imagePath)) return;
            final File f = new File(imagePath);
            if (!f.exists()) {
                showToast(IosgramConfig.t("Файл не найден", "File not found"));
                return;
            }
            try {
                final StoryEntry entry = StoryEntry.fromPhotoShoot(f, 0);
                entry.isShare = true;
                entry.fileDeletable = false;
                StoryRecorder.getInstance(act, account).openEdit(null, entry, 0, true);
            } catch (Throwable e) {
                FileLog.e(e);
                showToast(IosgramConfig.t("Не удалось открыть редактор историй", "Could not open story editor"));
            }
        }

        @Override
        public void promptEditTrack(long msgId, String curTitle, String curArtist, String curAlbum) {
            final ChatActivity chat = activeChat.get();
            final Context ctx = chat != null ? chat.getParentActivity() : null;
            if (ctx == null) return;
            final Theme.ResourcesProvider rp = chat.getResourceProvider();
            final LinearLayout wrap = new LinearLayout(ctx);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setPadding(dp(20), dp(10), dp(20), dp(4));
            final EditText etTitle = styleEditText(ctx, new EditText(ctx), IosgramConfig.t("Название трека", "Track title"), false, rp);
            etTitle.setText(curTitle == null ? "" : curTitle);
            etTitle.setSelection(etTitle.getText().length());
            final EditText etArtist = styleEditText(ctx, new EditText(ctx), IosgramConfig.t("Исполнитель", "Artist"), false, rp);
            etArtist.setText(curArtist == null ? "" : curArtist);
            final EditText etAlbum = styleEditText(ctx, new EditText(ctx), IosgramConfig.t("Альбом (необязательно)", "Album (optional)"), false, rp);
            etAlbum.setText(curAlbum == null ? "" : curAlbum);
            wrap.addView(etTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
            wrap.addView(etArtist, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
            wrap.addView(etAlbum, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            new AlertDialog.Builder(ctx, rp)
                .setTitle(IosgramConfig.t("Редактировать теги", "Edit track tags"))
                .setView(wrap)
                .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
                .setPositiveButton(IosgramConfig.t("Применить", "Apply"), (d, w) ->
                    engine.onTrackManualEdit(msgId,
                        etTitle.getText().toString().trim(),
                        etArtist.getText().toString().trim(),
                        etAlbum.getText().toString().trim())
                )
                .show();
        }

        @Override
        public void promptTextInput(String title, String hint, Utilities.Callback<String> cb) {
            final ChatActivity chat = activeChat.get();
            final Context ctx = chat != null ? chat.getParentActivity() : null;
            if (ctx == null) return;
            final Theme.ResourcesProvider rp = chat.getResourceProvider();
            final LinearLayout wrap = new LinearLayout(ctx);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setPadding(dp(20), dp(10), dp(20), dp(4));
            final EditText et = styleEditText(ctx, new EditText(ctx), hint, true, rp);
            et.setMinLines(1);
            et.setMaxLines(5);
            wrap.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            new AlertDialog.Builder(ctx, rp)
                .setTitle(title)
                .setView(wrap)
                .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
                .setPositiveButton("OK", (d, w) -> {
                    final String val = et.getText() == null ? "" : et.getText().toString().trim();
                    if (!val.isEmpty() && cb != null) cb.run(val);
                })
                .show();
        }

        @Override
        public void showHtml(String title, String html) {
            final ChatActivity chat = activeChat.get();
            final Context ctx = chat != null ? chat.getParentActivity() : null;
            if (ctx == null) return;
            IosgramAssistantMarkdown.showHtmlSheet(ctx, title, html);
        }

        @Override
        public void showToast(String text) {
            final ChatActivity chat = activeChat.get();
            if (chat == null || TextUtils.isEmpty(text)) return;
            try {
                BulletinFactory.of(chat).createSimpleBulletin(R.raw.info, text).show();
            } catch (Throwable ignore) {
            }
        }

        @Override
        public void copyText(String text) {
            if (TextUtils.isEmpty(text)) return;
            AndroidUtilities.addToClipboard(text);
            final ChatActivity chat = activeChat.get();
            if (chat == null) return;
            try {
                BulletinFactory.of(chat).createCopyBulletin(IosgramConfig.t("Скопировано", "Copied")).show();
            } catch (Throwable ignore) {
            }
        }

        @Override
        public void requestDownloadMessage(MessageObject mo, Utilities.Callback<File> onDone) {
            if (mo == null || onDone == null) return;
            final FileLoader fl = FileLoader.getInstance(account);
            if (mo.messageOwner != null && !TextUtils.isEmpty(mo.messageOwner.attachPath)) {
                final File af = new File(mo.messageOwner.attachPath);
                if (af.exists() && af.length() > 0L) {
                    onDone.run(af);
                    return;
                }
            }
            if (mo.messageOwner != null) {
                final File ex = fl.getPathToMessage(mo.messageOwner, false, false);
                if (ex != null && ex.exists() && ex.length() > 0L) {
                    onDone.run(ex);
                    return;
                }
                final File exCache = fl.getPathToMessage(mo.messageOwner, true, false);
                if (exCache != null && exCache.exists() && exCache.length() > 0L) {
                    onDone.run(exCache);
                    return;
                }
            }
            String key = "";
            if (mo.isPhoto() && mo.photoThumbs != null && !mo.photoThumbs.isEmpty()) {
                final TLRPC.PhotoSize best = FileLoader.getClosestPhotoSizeWithSize(mo.photoThumbs, 2560);
                if (best != null) {
                    final File pf = fl.getPathToAttach(best, true);
                    if (pf != null && pf.exists() && pf.length() > 0L) {
                        onDone.run(pf);
                        return;
                    }
                    key = FileLoader.getAttachFileName(best);
                }
            } else if (mo.getDocument() != null) {
                final File df = fl.getPathToAttach(mo.getDocument(), true);
                if (df != null && df.exists() && df.length() > 0L) {
                    onDone.run(df);
                    return;
                }
                key = FileLoader.getAttachFileName(mo.getDocument());
            }
            if (TextUtils.isEmpty(key)) {
                onDone.run(null);
                return;
            }
            ensureObservingDownloads();
            ArrayList<Utilities.Callback<File>> list = pendingDownloads.get(key);
            if (list == null) {
                list = new ArrayList<>(1);
                pendingDownloads.put(key, list);
            }
            list.add(onDone);
            IosgramAssistantEngine.startDownload(account, mo);
        }
    }

    // ---- TL builders & media conversion ----

    private static TLRPC.TL_peerUser userPeer(long uid) {
        final TLRPC.TL_peerUser p = new TLRPC.TL_peerUser();
        p.user_id = uid;
        return p;
    }

    private static TL_bots.TL_botInfo buildBotInfo() {
        final TL_bots.TL_botInfo info = new TL_bots.TL_botInfo();
        info.user_id = BOT_USER_ID;
        info.description = IosgramAssistantConfig.botDescription();
        info.menu_button = new TL_bots.TL_botMenuButtonCommands();
        info.flags = 1 | 2 | 4 | 8;

        final String[][] cmds = {
            {"lang", IosgramConfig.t("Редактировать язык и все строки", "Edit language & all strings")},
            {"theme", IosgramConfig.t("Создать или изменить тему (.attheme)", "Create or edit theme (.attheme)")},
            {"widget", IosgramConfig.t("Telegram HTML-виджеты", "Telegram HTML widgets")},
            {"sticker", IosgramConfig.t("Стикеры, эмодзи и стикерпаки", "Stickers, emoji & packs")},
            {"post", IosgramConfig.t("Конструктор поста, опроса, чеклиста", "Post, poll & checklist builder")},
            {"banner", IosgramConfig.t("Нарезать баннер историй (3x1)", "Slice story banner (3x1)")},
            {"font", IosgramConfig.t("Красивые шрифты для текста", "Fancy Unicode fonts")},
            {"lower", IosgramConfig.t("Перевести в лапслок", "Convert to lowercase")},
            {"calc", IosgramConfig.t("Калькулятор и валюты", "Calculator & currency")},
            {"clean", IosgramConfig.t("Убрать UTM-метки из ссылки", "Strip tracking params")},
            {"anon", IosgramConfig.t("Скрыть телефоны, почту, карты", "Redact personal data")},
            {"diag", IosgramConfig.t("Диагностика iOSgram", "Diagnostics")},
            {"proxy", IosgramConfig.t("Подбор прокси / WARP и разбор логов", "Proxy / WARP tuning & log analysis")},
            {"settings", IosgramConfig.t("Настроить провайдер ИИ и ключ", "AI provider & key settings")},
            {"help", IosgramConfig.t("Полный список команд", "Full command list")},
            {"clear", IosgramConfig.t("Очистить историю чата", "Clear chat history")}
        };
        for (String[] c : cmds) {
            final TLRPC.TL_botCommand bc = new TLRPC.TL_botCommand();
            bc.command = c[0];
            bc.description = c[1];
            info.commands.add(bc);
        }
        return info;
    }

    private static MessageObject toMessageObject(int account, Message m) {
        final TLRPC.TL_message tl = new TLRPC.TL_message();
        tl.id = toTgId(m.id);
        tl.dialog_id = BOT_USER_ID;
        tl.out = (m.role == IosgramAssistantModels.ROLE_USER);
        tl.date = (int) (Math.max(1L, m.timeMs) / 1000L);
        tl.peer_id = userPeer(BOT_USER_ID);
        tl.from_id = userPeer(tl.out ? UserConfig.getInstance(account).getClientUserId() : BOT_USER_ID);
        tl.flags = TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
        tl.unread = false;
        tl.media_unread = false;

        // Text + optional forwarded quote block
        final StringBuilder fullText = new StringBuilder();
        final ArrayList<TLRPC.MessageEntity> entities = new ArrayList<>();
        if (!TextUtils.isEmpty(m.quoteText) || !TextUtils.isEmpty(m.quoteTitle)) {
            final int qStart = fullText.length();
            if (!TextUtils.isEmpty(m.quoteTitle)) {
                final int tStart = fullText.length();
                fullText.append(m.quoteTitle.trim());
                final TLRPC.TL_messageEntityBold bold = new TLRPC.TL_messageEntityBold();
                bold.offset = tStart;
                bold.length = fullText.length() - tStart;
                entities.add(bold);
                if (!TextUtils.isEmpty(m.quoteText)) {
                    fullText.append('\n');
                }
            }
            if (!TextUtils.isEmpty(m.quoteText)) {
                String qt = m.quoteText.trim();
                if (qt.length() > 420) qt = qt.substring(0, 420) + "...";
                fullText.append(qt);
            }
            final int qLen = fullText.length() - qStart;
            if (qLen > 0) {
                final TLRPC.TL_messageEntityBlockquote bq = new TLRPC.TL_messageEntityBlockquote();
                bq.offset = qStart;
                bq.length = qLen;
                entities.add(bq);
            }
            if (!TextUtils.isEmpty(m.text)) {
                fullText.append("\n\n");
            }
        }

        String bodyRaw = m.text == null ? "" : m.text;
        if (m.mediaType != IosgramAssistantModels.MEDIA_NONE
            && m.mediaType != IosgramAssistantModels.MEDIA_BANNER_GRID
            && TextUtils.isEmpty(m.mediaPath)
            && m.meta().optBoolean("loading", false)) {
            final JSONObject meta = m.meta();
            final String t = meta.optString("title", "");
            final String ar = meta.optString("artist", "");
            final String nm = meta.optString("name", "");
            final String label = (!ar.isEmpty() && !t.isEmpty()) ? (ar + " — " + t) : (!t.isEmpty() ? t : nm);
            final String prefix = label.isEmpty()
                ? IosgramConfig.t("Скачиваю медиа...", "Downloading media...")
                : IosgramConfig.t("Скачиваю: " + label + "...", "Downloading: " + label + "...");
            bodyRaw = bodyRaw.trim().isEmpty() ? prefix : (prefix + "\n" + bodyRaw);
        }
        if (m.isPending) {
            if (bodyRaw.trim().isEmpty()) {
                bodyRaw = IosgramConfig.t("Думаю...", "Thinking...");
            }
        }
        if (!bodyRaw.isEmpty()) {
            final int baseOffset = fullText.length();
            final IosgramAssistantMarkdown.TelegramParsed parsed = IosgramAssistantMarkdown.toTelegramEntities(bodyRaw);
            fullText.append(parsed.text);
            if (parsed.entities != null) {
                for (int i = 0; i < parsed.entities.size(); i++) {
                    final TLRPC.MessageEntity e = parsed.entities.get(i);
                    e.offset += baseOffset;
                    entities.add(e);
                }
            }
        }

        tl.message = fullText.toString();
        if (!entities.isEmpty()) {
            tl.entities = entities;
            tl.flags |= TLRPC.MESSAGE_FLAG_HAS_ENTITIES;
        }

        // Media attachment (all local via attachPath)
        boolean hasLocalFile = false;
        if (m.mediaType == IosgramAssistantModels.MEDIA_BANNER_GRID) {
            final File preview = bannerPreviewFile(m.id);
            if (preview != null && preview.exists() && preview.length() > 0L) {
                attachPhotoMedia(tl, preview);
                hasLocalFile = true;
            }
        } else if (m.mediaType != IosgramAssistantModels.MEDIA_NONE && !TextUtils.isEmpty(m.mediaPath)) {
            final File f = new File(m.mediaPath);
            if (f.exists() && f.length() > 0L) {
                if (m.mediaType == IosgramAssistantModels.MEDIA_IMAGE) {
                    attachPhotoMedia(tl, f);
                } else {
                    attachDocumentMedia(tl, f, m.mediaType, m.meta());
                }
                hasLocalFile = true;
            }
        }

        // Inline keyboard buttons (native Telegram 13.4.6 TL_keyboard + KeyboardButtonStyle)
        if (m.buttons != null && !m.buttons.isEmpty()) {
            final TLRPC.TL_replyInlineMarkup markup = new TLRPC.TL_replyInlineMarkup();
            for (int r = 0; r < m.buttons.size(); r++) {
                final ArrayList<ActionButton> rowSrc = m.buttons.get(r);
                if (rowSrc == null || rowSrc.isEmpty()) continue;
                final TL_keyboard.TL_keyboardInlineButtonRow row = new TL_keyboard.TL_keyboardInlineButtonRow();
                for (int c = 0; c < rowSrc.size(); c++) {
                    final ActionButton b = rowSrc.get(c);
                    if (b == null || TextUtils.isEmpty(b.label)) continue;
                    final TL_keyboard.TL_keyboardInlineButton btn = new TL_keyboard.TL_keyboardInlineButton();
                    btn.text = b.label;
                    final TL_keyboard.TL_inlineButtonTypeCallback cb = new TL_keyboard.TL_inlineButtonTypeCallback();
                    cb.data = (CB_PREFIX + m.id + ":" + r + ":" + c).getBytes(StandardCharsets.UTF_8);
                    btn.type = cb;
                    if (b.style == IosgramAssistantModels.BTN_PRIMARY || b.style == IosgramAssistantModels.BTN_DANGER) {
                        final TL_keyboard.KeyboardButtonStyle st = new TL_keyboard.KeyboardButtonStyle();
                        if (b.style == IosgramAssistantModels.BTN_PRIMARY) {
                            st.bg_primary = true;
                            st.flags |= TLObject.FLAG_0;
                        } else {
                            st.bg_danger = true;
                            st.flags |= TLObject.FLAG_1;
                        }
                        btn.style = st;
                        btn.flags |= TLObject.FLAG_10;
                    }
                    row.buttons.add(btn);
                }
                if (!row.buttons.isEmpty()) {
                    markup.rows.add(row);
                }
            }
            if (!markup.rows.isEmpty()) {
                tl.reply_markup = markup;
                tl.flags |= TLRPC.MESSAGE_FLAG_HAS_MARKUP;
            }
        }

        final MessageObject mo = new MessageObject(account, tl, true, true);
        if (hasLocalFile) {
            mo.attachPathExists = true;
            mo.mediaExists = true;
        }
        return mo;
    }

    private static void attachPhotoMedia(TLRPC.TL_message tl, File f) {
        final IosgramAssistantMedia.ImageInfo info = IosgramAssistantMedia.probeImage(f.getAbsolutePath());
        final int w = info != null && info.width > 0 ? info.width : 800;
        final int h = info != null && info.height > 0 ? info.height : 600;

        final TLRPC.TL_messageMediaPhoto media = new TLRPC.TL_messageMediaPhoto();
        media.flags = 1;
        final TLRPC.TL_photo photo = new TLRPC.TL_photo();
        photo.id = -Math.abs((long) tl.id) - 20_000_000L;
        photo.access_hash = 0L;
        photo.file_reference = new byte[0];
        photo.date = tl.date;
        photo.dc_id = 0;

        final TLRPC.TL_photoSize ps = new TLRPC.TL_photoSize();
        ps.type = "x";
        ps.w = w;
        ps.h = h;
        ps.size = (int) Math.min(Integer.MAX_VALUE, f.length());
        ps.location = new TLRPC.TL_fileLocationUnavailable();
        photo.sizes.add(ps);

        media.photo = photo;
        tl.media = media;
        tl.attachPath = f.getAbsolutePath();
        tl.flags |= TLRPC.MESSAGE_FLAG_HAS_MEDIA;
    }

    private static void attachDocumentMedia(TLRPC.TL_message tl, File f, int mediaType, JSONObject meta) {
        final TLRPC.TL_messageMediaDocument media = new TLRPC.TL_messageMediaDocument();
        media.flags = 1;
        final TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.id = -Math.abs((long) tl.id) - 10_000_000L;
        doc.access_hash = 0L;
        doc.file_reference = new byte[0];
        doc.date = tl.date;
        doc.mime_type = guessMime(f.getAbsolutePath(), mediaType);
        doc.size = f.length();
        doc.dc_id = 0;

        if (mediaType == IosgramAssistantModels.MEDIA_AUDIO || mediaType == IosgramAssistantModels.MEDIA_VOICE) {
            final TLRPC.TL_documentAttributeAudio attr = new TLRPC.TL_documentAttributeAudio();
            attr.voice = (mediaType == IosgramAssistantModels.MEDIA_VOICE);
            attr.duration = meta.optInt("duration", 0);
            if (!attr.voice) {
                final String title = meta.optString("title", "");
                final String artist = meta.optString("artist", "");
                if (!TextUtils.isEmpty(title)) {
                    attr.title = title;
                    attr.flags |= 1;
                }
                if (!TextUtils.isEmpty(artist)) {
                    attr.performer = artist;
                    attr.flags |= 2;
                }
                final String cover = meta.optString("cover", "");
                if (!TextUtils.isEmpty(cover)) {
                    final TLRPC.PhotoSize cachedThumb = AUDIO_THUMB_CACHE.get(cover);
                    if (cachedThumb != null) {
                        doc.thumbs.add(cachedThumb);
                        doc.flags |= 1;
                    } else {
                        ASSISTANT_IO_QUEUE.postRunnable(() -> prewarmAudioThumb(cover));
                    }
                }
            } else {
                attr.flags |= TLObject.FLAG_10;
            }
            doc.attributes.add(attr);
        } else if (mediaType == IosgramAssistantModels.MEDIA_VIDEO || mediaType == IosgramAssistantModels.MEDIA_ROUND) {
            final TLRPC.TL_documentAttributeVideo attr = new TLRPC.TL_documentAttributeVideo();
            attr.round_message = (mediaType == IosgramAssistantModels.MEDIA_ROUND);
            attr.supports_streaming = true;
            final String vPath = f.getAbsolutePath();
            final int[] cachedInfo = VIDEO_INFO_CACHE.get(vPath);
            final int defW = cachedInfo != null && cachedInfo[0] > 0 ? cachedInfo[0] : (attr.round_message ? 384 : 720);
            final int defH = cachedInfo != null && cachedInfo[1] > 0 ? cachedInfo[1] : (attr.round_message ? 384 : 1280);
            final int defDur = cachedInfo != null && cachedInfo[2] > 0 ? cachedInfo[2] : 0;
            final int mw = meta.optInt("width", 0);
            final int mh = meta.optInt("height", 0);
            final int md = meta.optInt("duration", 0);
            attr.w = mw > 0 ? mw : defW;
            attr.h = mh > 0 ? mh : defH;
            attr.duration = md > 0 ? md : defDur;
            doc.attributes.add(attr);
            final TLRPC.PhotoSize vThumb = VIDEO_THUMB_CACHE.get(vPath);
            if (vThumb != null) {
                doc.thumbs.add(vThumb);
                doc.flags |= 1;
            }
        } else if (mediaType == IosgramAssistantModels.MEDIA_STICKER) {
            final TLRPC.TL_documentAttributeSticker st = new TLRPC.TL_documentAttributeSticker();
            st.alt = meta.optString("emoji", "");
            st.stickerset = new TLRPC.TL_inputStickerSetEmpty();
            doc.attributes.add(st);
            if (f.getName().toLowerCase(Locale.US).endsWith(".webm")) {
                final TLRPC.TL_documentAttributeVideo va = new TLRPC.TL_documentAttributeVideo();
                va.w = 512;
                va.h = 512;
                va.duration = 2;
                doc.attributes.add(va);
            } else {
                final TLRPC.TL_documentAttributeImageSize sz = new TLRPC.TL_documentAttributeImageSize();
                final IosgramAssistantMedia.ImageInfo info = IosgramAssistantMedia.probeImage(f.getAbsolutePath());
                sz.w = info != null && info.width > 0 ? info.width : 512;
                sz.h = info != null && info.height > 0 ? info.height : 512;
                doc.attributes.add(sz);
            }
        }

        final TLRPC.TL_documentAttributeFilename fn = new TLRPC.TL_documentAttributeFilename();
        final String displayName = meta.optString("name", "");
        fn.file_name = !TextUtils.isEmpty(displayName) ? displayName : f.getName();
        doc.attributes.add(fn);

        media.document = doc;
        tl.media = media;
        tl.attachPath = f.getAbsolutePath();
        tl.flags |= TLRPC.MESSAGE_FLAG_HAS_MEDIA;
    }

    private static File bannerPreviewFile(long localMsgId) {
        if (localMsgId <= 0L) return null;
        final File dir = IosgramAssistantConfig.mediaDir();
        return dir != null ? new File(dir, "banner_grid_preview_" + localMsgId + ".jpg") : null;
    }

    private static void scheduleVideoThumb(int account, Message m) {
        if (m == null || m.id <= 0L || TextUtils.isEmpty(m.mediaPath)) return;
        final String path = m.mediaPath;
        if (VIDEO_THUMB_CACHE.containsKey(path) && VIDEO_INFO_CACHE.containsKey(path)) return;
        if (!GENERATING_VIDEO_THUMBS.add(m.id)) return;
        ASSISTANT_IO_QUEUE.postRunnable(() -> {
            int[] info = null;
            try {
                info = prewarmVideoThumb(path);
            } finally {
                GENERATING_VIDEO_THUMBS.remove(m.id);
            }
            if (info != null || VIDEO_THUMB_CACHE.containsKey(path)) {
                AndroidUtilities.runOnUIThread(() -> {
                    final ArrayList<MessageObject> arr = new ArrayList<>(1);
                    arr.add(toMessageObject(account, m));
                    NotificationCenter.getInstance(account).postNotificationName(
                        NotificationCenter.replaceMessagesObjects, BOT_USER_ID, arr
                    );
                });
            }
        });
    }

    private static void scheduleAudioThumb(int account, Message m) {
        if (m == null || m.id <= 0L) return;
        final String cover = m.meta().optString("cover", "");
        if (TextUtils.isEmpty(cover) || "null".equals(cover) || AUDIO_THUMB_CACHE.containsKey(cover)) return;
        if (!GENERATING_AUDIO_THUMBS.add(m.id)) return;
        ASSISTANT_IO_QUEUE.postRunnable(() -> {
            boolean ok = false;
            try {
                ok = prewarmAudioThumb(cover);
            } finally {
                GENERATING_AUDIO_THUMBS.remove(m.id);
            }
            if (ok) {
                AndroidUtilities.runOnUIThread(() -> {
                    final ArrayList<MessageObject> arr = new ArrayList<>(1);
                    arr.add(toMessageObject(account, m));
                    NotificationCenter.getInstance(account).postNotificationName(
                        NotificationCenter.replaceMessagesObjects, BOT_USER_ID, arr
                    );
                });
            }
        });
    }

    /** Synchronously builds the banner grid preview JPEG (call off the UI thread). */
    static boolean buildBannerPreviewSync(long localMsgId, JSONObject meta) {
        if (localMsgId <= 0L || meta == null) return false;
        final File out = bannerPreviewFile(localMsgId);
        if (out == null) return false;
        if (out.exists() && out.length() > 0L) return true;
        Bitmap collage = null;
        try {
            final int cols = Math.max(2, meta.optInt("cols", 3));
            final int rows = Math.max(1, meta.optInt("rows", 1));
            final String mode = meta.optString("mode", IosgramAssistantMedia.MODE_PROFILE_FIT);
            final JSONArray vp = meta.optJSONArray("visualPaths");
            final JSONArray po = meta.optJSONArray("publishOrder");
            if (vp == null || vp.length() == 0) return false;
            final int gap = 6;
            final int cellW = Math.max(160, (780 - gap * (cols - 1)) / cols);
            final float ratio = IosgramAssistantMedia.MODE_SQUARE_1_1.equals(mode) ? 1f : 1.25f;
            final int cellH = Math.round(cellW * ratio);
            final int totalW = cellW * cols + gap * (cols - 1);
            final int totalH = cellH * rows + gap * (rows - 1);
            collage = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(collage);
            canvas.drawColor(0xFF141416);

            final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            pillPaint.setColor(0xB8000000);
            final Paint txtPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            txtPaint.setColor(Color.WHITE);
            txtPaint.setTypeface(Typeface.DEFAULT_BOLD);
            txtPaint.setTextAlign(Paint.Align.CENTER);
            txtPaint.setTextSize(26f);

            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    final int idx = r * cols + c;
                    final String path = vp.optString(idx, "");
                    if (TextUtils.isEmpty(path)) continue;
                    final Bitmap tile = IosgramAssistantMedia.decodeScaled(path, Math.max(cellW, cellH) + 64);
                    if (tile == null) continue;
                    final int left = c * (cellW + gap);
                    final int top = r * (cellH + gap);
                    try {
                        final Rect dst = new Rect(left, top, left + cellW, top + cellH);
                        final float s = Math.max((float) cellW / tile.getWidth(), (float) cellH / tile.getHeight());
                        final int sw = Math.round(cellW / s);
                        final int sh = Math.round(cellH / s);
                        final int sx = Math.max(0, (tile.getWidth() - sw) / 2);
                        final int sy = Math.max(0, (tile.getHeight() - sh) / 2);
                        canvas.drawBitmap(tile, new Rect(sx, sy, sx + sw, sy + sh), dst, bmpPaint);
                    } finally {
                        tile.recycle();
                    }
                    final int order = po != null ? po.optInt(idx, idx + 1) : idx + 1;
                    final RectF badge = new RectF(left + 10, top + 10, left + 52, top + 52);
                    canvas.drawRoundRect(badge, 21f, 21f, pillPaint);
                    final Paint.FontMetrics fm = txtPaint.getFontMetrics();
                    final float ty = badge.centerY() - (fm.ascent + fm.descent) * 0.5f;
                    canvas.drawText(String.valueOf(order), badge.centerX(), ty, txtPaint);
                }
            }
            final File tmp = new File(out.getParentFile(), out.getName() + ".tmp");
            IosgramAssistantMedia.saveJpeg(collage, tmp, 90);
            if (tmp.exists() && tmp.length() > 0L) {
                if (!tmp.renameTo(out)) {
                    IosgramAssistantMedia.saveJpeg(collage, out, 90);
                    tmp.delete();
                }
            }
            return out.exists() && out.length() > 0L;
        } catch (Throwable t) {
            FileLog.e("iosgram_assistant banner collage failed", t);
            return false;
        } finally {
            if (collage != null) collage.recycle();
        }
    }

    private static void scheduleBannerPreview(int account, Message m, Session session) {
        if (m == null || m.id <= 0L) return;
        final File out = bannerPreviewFile(m.id);
        if (out == null || (out.exists() && out.length() > 0L)) return;
        if (!GENERATING_BANNERS.add(m.id)) return;
        final JSONObject meta = m.meta();
        ASSISTANT_IO_QUEUE.postRunnable(() -> {
            boolean ok = false;
            try {
                ok = buildBannerPreviewSync(m.id, meta);
            } finally {
                GENERATING_BANNERS.remove(m.id);
            }
            if (ok) {
                AndroidUtilities.runOnUIThread(() -> {
                    final MessageObject mo = toMessageObject(account, m);
                    final ArrayList<MessageObject> arr = new ArrayList<>(1);
                    arr.add(mo);
                    NotificationCenter.getInstance(account).postNotificationName(
                        NotificationCenter.replaceMessagesObjects, BOT_USER_ID, arr
                    );
                    if (!session.messages.isEmpty() && session.messages.get(session.messages.size() - 1).id == m.id) {
                        session.rebuildPreviewAndDialog();
                        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
                    }
                });
            }
        });
    }

    private static MessageObject makeTopicMessage(int account, long dialogId, int topicId) {
        final TLRPC.TL_message m = new TLRPC.TL_message();
        m.id = topicId;
        m.dialog_id = dialogId;
        m.peer_id = MessagesController.getInstance(account).getPeer(dialogId);
        return new MessageObject(account, m, false, false);
    }

    private static void sendRoundVideoToDialog(AccountInstance ai, long dialogId, MessageObject topMsg,
                                               String path, boolean notify, int scheduleDate) {
        final File f = new File(path);
        if (!f.exists()) return;
        final VideoEditedInfo vei = new VideoEditedInfo();
        vei.roundVideo = true;
        vei.originalPath = path;
        vei.startTime = -1;
        vei.endTime = -1;
        vei.resultWidth = 384;
        vei.resultHeight = 384;
        vei.bitrate = 900_000;
        vei.framerate = 30;
        MediaMetadataRetriever mmr = null;
        try {
            mmr = new MediaMetadataRetriever();
            mmr.setDataSource(path);
            final String w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            final String h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            final String d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            final String rot = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            vei.originalWidth = w != null ? Integer.parseInt(w) : 384;
            vei.originalHeight = h != null ? Integer.parseInt(h) : 384;
            final long durMs = d != null ? Math.min(59_500L, Long.parseLong(d)) : 5000L;
            vei.estimatedDuration = durMs;
            if (d != null && Long.parseLong(d) > 59_500L) {
                vei.startTime = 0L;
                vei.endTime = 59_500_000L;
            }
            vei.rotationValue = rot != null ? Integer.parseInt(rot) : 0;
            vei.estimatedSize = Math.max(256_000L, (durMs * vei.bitrate) / 8000L);
        } catch (Throwable ignore) {
        } finally {
            if (mmr != null) try { mmr.release(); } catch (Throwable ignore) {}
        }
        SendMessagesHelper.prepareSendingVideo(ai, path, vei, null, null, dialogId, null, topMsg,
            null, null, null, 0, null, notify, scheduleDate, 0, false, false, null, null, 0L, 0L);
    }

    private static void sendAudioToDialog(AccountInstance ai, long dialogId, String path, String metaJson,
                                          String caption, boolean notify, int scheduleDate) {
        final File f = new File(path);
        if (!f.exists()) return;
        JSONObject meta = new JSONObject();
        try { if (!TextUtils.isEmpty(metaJson)) meta = new JSONObject(metaJson); } catch (Throwable ignore) {}
        final String title = meta.optString("title", "");
        final String artist = meta.optString("artist", "");
        final String cover = meta.optString("cover", "");
        final int dur = meta.optInt("duration", 0);

        final TLRPC.TL_message msg = new TLRPC.TL_message();
        msg.message = "";
        msg.attachPath = path;
        msg.flags = TLRPC.MESSAGE_FLAG_HAS_MEDIA;
        final TLRPC.TL_messageMediaDocument media = new TLRPC.TL_messageMediaDocument();
        media.flags = 1;
        final TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.id = 0;
        doc.access_hash = 0;
        doc.file_reference = new byte[0];
        doc.date = (int) (System.currentTimeMillis() / 1000L);
        doc.mime_type = guessMime(path, IosgramAssistantModels.MEDIA_AUDIO);
        doc.size = f.length();
        doc.dc_id = 0;

        final TLRPC.TL_documentAttributeAudio attr = new TLRPC.TL_documentAttributeAudio();
        attr.duration = dur;
        if (!TextUtils.isEmpty(title)) {
            attr.title = title;
            attr.flags |= 1;
        }
        if (!TextUtils.isEmpty(artist)) {
            attr.performer = artist;
            attr.flags |= 2;
        }
        doc.attributes.add(attr);

        final TLRPC.TL_documentAttributeFilename fn = new TLRPC.TL_documentAttributeFilename();
        fn.file_name = f.getName();
        doc.attributes.add(fn);

        if (!TextUtils.isEmpty(cover) && new File(cover).exists()) {
            final Bitmap covBmp = IosgramAssistantMedia.decodeScaled(cover, 320);
            if (covBmp != null) {
                try {
                    final TLRPC.PhotoSize thumb = ImageLoader.scaleAndSaveImage(covBmp, 320f, 320f, 88, false);
                    if (thumb != null) {
                        doc.thumbs.add(thumb);
                        doc.flags |= 1;
                    }
                } catch (Throwable ignore) {
                } finally {
                    covBmp.recycle();
                }
            }
        }

        media.document = doc;
        msg.media = media;
        final MessageObject mo = new MessageObject(ai.getCurrentAccount(), msg, false, false);
        final ArrayList<MessageObject> list = new ArrayList<>(Collections.singletonList(mo));
        SendMessagesHelper.prepareSendingAudioDocuments(ai, list, caption, dialogId, null, null, null,
            notify, scheduleDate, 0, null, null, 0L, false, 0L);
    }

    private static String guessMime(String path, int mediaType) {
        final String ext = IosgramAssistantMedia.extensionOf(path);
        if ("png".equals(ext)) return "image/png";
        if ("webp".equals(ext)) return "image/webp";
        if ("jpg".equals(ext) || "jpeg".equals(ext)) return "image/jpeg";
        if ("mp3".equals(ext)) return "audio/mpeg";
        if ("m4a".equals(ext)) return "audio/mp4";
        if ("flac".equals(ext)) return "audio/flac";
        if ("ogg".equals(ext) || "opus".equals(ext)) return "audio/ogg";
        if ("wav".equals(ext)) return "audio/wav";
        if ("mp4".equals(ext)) return "video/mp4";
        if (mediaType == IosgramAssistantModels.MEDIA_STICKER) return path != null && path.endsWith(".webm") ? "video/webm" : "image/webp";
        if (mediaType == IosgramAssistantModels.MEDIA_IMAGE) return "image/jpeg";
        if (mediaType == IosgramAssistantModels.MEDIA_AUDIO) return "audio/mpeg";
        if (mediaType == IosgramAssistantModels.MEDIA_VOICE) return "audio/ogg";
        if (mediaType == IosgramAssistantModels.MEDIA_VIDEO || mediaType == IosgramAssistantModels.MEDIA_ROUND) return "video/mp4";
        if (path != null && path.endsWith(".pdf")) return "application/pdf";
        if (path != null && path.endsWith(".html")) return "text/html";
        if (path != null && path.endsWith(".md")) return "text/markdown";
        if (path != null && (path.endsWith(".txt") || path.endsWith(".conf") || path.endsWith(".ini") || path.endsWith(".log"))) return "text/plain";
        if (path != null && path.endsWith(".json")) return "application/json";
        if (path != null && path.endsWith(".xml")) return "application/xml";
        if (path != null && path.endsWith(".attheme")) return "application/octet-stream";
        if (path != null && path.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }
}
