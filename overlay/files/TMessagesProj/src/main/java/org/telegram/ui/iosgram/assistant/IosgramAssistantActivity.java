package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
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
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.Stories.recorder.StoryEntry;
import org.telegram.ui.Stories.recorder.StoryRecorder;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramAppIcon;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramQuickLook;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.ActionButton;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.AttachmentDraft;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.IncomingPayload;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.Message;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Local virtual chat screen for the {@code iOSgram} assistant.
 *
 * <p>Provides an iOS-styled conversation view, Markdown bubbles, collapsible quotes, inline audio
 * playback, 4:5/9:16 banner preview grids with publication-order badges, inline action keyboards,
 * slash-command popup, preset prompt chips, multi-file attachment picker, and direct sharing to
 * Telegram chats or the Stories editor.
 */
public final class IosgramAssistantActivity extends BaseFragment
    implements NotificationCenter.NotificationCenterDelegate, IosgramAssistantEngine.Host {

    private static final int REQ_PICK_FILES = 9411;
    private static final int MENU_SETTINGS = 1;
    private static final int MENU_MORE = 2;

    private final ArrayList<Message> messages = new ArrayList<>();
    private final ArrayList<AttachmentDraft> pendingAttachments = new ArrayList<>();
    private final Map<String, Utilities.Callback<File>> pendingDownloads = new HashMap<>();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());

    private LruCache<String, Bitmap> thumbCache;
    private final LruCache<String, CharSequence> markdownCache = new LruCache<>(64);
    private IosgramAssistantEngine engine;
    private RecyclerView listView;
    private LinearLayoutManager layoutManager;
    private ChatAdapter adapter;
    private EditText inputEdit;
    private ImageView sendBtn;
    private LinearLayout attachStrip;
    private HorizontalScrollView attachScroll;
    private ScrollView slashPopup;
    private LinearLayout slashList;
    private LinearLayout bottomContainer;
    private LinearLayout composerGroup;
    private View startBotBtn;
    private View emptyBotView;
    private IosgramAssistantMascotView emptyMascotView;
    private AnimatorSet emptyBannerAnim;
    private boolean isResumed;
    private TextView headerTitleView;
    private TextView headerSubView;
    private int prevSoftInputMode = -1;

    private String pendingPickAction = "";
    private String pendingPickPayload = "";

    private MediaPlayer mediaPlayer;
    private boolean mediaPlayerPrepared;
    private boolean audioPausedByFocus;
    private boolean audioSeeking;
    private AudioManager audioManager;
    private Object audioFocusRequest; // android.media.AudioFocusRequest on API 26+
    private SeekBar activeSeekBar;
    private TextView activeAudioTimeView;
    private View headerAvatarView;
    private long playingMessageId = -1L;

    private final Runnable audioProgressTick = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer == null || !mediaPlayerPrepared || playingMessageId == -1L) return;
            try {
                final int pos = Math.max(0, mediaPlayer.getCurrentPosition());
                final int dur = Math.max(0, mediaPlayer.getDuration());
                if (!audioSeeking) {
                    if (activeSeekBar != null && dur > 0) {
                        if (activeSeekBar.getMax() != dur) activeSeekBar.setMax(dur);
                        activeSeekBar.setProgress(Math.min(pos, dur));
                    }
                    if (activeAudioTimeView != null) {
                        activeAudioTimeView.setText(formatAudioProgress(pos, dur));
                    }
                }
                if (mediaPlayer.isPlaying()) {
                    AndroidUtilities.runOnUIThread(this, 250);
                }
            } catch (Throwable ignore) {}
        }
    };

    private final AudioManager.OnAudioFocusChangeListener audioFocusListener = change -> AndroidUtilities.runOnUIThread(() -> {
        if (mediaPlayer == null || !mediaPlayerPrepared) return;
        if (change == AudioManager.AUDIOFOCUS_LOSS) {
            stopAudio();
            if (adapter != null) adapter.notifyDataSetChanged();
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.pause();
                    audioPausedByFocus = true;
                    AndroidUtilities.cancelRunOnUIThread(audioProgressTick);
                    if (adapter != null) adapter.notifyDataSetChanged();
                }
            } catch (Throwable ignore) {}
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            try { mediaPlayer.setVolume(0.22f, 0.22f); } catch (Throwable ignore) {}
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            try {
                mediaPlayer.setVolume(1f, 1f);
                if (audioPausedByFocus && !mediaPlayer.isPlaying()) {
                    audioPausedByFocus = false;
                    mediaPlayer.start();
                    scheduleAudioTick();
                    if (adapter != null) adapter.notifyDataSetChanged();
                }
            } catch (Throwable ignore) {}
        }
    });

    public IosgramAssistantActivity() {
        super();
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        final int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
        thumbCache = new LruCache<String, Bitmap>(Math.max(4096, Math.min(24576, maxKb / 12))) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value == null ? 0 : Math.max(1, value.getByteCount() / 1024);
            }
        };
        engine = new IosgramAssistantEngine(this);
        getNotificationCenter().addObserver(this, NotificationCenter.fileLoaded);
        getNotificationCenter().addObserver(this, NotificationCenter.fileLoadFailed);
        IosgramAssistantBridge.registerActive(this);

        IosgramAssistantStore.get().cleanupStalePending(currentAccount);
        messages.clear();
        messages.addAll(IosgramAssistantStore.get().loadRecent(currentAccount, 200));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(IosgramAssistantConfig::pruneMediaDirIfNeeded);
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        isResumed = false;
        stopEmptyBannerAnimation(true);
        IosgramAssistantBridge.unregisterActive(this);
        if (engine != null) engine.cancelActiveAi();
        getNotificationCenter().removeObserver(this, NotificationCenter.fileLoaded);
        getNotificationCenter().removeObserver(this, NotificationCenter.fileLoadFailed);
        pendingDownloads.clear();
        stopAudio();
        if (thumbCache != null) thumbCache.evictAll();
        markdownCache.evictAll();
        if (prevSoftInputMode != -1 && getParentActivity() != null && getParentActivity().getWindow() != null) {
            getParentActivity().getWindow().setSoftInputMode(prevSoftInputMode);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        isResumed = true;
        if (Build.VERSION.SDK_INT < 30 && getParentActivity() != null && getParentActivity().getWindow() != null) {
            if (prevSoftInputMode == -1) {
                prevSoftInputMode = getParentActivity().getWindow().getAttributes().softInputMode;
            }
            getParentActivity().getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        refreshHeader();
        syncEmptyBannerAnimation();
    }

    @Override
    public void onPause() {
        super.onPause();
        isResumed = false;
        stopEmptyBannerAnimation(false);
        stopAudio();
    }

    @Override
    public View createView(Context context) {
        final boolean dark = Theme.isCurrentThemeDark();
        final int accent = IosColors.accent();
        final int bgColor = dark ? 0xFF000000 : 0xFFF2F2F7;
        final int barBg = dark ? 0xFF161618 : 0xFFFFFFFF;
        final int fgColor = dark ? 0xFFFFFFFF : 0xFF111114;
        final int subColor = dark ? 0xFF98989F : 0xFF6E6E73;

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setBackgroundColor(barBg);
        actionBar.setItemsColor(accent, false);
        actionBar.setTitleColor(fgColor);
        actionBar.setSubtitleColor(subColor);
        actionBar.setAllowOverlayTitle(false);
        actionBar.setCastShadows(false);

        // Custom title layout with iOSgram app icon avatar
        final LinearLayout titleBox = new LinearLayout(context);
        titleBox.setOrientation(LinearLayout.HORIZONTAL);
        titleBox.setGravity(Gravity.CENTER_VERTICAL);
        final AvatarView avatar = new AvatarView(context, accent);
        headerAvatarView = avatar;
        titleBox.addView(avatar, LayoutHelper.createLinear(34, 34, 0, 0, 10, 0));
        final LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        headerTitleView = new TextView(context);
        headerTitleView.setText(IosgramAssistantConfig.botName());
        headerTitleView.setTextColor(fgColor);
        headerTitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        headerTitleView.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
        headerTitleView.setSingleLine(true);
        headerTitleView.setEllipsize(TextUtils.TruncateAt.END);
        headerSubView = new TextView(context);
        headerSubView.setText(IosgramAssistantConfig.headerSubtitle());
        headerSubView.setTextColor(subColor);
        headerSubView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        headerSubView.setSingleLine(true);
        headerSubView.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(headerTitleView);
        titleCol.addView(headerSubView);
        titleBox.addView(titleCol, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        titleBox.setOnClickListener(v -> openProfile());
        actionBar.addView(titleBox, LayoutHelper.createFrame(
            LayoutHelper.MATCH_PARENT, 56,
            Gravity.LEFT | Gravity.BOTTOM, 58, 0, 100, 0
        ));

        final ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_SETTINGS, R.drawable.msg_settings);
        menu.addItem(MENU_MORE, R.drawable.msg_help);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_SETTINGS) {
                    openSettings();
                } else if (id == MENU_MORE) {
                    showHeaderMenu();
                }
            }
        });

        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgColor);

        final View topDiv = new View(context);
        topDiv.setBackgroundColor(dark ? 0x22FFFFFF : 0x18000000);
        root.addView(topDiv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        // Message list + floating slash popup
        final FrameLayout listFrame = new FrameLayout(context);
        listView = new RecyclerView(context);
        listView.setClipToPadding(false);
        listView.setPadding(dp(12), dp(10), dp(12), dp(10));
        listView.setItemAnimator(null);
        layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
        layoutManager.setStackFromEnd(true);
        listView.setLayoutManager(layoutManager);
        adapter = new ChatAdapter(context);
        listView.setAdapter(adapter);
        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && slashPopup != null && slashPopup.getVisibility() == View.VISIBLE) {
                    slashPopup.setVisibility(View.GONE);
                }
            }
        });
        listFrame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        emptyBotView = buildEmptyBotView(context, dark, accent, fgColor, subColor);
        listFrame.addView(emptyBotView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        slashPopup = buildSlashPopup(context, dark, accent, fgColor, subColor);
        slashPopup.setVisibility(View.GONE);
        listFrame.addView(slashPopup, LayoutHelper.createFrame(
            LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 10, 0, 10, 6
        ));

        root.addView(listFrame, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        // Bottom composer area
        bottomContainer = new LinearLayout(context);
        bottomContainer.setOrientation(LinearLayout.VERTICAL);
        bottomContainer.setBackgroundColor(barBg);

        final View botDiv = new View(context);
        botDiv.setBackgroundColor(dark ? 0x22FFFFFF : 0x18000000);
        bottomContainer.addView(botDiv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        composerGroup = new LinearLayout(context);
        composerGroup.setOrientation(LinearLayout.VERTICAL);

        // Preset prompt chips
        composerGroup.addView(buildPresetChips(context, dark, fgColor, accent));

        // Pending attachment strip
        attachScroll = new HorizontalScrollView(context);
        attachScroll.setHorizontalScrollBarEnabled(false);
        attachScroll.setVisibility(View.GONE);
        attachStrip = new LinearLayout(context);
        attachStrip.setOrientation(LinearLayout.HORIZONTAL);
        attachStrip.setPadding(dp(12), dp(6), dp(12), dp(2));
        attachScroll.addView(attachStrip);
        composerGroup.addView(attachScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Input bar
        final LinearLayout inputRow = new LinearLayout(context);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.BOTTOM);
        inputRow.setPadding(dp(8), dp(6), dp(8), dp(8));

        // Bot-style "Menu" pill button toggling the slash command list
        final LinearLayout menuPill = new LinearLayout(context);
        menuPill.setOrientation(LinearLayout.HORIZONTAL);
        menuPill.setGravity(Gravity.CENTER);
        menuPill.setPadding(dp(10), 0, dp(10), 0);
        final GradientDrawable menuPillBg = new GradientDrawable();
        menuPillBg.setCornerRadius(dp(18));
        menuPillBg.setColor(accent);
        menuPill.setBackground(menuPillBg);
        final int menuFg = IosgramAssistantAvatarDrawable.contrastForeground(accent);
        final ImageView menuIcon = new ImageView(context);
        menuIcon.setImageResource(R.drawable.bot_lines);
        menuIcon.setColorFilter(new PorterDuffColorFilter(menuFg, PorterDuff.Mode.MULTIPLY));
        menuIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        menuPill.addView(menuIcon, LayoutHelper.createLinear(18, 18));
        final TextView menuLabel = new TextView(context);
        menuLabel.setText(IosgramConfig.t("Меню", "Menu"));
        menuLabel.setTextColor(menuFg);
        menuLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        menuLabel.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
        menuPill.addView(menuLabel, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 4, 0, 0, 0));
        menuPill.setOnClickListener(v -> toggleSlashMenu());
        inputRow.addView(menuPill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 36, 0, 0, 2, 2));

        final ImageView attachBtn = new ImageView(context);
        attachBtn.setImageResource(R.drawable.msg_input_attach2);
        attachBtn.setColorFilter(new PorterDuffColorFilter(subColor, PorterDuff.Mode.MULTIPLY));
        attachBtn.setScaleType(ImageView.ScaleType.CENTER);
        attachBtn.setOnClickListener(v -> openFilePicker("*/*", "", ""));
        inputRow.addView(attachBtn, LayoutHelper.createLinear(40, 40, 0, 0, 4, 0));

        inputEdit = new EditText(context);
        inputEdit.setHint(IosgramConfig.t("Сообщение, трек или фото...", "Message, track, or photo..."));
        inputEdit.setHintTextColor(subColor);
        inputEdit.setTextColor(fgColor);
        inputEdit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        inputEdit.setMaxLines(5);
        inputEdit.setMinHeight(dp(40));
        inputEdit.setPadding(dp(14), dp(8), dp(14), dp(8));
        inputEdit.setGravity(Gravity.CENTER_VERTICAL);
        inputEdit.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        final GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(20));
        pill.setColor(dark ? 0xFF2C2C2E : 0xFFEFEFF4);
        inputEdit.setBackground(pill);
        inputEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                final String t = s == null ? "" : s.toString();
                updateSlashPopup(t);
                updateSendButtonState(accent, dark);
            }
        });
        inputRow.addView(inputEdit, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));

        sendBtn = new ImageView(context);
        sendBtn.setImageResource(R.drawable.msg_send);
        sendBtn.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.MULTIPLY));
        sendBtn.setScaleType(ImageView.ScaleType.CENTER);
        sendBtn.setOnClickListener(v -> triggerSend());
        inputRow.addView(sendBtn, LayoutHelper.createLinear(40, 40));
        updateSendButtonState(accent, dark);

        composerGroup.addView(inputRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        bottomContainer.addView(composerGroup, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Telegram-bot-style bottom START CTA shown while the chat has no messages
        final FrameLayout startWrap = new FrameLayout(context);
        startWrap.setPadding(dp(14), dp(8), dp(14), dp(10));
        final TextView startTv = new TextView(context);
        startTv.setText(IosgramConfig.t("НАЧАТЬ", "START"));
        startTv.setGravity(Gravity.CENTER);
        startTv.setTextColor(accent);
        startTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        startTv.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
        startTv.setLetterSpacing(0.06f);
        final GradientDrawable startBg = new GradientDrawable();
        startBg.setCornerRadius(dp(14));
        startBg.setColor(ColorUtils.setAlphaComponent(accent, dark ? 34 : 22));
        startTv.setBackground(startBg);
        startTv.setOnClickListener(v -> startBot());
        startWrap.addView(startTv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 46));
        startBotBtn = startWrap;
        bottomContainer.addView(startBotBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        root.addView(bottomContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Handle navigation bar & IME insets cleanly on edge-to-edge devices
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            final int mask = Build.VERSION.SDK_INT >= 30
                ? (WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.ime())
                : WindowInsetsCompat.Type.navigationBars();
            final Insets sys = insets.getInsets(mask);
            bottomContainer.setPadding(0, 0, 0, sys.bottom);
            return insets;
        });

        fragmentView = root;
        updateEmptyState();

        // Consume any forwarded payload or prompt delivered via IosgramAssistantBridge
        consumePendingFromBridge();
        if (engine != null && !messages.isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> engine.maybePostMorningCard(), 160);
        }
        if (!messages.isEmpty()) {
            listView.scrollToPosition(messages.size() - 1);
        }

        return fragmentView;
    }

    void consumePendingFromBridge() {
        final IncomingPayload payload = IosgramAssistantBridge.consumePendingPayload(currentAccount);
        if (payload != null && engine != null) {
            AndroidUtilities.runOnUIThread(() -> engine.handleIncomingPayload(payload), 80);
        }
        final String prompt = IosgramAssistantBridge.consumePendingPrompt(currentAccount);
        if (!TextUtils.isEmpty(prompt) && engine != null) {
            AndroidUtilities.runOnUIThread(() -> engine.handleUserSend(prompt, null), 120);
        }
    }

    private void showHeaderMenu() {
        final View anchor = actionBar.createMenu().getItem(MENU_MORE);
        final ItemOptions opts = ItemOptions.makeOptions(this, anchor != null ? anchor : actionBar);
        opts.add(R.drawable.msg_bot, IosgramConfig.t("О боте", "Bot Info"), this::openProfile);
        opts.add(R.drawable.msg_settings, IosgramConfig.t("Настройки ИИ", "AI Settings"), this::openSettings);
        opts.add(R.drawable.msg_search, IosgramConfig.t("Поиск по истории", "Search history"), () -> engine.handleAction("send_cmd", "/search"));
        opts.add(R.drawable.msg_add, IosgramConfig.t("Новый контекст ИИ", "New AI context"), () -> engine.handleAction("send_cmd", "/new"));
        opts.add(R.drawable.msg_help, IosgramConfig.t("Гайд по API-ключам", "API Key Guide"), () -> engine.handleAction("send_cmd", "/keys"));
        opts.add(R.drawable.msg_info, IosgramConfig.t("Крашлоги", "Crash logs"), () -> engine.handleAction("send_cmd", "/crash"));
        opts.add(R.drawable.msg_info, IosgramConfig.t("Диагностика", "Diagnostics"), () -> engine.handleAction("send_cmd", "/diag"));
        opts.add(R.drawable.msg_share, IosgramConfig.t("Экспорт истории (.md)", "Export history (.md)"), () -> engine.handleAction("send_cmd", "/export"));
        opts.add(R.drawable.msg_help, IosgramConfig.t("Список команд", "Commands"), () -> engine.handleAction("send_cmd", "/help"));
        opts.add(R.drawable.msg_clear, IosgramConfig.t("Очистить чат", "Clear chat"), true, this::confirmClear);
        opts.show();
    }

    private void confirmClear() {
        final Context ctx = getParentActivity();
        if (ctx == null) return;
        new AlertDialog.Builder(ctx, getResourceProvider())
            .setTitle(IosgramConfig.t("Очистить историю?", "Clear chat history?"))
            .setMessage(IosgramConfig.t("Сообщения в локальном чате iOSgram будут удалены.", "Messages in the local iOSgram chat will be deleted."))
            .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
            .setPositiveButton(IosgramConfig.t("Очистить", "Clear"), (d, w) -> clearMessages())
            .show();
    }

    private View buildPresetChips(Context ctx, boolean dark, int fg, int accent) {
        final HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        hsv.setPadding(dp(10), dp(7), dp(10), dp(2));
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);

        final String[][] presets = {
            {IosgramConfig.t("Стикерпак", "Stickers"), "cmd:/sticker"},
            {IosgramConfig.t("Цитата", "Quote"), "cmd:/quote"},
            {IosgramConfig.t("Мем", "Meme"), "cmd:/meme"},
            {IosgramConfig.t("Пост в канал", "Post"), "cmd:/post"},
            {IosgramConfig.t("HTML-виджет", "Widget"), "cmd:/widget"},
            {IosgramConfig.t("Тема TG", "Theme"), "cmd:/theme"},
            {IosgramConfig.t("Язык / строки", "Language"), "cmd:/lang"},
            {IosgramConfig.t("Отсчёт дней", "Countdown"), "cmd:/countdown"},
            {IosgramConfig.t("Баннер 3x1", "Banner 3x1"), "cmd:/banner"},
            {IosgramConfig.t("Ключи ИИ", "API Keys"), "cmd:/keys"},
            {IosgramConfig.t("Крашлоги", "Crash logs"), "cmd:/crash"},
            {IosgramConfig.t("Непрочитанные", "Unread"), "cmd:/unread"},
            {IosgramConfig.t("Команды", "Commands"), "cmd:/help"}
        };

        for (String[] pair : presets) {
            final TextView chip = new TextView(ctx);
            chip.setText(pair[0]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            chip.setTextColor(fg);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            final GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(15));
            gd.setColor(dark ? 0xFF2C2C2E : 0xFFEFEFF4);
            chip.setBackground(gd);
            final String action = pair[1];
            chip.setOnClickListener(v -> {
                if (action.startsWith("cmd:")) {
                    engine.handleAction("send_cmd", action.substring(4));
                } else {
                    engine.handleUserSend(action.substring(4), null);
                }
            });
            row.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
        }
        hsv.addView(row);
        return hsv;
    }

    private View buildEmptyBotView(Context ctx, boolean dark, int accent, int fg, int sub) {
        stopEmptyBannerAnimation(true);
        final ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);

        final FrameLayout centerWrap = new FrameLayout(ctx);
        centerWrap.setPadding(dp(24), dp(24), dp(24), dp(24));

        final LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(20));
        cardBg.setColor(dark ? 0xFF1C1C1E : 0xFFFFFFFF);
        cardBg.setStroke(dp(1), dark ? 0x1EFFFFFF : 0x12000000);
        card.setBackground(cardBg);
        if (Build.VERSION.SDK_INT >= 21) {
            card.setElevation(dp(4));
            card.setClipToOutline(true);
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(20));
                }
            });
        }

        final int cardWidthPx = Math.min(dp(316), Math.max(dp(248), ctx.getResources().getDisplayMetrics().widthPixels - dp(40)));
        final int bannerHeightPx = Math.max(dp(148), Math.round(cardWidthPx * (640f / 1024f)));

        // Cute animated mascot banner (exact 1024:640 ratio so art & logo stay uncropped)
        final FrameLayout bannerWrap = new FrameLayout(ctx);
        bannerWrap.setBackground(IosgramAssistantProfileActivity.makeBannerPlaceholder());
        final ImageView bannerImg = new ImageView(ctx);
        bannerImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bannerWrap.addView(bannerImg, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        bannerWrap.setOnClickListener(v -> openProfile());
        card.addView(bannerWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, bannerHeightPx));

        IosgramAssistantProfileActivity.loadBannerAsync(ctx, bmp -> {
            if (bmp != null && !bmp.isRecycled()) {
                bannerImg.setImageBitmap(bmp);
            }
        });

        final ObjectAnimator sx = ObjectAnimator.ofFloat(bannerImg, View.SCALE_X, 1.0f, 1.028f);
        final ObjectAnimator sy = ObjectAnimator.ofFloat(bannerImg, View.SCALE_Y, 1.0f, 1.028f);
        final ObjectAnimator ty = ObjectAnimator.ofFloat(bannerImg, View.TRANSLATION_Y, 0f, -dp(1.5f));
        for (ObjectAnimator a : new ObjectAnimator[]{sx, sy, ty}) {
            a.setDuration(3600L);
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.setRepeatMode(ValueAnimator.REVERSE);
            a.setInterpolator(new AccelerateDecelerateInterpolator());
        }
        emptyBannerAnim = new AnimatorSet();
        emptyBannerAnim.playTogether(sx, sy, ty);

        // Bot description text block ("What can this bot do?")
        final LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(15), dp(18), dp(12));

        final TextView titleTv = new TextView(ctx);
        titleTv.setText(IosgramConfig.t("Что умеет этот бот?", "What can this bot do?"));
        titleTv.setTextColor(fg);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleTv.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
        body.addView(titleTv);

        final TextView descTv = new TextView(ctx);
        descTv.setText(IosgramConfig.t(
            "Встроенный локальный ассистент iOSgram. Всё, что можно сделать без облака, "
                + "работает прямо на устройстве и без траты токенов.\n\n"
                + "Создаёт стикеры и эмодзипаки, полные темы .attheme, редактирует язык "
                + "и все ~10 000+ строк приложения, режет баннеры историй, помогает с треками, "
                + "цитатами, мемами, HTML-виджетами, постами и диагностикой.\n\n"
                + "Перешли сюда сообщение через «В ассистента» или нажми «НАЧАТЬ» ниже.",
            "Built-in local iOSgram assistant. Everything deterministic runs directly on "
                + "your device with zero AI tokens.\n\n"
                + "Creates sticker and emoji packs, full .attheme themes, edits language "
                + "across all ~10,000+ app strings, slices story banners, and helps with tracks, "
                + "quotes, memes, HTML widgets, posts, and diagnostics.\n\n"
                + "Forward any message via \"Send to Assistant\" or tap START below."
        ));
        descTv.setTextColor(sub);
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.8f);
        descTv.setLineSpacing(dp(2.5f), 1.0f);
        body.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        final LinearLayout footerRow = new LinearLayout(ctx);
        footerRow.setOrientation(LinearLayout.HORIZONTAL);
        footerRow.setGravity(Gravity.CENTER_VERTICAL);
        final TextView aboutLink = new TextView(ctx);
        aboutLink.setText(IosgramConfig.t("Подробнее о боте", "About this bot"));
        aboutLink.setTextColor(accent);
        aboutLink.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        aboutLink.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
        aboutLink.setPadding(0, dp(8), 0, dp(4));
        aboutLink.setOnClickListener(v -> openProfile());
        footerRow.addView(aboutLink, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        emptyMascotView = new IosgramAssistantMascotView(ctx, IosgramAssistantMascotView.MODE_COZY);
        footerRow.addView(emptyMascotView, LayoutHelper.createLinear(58, 46, 8, 0, 0, 0));
        body.addView(footerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));

        card.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        centerWrap.addView(card, new FrameLayout.LayoutParams(cardWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        scroll.addView(centerWrap, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private void updateEmptyState() {
        final boolean empty = messages.isEmpty();
        if (emptyBotView != null) {
            emptyBotView.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
        if (listView != null) {
            listView.setVisibility(empty ? View.GONE : View.VISIBLE);
        }
        if (startBotBtn != null) {
            startBotBtn.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
        if (composerGroup != null) {
            composerGroup.setVisibility(empty ? View.GONE : View.VISIBLE);
        }
        if (empty && slashPopup != null) {
            slashPopup.setVisibility(View.GONE);
        }
        syncEmptyBannerAnimation();
    }

    private void syncEmptyBannerAnimation() {
        final boolean shouldRun = isResumed && messages.isEmpty()
            && emptyBotView != null && emptyBotView.getVisibility() == View.VISIBLE;
        if (emptyMascotView != null) {
            if (shouldRun) emptyMascotView.resume();
            else emptyMascotView.pause();
        }
        if (emptyBannerAnim == null) return;
        if (shouldRun) {
            if (Build.VERSION.SDK_INT >= 19 && emptyBannerAnim.isPaused()) {
                emptyBannerAnim.resume();
            } else if (!emptyBannerAnim.isStarted()) {
                emptyBannerAnim.start();
            }
        } else {
            stopEmptyBannerAnimation(false);
        }
    }

    private void stopEmptyBannerAnimation(boolean destroy) {
        if (emptyMascotView != null) {
            emptyMascotView.pause();
            if (destroy) emptyMascotView = null;
        }
        if (emptyBannerAnim == null) return;
        if (destroy) {
            emptyBannerAnim.cancel();
            emptyBannerAnim = null;
        } else if (Build.VERSION.SDK_INT >= 19 && emptyBannerAnim.isRunning()) {
            emptyBannerAnim.pause();
        } else if (emptyBannerAnim.isStarted()) {
            emptyBannerAnim.cancel();
        }
    }

    private void startBot() {
        IosgramAssistantStore.get().ensureWelcome(currentAccount);
        messages.clear();
        messages.addAll(IosgramAssistantStore.get().loadRecent(currentAccount, 200));
        if (adapter != null) adapter.notifyDataSetChanged();
        updateEmptyState();
        scrollToBottom();
    }

    private void openProfile() {
        if (getParentActivity() == null) return;
        presentFragment(new IosgramAssistantProfileActivity(
            this::refreshHeader,
            this::clearMessages,
            this::runCommandFromProfile
        ));
    }

    private void runCommandFromProfile(String cmd) {
        if (engine == null || TextUtils.isEmpty(cmd)) return;
        engine.handleAction("send_cmd", cmd);
    }

    private ScrollView buildSlashPopup(Context ctx, boolean dark, int accent, int fg, int sub) {
        final ScrollView scroll = new ScrollView(ctx) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int maxH = dp(296);
                final int spec = MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST);
                super.onMeasure(widthMeasureSpec, spec);
            }
        };
        scroll.setVerticalScrollBarEnabled(true);
        final GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(16));
        gd.setColor(dark ? 0xF2242426 : 0xF8FFFFFF);
        gd.setStroke(dp(1), dark ? 0x26FFFFFF : 0x1A000000);
        scroll.setBackground(gd);
        if (Build.VERSION.SDK_INT >= 21) {
            scroll.setElevation(dp(8));
            scroll.setClipToOutline(true);
        }

        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(6), dp(8), dp(6));
        slashList = box;

        final String[][] cmds = {
            {"/lang", IosgramConfig.t("Редактировать язык и все строки", "Edit language & all strings")},
            {"/theme", IosgramConfig.t("Создать или изменить тему (.attheme)", "Create or edit theme (.attheme)")},
            {"/widget", IosgramConfig.t("Telegram HTML-виджеты", "Telegram HTML widgets")},
            {"/sticker", IosgramConfig.t("Стикеры, эмодзи и стикерпаки", "Stickers, emoji & packs")},
            {"/post", IosgramConfig.t("Конструктор поста, опроса, чеклиста", "Post, poll & checklist builder")},
            {"/banner", IosgramConfig.t("Нарезать баннер историй (3x1)", "Slice story banner (3x1)")},
            {"/font", IosgramConfig.t("Красивые шрифты для текста", "Fancy Unicode fonts")},
            {"/lower", IosgramConfig.t("Перевести в лапслок", "Convert to lowercase")},
            {"/calc", IosgramConfig.t("Калькулятор и валюты", "Calculator & currency")},
            {"/clean", IosgramConfig.t("Убрать UTM-метки из ссылки", "Strip tracking params")},
            {"/anon", IosgramConfig.t("Скрыть телефоны, почту, карты", "Redact personal data")},
            {"/diag", IosgramConfig.t("Диагностика iOSgram", "Diagnostics")},
            {"/settings", IosgramConfig.t("Настроить провайдер ИИ и ключ", "AI provider & key settings")},
            {"/help", IosgramConfig.t("Полный список команд", "Full command list")},
            {"/clear", IosgramConfig.t("Очистить историю чата", "Clear chat history")}
        };

        for (String[] c : cmds) {
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setTag(c[0]);
            final TextView cmdTv = new TextView(ctx);
            cmdTv.setText(c[0]);
            cmdTv.setTextColor(accent);
            cmdTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            cmdTv.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
            final TextView descTv = new TextView(ctx);
            descTv.setText("  " + c[1]);
            descTv.setTextColor(sub);
            descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            descTv.setSingleLine(true);
            descTv.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(cmdTv);
            row.addView(descTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
            final String fullCmd = c[0];
            row.setOnClickListener(v -> {
                if ("/font".equals(fullCmd) || "/calc".equals(fullCmd) || "/clean".equals(fullCmd) || "/anon".equals(fullCmd)) {
                    inputEdit.setText(fullCmd + " ");
                    inputEdit.setSelection(inputEdit.getText().length());
                } else {
                    inputEdit.setText("");
                    engine.handleAction("send_cmd", fullCmd);
                }
                slashPopup.setVisibility(View.GONE);
            });
            box.addView(row);
        }
        scroll.addView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private void toggleSlashMenu() {
        if (slashPopup == null || slashList == null) return;
        if (slashPopup.getVisibility() == View.VISIBLE) {
            slashPopup.setVisibility(View.GONE);
            return;
        }
        for (int i = 0; i < slashList.getChildCount(); i++) {
            slashList.getChildAt(i).setVisibility(View.VISIBLE);
        }
        slashPopup.scrollTo(0, 0);
        slashPopup.setVisibility(View.VISIBLE);
    }

    private void updateSlashPopup(String text) {
        if (slashPopup == null || slashList == null) return;
        if (text == null || !text.startsWith("/") || text.contains(" ")) {
            slashPopup.setVisibility(View.GONE);
            return;
        }
        final String low = text.toLowerCase(Locale.US);
        int visible = 0;
        for (int i = 0; i < slashList.getChildCount(); i++) {
            final View child = slashList.getChildAt(i);
            final String tag = child.getTag() instanceof String ? (String) child.getTag() : "";
            final boolean show = tag.startsWith(low);
            child.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) visible++;
        }
        slashPopup.setVisibility(visible > 0 ? View.VISIBLE : View.GONE);
    }

    private void updateSendButtonState(int accent, boolean dark) {
        if (sendBtn == null || inputEdit == null) return;
        final boolean active = !TextUtils.isEmpty(inputEdit.getText().toString().trim()) || !pendingAttachments.isEmpty();
        final GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(active ? accent : (dark ? 0xFF3A3A3C : 0xFFD1D1D6));
        sendBtn.setBackground(circle);
    }

    private void rebuildAttachmentStrip() {
        if (attachStrip == null || attachScroll == null) return;
        attachStrip.removeAllViews();
        if (pendingAttachments.isEmpty()) {
            attachScroll.setVisibility(View.GONE);
            updateSendButtonState(IosColors.accent(), Theme.isCurrentThemeDark());
            return;
        }
        attachScroll.setVisibility(View.VISIBLE);
        final Context ctx = getParentActivity();
        if (ctx == null) return;
        final boolean dark = Theme.isCurrentThemeDark();
        for (int i = 0; i < pendingAttachments.size(); i++) {
            final int idx = i;
            final AttachmentDraft d = pendingAttachments.get(i);
            final LinearLayout pill = new LinearLayout(ctx);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setPadding(dp(10), dp(5), dp(6), dp(5));
            final GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(14));
            gd.setColor(dark ? 0xFF3A3A3C : 0xFFE5E5EA);
            pill.setBackground(gd);

            final TextView name = new TextView(ctx);
            name.setText(d.displayName);
            name.setTextColor(dark ? Color.WHITE : 0xFF111114);
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            name.setMaxWidth(dp(140));
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            pill.addView(name);

            final ImageView close = new ImageView(ctx);
            close.setImageResource(R.drawable.msg_close);
            close.setColorFilter(new PorterDuffColorFilter(dark ? 0xFFAEAEB2 : 0xFF6E6E73, PorterDuff.Mode.MULTIPLY));
            close.setPadding(dp(6), dp(2), dp(2), dp(2));
            close.setOnClickListener(v -> {
                if (idx >= 0 && idx < pendingAttachments.size()) {
                    pendingAttachments.remove(idx);
                    rebuildAttachmentStrip();
                }
            });
            pill.addView(close, LayoutHelper.createLinear(22, 22));
            attachStrip.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
        }
        updateSendButtonState(IosColors.accent(), dark);
    }

    private void triggerSend() {
        final String text = inputEdit.getText() == null ? "" : inputEdit.getText().toString().trim();
        final ArrayList<AttachmentDraft> atts = new ArrayList<>(pendingAttachments);
        if (text.isEmpty() && atts.isEmpty()) return;
        inputEdit.setText("");
        pendingAttachments.clear();
        rebuildAttachmentStrip();
        slashPopup.setVisibility(View.GONE);
        engine.handleUserSend(text, atts);
    }

    private void scrollToBottom() {
        if (listView != null && !messages.isEmpty()) {
            listView.post(() -> {
                if (listView != null && !messages.isEmpty()) {
                    listView.scrollToPosition(messages.size() - 1);
                }
            });
        }
    }

    // ---- Audio playback ----

    private boolean isAudioActivelyPlaying(long msgId) {
        if (playingMessageId != msgId || mediaPlayer == null || !mediaPlayerPrepared) return false;
        try { return mediaPlayer.isPlaying(); } catch (Throwable ignore) { return false; }
    }

    private static String formatAudioProgress(int posMs, int durMs) {
        final String cur = IosgramAssistantAudio.formatDuration(Math.max(0, posMs / 1000));
        if (durMs <= 0) return cur;
        return cur + " / " + IosgramAssistantAudio.formatDuration(Math.max(0, durMs / 1000));
    }

    private void scheduleAudioTick() {
        AndroidUtilities.cancelRunOnUIThread(audioProgressTick);
        AndroidUtilities.runOnUIThread(audioProgressTick, 120);
    }

    @SuppressWarnings("deprecation")
    private boolean requestAudioFocus() {
        try {
            final Context ctx = getParentActivity();
            if (ctx == null) return true;
            if (audioManager == null) {
                audioManager = (AudioManager) ctx.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
            }
            if (audioManager == null) return true;
            if (Build.VERSION.SDK_INT >= 26) {
                final AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
                final AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(audioFocusListener)
                    .build();
                audioFocusRequest = req;
                return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            }
            return audioManager.requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        } catch (Throwable ignore) {
            return true;
        }
    }

    @SuppressWarnings("deprecation")
    private void abandonAudioFocus() {
        try {
            if (audioManager == null) return;
            if (Build.VERSION.SDK_INT >= 26 && audioFocusRequest instanceof AudioFocusRequest) {
                audioManager.abandonAudioFocusRequest((AudioFocusRequest) audioFocusRequest);
            } else {
                audioManager.abandonAudioFocus(audioFocusListener);
            }
        } catch (Throwable ignore) {}
        audioFocusRequest = null;
    }

    private void togglePlayAudio(Message m) {
        if (m == null || TextUtils.isEmpty(m.mediaPath)) return;
        if (playingMessageId == m.id && mediaPlayer != null) {
            if (!mediaPlayerPrepared) {
                stopAudio();
            } else {
                try {
                    if (mediaPlayer.isPlaying()) {
                        mediaPlayer.pause();
                        audioPausedByFocus = false;
                        AndroidUtilities.cancelRunOnUIThread(audioProgressTick);
                        abandonAudioFocus();
                    } else if (requestAudioFocus()) {
                        audioPausedByFocus = false;
                        mediaPlayer.setVolume(1f, 1f);
                        mediaPlayer.start();
                        scheduleAudioTick();
                    }
                } catch (Throwable ignore) {
                    stopAudio();
                }
            }
            if (adapter != null) adapter.notifyDataSetChanged();
            return;
        }
        stopAudio();
        if (!requestAudioFocus()) {
            showToast(IosgramConfig.t("Не удалось получить аудиофокус", "Could not acquire audio focus"));
            return;
        }
        try {
            final MediaPlayer mp = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= 21) {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            }
            mp.setDataSource(m.mediaPath);
            mp.setOnPreparedListener(p -> {
                if (mediaPlayer != p) {
                    try { p.release(); } catch (Throwable ignore) {}
                    return;
                }
                mediaPlayerPrepared = true;
                try { p.start(); } catch (Throwable ignore) {}
                scheduleAudioTick();
                if (adapter != null) adapter.notifyDataSetChanged();
            });
            mp.setOnCompletionListener(p -> {
                stopAudio();
                if (adapter != null) adapter.notifyDataSetChanged();
            });
            mp.setOnErrorListener((p, what, extra) -> {
                stopAudio();
                if (adapter != null) adapter.notifyDataSetChanged();
                return true;
            });
            mediaPlayer = mp;
            mediaPlayerPrepared = false;
            audioPausedByFocus = false;
            playingMessageId = m.id;
            mp.prepareAsync();
            if (adapter != null) adapter.notifyDataSetChanged();
        } catch (Throwable e) {
            FileLog.e(e);
            stopAudio();
            showToast(IosgramConfig.t("Не удалось воспроизвести файл", "Could not play audio"));
        }
    }

    private void stopAudio() {
        AndroidUtilities.cancelRunOnUIThread(audioProgressTick);
        playingMessageId = -1L;
        mediaPlayerPrepared = false;
        audioPausedByFocus = false;
        audioSeeking = false;
        activeSeekBar = null;
        activeAudioTimeView = null;
        if (mediaPlayer != null) {
            try { mediaPlayer.stop(); } catch (Throwable ignore) {}
            try { mediaPlayer.release(); } catch (Throwable ignore) {}
            mediaPlayer = null;
        }
        abandonAudioFocus();
    }

    // ---- Activity result (file picker) ----

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_FILES || resultCode != Activity.RESULT_OK || data == null) {
            pendingPickAction = "";
            pendingPickPayload = "";
            return;
        }
        final Context ctx = getParentActivity();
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

        final String act = pendingPickAction;
        final String pay = pendingPickPayload;
        pendingPickAction = "";
        pendingPickPayload = "";

        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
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
                if (!TextUtils.isEmpty(act)) {
                    engine.onPickedFileForAction(act, pay, imported.get(0));
                } else {
                    pendingAttachments.addAll(imported);
                    rebuildAttachmentStrip();
                }
            });
        });
    }

    // ---- NotificationCenter (file download completion) ----

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (account != currentAccount || args == null || args.length == 0) return;
        final String fileName = args[0] instanceof String ? (String) args[0] : null;
        if (TextUtils.isEmpty(fileName)) return;
        final Utilities.Callback<File> cb = pendingDownloads.remove(fileName);
        if (cb == null) return;
        if (id == NotificationCenter.fileLoaded && args.length > 1 && args[1] instanceof File) {
            cb.run((File) args[1]);
        } else {
            cb.run(null);
        }
    }

    // ---- IosgramAssistantEngine.Host implementation ----

    @Override public int getAccount() { return currentAccount; }
    @Override public BaseFragment getFragment() { return this; }
    @Override public List<Message> getMessages() { return new ArrayList<>(messages); }

    @Override
    public void addMessage(Message m) {
        if (m == null) return;
        final boolean wasEmpty = messages.isEmpty();
        if (m.id <= 0L) {
            m.id = IosgramAssistantStore.get().allocateId();
        }
        final Message snap = m.copyForDb();
        final int acc = currentAccount;
        IosgramAssistantDialog.ASSISTANT_DB_QUEUE.postRunnable(() -> IosgramAssistantStore.get().insert(acc, snap));
        messages.add(m);
        if (adapter != null) adapter.notifyItemInserted(messages.size() - 1);
        if (wasEmpty) updateEmptyState();
        scrollToBottom();
    }

    private long lastPendingDbWriteMs;

    private boolean isNearBottom() {
        if (layoutManager == null || messages.isEmpty()) return true;
        final int last = layoutManager.findLastVisibleItemPosition();
        return last == androidx.recyclerview.widget.RecyclerView.NO_POSITION || last >= messages.size() - 2;
    }

    @Override
    public void updateMessage(Message m) {
        if (m == null) return;
        // Ignore stale background updates for messages removed by clearMessages()/deleteMessage().
        boolean exists = false;
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).id == m.id) {
                messages.set(i, m);
                exists = true;
                if (adapter != null) adapter.notifyItemChanged(i);
                break;
            }
        }
        if (!exists) return;
        final long now = System.currentTimeMillis();
        if (!m.isPending || now - lastPendingDbWriteMs >= 1500L) {
            lastPendingDbWriteMs = now;
            final Message snap = m.copyForDb();
            final int acc = currentAccount;
            IosgramAssistantDialog.ASSISTANT_DB_QUEUE.postRunnable(() -> IosgramAssistantStore.get().update(acc, snap));
        }
        if (!m.isPending || isNearBottom()) {
            scrollToBottom();
        }
    }

    @Override
    public void deleteMessage(long id) {
        if (playingMessageId == id) stopAudio();
        final int acc = currentAccount;
        IosgramAssistantDialog.ASSISTANT_DB_QUEUE.postRunnable(() -> IosgramAssistantStore.get().delete(acc, id));
        String fileToDelete = null;
        for (int i = 0; i < messages.size(); i++) {
            if (messages.get(i).id == id) {
                fileToDelete = messages.get(i).mediaPath;
                messages.remove(i);
                if (adapter != null) adapter.notifyItemRemoved(i);
                break;
            }
        }
        if (!TextUtils.isEmpty(fileToDelete)) {
            final String p = fileToDelete;
            IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> IosgramAssistantConfig.deleteOwnedMediaFile(p));
        }
        if (messages.isEmpty()) updateEmptyState();
    }

    @Override
    public void clearMessages() {
        stopAudio();
        final ArrayList<String> filesToDelete = new ArrayList<>();
        for (Message m : messages) {
            if (m != null && !TextUtils.isEmpty(m.mediaPath)) filesToDelete.add(m.mediaPath);
        }
        final int acc = currentAccount;
        IosgramAssistantDialog.ASSISTANT_DB_QUEUE.postRunnable(() -> IosgramAssistantStore.get().clear(acc));
        if (!filesToDelete.isEmpty()) {
            IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
                for (String p : filesToDelete) IosgramAssistantConfig.deleteOwnedMediaFile(p);
            });
        }
        messages.clear();
        markdownCache.evictAll();
        if (adapter != null) adapter.notifyDataSetChanged();
        updateEmptyState();
    }

    @Override
    public void refreshHeader() {
        if (headerSubView != null) {
            headerSubView.setText(IosgramAssistantConfig.headerSubtitle());
        }
        if (headerAvatarView != null) {
            headerAvatarView.invalidate();
        }
    }

    @Override
    public void openSettings() {
        if (getParentActivity() == null) return;
        IosgramAssistantSettingsSheet.show(getParentActivity(), this::refreshHeader, this::confirmClear);
    }

    @Override
    public void openFilePicker(String mime, String pendingAction, String pendingPayload) {
        pendingPickAction = pendingAction == null ? "" : pendingAction;
        pendingPickPayload = pendingPayload == null ? "" : pendingPayload;
        final String effMime = TextUtils.isEmpty(mime) ? "*/*" : mime;
        final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(effMime);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (TextUtils.isEmpty(pendingAction)) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        final String title = effMime.startsWith("image/")
            ? IosgramConfig.t("Выбрать изображение", "Choose image")
            : (effMime.startsWith("audio/")
                ? IosgramConfig.t("Выбрать аудио", "Choose audio")
                : IosgramConfig.t("Выбрать файл", "Choose file"));
        try {
            startActivityForResult(Intent.createChooser(intent, title), REQ_PICK_FILES);
        } catch (Throwable e) {
            try {
                final Intent fallback = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                fallback.addCategory(Intent.CATEGORY_OPENABLE);
                fallback.setType(effMime);
                if (TextUtils.isEmpty(pendingAction)) {
                    fallback.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                startActivityForResult(fallback, REQ_PICK_FILES);
            } catch (Throwable e2) {
                FileLog.e(e2);
                showToast(IosgramConfig.t("Не удалось открыть выбор файла", "Could not open file picker"));
            }
        }
    }

    @Override
    public void saveFileToDevice(String path, int mediaType, String displayName) {
        final Context ctx = getParentActivity();
        if (ctx == null || TextUtils.isEmpty(path)) return;
        if (!IosgramAssistantConfig.isAllowedLocalMediaPath(path)) {
            showToast(IosgramConfig.t("Недопустимый путь к файлу", "Invalid file path"));
            return;
        }
        final int type = mediaType == IosgramAssistantModels.MEDIA_IMAGE ? 0
            : (mediaType == IosgramAssistantModels.MEDIA_VIDEO ? 1
            : (mediaType == IosgramAssistantModels.MEDIA_AUDIO ? 3 : 2));
        final String mime = guessMime(path, mediaType);
        MediaController.saveFile(path, ctx, type, displayName, mime, uri -> AndroidUtilities.runOnUIThread(() -> {
            showToast(IosgramConfig.t("Сохранено на устройство", "Saved to device"));
        }));
    }

    @Override
    public void saveFilesBatch(List<String> paths, List<String> names, int mediaType) {
        final Context ctx = getParentActivity();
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
            final AccountInstance ai = AccountInstance.getInstance(currentAccount);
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
                final MessageObject topMsg = key.topicId != 0 ? makeTopicMessage(key.dialogId, (int) key.topicId) : null;
                if (mediaType == IosgramAssistantModels.MEDIA_NONE || TextUtils.isEmpty(path)) {
                    if (forceDraft || (!meta.has("silent") && !meta.has("schedule"))) {
                        MediaDataController.getInstance(currentAccount).saveDraft(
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
        presentFragment(dialogs);
    }

    @Override
    public void sharePoll(org.telegram.ui.Components.poll.PollSendParams params, boolean silent, int scheduleDate) {
        if (params == null) return;
        final Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putInt("dialogsType", 0);
        args.putBoolean("canSelectTopics", true);
        final DialogsActivity dialogs = new DialogsActivity(args);
        dialogs.setDelegate((fragment, dids, message, param, notify, sched, repeat, topicsFragment) -> {
            if (dids == null || dids.isEmpty()) return true;
            final AccountInstance ai = AccountInstance.getInstance(currentAccount);
            final int effSched = scheduleDate > 0 ? scheduleDate : sched;
            for (MessagesStorage.TopicKey key : dids) {
                final MessageObject topMsg = key.topicId != 0 ? makeTopicMessage(key.dialogId, (int) key.topicId) : null;
                SendMessagesHelper.prepareSendingPoll(ai, params, key.dialogId, null, topMsg, null, null,
                    !silent && notify, effSched, null, 0L, 0L, null);
            }
            fragment.finishFragment();
            showToast(IosgramConfig.t("Опрос отправлен", "Poll sent"));
            return true;
        });
        presentFragment(dialogs);
    }

    @Override
    public void shareTodo(TLRPC.TodoList todo, boolean silent, int scheduleDate) {
        if (todo == null) return;
        final Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putInt("dialogsType", 0);
        args.putBoolean("canSelectTopics", true);
        final DialogsActivity dialogs = new DialogsActivity(args);
        dialogs.setDelegate((fragment, dids, message, param, notify, sched, repeat, topicsFragment) -> {
            if (dids == null || dids.isEmpty()) return true;
            final AccountInstance ai = AccountInstance.getInstance(currentAccount);
            final int effSched = scheduleDate > 0 ? scheduleDate : sched;
            for (MessagesStorage.TopicKey key : dids) {
                final MessageObject topMsg = key.topicId != 0 ? makeTopicMessage(key.dialogId, (int) key.topicId) : null;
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
        presentFragment(dialogs);
    }

    private MessageObject makeTopicMessage(long dialogId, int topicId) {
        final TLRPC.TL_message m = new TLRPC.TL_message();
        m.id = topicId;
        m.dialog_id = dialogId;
        m.peer_id = MessagesController.getInstance(currentAccount).getPeer(dialogId);
        return new MessageObject(currentAccount, m, false, false);
    }

    private void sendRoundVideoToDialog(AccountInstance ai, long dialogId, MessageObject topMsg,
                                        String path, boolean notify, int scheduleDate) {
        final File f = new File(path);
        if (!f.exists()) return;
        final org.telegram.messenger.VideoEditedInfo vei = new org.telegram.messenger.VideoEditedInfo();
        vei.roundVideo = true;
        vei.originalPath = path;
        vei.startTime = -1;
        vei.endTime = -1;
        vei.resultWidth = 384;
        vei.resultHeight = 384;
        vei.bitrate = 900_000;
        vei.framerate = 30;
        android.media.MediaMetadataRetriever mmr = null;
        try {
            mmr = new android.media.MediaMetadataRetriever();
            mmr.setDataSource(path);
            final String w = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            final String h = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            final String d = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            final String rot = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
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

    @Override
    public void shareBannerBatch(List<String> paths, boolean asDocument) {
        if (paths == null || paths.isEmpty()) return;
        final Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putInt("dialogsType", 0);
        args.putBoolean("canSelectTopics", true);
        final DialogsActivity dialogs = new DialogsActivity(args);
        dialogs.setDelegate((fragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            if (dids == null || dids.isEmpty()) return true;
            final AccountInstance ai = AccountInstance.getInstance(currentAccount);
            for (MessagesStorage.TopicKey key : dids) {
                final MessageObject topMsg = key.topicId != 0 ? makeTopicMessage(key.dialogId, (int) key.topicId) : null;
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
        presentFragment(dialogs);
    }

    private void sendAudioToDialog(AccountInstance ai, long dialogId, String path, String metaJson,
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
        final MessageObject mo = new MessageObject(currentAccount, msg, false, false);
        final ArrayList<MessageObject> list = new ArrayList<>(Collections.singletonList(mo));
        SendMessagesHelper.prepareSendingAudioDocuments(ai, list, caption, dialogId, null, null, null,
            notify, scheduleDate, 0, null, null, 0L, false, 0L);
    }

    @Override
    public void openStoryEditor(String imagePath) {
        final Activity act = getParentActivity();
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
            StoryRecorder.getInstance(act, currentAccount).openEdit(null, entry, 0, true);
        } catch (Throwable e) {
            FileLog.e(e);
            showToast(IosgramConfig.t("Не удалось открыть редактор историй", "Could not open story editor"));
        }
    }

    @Override
    public void promptEditTrack(long msgId, String curTitle, String curArtist, String curAlbum) {
        final Context ctx = getParentActivity();
        if (ctx == null) return;
        final LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(10), dp(20), dp(4));
        final EditText etTitle = IosgramAssistantDialog.styleEditText(ctx, new EditText(ctx), IosgramConfig.t("Название трека", "Track title"), false, getResourceProvider());
        etTitle.setText(curTitle == null ? "" : curTitle);
        etTitle.setSelection(etTitle.getText().length());
        final EditText etArtist = IosgramAssistantDialog.styleEditText(ctx, new EditText(ctx), IosgramConfig.t("Исполнитель", "Artist"), false, getResourceProvider());
        etArtist.setText(curArtist == null ? "" : curArtist);
        final EditText etAlbum = IosgramAssistantDialog.styleEditText(ctx, new EditText(ctx), IosgramConfig.t("Альбом (необязательно)", "Album (optional)"), false, getResourceProvider());
        etAlbum.setText(curAlbum == null ? "" : curAlbum);
        wrap.addView(etTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        wrap.addView(etArtist, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        wrap.addView(etAlbum, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        new AlertDialog.Builder(ctx, getResourceProvider())
            .setTitle(IosgramConfig.t("Редактировать теги", "Edit track tags"))
            .setView(wrap)
            .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
            .setPositiveButton(IosgramConfig.t("Применить", "Apply"), (d, w) -> {
                engine.onTrackManualEdit(msgId,
                    etTitle.getText().toString().trim(),
                    etArtist.getText().toString().trim(),
                    etAlbum.getText().toString().trim());
            })
            .show();
    }

    @Override
    public void promptTextInput(String title, String hint, Utilities.Callback<String> cb) {
        final Context ctx = getParentActivity();
        if (ctx == null) return;
        final LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(10), dp(20), dp(4));
        final EditText et = IosgramAssistantDialog.styleEditText(ctx, new EditText(ctx), hint, true, getResourceProvider());
        et.setMinLines(1);
        et.setMaxLines(5);
        wrap.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        new AlertDialog.Builder(ctx, getResourceProvider())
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
        if (getParentActivity() == null) return;
        IosgramAssistantMarkdown.showHtmlSheet(getParentActivity(), title, html);
    }

    @Override
    public void showToast(String text) {
        if (TextUtils.isEmpty(text)) return;
        try {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, text).show();
        } catch (Throwable ignore) {
        }
    }

    @Override
    public void copyText(String text) {
        if (TextUtils.isEmpty(text)) return;
        AndroidUtilities.addToClipboard(text);
        try {
            BulletinFactory.of(this).createCopyBulletin(IosgramConfig.t("Скопировано", "Copied")).show();
        } catch (Throwable ignore) {
        }
    }

    @Override
    public void requestDownloadMessage(MessageObject mo, Utilities.Callback<File> onDone) {
        if (mo == null || onDone == null) return;
        String key = "";
        if (mo.isPhoto() && mo.photoThumbs != null && !mo.photoThumbs.isEmpty()) {
            final TLRPC.PhotoSize best = FileLoader.getClosestPhotoSizeWithSize(mo.photoThumbs, 2560);
            if (best != null) key = FileLoader.getAttachFileName(best);
        } else if (mo.getDocument() != null) {
            key = FileLoader.getAttachFileName(mo.getDocument());
        }
        if (TextUtils.isEmpty(key)) {
            onDone.run(null);
            return;
        }
        pendingDownloads.put(key, onDone);
        IosgramAssistantEngine.startDownload(currentAccount, mo);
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
        if (mediaType == IosgramAssistantModels.MEDIA_VIDEO || mediaType == IosgramAssistantModels.MEDIA_ROUND) return "video/mp4";
        if (path != null && path.endsWith(".pdf")) return "application/pdf";
        if (path != null && path.endsWith(".html")) return "text/html";
        if (path != null && path.endsWith(".md")) return "text/markdown";
        if (path != null && path.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }

    private void loadThumbAsync(ImageView iv, String path, int maxSide) {
        if (iv == null || TextUtils.isEmpty(path)) return;
        final String key = path + "@" + maxSide;
        iv.setTag(key);
        final Bitmap cached = thumbCache != null ? thumbCache.get(key) : null;
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setImageDrawable(null);
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final Bitmap bmp = IosgramAssistantMedia.decodeScaled(path, maxSide);
            if (bmp != null && thumbCache != null) thumbCache.put(key, bmp);
            AndroidUtilities.runOnUIThread(() -> {
                if (bmp != null && key.equals(iv.getTag())) {
                    iv.setImageBitmap(bmp);
                }
            });
        });
    }

    private void showMessageContextMenu(View anchor, Message m) {
        final ItemOptions opts = ItemOptions.makeOptions(this, anchor);
        if (!TextUtils.isEmpty(m.text)) {
            opts.add(R.drawable.msg_copy, IosgramConfig.t("Копировать", "Copy"), () -> copyText(m.text));
        }
        if (m.mediaType != IosgramAssistantModels.MEDIA_NONE && !TextUtils.isEmpty(m.mediaPath) && m.mediaType != IosgramAssistantModels.MEDIA_BANNER_GRID) {
            opts.add(R.drawable.msg_download, IosgramConfig.t("Сохранить", "Save"),
                () -> saveFileToDevice(m.mediaPath, m.mediaType, new File(m.mediaPath).getName()));
            opts.add(R.drawable.msg_forward, IosgramConfig.t("Отправить в чат", "Send to chat"),
                () -> shareToChat("", m.mediaPath, m.mediaType, m.mediaMetaJson));
        } else if (!TextUtils.isEmpty(m.text)) {
            opts.add(R.drawable.msg_forward, IosgramConfig.t("В черновик чата", "Save to chat draft"),
                () -> shareToChat(m.text, "", IosgramAssistantModels.MEDIA_NONE, ""));
        }
        opts.add(R.drawable.msg_delete, IosgramConfig.t("Удалить", "Delete"), true, () -> deleteMessage(m.id));
        opts.show();
    }

    // ---- Custom AvatarView using IosgramAppIcon (zero allocations in onDraw) ----

    private static final class AvatarView extends View {
        private final IosgramAssistantAvatarDrawable drawable;

        AvatarView(Context ctx, int ignoredBg) {
            super(ctx);
            this.drawable = new IosgramAssistantAvatarDrawable(true, false, dp(34));
            setBackground(drawable);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            drawable.setBounds(0, 0, w, h);
        }
    }

    // ---- RecyclerView Adapter ----

    private final class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.Holder> {
        private final Context ctx;

        ChatAdapter(Context ctx) {
            this.ctx = ctx;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final LinearLayout outer = new LinearLayout(ctx);
            outer.setOrientation(LinearLayout.VERTICAL);
            outer.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            outer.setPadding(0, dp(3), 0, dp(4));
            return new Holder(outer);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            final Message m = messages.get(position);
            final boolean isUser = m.role == IosgramAssistantModels.ROLE_USER;
            final boolean dark = Theme.isCurrentThemeDark();
            final int accent = IosColors.accent();
            final int bubbleBg = isUser ? accent : (dark ? 0xFF1C1C1E : 0xFFFFFFFF);
            final int fg = isUser ? Color.WHITE : (dark ? 0xFFFFFFFF : 0xFF111114);
            final int sub = isUser ? 0xCCF2F2F7 : (dark ? 0xFF98989F : 0xFF6E6E73);
            final int codeBg = isUser ? 0x33000000 : (dark ? 0xFF2C2C2E : 0xFFEFEFF4);

            h.outer.removeAllViews();
            h.outer.setGravity(isUser ? Gravity.RIGHT : Gravity.LEFT);

            final int maxBubbleW = (int) (AndroidUtilities.displaySize.x * 0.84f);
            final LinearLayout bubble = new LinearLayout(ctx);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(dp(12), dp(9), dp(12), dp(8));
            final GradientDrawable bg = new GradientDrawable();
            bg.setColor(bubbleBg);
            final float r = dp(18);
            final float tail = dp(6);
            bg.setCornerRadii(isUser
                ? new float[]{r, r, r, r, tail, tail, r, r}
                : new float[]{r, r, r, r, r, r, tail, tail});
            bubble.setBackground(bg);
            bubble.setOnLongClickListener(v -> {
                showMessageContextMenu(v, m);
                return true;
            });

            // Header quote / forwarded indicator / collapsible block
            if (!TextUtils.isEmpty(m.quoteTitle) || !TextUtils.isEmpty(m.quoteText)) {
                final LinearLayout qBox = new LinearLayout(ctx);
                qBox.setOrientation(LinearLayout.VERTICAL);
                qBox.setPadding(dp(10), dp(6), dp(10), dp(6));
                final GradientDrawable qBg = new GradientDrawable();
                qBg.setCornerRadius(dp(10));
                qBg.setColor(isUser ? 0x26000000 : ColorUtils.setAlphaComponent(accent, 22));
                qBox.setBackground(qBg);
                if (!TextUtils.isEmpty(m.quoteTitle)) {
                    final TextView qt = new TextView(ctx);
                    qt.setText(m.quoteTitle);
                    qt.setTextColor(isUser ? Color.WHITE : accent);
                    qt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                    qt.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
                    qBox.addView(qt);
                }
                if (!TextUtils.isEmpty(m.quoteText)) {
                    final TextView qb = new TextView(ctx);
                    qb.setText(m.quoteText);
                    qb.setTextColor(fg);
                    qb.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                    qb.setMaxLines(m.quoteExpanded ? 500 : 6);
                    qb.setEllipsize(TextUtils.TruncateAt.END);
                    qBox.addView(qb, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
                    qBox.setOnClickListener(v -> {
                        m.quoteExpanded = !m.quoteExpanded;
                        final int pos = h.getAdapterPosition();
                        if (pos >= 0) notifyItemChanged(pos);
                    });
                }
                bubble.addView(qBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));
            }

            // Media attachment rendering
            if (m.mediaType == IosgramAssistantModels.MEDIA_IMAGE && !TextUtils.isEmpty(m.mediaPath)) {
                final JSONObject meta = m.meta();
                final int iw = Math.max(1, meta.optInt("w", 4));
                final int ih = Math.max(1, meta.optInt("h", 3));
                final int targetW = Math.min(maxBubbleW - dp(24), dp(270));
                final int targetH = Math.max(dp(110), Math.min(dp(340), Math.round(targetW * (ih / (float) iw))));
                final ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                if (Build.VERSION.SDK_INT >= 21) {
                    iv.setClipToOutline(true);
                    final GradientDrawable mask = new GradientDrawable();
                    mask.setCornerRadius(dp(12));
                    mask.setColor(dark ? 0xFF2C2C2E : 0xFFE5E5EA);
                    iv.setBackground(mask);
                }
                loadThumbAsync(iv, m.mediaPath, 720);
                iv.setOnClickListener(v -> IosgramQuickLook.open(new File(m.mediaPath), new File(m.mediaPath).getName(), "image/*"));
                bubble.addView(iv, new LinearLayout.LayoutParams(targetW, targetH));
            } else if (m.mediaType == IosgramAssistantModels.MEDIA_STICKER && !TextUtils.isEmpty(m.mediaPath)) {
                if (m.mediaPath.toLowerCase(Locale.US).endsWith(".webm")) {
                    bubble.addView(buildGenericMediaRow(m, fg, sub, accent, isUser));
                } else {
                    final ImageView iv = new ImageView(ctx);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    loadThumbAsync(iv, m.mediaPath, 512);
                    iv.setOnClickListener(v -> IosgramQuickLook.open(new File(m.mediaPath), new File(m.mediaPath).getName(), "image/webp"));
                    bubble.addView(iv, new LinearLayout.LayoutParams(dp(180), dp(180)));
                }
            } else if (m.mediaType == IosgramAssistantModels.MEDIA_BANNER_GRID) {
                bubble.addView(buildBannerGridView(m, Math.min(maxBubbleW - dp(24), dp(290)), accent));
            } else if (m.mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                bubble.addView(buildAudioRowView(m, isUser, fg, sub, accent));
            } else if (m.mediaType == IosgramAssistantModels.MEDIA_VOICE
                || m.mediaType == IosgramAssistantModels.MEDIA_VIDEO
                || m.mediaType == IosgramAssistantModels.MEDIA_ROUND
                || m.mediaType == IosgramAssistantModels.MEDIA_FILE
                || m.mediaType == IosgramAssistantModels.MEDIA_WIDGET
                || m.mediaType == IosgramAssistantModels.MEDIA_THEME) {
                bubble.addView(buildGenericMediaRow(m, fg, sub, accent, isUser));
            }

            // Text (Markdown) — with animated cat mascot while the bot is working
            if (!TextUtils.isEmpty(m.text)) {
                final TextView tv = new TextView(ctx);
                final int linkColor = isUser ? Color.WHITE : accent;
                CharSequence rendered;
                if (!m.isPending) {
                    final String ck = m.id + ":" + m.text.hashCode() + ":" + fg + ":" + linkColor + ":" + codeBg;
                    rendered = markdownCache.get(ck);
                    if (rendered == null) {
                        rendered = IosgramAssistantMarkdown.render(m.text, fg, linkColor, codeBg);
                        markdownCache.put(ck, rendered);
                    }
                } else {
                    rendered = IosgramAssistantMarkdown.render(m.text, fg, linkColor, codeBg);
                }
                tv.setText(rendered);
                tv.setTextColor(fg);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                tv.setLineSpacing(dp(2), 1f);
                tv.setMovementMethod(LinkMovementMethod.getInstance());
                tv.setHighlightColor(Color.TRANSPARENT);
                tv.setOnLongClickListener(v -> {
                    showMessageContextMenu(bubble, m);
                    return true;
                });
                final int topMargin = m.mediaType != IosgramAssistantModels.MEDIA_NONE ? dp(7) : 0;
                if (!isUser && m.isPending) {
                    final LinearLayout pendRow = new LinearLayout(ctx);
                    pendRow.setOrientation(LinearLayout.HORIZONTAL);
                    pendRow.setGravity(Gravity.CENTER_VERTICAL);
                    final String low = m.text.toLowerCase(Locale.ROOT);
                    final int catMode = (low.contains("ищу") || low.contains("поиск") || low.contains("search"))
                        ? IosgramAssistantMascotView.MODE_THINK
                        : IosgramAssistantMascotView.MODE_TYPING;
                    final IosgramAssistantMascotView cat = new IosgramAssistantMascotView(ctx, catMode);
                    pendRow.addView(cat, LayoutHelper.createLinear(44, 35, 0, 0, 8, 0));
                    tv.setMaxWidth(Math.max(dp(120), maxBubbleW - dp(80)));
                    pendRow.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                    final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
                    lp.topMargin = topMargin;
                    bubble.addView(pendRow, lp);
                } else {
                    final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
                    lp.topMargin = topMargin;
                    bubble.addView(tv, lp);
                }
            }

            // Footer: provider badge + time
            final LinearLayout foot = new LinearLayout(ctx);
            foot.setOrientation(LinearLayout.HORIZONTAL);
            foot.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            final StringBuilder footStr = new StringBuilder();
            if (!isUser && !TextUtils.isEmpty(m.providerTag)) {
                footStr.append(m.providerTag).append("  ");
            }
            footStr.append(timeFmt.format(new Date(m.timeMs)));
            final TextView ft = new TextView(ctx);
            ft.setText(footStr.toString());
            ft.setTextColor(sub);
            ft.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            foot.addView(ft);
            final LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
            flp.topMargin = dp(4);
            bubble.addView(foot, flp);

            final LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
            blp.leftMargin = isUser ? dp(44) : 0;
            blp.rightMargin = isUser ? 0 : dp(28);
            h.outer.addView(bubble, blp);

            // Inline keyboard rows below bot bubble
            if (!isUser && m.buttons != null && !m.buttons.isEmpty()) {
                final LinearLayout kb = new LinearLayout(ctx);
                kb.setOrientation(LinearLayout.VERTICAL);
                for (ArrayList<ActionButton> row : m.buttons) {
                    if (row == null || row.isEmpty()) continue;
                    final LinearLayout rView = new LinearLayout(ctx);
                    rView.setOrientation(LinearLayout.HORIZONTAL);
                    for (int i = 0; i < row.size(); i++) {
                        final ActionButton b = row.get(i);
                        final TextView bt = new TextView(ctx);
                        bt.setText(b.label);
                        bt.setGravity(Gravity.CENTER);
                        bt.setSingleLine(true);
                        bt.setEllipsize(TextUtils.TruncateAt.END);
                        bt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                        bt.setTypeface(IosFonts.medium() != null ? IosFonts.medium() : Typeface.DEFAULT_BOLD);
                        bt.setPadding(dp(8), dp(9), dp(8), dp(9));
                        final GradientDrawable bbg = new GradientDrawable();
                        bbg.setCornerRadius(dp(11));
                        if (b.style == IosgramAssistantModels.BTN_PRIMARY) {
                            bbg.setColor(ColorUtils.setAlphaComponent(accent, dark ? 64 : 30));
                            bt.setTextColor(dark ? Color.WHITE : accent);
                        } else if (b.style == IosgramAssistantModels.BTN_DANGER) {
                            bbg.setColor(0x24FF3B30);
                            bt.setTextColor(0xFFFF3B30);
                        } else {
                            bbg.setColor(dark ? 0xFF2C2C2E : 0xFFFFFFFF);
                            bt.setTextColor(dark ? Color.WHITE : 0xFF111114);
                        }
                        bt.setBackground(bbg);
                        bt.setOnClickListener(v -> engine.handleAction(b.action, b.payload));
                        final LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f);
                        if (i > 0) klp.leftMargin = dp(5);
                        rView.addView(bt, klp);
                    }
                    final LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
                    rlp.topMargin = dp(5);
                    kb.addView(rView, rlp);
                }
                final LinearLayout.LayoutParams kblp = new LinearLayout.LayoutParams(maxBubbleW, LayoutHelper.WRAP_CONTENT);
                kblp.rightMargin = dp(28);
                h.outer.addView(kb, kblp);
            }
        }

        private View buildBannerGridView(Message m, int totalW, int accent) {
            final JSONObject meta = m.meta();
            final int cols = Math.max(2, meta.optInt("cols", 3));
            final int rows = Math.max(1, meta.optInt("rows", 1));
            final String mode = meta.optString("mode", IosgramAssistantMedia.MODE_PROFILE_FIT);
            final JSONArray vp = meta.optJSONArray("visualPaths");
            final JSONArray po = meta.optJSONArray("publishOrder");
            final int gap = dp(2);
            final int cellW = Math.max(dp(60), (totalW - gap * (cols - 1)) / cols);
            final float ratio = IosgramAssistantMedia.MODE_SQUARE_1_1.equals(mode) ? 1f : 1.25f;
            final int cellH = Math.round(cellW * ratio);

            final LinearLayout grid = new LinearLayout(ctx);
            grid.setOrientation(LinearLayout.VERTICAL);
            for (int r = 0; r < rows; r++) {
                final LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                for (int c = 0; c < cols; c++) {
                    final int idx = r * cols + c;
                    final String path = vp != null ? vp.optString(idx, "") : "";
                    final int order = po != null ? po.optInt(idx, idx + 1) : idx + 1;
                    final FrameLayout cell = new FrameLayout(ctx);
                    final ImageView iv = new ImageView(ctx);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    loadThumbAsync(iv, path, 420);
                    cell.addView(iv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

                    final TextView badge = new TextView(ctx);
                    badge.setText(String.valueOf(order));
                    badge.setTextColor(Color.WHITE);
                    badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                    badge.setTypeface(Typeface.DEFAULT_BOLD);
                    badge.setGravity(Gravity.CENTER);
                    final GradientDrawable bg = new GradientDrawable();
                    bg.setShape(GradientDrawable.OVAL);
                    bg.setColor(0xC0000000);
                    badge.setBackground(bg);
                    cell.addView(badge, LayoutHelper.createFrame(22, 22, Gravity.TOP | Gravity.RIGHT, 0, 5, 5, 0));

                    if (!TextUtils.isEmpty(path)) {
                        cell.setOnClickListener(v -> {
                            if (IosgramAssistantMedia.MODE_SQUARE_1_1.equals(mode)) {
                                IosgramQuickLook.open(new File(path), new File(path).getName(), "image/jpeg");
                            } else {
                                openStoryEditor(path);
                            }
                        });
                    }
                    final LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(cellW, cellH);
                    if (c > 0) clp.leftMargin = gap;
                    row.addView(cell, clp);
                }
                final LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
                if (r > 0) rlp.topMargin = gap;
                grid.addView(row, rlp);
            }
            if (Build.VERSION.SDK_INT >= 21) {
                grid.setClipToOutline(true);
                final GradientDrawable mask = new GradientDrawable();
                mask.setCornerRadius(dp(12));
                grid.setBackground(mask);
            }
            return grid;
        }

        private View buildAudioRowView(Message m, boolean isUser, int fg, int sub, int accent) {
            final JSONObject meta = m.meta();
            final String title = meta.optString("title", IosgramConfig.t("Без названия", "Untitled"));
            final String artist = meta.optString("artist", IosgramConfig.t("Неизвестен", "Unknown"));
            final String cover = meta.optString("cover", "");
            final int dur = meta.optInt("duration", 0);
            final String ext = meta.optString("ext", "").toUpperCase(Locale.US);
            final boolean isCurrent = playingMessageId == m.id;
            final boolean playing = isAudioActivelyPlaying(m.id);

            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumWidth(dp(230));

            final FrameLayout artWrap = new FrameLayout(ctx);
            final GradientDrawable artBg = new GradientDrawable();
            artBg.setCornerRadius(dp(10));
            artBg.setColor(isUser ? 0x33000000 : ColorUtils.setAlphaComponent(accent, 34));
            artWrap.setBackground(artBg);

            final ImageView art = new ImageView(ctx);
            art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (Build.VERSION.SDK_INT >= 21) {
                art.setClipToOutline(true);
                art.setBackground(artBg);
            }
            if (!TextUtils.isEmpty(cover) && new File(cover).exists()) {
                loadThumbAsync(art, cover, 160);
            }
            artWrap.addView(art, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

            final ImageView playIcon = new ImageView(ctx);
            playIcon.setImageResource(playing ? R.drawable.ios_chat_context_menu_pause : R.drawable.ios_chat_context_menu_play);
            playIcon.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.MULTIPLY));
            playIcon.setScaleType(ImageView.ScaleType.CENTER);
            final GradientDrawable playBg = new GradientDrawable();
            playBg.setShape(GradientDrawable.OVAL);
            playBg.setColor(TextUtils.isEmpty(cover) ? (isUser ? 0x44FFFFFF : accent) : 0x99000000);
            playIcon.setBackground(playBg);
            artWrap.addView(playIcon, LayoutHelper.createFrame(30, 30, Gravity.CENTER));
            artWrap.setOnClickListener(v -> togglePlayAudio(m));
            row.addView(artWrap, LayoutHelper.createLinear(54, 54, 0, 0, 10, 0));

            final LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            final TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextColor(fg);
            t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            t.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            final TextView a = new TextView(ctx);
            a.setText(artist);
            a.setTextColor(sub);
            a.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            a.setSingleLine(true);
            a.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(t);
            col.addView(a);
            if (dur > 0 || !ext.isEmpty()) {
                final TextView d = new TextView(ctx);
                d.setText((dur > 0 ? IosgramAssistantAudio.formatDuration(dur) : "")
                    + (dur > 0 && !ext.isEmpty() ? ", " : "") + ext);
                d.setTextColor(sub);
                d.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
                col.addView(d);
            }
            row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
            if (isCurrent) {
                final LinearLayout wrap = new LinearLayout(ctx);
                wrap.setOrientation(LinearLayout.VERTICAL);
                wrap.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                wrap.addView(buildInlineSeekBar(ctx, dur, sub, isUser ? Color.WHITE : accent),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
                return wrap;
            }
            return row;
        }

        private View buildInlineSeekBar(Context ctx, int fallbackDurSec, int sub, int tint) {
            final LinearLayout box = new LinearLayout(ctx);
            box.setOrientation(LinearLayout.HORIZONTAL);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setMinimumWidth(dp(230));

            int durMs = Math.max(0, fallbackDurSec) * 1000;
            int posMs = 0;
            if (mediaPlayer != null && mediaPlayerPrepared) {
                try {
                    final int md = mediaPlayer.getDuration();
                    if (md > 0) durMs = md;
                    posMs = Math.max(0, mediaPlayer.getCurrentPosition());
                } catch (Throwable ignore) {}
            }

            final SeekBar sb = new SeekBar(ctx);
            sb.setMax(Math.max(1000, durMs));
            sb.setProgress(Math.min(posMs, sb.getMax()));
            sb.setPadding(dp(6), dp(2), dp(6), dp(2));
            if (Build.VERSION.SDK_INT >= 21) {
                sb.setThumbTintList(ColorStateList.valueOf(tint));
                sb.setProgressTintList(ColorStateList.valueOf(tint));
                sb.setProgressBackgroundTintList(ColorStateList.valueOf(ColorUtils.setAlphaComponent(sub, 90)));
            }
            final TextView tv = new TextView(ctx);
            tv.setText(formatAudioProgress(posMs, durMs));
            tv.setTextColor(sub);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            tv.setSingleLine(true);

            final int finalDurMs = durMs;
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser) {
                        tv.setText(formatAudioProgress(progress, Math.max(seekBar.getMax(), finalDurMs)));
                    }
                }
                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    audioSeeking = true;
                }
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    audioSeeking = false;
                    if (mediaPlayer != null && mediaPlayerPrepared) {
                        try { mediaPlayer.seekTo(seekBar.getProgress()); } catch (Throwable ignore) {}
                    }
                    scheduleAudioTick();
                }
            });
            activeSeekBar = sb;
            activeAudioTimeView = tv;
            box.addView(sb, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));
            box.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            return box;
        }

        private View buildGenericMediaRow(Message m, int fg, int sub, int accent, boolean isUser) {
            final JSONObject meta = m.meta();
            final String name = meta.optString("name", IosgramConfig.t("Файл", "File"));
            final int dur = meta.optInt("duration", 0);
            final long sz = meta.optLong("size", 0L);

            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            final ImageView ic = new ImageView(ctx);
            final int res = m.mediaType == IosgramAssistantModels.MEDIA_VOICE
                ? (isAudioActivelyPlaying(m.id) ? R.drawable.ios_chat_context_menu_pause : R.drawable.ios_chat_context_menu_play)
                : (m.mediaType == IosgramAssistantModels.MEDIA_VIDEO ? R.drawable.msg_videocall : R.drawable.msg_media);
            ic.setImageResource(res);
            ic.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.MULTIPLY));
            ic.setScaleType(ImageView.ScaleType.CENTER);
            final GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(isUser ? 0x33FFFFFF : accent);
            ic.setBackground(circle);
            row.addView(ic, LayoutHelper.createLinear(40, 40, 0, 0, 10, 0));

            final LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            final TextView t = new TextView(ctx);
            t.setText(m.mediaType == IosgramAssistantModels.MEDIA_VOICE
                ? IosgramConfig.t(meta.optBoolean("isRound") ? "Кружок" : "Голосовое сообщение", "Voice / video note")
                : name);
            t.setTextColor(fg);
            t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            t.setTypeface(IosFonts.medium() != null ? IosFonts.medium() : Typeface.DEFAULT_BOLD);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            final TextView s = new TextView(ctx);
            s.setText(dur > 0 ? IosgramAssistantAudio.formatDuration(dur) : IosgramAssistantConfig.formatBytes(sz));
            s.setTextColor(sub);
            s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            col.addView(t);
            col.addView(s);
            row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
            if (m.mediaType == IosgramAssistantModels.MEDIA_VOICE && !TextUtils.isEmpty(m.mediaPath)) {
                ic.setOnClickListener(v -> togglePlayAudio(m));
                if (playingMessageId == m.id) {
                    final LinearLayout wrap = new LinearLayout(ctx);
                    wrap.setOrientation(LinearLayout.VERTICAL);
                    wrap.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                    wrap.addView(buildInlineSeekBar(ctx, dur, sub, isUser ? Color.WHITE : accent),
                        LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
                    return wrap;
                }
            }
            return row;
        }

        @Override
        public int getItemCount() {
            return messages.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final LinearLayout outer;
            Holder(LinearLayout outer) {
                super(outer);
                this.outer = outer;
            }
        }
    }
}
