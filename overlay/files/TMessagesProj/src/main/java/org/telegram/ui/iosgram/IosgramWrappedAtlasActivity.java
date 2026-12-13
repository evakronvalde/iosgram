package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ios.IosFonts;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Full-screen Crystalline Atlas: adaptive personal deck + eight-scene Channel Studio. */
public final class IosgramWrappedAtlasActivity extends BaseFragment {
    private static final int REQ_PHOTO = 74131;
    private static final int REQ_AUDIO = 74132;
    private static final int MAX_SCENES = IosgramWrappedDeck.MAX_SCENES;

    private int targetYear;
    private long channelDialogId;
    private boolean loading, playing = true, holdPaused, controlsVisible = true, privacyMask;
    private volatile boolean destroyed;
    private volatile int generation;
    private int slideIndex;
    private int systemTopInset, systemBottomInset;
    private int oldStatusColor, oldNavColor;

    private IosgramWrappedStore store;
    private IosgramWrappedStore.PeriodStats stats;
    private IosgramWrappedStore.SharedCodeRecord duetRecord;
    private IosgramWrappedDeck.Facts facts;
    private IosgramWrappedDeck.Deck deck;
    private IosgramMusicLibrary.Track favoriteTrack;
    private IosgramWrappedReelEncoder.Session reelSession;
    private File lastReel;
    private AlertDialog exportDialog;
    private AlertDialog pngProgressDialog;
    private final Set<Integer> availableAiVariants = new TreeSet<>();
    private final List<Integer> availableYears = new ArrayList<>();

    private FrameLayout root;
    private AtlasView atlasView;
    private FrameLayout loadingView;
    private TextView loadingTitle, loadingSubtitle, topTitle;
    private TextView syncButton, playButton, privacyButton;
    private LinearLayout topBar, bottomBar, contextRow;
    private HorizontalScrollView contextScroll;

    private final Map<String, Bitmap> slideBitmaps = new HashMap<>();
    private final Map<String, IosgramWrappedVisuals.Asset> slideAssets = new HashMap<>();
    private final Set<String> visualAttempts = new HashSet<>();

    public IosgramWrappedAtlasActivity() {
        this(UserConfig.selectedAccount, defaultYear(), 0L);
    }

    public IosgramWrappedAtlasActivity(int account, int year, long channelId) {
        setCurrentAccount(account);
        targetYear = year;
        channelDialogId = channelId;
        privacyMask = IosgramConfig.prefs().getBoolean("wrapped_atlas_privacy_" + account, true);
    }

    public static int defaultYear() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        return c.get(java.util.Calendar.MONTH) == java.util.Calendar.JANUARY && c.get(java.util.Calendar.DAY_OF_MONTH) <= 20
            ? c.get(java.util.Calendar.YEAR) - 1 : c.get(java.util.Calendar.YEAR);
    }

    public static void open(int account, int year) { open(account, year, 0L); }

    public static void open(int account, int year, long channelDialogId) {
        if (LaunchActivity.instance == null || LaunchActivity.instance.getActionBarLayout() == null) return;
        LaunchActivity.instance.getActionBarLayout().presentFragment(new IosgramWrappedAtlasActivity(account, year, channelDialogId));
    }

    private boolean ru() { return IosgramConfig.isRussian(); }
    private String t(String ru, String en) { return ru() ? ru : en; }
    private int dp(float value) { return AndroidUtilities.dp(value); }

    @Override
    public boolean onFragmentCreate() {
        store = IosgramWrappedStore.getInstance(currentAccount);
        store.addListener(syncListener);
        return super.onFragmentCreate();
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        if (getParentActivity() != null) {
            Window window = getParentActivity().getWindow();
            oldStatusColor = window.getStatusBarColor(); oldNavColor = window.getNavigationBarColor();
            window.setStatusBarColor(Color.TRANSPARENT); window.setNavigationBarColor(0xFF050B14);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            if (Build.VERSION.SDK_INT >= 29) {
                window.setStatusBarContrastEnforced(false); window.setNavigationBarContrastEnforced(false);
            }
        }
        systemTopInset = AndroidUtilities.statusBarHeight;
        systemBottomInset = AndroidUtilities.navigationBarHeight;
        root = new FrameLayout(context);
        root.setBackgroundColor(0xFF050B14);
        root.setFitsSystemWindows(false);
        atlasView = new AtlasView(context);
        atlasView.setVisibility(View.INVISIBLE);
        root.addView(atlasView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        buildLoading(context);
        buildControls(context);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            systemTopInset = insets.getSystemWindowInsetTop();
            systemBottomInset = insets.getSystemWindowInsetBottom();
            topBar.setPadding(0, systemTopInset + dp(8), 0, 0);
            bottomBar.setPadding(0, 0, 0, systemBottomInset + dp(8));
            atlasView.invalidate();
            return insets;
        });
        topBar.setPadding(0, systemTopInset + dp(8), 0, 0);
        bottomBar.setPadding(0, 0, 0, systemBottomInset + dp(8));
        fragmentView = root;
        loadAtlas(false);
        return fragmentView;
    }

    @Override
    public boolean isSupportEdgeToEdge() { return true; }
    @Override
    public boolean isLightStatusBar() { return false; }

    private void buildLoading(Context context) {
        loadingView = new FrameLayout(context);
        loadingView.setBackgroundColor(0xFF07111F);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL); column.setGravity(Gravity.CENTER_HORIZONTAL);
        ProgressBar spinner = new ProgressBar(context);
        column.addView(spinner, LayoutHelper.createLinear(44, 44, 0, 0, 0, 22));
        loadingTitle = textView(context, 24, IosFonts.Weight.BOLD, Color.WHITE);
        loadingTitle.setGravity(Gravity.CENTER); loadingTitle.setText(t("Собираем атлас года", "Building your year atlas"));
        column.addView(loadingTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        loadingSubtitle = textView(context, 15, IosFonts.Weight.REGULAR, 0xB8FFFFFF);
        loadingSubtitle.setGravity(Gravity.CENTER); loadingSubtitle.setLineSpacing(dp(3), 1f);
        loadingSubtitle.setText(t("Локальные факты появятся сразу. Сеть нужна только для необязательных AI-сцен и кадров.", "Local facts come first. Network is optional and only adds AI scenes and editorial visuals."));
        column.addView(loadingSubtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 28, 0, 28, 18));
        syncButton = pillButton(context, t("Догрузить историю", "Sync history"), true);
        syncButton.setVisibility(View.GONE);
        syncButton.setOnClickListener(v -> {
            store.startSync(targetYear, true);
            syncButton.setEnabled(false);
            loadingSubtitle.setText(t("История догружается в фоне. Можно оставить экран открытым или вернуться позже.", "History is syncing in the background. Stay here or come back later."));
        });
        column.addView(syncButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 46));
        loadingView.addView(column, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
        root.addView(loadingView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
    }

    private void buildControls(Context context) {
        topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL); topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(0, systemTopInset + dp(8), 0, 0);
        TextView back = circleButton(context, "‹", t("Назад", "Back"));
        back.setOnClickListener(v -> finishFragment());
        topBar.addView(back, LayoutHelper.createLinear(46, 46, 14, 0, 6, 0));
        topTitle = textView(context, 15, IosFonts.Weight.SEMIBOLD, Color.WHITE);
        topTitle.setGravity(Gravity.CENTER); topTitle.setSingleLine(true); topTitle.setEllipsize(TextUtils.TruncateAt.END);
        topTitle.setText(channelDialogId != 0 ? "Channel Studio" : targetYear > 0 ? String.valueOf(targetYear) : t("Все годы", "All time"));
        topBar.addView(topTitle, LayoutHelper.createLinear(0, 46, 1f));
        privacyButton = circleButton(context, privacyMask ? "◉" : "○", t("Скрыть имена в экспорте", "Mask names for export"));
        privacyButton.setOnClickListener(v -> togglePrivacy());
        topBar.addView(privacyButton, LayoutHelper.createLinear(46, 46, 6, 0, 6, 0));
        TextView menu = circleButton(context, "⋯", t("Меню атласа", "Atlas menu"));
        menu.setOnClickListener(v -> showMainMenu());
        topBar.addView(menu, LayoutHelper.createLinear(46, 46, 6, 0, 14, 0));
        root.addView(topBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        bottomBar = new LinearLayout(context);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(0, 0, 0, systemBottomInset + dp(8));
        contextScroll = new HorizontalScrollView(context);
        contextScroll.setHorizontalScrollBarEnabled(false);
        contextRow = new LinearLayout(context); contextRow.setOrientation(LinearLayout.HORIZONTAL);
        contextRow.setPadding(dp(12), 0, dp(12), 0);
        contextScroll.addView(contextRow, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bottomBar.addView(contextScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, 0, 0, 0, 5));

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL); actions.setGravity(Gravity.CENTER);
        actions.setPadding(dp(12), 0, dp(12), 0);
        playButton = circleButton(context, "Ⅱ", t("Пауза", "Pause"));
        playButton.setOnClickListener(v -> togglePlaying());
        actions.addView(playButton, LayoutHelper.createLinear(44, 48, 0, 0, 8, 0));
        addMainAction(actions, t("PNG", "PNG"), v -> showPngOptions());
        addMainAction(actions, t("Reel", "Reel"), v -> showReelStudio());
        addMainAction(actions, t("Story", "Story"), v -> exportCurrentPng(false, ExportTarget.STORY));
        addMainAction(actions, t("В чат", "Share"), v -> exportCurrentPng(false, ExportTarget.CHAT));
        bottomBar.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52));
        root.addView(bottomBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
        topBar.setVisibility(View.INVISIBLE); bottomBar.setVisibility(View.INVISIBLE);
    }

    private void addMainAction(LinearLayout parent, String label, View.OnClickListener listener) {
        TextView button = pillButton(parent.getContext(), label, false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        button.setOnClickListener(listener);
        parent.addView(button, LayoutHelper.createLinear(0, 48, 1f, 0, 4, 0, 4));
    }

    private TextView textView(Context context, float sp, IosFonts.Weight weight, int color) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); view.setTypeface(IosFonts.system(sp, weight)); view.setTextColor(color);
        view.setIncludeFontPadding(false);
        return view;
    }

    private TextView circleButton(Context context, String glyph, String description) {
        TextView view = pillButton(context, glyph, false);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, glyph.equals("‹") ? 31 : 20);
        view.setContentDescription(description); view.setGravity(Gravity.CENTER);
        return view;
    }

    private TextView pillButton(Context context, String label, boolean accent) {
        TextView view = textView(context, 14, IosFonts.Weight.SEMIBOLD, Color.WHITE);
        view.setText(label); view.setGravity(Gravity.CENTER); view.setSingleLine(true);
        view.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(24));
        shape.setColor(accent ? 0xD67863E8 : 0x38FFFFFF); shape.setStroke(dp(1), accent ? 0x80FFFFFF : 0x38FFFFFF);
        if (Build.VERSION.SDK_INT >= 21) view.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x38FFFFFF), shape, null));
        else view.setBackground(shape);
        view.setClickable(true); view.setFocusable(true); view.setMinHeight(dp(40));
        return view;
    }

    private boolean isRequestCurrent(int requestGeneration, int requestAccount, int storeGeneration) {
        return !destroyed && requestGeneration == generation && requestAccount == currentAccount
            && storeGeneration == IosgramWrappedStore.accountGeneration(requestAccount);
    }

    private void loadAtlas(boolean preserveSlide) {
        if (destroyed) return;
        final int gen = ++generation;
        final int requestYear = targetYear;
        final long requestChannel = channelDialogId;
        final int requestAccount = currentAccount;
        final boolean requestPrivacy = privacyMask;
        final boolean requestRu = ru();
        final int storeGeneration = IosgramWrappedStore.accountGeneration(requestAccount);
        final int previousSlide = slideIndex;
        loading = true;
        if (deck == null) {
            loadingView.setVisibility(View.VISIBLE); atlasView.setVisibility(View.INVISIBLE);
            topBar.setVisibility(View.INVISIBLE); bottomBar.setVisibility(View.INVISIBLE);
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                if (storeGeneration != IosgramWrappedStore.accountGeneration(requestAccount)) return;
                IosgramWrappedStore.PeriodStats loadedStats = store.loadYearIfCurrent(requestYear, storeGeneration);
                if (loadedStats == null) return;
                IosgramWrappedStore.SharedCodeRecord pair = requestChannel == 0 && store.isDuetOptedIn()
                    ? store.loadBestSharedCodeIfCurrent(requestYear, storeGeneration) : null;
                if (storeGeneration != IosgramWrappedStore.accountGeneration(requestAccount)) return;
                IosgramWrappedStore.OwnChannelAgg channel = null;
                if (requestChannel != 0) {
                    for (IosgramWrappedStore.OwnChannelAgg c : loadedStats.ownChannels) if (c.dialogId == requestChannel) { channel = c; break; }
                }
                List<Integer> years = store.getAvailableYears();
                IosgramMusicLibrary.Track suggestion = null;
                IosgramWrappedDeck.Facts localFacts = channel != null
                    ? IosgramWrappedAtlasData.channel(loadedStats, channel, requestPrivacy, requestRu)
                    : IosgramWrappedAtlasData.personal(loadedStats, pair, requestPrivacy, requestRu);
                if (channel == null) suggestion = IosgramWrappedReelAudio.favoriteSuggestion(requestAccount, localFacts.tracks);
                IosgramWrappedDeck.Deck localDeck = IosgramWrappedDeck.planPersonal(localFacts);
                if (storeGeneration != IosgramWrappedStore.accountGeneration(requestAccount)) return;
                persistDeckManifest(localDeck, requestYear, requestChannel, requestAccount, requestPrivacy, storeGeneration);
                final IosgramWrappedStore.OwnChannelAgg selectedChannel = channel;
                final IosgramMusicLibrary.Track finalSuggestion = suggestion;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!isRequestCurrent(gen, requestAccount, storeGeneration)) return;
                    stats = loadedStats; duetRecord = pair; facts = localFacts; deck = localDeck; favoriteTrack = finalSuggestion;
                    availableYears.clear(); availableYears.addAll(years);
                    availableAiVariants.clear(); availableAiVariants.add(-1);
                    if (IosgramWrappedAi.isConfigured(currentAccount)) availableAiVariants.add(0);
                    for (Integer created : IosgramWrappedAi.createdVariants(currentAccount, targetYear)) if (!availableAiVariants.contains(created)) availableAiVariants.add(created);
                    slideIndex = preserveSlide ? Math.min(previousSlide, Math.max(0, deck.slides.size() - 1)) : 0;
                    loading = false;
                    loadingView.setVisibility(View.GONE); atlasView.setVisibility(View.VISIBLE);
                    topBar.setVisibility(controlsVisible ? View.VISIBLE : View.INVISIBLE);
                    bottomBar.setVisibility(controlsVisible ? View.VISIBLE : View.INVISIBLE);
                    if (selectedChannel != null) topTitle.setText(selectedChannel.title);
                    else topTitle.setText(targetYear > 0 ? String.valueOf(targetYear) : t("Все годы", "All time"));
                    slideBitmaps.clear(); slideAssets.clear(); visualAttempts.clear();
                    if (deck.slides.isEmpty()) showEmptyState();
                    else {
                        showSlide(slideIndex, false);
                        IosgramWrappedVisuals.prefetchAsync(currentAccount, deck.slides);
                        continueAfterLocalDeck(gen);
                    }
                });
            } catch (Throwable e) {
                FileLog.e("Wrapped Atlas load failed: " + e.getClass().getSimpleName());
                AndroidUtilities.runOnUIThread(() -> { if (isRequestCurrent(gen, requestAccount, storeGeneration)) showEmptyState(); });
            }
        });
    }

    private void showEmptyState() {
        loadingView.setVisibility(View.VISIBLE); atlasView.setVisibility(View.INVISIBLE); bottomBar.setVisibility(View.INVISIBLE);
        topBar.setVisibility(View.VISIBLE);
        loadingTitle.setText(channelDialogId != 0 ? t("В этом периоде нет постов", "No channel posts in this period")
            : targetYear > 0 ? t("Год ещё собирается", "Your year is still taking shape") : t("Атлас ещё собирается", "Your atlas is still taking shape"));
        loadingSubtitle.setText(t("В доступной истории пока нет данных для этого периода. Догрузи чаты, Stories или музыку — никакие пробелы не будут выдуманы.",
            "Covered history has no data for this period yet. Sync chats, Stories, or music; missing intervals are never invented."));
        syncButton.setVisibility(channelDialogId == 0 ? View.VISIBLE : View.GONE); syncButton.setEnabled(!store.isSyncing());
    }

    private void continueAfterLocalDeck(int gen) {
        if (channelDialogId != 0 || !store.isDuetOptedIn() || stats == null || stats.topPeople.isEmpty()) {
            requestAutomaticAi(gen); return;
        }
        long peer = duetRecord != null ? duetRecord.dialogId : stats.topPeople.get(0).dialogId;
        boolean started = store.syncSharedCode(targetYear, peer, false, (record, error) -> {
            if (destroyed || gen != generation) return;
            if (record != null && record.result != null) {
                duetRecord = record;
                rebuildDeck(facts.manifest, slideIndex);
            }
            requestAutomaticAi(gen);
        });
        if (!started) requestAutomaticAi(gen);
    }

    private void requestAutomaticAi(int gen) {
        if (!IosgramWrappedAi.isConfigured(currentAccount) || facts == null || IosgramWrappedAi.selectedVariant(currentAccount, targetYear) < 0) return;
        IosgramWrappedAi.analyzeAsync(currentAccount, targetYear, facts, IosgramWrappedAi.selectedVariant(currentAccount, targetYear), false,
            (manifest, status) -> {
                if (destroyed || gen != generation) return;
                if (manifest != null) applyManifest(manifest, slideIndex);
                else if (!"not_configured".equals(status) && !"in_flight".equals(status) && !"cached".equals(status)) showAiStatus(status);
            });
    }

    private void applyManifest(IosgramWrappedDeck.Manifest manifest, int keepSlide) {
        if (!availableAiVariants.contains(manifest.variant)) availableAiVariants.add(manifest.variant);
        IosgramWrappedAi.markVariantCreated(currentAccount, targetYear, manifest.variant);
        IosgramWrappedAi.selectVariant(currentAccount, targetYear, manifest.variant);
        rebuildDeck(manifest, keepSlide);
        IosgramWrappedVisuals.prefetchAsync(currentAccount, deck.slides);
    }

    private void rebuildDeck(IosgramWrappedDeck.Manifest manifest, int keepSlide) {
        if (stats == null) return;
        final int gen = generation;
        final int requestYear = targetYear;
        final long requestChannel = channelDialogId;
        final int requestAccount = currentAccount;
        final boolean requestPrivacy = privacyMask;
        final boolean requestRu = ru();
        final int storeGeneration = IosgramWrappedStore.accountGeneration(requestAccount);
        final IosgramWrappedStore.PeriodStats snapshotStats = stats;
        final IosgramWrappedStore.SharedCodeRecord snapshotPair = duetRecord;
        Utilities.globalQueue.postRunnable(() -> {
            if (storeGeneration != IosgramWrappedStore.accountGeneration(requestAccount)) return;
            IosgramWrappedDeck.Facts nextFacts = requestChannel != 0
                ? IosgramWrappedAtlasData.channel(snapshotStats, findChannel(snapshotStats, requestChannel), requestPrivacy, requestRu)
                : IosgramWrappedAtlasData.personal(snapshotStats, snapshotPair, requestPrivacy, requestRu);
            nextFacts.manifest = manifest != null ? manifest : new IosgramWrappedDeck.Manifest();
            IosgramWrappedDeck.Deck nextDeck = IosgramWrappedDeck.planPersonal(nextFacts);
            persistDeckManifest(nextDeck, requestYear, requestChannel, requestAccount, requestPrivacy, storeGeneration);
            AndroidUtilities.runOnUIThread(() -> {
                if (!isRequestCurrent(gen, requestAccount, storeGeneration)) return;
                facts = nextFacts; deck = nextDeck;
                slideIndex = Math.max(0, Math.min(keepSlide, deck.slides.size() - 1));
                slideBitmaps.clear(); slideAssets.clear(); visualAttempts.clear();
                showSlide(slideIndex, false);
            });
        });
    }

    private IosgramWrappedStore.OwnChannelAgg findChannel(IosgramWrappedStore.PeriodStats st, long id) {
        if (st != null) for (IosgramWrappedStore.OwnChannelAgg c : st.ownChannels) if (c.dialogId == id) return c;
        return null;
    }

    private void persistDeckManifest(IosgramWrappedDeck.Deck value, int requestYear, long requestChannel,
                                     int requestAccount, boolean requestPrivacy, int storeGeneration) {
        if (storeGeneration != IosgramWrappedStore.accountGeneration(requestAccount)) return;
        try {
            JSONObject o = new JSONObject(); o.put("version", 1); o.put("renderer", IosgramWrappedDeck.RENDERER_VERSION);
            o.put("year", requestYear); o.put("account", requestAccount); o.put("dataRevision", store.dataRevision());
            o.put("channel", requestChannel); o.put("privacyMask", requestPrivacy);
            o.put("aiVariant", value.facts.manifest != null ? value.facts.manifest.variant : 0);
            o.put("aiModel", value.facts.manifest != null ? value.facts.manifest.model : "local");
            JSONArray ids = new JSONArray(); for (IosgramWrappedDeck.Slide s : value.slides) ids.put(s.id); o.put("slides", ids);
            IosgramWrappedReelAudio.Soundtrack audio = IosgramWrappedReelAudio.current(requestAccount);
            o.put("muted", audio == null || audio.muted); o.put("audioOffsetMs", audio != null ? audio.offsetMs : 0);
            store.putDeckManifestIfCurrent(requestYear, value.manifestKey, o.toString(), storeGeneration);
        } catch (Throwable ignore) {}
    }

    private void showSlide(int index, boolean animate) {
        if (deck == null || deck.slides.isEmpty()) return;
        slideIndex = Math.max(0, Math.min(index, deck.slides.size() - 1));
        atlasView.slideElapsedMs = 0; atlasView.lastTickMs = SystemClock.uptimeMillis();
        IosgramWrappedDeck.Slide slide = deck.slides.get(slideIndex);
        prepareVisual(slide);
        if (slideIndex + 1 < deck.slides.size()) prepareVisual(deck.slides.get(slideIndex + 1));
        if (slideIndex > 0) prepareVisual(deck.slides.get(slideIndex - 1));
        playButton.setText(playing ? "Ⅱ" : "▶");
        playButton.setContentDescription(t(playing ? "Пауза" : "Продолжить", playing ? "Pause" : "Play"));
        atlasView.setContentDescription(accessibilityText(slide));
        if (Build.VERSION.SDK_INT >= 19) atlasView.announceForAccessibility(slide.eyebrow + ". " + slide.title);
        rebuildContextRow(slide);
        atlasView.invalidate();
    }

    private String accessibilityText(IosgramWrappedDeck.Slide s) {
        StringBuilder b = new StringBuilder(s.title);
        if (!TextUtils.isEmpty(s.subtitle)) b.append(". ").append(s.subtitle);
        if (!TextUtils.isEmpty(s.hero)) b.append(". ").append(s.hero).append(' ').append(s.heroLabel);
        for (IosgramWrappedDeck.Metric m : s.metrics) b.append(". ").append(m.value).append(' ').append(m.label);
        for (IosgramWrappedDeck.Item item : s.items) b.append(". ").append(item.title).append(' ').append(item.value);
        if (!TextUtils.isEmpty(s.copy)) b.append(". ").append(s.copy);
        IosgramWrappedVisuals.Asset asset = slideAssets.get(visualKey(s));
        if (asset != null) b.append(". ").append(asset.compactCredit());
        return b.toString();
    }

    private void rebuildContextRow(IosgramWrappedDeck.Slide slide) {
        contextRow.removeAllViews();
        IosgramWrappedVisuals.Asset asset = slideAssets.get(visualKey(slide));
        boolean personal = asset != null && "local".equals(asset.provider);
        if (slide.visual != null && !slide.visual.queries.isEmpty() && !personal) {
            addContextButton(t("Другой кадр", "Another frame"), v -> nextFrame(slide));
        }
        if (slide.visual != null || slide.kind == IosgramWrappedDeck.Kind.VIBE || slide.kind == IosgramWrappedDeck.Kind.COVER) {
            addContextButton(t("Своё фото", "Own photo"), v -> pickPersonalPhoto());
        }
        if (asset != null) addContextButton(t("Источник", "Credit"), v -> showDetails(true));
        if (slide.ai && IosgramWrappedAi.isConfigured(currentAccount)) {
            addContextButton(t("AI-вариант", "AI variant"), v -> requestNewAiVariant());
        }
        if (slide.kind == IosgramWrappedDeck.Kind.DUET) addContextButton(t("Методика", "Method"), v -> showDuetMethod());
        if (slide.kind == IosgramWrappedDeck.Kind.FINALE || slide.kind == IosgramWrappedDeck.Kind.CHANNEL_FINALE) {
            addContextButton("4:5 PNG", v -> exportCurrentPng(true, ExportTarget.EXTERNAL));
        }
        addContextButton(t("О данных", "About data"), v -> showDetails(false));
    }

    private void addContextButton(String label, View.OnClickListener click) {
        TextView button = pillButton(getContext(), label, false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12); button.setMinHeight(dp(34));
        button.setOnClickListener(click);
        contextRow.addView(button, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 3, 0, 3));
    }

    private String visualKey(IosgramWrappedDeck.Slide slide) {
        return slide.id + ":" + (slide.visual != null ? slide.visual.key : "procedural");
    }

    private void prepareVisual(IosgramWrappedDeck.Slide slide) {
        final String mapKey = visualKey(slide);
        if (slideBitmaps.containsKey(mapKey) || !visualAttempts.add(mapKey)) return;
        final int gen = generation;
        final int requestAccount = currentAccount;
        final int storeGeneration = IosgramWrappedStore.accountGeneration(requestAccount);
        Utilities.globalQueue.postRunnable(() -> {
            if (storeGeneration != IosgramWrappedStore.accountGeneration(requestAccount)) return;
            IosgramWrappedVisuals.Asset personal = IosgramWrappedVisuals.Asset.forAccount(requestAccount,
                store.getVisualAssetIfCurrent(slide.id + ":personal", storeGeneration));
            if (storeGeneration != IosgramWrappedStore.accountGeneration(requestAccount)) return;
            if (personal != null) {
                Bitmap bitmap = IosgramWrappedVisuals.bitmapForAsset(personal, 1800);
                AndroidUtilities.runOnUIThread(() -> installVisual(gen, requestAccount, storeGeneration, mapKey, personal, bitmap));
                return;
            }
            int alternative = IosgramWrappedCanvas.visualAlternative(requestAccount, slide);
            IosgramWrappedVisuals.Asset cached = IosgramWrappedVisuals.cachedAsset(requestAccount, slide.visual, alternative);
            if (cached != null) {
                Bitmap bitmap = IosgramWrappedVisuals.bitmapForAsset(cached, 1800);
                AndroidUtilities.runOnUIThread(() -> installVisual(gen, requestAccount, storeGeneration, mapKey, cached, bitmap));
                return;
            }
            if (slide.visual != null && !slide.visual.queries.isEmpty()) {
                IosgramWrappedVisuals.resolveAsync(requestAccount, slide.visual, alternative,
                    (asset, bitmap) -> installVisual(gen, requestAccount, storeGeneration, mapKey, asset, bitmap));
            }
        });
    }

    private void installVisual(int gen, int requestAccount, int storeGeneration, String key,
                               IosgramWrappedVisuals.Asset asset, Bitmap bitmap) {
        if (!isRequestCurrent(gen, requestAccount, storeGeneration) || asset == null || bitmap == null) return;
        slideAssets.put(key, asset); slideBitmaps.put(key, bitmap);
        if (deck != null && slideIndex < deck.slides.size() && visualKey(deck.slides.get(slideIndex)).equals(key)) {
            atlasView.setContentDescription(accessibilityText(deck.slides.get(slideIndex)));
            rebuildContextRow(deck.slides.get(slideIndex));
        }
        atlasView.invalidate();
    }

    private void nextFrame(IosgramWrappedDeck.Slide slide) {
        if (slide.visual == null) return;
        IosgramWrappedCanvas.nextVisualAlternative(currentAccount, slide);
        String key = visualKey(slide); slideAssets.remove(key); slideBitmaps.remove(key); visualAttempts.remove(key);
        Toast.makeText(getContext(), t("Ищем другой открытый кадр…", "Looking for another openly licensed frame…"), Toast.LENGTH_SHORT).show();
        prepareVisual(slide); atlasView.invalidate();
    }

    private void pickPersonalPhoto() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT); intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("image/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, REQ_PHOTO);
        } catch (Throwable e) { Toast.makeText(getContext(), t("Галерея недоступна", "Gallery is unavailable"), Toast.LENGTH_SHORT).show(); }
    }

    private void togglePlaying() {
        playing = !playing;
        if (playing && deck != null && slideIndex == deck.slides.size() - 1 && atlasView.slideElapsedMs >= deck.slides.get(slideIndex).durationMs) showSlide(0, true);
        else showSlide(slideIndex, false);
    }

    private void toggleControls() {
        controlsVisible = !controlsVisible;
        topBar.animate().alpha(controlsVisible ? 1f : 0f).setDuration(180).withEndAction(() -> {
            topBar.setVisibility(controlsVisible ? View.VISIBLE : View.INVISIBLE);
        }).start();
        bottomBar.animate().alpha(controlsVisible ? 1f : 0f).setDuration(180).withEndAction(() -> {
            bottomBar.setVisibility(controlsVisible ? View.VISIBLE : View.INVISIBLE);
        }).start();
        if (controlsVisible) { topBar.setVisibility(View.VISIBLE); bottomBar.setVisibility(View.VISIBLE); }
    }

    private void togglePrivacy() {
        privacyMask = !privacyMask;
        IosgramConfig.prefs().edit().putBoolean("wrapped_atlas_privacy_" + currentAccount, privacyMask).apply();
        privacyButton.setText(privacyMask ? "◉" : "○");
        Toast.makeText(getContext(), privacyMask ? t("Имена скрыты в сценах и экспорте", "Names are masked in scenes and exports")
            : t("Имена видны — проверь сцену перед отправкой", "Names are visible — review before sharing"), Toast.LENGTH_SHORT).show();
        rebuildDeck(facts != null ? facts.manifest : null, slideIndex);
    }

    private void showMainMenu() {
        ArrayList<String> items = new ArrayList<>();
        items.add(t("Выбрать год", "Choose year"));
        if (channelDialogId == 0 && stats != null && !stats.ownChannels.isEmpty()) items.add(t("Channel Studio — мои каналы", "Channel Studio — my channels"));
        if (channelDialogId == 0) items.add(store.isDuetOptedIn() ? t("Общий код: включён", "Shared Code: on") : t("Включить «Ваш общий код»", "Enable Shared Code"));
        if (IosgramWrappedAi.isConfigured(currentAccount) && availableAiVariants.size() > 1) items.add(t("Сохранённые AI-варианты", "Saved AI variants"));
        items.add(t("AI Worker и приватность", "AI Worker & privacy"));
        items.add(t("Классический вид", "Classic view"));
        items.add(t("Проиграть с начала", "Replay from start"));
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(t("Атлас года", "Year Atlas"));
        builder.setItems(items.toArray(new String[0]), (dialog, which) -> {
            String selected = items.get(which);
            if (which == 0) showYearPicker();
            else if (selected.startsWith("Channel Studio")) showChannelPicker();
            else if (selected.contains("AI Worker")) presentFragment(new IosgramWrappedAtlasSettingsActivity());
            else if (selected.startsWith(t("Классический", "Classic"))) new IosgramWrappedSheet(getParentActivity(), currentAccount).show();
            else if (selected.startsWith(t("Проиграть", "Replay"))) { playing = true; showSlide(0, true); }
            else if (selected.startsWith(t("Сохранённые", "Saved"))) showAiVariants();
            else toggleDuetOptIn();
        });
        showDialog(builder.create());
    }

    private void showYearPicker() {
        if (availableYears.isEmpty()) return;
        String[] labels = new String[availableYears.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = availableYears.get(i) > 0 ? String.valueOf(availableYears.get(i)) : t("Все годы", "All time");
        new AlertDialog.Builder(getParentActivity()).setTitle(t("Период атласа", "Atlas period")).setItems(labels, (d, which) -> {
            targetYear = availableYears.get(which); lastReel = null; loadAtlas(false);
        }).show();
    }

    private void showChannelPicker() {
        if (stats == null || stats.ownChannels.isEmpty()) return;
        final List<IosgramWrappedStore.OwnChannelAgg> channels = stats.ownChannels;
        String[] labels = new String[channels.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = channels.get(i).title + " · " + channels.get(i).postCount;
        new AlertDialog.Builder(getParentActivity()).setTitle("Channel Studio").setItems(labels, (d, which) ->
            presentFragment(new IosgramWrappedAtlasActivity(currentAccount, targetYear, channels.get(which).dialogId))).show();
    }

    private void toggleDuetOptIn() {
        if (store.isDuetOptedIn()) {
            new AlertDialog.Builder(getParentActivity()).setTitle(t("Выключить «Ваш общий код»?", "Disable Shared Code?"))
                .setMessage(t("Локальные двусторонние выборки и результаты пар будут удалены. Основная статистика останется.", "Local two-sided samples and pair results will be erased. Personal aggregates stay intact."))
                .setPositiveButton(t("Выключить", "Disable"), (d, w) -> { store.setDuetOptedIn(false); duetRecord = null; loadAtlas(false); })
                .setNegativeButton(t("Отмена", "Cancel"), null).show();
        } else {
            new AlertDialog.Builder(getParentActivity()).setTitle(t("Ваш общий код", "Your Shared Code"))
                .setMessage(t("Для одного близкого диалога iOSgram локально сопоставит реплики двух сторон: конкретные интересы, фразы, медиа и ритм. Входящий текст не архивируется в SQLite; защищённые, пересланные и sensitive-фрагменты пропускаются. Запрос собеседнику не отправляется.",
                    "For one close DM, iOSgram locally compares both sides' concrete interests, phrases, media and rhythm. Incoming text is never archived in SQLite; protected, forwarded and sensitive fragments are skipped. No request is sent to the other person."))
                .setPositiveButton(t("Включить локально", "Enable locally"), (d, w) -> { store.setDuetOptedIn(true); loadAtlas(false); })
                .setNegativeButton(t("Позже", "Later"), null).show();
        }
    }

    private void requestNewAiVariant() {
        int variant = IosgramWrappedAi.nextVariant(currentAccount, targetYear);
        if (variant < 0) { Toast.makeText(getContext(), t("Дневной лимит творческих вариантов исчерпан — факты и текущая колода сохранены", "Daily creative variant limit reached; your facts and current deck are unchanged"), Toast.LENGTH_LONG).show(); return; }
        requestAiVariant(variant, true);
    }

    private void requestAiVariant(int variant, boolean force) {
        final int gen = generation;
        Toast.makeText(getContext(), t("Собираем новый AI-образ…", "Creating a new AI interpretation…"), Toast.LENGTH_SHORT).show();
        IosgramWrappedAi.analyzeAsync(currentAccount, targetYear, facts, variant, force, (manifest, status) -> {
            if (destroyed || gen != generation) return;
            if (manifest != null) applyManifest(manifest, slideIndex); else showAiStatus(status);
        });
    }

    private void showAiVariants() {
        List<Integer> variants = new ArrayList<>(new java.util.LinkedHashSet<>(availableAiVariants));
        java.util.Collections.sort(variants);
        String[] labels = new String[variants.size()];
        for (int i = 0; i < variants.size(); i++) {
            labels[i] = variants.get(i) < 0 ? t("Локальный атлас • без AI", "Local Atlas • no AI")
                : variants.get(i) == 0 ? t("Базовый AI-образ", "Base AI interpretation") : t("Вариант ", "Variant ") + variants.get(i);
        }
        new AlertDialog.Builder(getParentActivity()).setTitle(t("Варианты без пересчёта фактов", "Variants without changing facts")).setItems(labels, (d, which) -> {
            int variant = variants.get(which);
            if (variant < 0) { IosgramWrappedAi.selectVariant(currentAccount, targetYear, -1); rebuildDeck(null, slideIndex); }
            else requestAiVariant(variant, false);
        }).show();
    }

    private void showAiStatus(String status) {
        String message;
        if ("daily_limit".equals(status)) message = t("Дневной лимит AI-вариантов и повторных генераций исчерпан; локальная колода сохранена.", "Daily AI variant and regeneration limit reached; your local deck is unchanged.");
        else if ("quota".equals(status)) message = t("Free-квота на сегодня закончилась. Локальный атлас полностью доступен, 0 ₽.", "Today's Free quota is exhausted. Your full local Atlas remains available at 0 cost.");
        else if ("unauthorized".equals(status)) message = t("Worker отклонил API-ключ. Проверь подключение в настройках.", "Worker rejected the API token. Check it in settings.");
        else if ("insufficient_safe_digest".equals(status)) message = t("Недостаточно безопасных фрагментов для AI — используется локальная колода.", "Not enough safe evidence for AI; using the local deck.");
        else return;
        Toast.makeText(getContext(), message, Toast.LENGTH_LONG).show();
    }

    private void showDetails(boolean focusCredit) {
        if (deck == null) return;
        IosgramWrappedDeck.Slide slide = deck.slides.get(slideIndex);
        IosgramWrappedVisuals.Asset asset = slideAssets.get(visualKey(slide));
        StringBuilder message = new StringBuilder();
        if (focusCredit && asset != null) message.append(asset.fullAttribution(ru()));
        else {
            message.append(facts.coverageLabel).append("\n\n");
            message.append(facts.manifest != null && facts.manifest.fromAi
                ? t("AI: ", "AI: ") + facts.manifest.model + t(" • только названия, связи хобби и визуальные концепты. Все числа посчитаны локально.", " • titles, hobby links and visual concepts only. Every number is computed locally.")
                : t("Локальная колода без LLM. Все сцены, PNG и Reel работают без настройки Worker.", "Local deck without an LLM. Every scene, PNG and Reel works without a Worker."));
            if (asset != null) message.append("\n\n").append(asset.fullAttribution(ru()));
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity()).setTitle(focusCredit ? t("Источник кадра", "Visual credit") : t("Данные этой колоды", "About this deck"))
            .setMessage(message.toString()).setPositiveButton(t("Готово", "Done"), null);
        if (asset != null && "local".equals(asset.provider)) builder.setNeutralButton(t("Убрать личный кадр", "Remove personal photo"), (d, w) -> removePersonalPhoto(slide));
        else if (asset != null && !TextUtils.isEmpty(asset.landingUrl)) builder.setNeutralButton(t("Открыть источник", "Open source"), (d, w) -> {
            try { getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(asset.landingUrl))); } catch (Throwable ignore) {}
        });
        showDialog(builder.create());
    }

    private void removePersonalPhoto(IosgramWrappedDeck.Slide slide) {
        final int gen = generation, requestAccount = currentAccount;
        final int storeGeneration = IosgramWrappedStore.accountGeneration(requestAccount);
        Utilities.globalQueue.postRunnable(() -> {
            synchronized (IosgramWrappedStore.accountLifecycleLock(requestAccount)) {
                if (storeGeneration != IosgramWrappedStore.accountGeneration(requestAccount)) return;
                IosgramWrappedVisuals.Asset asset = IosgramWrappedVisuals.Asset.forAccount(requestAccount,
                    store.getVisualAssetIfCurrent(slide.id + ":personal", storeGeneration));
                if (!store.deleteVisualAssetIfCurrent(slide.id + ":personal", storeGeneration)) return;
                if (asset != null && !TextUtils.isEmpty(asset.localFile)) new File(asset.localFile).delete();
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (!isRequestCurrent(gen, requestAccount, storeGeneration)) return;
                String key = visualKey(slide); slideAssets.remove(key); slideBitmaps.remove(key); visualAttempts.remove(key);
                prepareVisual(slide); rebuildContextRow(slide); atlasView.invalidate();
            });
        });
    }

    private void showDuetMethod() {
        String text = t("Игровой индекс ~0–99%: 45% конкретные интересы, 25% общие/перенятые фразы, 20% медиа, 10% совпадение часов. Мягкое сжатие неопределённости к 50%; объём сообщений влияет только на допуск и уверенность, но не даёт очков.\n\nГейты: минимум по 50 подходящих сообщений с каждой стороны, 15 общих активных дней и по 7 дней на сторону, минимум две заполненные смысловые группы. Мгновенные эхо-ответы, forwards, sensitive и защищённые сообщения исключены. AI может подписать похожие хобби, но не меняет процент.",
            "Playful ~0–99% index: 45% concrete interests, 25% shared/adopted phrases, 20% media, 10% hour overlap. Uncertainty shrinks toward 50%; volume affects eligibility/confidence, never points.\n\nGates: at least 50 eligible messages per side, 15 shared active days and 7 per side, and two populated semantic groups. Immediate echoes, forwards, sensitive and protected messages are excluded. AI may label similar hobbies but cannot change the score.");
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity()).setTitle(t("Методика общего кода", "Shared Code methodology")).setMessage(text).setPositiveButton(t("Понятно", "Got it"), null);
        if (duetRecord != null) builder.setNeutralButton(t("Исключить диалог", "Exclude this dialog"), (d, w) -> {
            store.setDuetPeerExcluded(duetRecord.dialogId, true); duetRecord = null; loadAtlas(false);
        });
        showDialog(builder.create());
    }

    private enum ExportTarget { GALLERY, CHAT, STORY, EXTERNAL }

    private void showPngOptions() {
        String[] items = {t("PNG 9:16 — в Telegram", "9:16 PNG — to Telegram"), t("PNG 4:5 — в Telegram", "4:5 PNG — to Telegram"),
            t("PNG 9:16 — в галерею", "9:16 PNG — to Gallery"), t("PNG 9:16 — другие приложения", "9:16 PNG — other apps"), t("PNG 4:5 — в Story", "4:5 PNG — to Story")};
        ExportTarget[] targets = {ExportTarget.CHAT, ExportTarget.CHAT, ExportTarget.GALLERY, ExportTarget.EXTERNAL, ExportTarget.STORY};
        boolean[] ratio = {false, true, false, false, true};
        new AlertDialog.Builder(getParentActivity()).setTitle(t("Экспорт текущей сцены", "Export current scene")).setItems(items, (d, which) -> exportCurrentPng(ratio[which], targets[which])).show();
    }

    private void exportCurrentPng(boolean fourByFive, ExportTarget target) {
        if (deck == null || deck.slides.isEmpty()) return;
        final IosgramWrappedDeck.Deck exportDeck = deck;
        final IosgramWrappedDeck.Slide slide = exportDeck.slides.get(slideIndex);
        final IosgramWrappedCanvas.AssetProvider exportAssets = IosgramWrappedCanvas.frozenProvider(currentAccount,
            java.util.Collections.singletonList(slide), new HashMap<>(slideAssets), new HashMap<>(slideBitmaps));
        final int index = slideIndex, total = exportDeck.slides.size();
        final int gen = generation, requestAccount = currentAccount;
        final int storeGeneration = IosgramWrappedStore.accountGeneration(requestAccount);
        final AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        pngProgressDialog = progress;
        progress.setMessage(t("Рендерим сцену…", "Rendering scene…")); showDialog(progress);
        IosgramWrappedShare.renderPngAsync(requestAccount, slide, index, total, fourByFive, currentFontScale(), exportAssets,
            (result, caption, error) -> {
                try { progress.dismiss(); } catch (Throwable ignore) {}
                if (pngProgressDialog == progress) pngProgressDialog = null;
                if (!isRequestCurrent(gen, requestAccount, storeGeneration)) return;
                if (error != null || result == null) { Toast.makeText(getContext(), t("Не удалось создать PNG", "Could not render PNG"), Toast.LENGTH_SHORT).show(); return; }
                if (target == ExportTarget.CHAT) IosgramWrappedShare.openChatPicker(this, result.image, false, caption);
                else if (target == ExportTarget.STORY) IosgramWrappedShare.openStory(this, result.image, false, caption);
                else if (target == ExportTarget.GALLERY) IosgramWrappedShare.saveGallery(this, result.image, false);
                else IosgramWrappedShare.external(getParentActivity(), result.image, false, caption);
            });
    }

    private void showReelStudio() {
        if (deck == null || deck.slides.isEmpty()) return;
        IosgramWrappedDeck.Timeline timeline = IosgramWrappedDeck.buildReelTimeline(deck);
        IosgramWrappedReelAudio.Soundtrack soundtrack = IosgramWrappedReelAudio.current(currentAccount);
        Context context = getParentActivity();
        LinearLayout column = new LinearLayout(context); column.setOrientation(LinearLayout.VERTICAL); column.setPadding(dp(22), dp(6), dp(22), 0);
        TextView summary = textView(context, 14, IosFonts.Weight.REGULAR, 0xCCFFFFFF);
        summary.setText(String.format(Locale.US, t("%d сцен • %.1f сек • MP4 H.264/AAC\n1080p, автоматический fallback 720p", "%d scenes • %.1f s • MP4 H.264/AAC\n1080p with automatic 720p fallback"),
            timeline.frames.size(), timeline.totalMs / 1000f));
        column.addView(summary, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));
        TextView trackLabel = textView(context, 16, IosFonts.Weight.SEMIBOLD, Color.WHITE);
        trackLabel.setText(soundtrack != null && soundtrack.usable() ? soundtrack.displayName() : t("Трек не выбран — можно экспортировать без звука", "No track selected — muted export is ready"));
        column.addView(trackLabel, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));
        TextView pick = pillButton(context, t("Выбрать полный трек из медиатеки", "Choose a full song from device"), true);
        column.addView(pick, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 0, 0, 0, 8));
        AlertDialog.Builder builder = new AlertDialog.Builder(context).setTitle(t("Музыкальный Reel", "Musical Reel")).setView(column)
            .setNegativeButton(t("Закрыть", "Close"), null);
        AlertDialog dialog = builder.create();
        pick.setOnClickListener(v -> { dialog.dismiss(); pickAudio(); });
        if (favoriteTrack != null) {
            TextView favorite = pillButton(context, t("Взять трек №1: ", "Use qualified #1: ") + safeShort(favoriteTrack.title), false);
            favorite.setOnClickListener(v -> {
                dialog.dismiss();
                final int gen = generation, requestAccount = currentAccount;
                final int storeGeneration = IosgramWrappedStore.accountGeneration(requestAccount);
                final IosgramMusicLibrary.Track requestedTrack = favoriteTrack;
                Utilities.globalQueue.postRunnable(() -> {
                    try {
                        IosgramWrappedReelAudio.importLibraryTrackBlocking(requestAccount, requestedTrack);
                        AndroidUtilities.runOnUIThread(() -> {
                            if (isRequestCurrent(gen, requestAccount, storeGeneration)) {
                                Toast.makeText(getContext(), t("Трек №1 готов", "Qualified #1 is ready"), Toast.LENGTH_SHORT).show();
                                showReelStudio();
                            }
                        });
                    } catch (Throwable e) {
                        AndroidUtilities.runOnUIThread(() -> {
                            if (isRequestCurrent(gen, requestAccount, storeGeneration)) {
                                Toast.makeText(getContext(), t("Сначала скачай полный трек или выбери файл на устройстве", "Download the full song first or choose an on-device file"), Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                });
            });
            column.addView(favorite, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 0, 0, 0, 8));
        }
        CheckBox mute = new CheckBox(context); mute.setTextColor(Color.WHITE); mute.setTextSize(15);
        mute.setText(t("Без звука (в MP4 не будет audio track)", "Mute (MP4 will contain no audio track)"));
        mute.setChecked(soundtrack == null || soundtrack.muted || !soundtrack.usable());
        column.addView(mute, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));
        TextView offsetLabel = textView(context, 14, IosFonts.Weight.MEDIUM, 0xDDFFFFFF);
        SeekBar offset = new SeekBar(context);
        long available = soundtrack != null && soundtrack.usable() ? Math.max(0, soundtrack.durationMs - Math.min(timeline.totalMs, soundtrack.durationMs)) : 0;
        offset.setMax((int) Math.min(Integer.MAX_VALUE, available / 1000L));
        offset.setProgress((int) Math.min(offset.getMax(), soundtrack != null ? soundtrack.offsetMs / 1000L : 0));
        offsetLabel.setText(t("Начало фрагмента: ", "Start offset: ") + formatTime(offset.getProgress()));
        offset.setEnabled(!mute.isChecked() && soundtrack != null && soundtrack.usable());
        column.addView(offsetLabel, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 28));
        column.addView(offset, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38, 0, 0, 0, 8));
        mute.setOnCheckedChangeListener((button, checked) -> {
            IosgramWrappedReelAudio.setMuted(currentAccount, checked); if (soundtrack != null) soundtrack.muted = checked;
            offset.setEnabled(!checked && soundtrack != null && soundtrack.usable());
        });
        offset.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) { offsetLabel.setText(t("Начало фрагмента: ", "Start offset: ") + formatTime(progress)); }
            @Override public void onStartTrackingTouch(SeekBar bar) { IosgramWrappedReelAudio.stopPreview(); }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                IosgramWrappedReelAudio.setOffsetMs(currentAccount, bar.getProgress() * 1000L);
                if (soundtrack != null) soundtrack.offsetMs = bar.getProgress() * 1000L;
            }
        });
        if (soundtrack != null && soundtrack.usable()) {
            TextView preview = pillButton(context, t("▶ Прослушать фрагмент (WRAPPED_PREVIEW)", "▶ Preview excerpt (WRAPPED_PREVIEW)"), false);
            preview.setOnClickListener(v -> IosgramWrappedReelAudio.togglePreview(soundtrack, timeline.totalMs));
            column.addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, 0, 0, 0, 10));
        }
        TextView export = pillButton(context, t("Собрать MP4", "Render MP4"), true);
        export.setOnClickListener(v -> {
            if (!mute.isChecked() && (soundtrack == null || !soundtrack.usable())) {
                Toast.makeText(context, t("Выбери полный трек или включи «Без звука»", "Choose a full song or enable mute"), Toast.LENGTH_SHORT).show(); return;
            }
            IosgramWrappedReelAudio.stopPreview(); dialog.dismiss();
            startReelExport(mute.isChecked() ? null : soundtrack);
        });
        column.addView(export, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 4, 0, 10));
        dialog.setOnDismissListener(d -> IosgramWrappedReelAudio.stopPreview());
        showDialog(dialog);
    }

    private void pickAudio() {
        try { startActivityForResult(IosgramWrappedReelAudio.pickerIntent(), REQ_AUDIO); }
        catch (Throwable e) { Toast.makeText(getContext(), t("Системный выбор аудио недоступен", "System audio picker is unavailable"), Toast.LENGTH_SHORT).show(); }
    }

    private void startReelExport(IosgramWrappedReelAudio.Soundtrack soundtrack) {
        if (reelSession != null || deck == null) return;
        final IosgramWrappedDeck.Deck exportDeck = deck;
        final IosgramWrappedCanvas.AssetProvider exportAssets = IosgramWrappedCanvas.frozenProvider(currentAccount,
            exportDeck.slides, new HashMap<>(slideAssets), new HashMap<>(slideBitmaps));
        IosgramWrappedReelAudio.stopPreview();
        Context context = getParentActivity();
        LinearLayout box = new LinearLayout(context); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(22), dp(12), dp(22), dp(8));
        TextView status = textView(context, 15, IosFonts.Weight.MEDIUM, Color.WHITE); status.setText(t("Подготовка кадров…", "Preparing frames…"));
        ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(1000);
        box.addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36));
        box.addView(bar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 24));
        exportDialog = new AlertDialog.Builder(context).setTitle(t("Собираем Musical Reel", "Rendering Musical Reel")).setView(box)
            .setNegativeButton(t("Отменить", "Cancel"), (d, w) -> { if (reelSession != null) reelSession.cancel(); }).create();
        exportDialog.setCancelable(false); exportDialog.setCanceledOnTouchOutside(false); showDialog(exportDialog);
        final int gen = generation, requestAccount = currentAccount;
        final int storeGeneration = IosgramWrappedStore.accountGeneration(requestAccount);
        reelSession = IosgramWrappedReelEncoder.exportAsync(requestAccount, exportDeck, soundtrack, currentFontScale(), exportAssets,
            new IosgramWrappedReelEncoder.Callback() {
                @Override public void onProgress(float fraction, int width, int height) {
                    if (exportDialog == null || !isRequestCurrent(gen, requestAccount, storeGeneration)) return;
                    bar.setProgress(Math.round(fraction * 1000));
                    status.setText(String.format(Locale.US, "%d%% • %dp H.264%s", Math.round(fraction * 100), height, soundtrack != null ? " + AAC" : t(" • без звука", " • muted")));
                }
                @Override public void onComplete(File file, IosgramWrappedReelEncoder.Verification verification) {
                    if (!isRequestCurrent(gen, requestAccount, storeGeneration)) return;
                    reelSession = null; dismissExportDialog(); lastReel = file;
                    showReelReady(exportDeck, exportAssets, file, verification);
                }
                @Override public void onError(String reason, Throwable error) {
                    reelSession = null; dismissExportDialog();
                    if (!isRequestCurrent(gen, requestAccount, storeGeneration) || "cancelled".equals(reason)) return;
                    if ("audio_decode".equals(reason)) {
                        new AlertDialog.Builder(context).setTitle(t("Не удалось прочитать этот трек", "This audio file could not be decoded"))
                            .setMessage(t("Формат или повреждение файла не поддерживается кодеком устройства. Выбери другой полный трек или собери Reel без звука.", "The device codec cannot decode this format or damaged file. Choose another full song or render muted."))
                            .setPositiveButton(t("Выбрать другой", "Choose another"), (d, w) -> showReelStudio())
                            .setNeutralButton(t("Без звука", "Render muted"), (d, w) -> { IosgramWrappedReelAudio.setMuted(currentAccount, true); startReelExport(null); })
                            .setNegativeButton(t("Отмена", "Cancel"), null).show();
                    } else Toast.makeText(context, t("Экспорт MP4 не завершён. Попробуй ещё раз после закрытия тяжёлых приложений.", "MP4 export did not finish. Close heavy apps and try again."), Toast.LENGTH_LONG).show();
                }
            });
    }

    private void dismissExportDialog() {
        if (exportDialog != null) { try { exportDialog.dismiss(); } catch (Throwable ignore) {} exportDialog = null; }
    }

    private void showReelReady(IosgramWrappedDeck.Deck exportedDeck, IosgramWrappedCanvas.AssetProvider exportedAssets,
                               File file, IosgramWrappedReelEncoder.Verification verification) {
        String caption = IosgramWrappedShare.reelCaption(currentAccount, exportedDeck, ru());
        String[] items = {t("Отправить в Telegram", "Send in Telegram"), t("Открыть в Story Recorder", "Open in Story Recorder"),
            t("Сохранить в галерею", "Save to Gallery"), t("Другие приложения", "Other apps")};
        new AlertDialog.Builder(getParentActivity()).setTitle(t("Reel готов", "Your Reel is ready"))
            .setMessage(String.format(Locale.US, "MP4 • %d×%d • %.1f %s%s", verification.width, verification.height,
                verification.videoDurationUs / 1_000_000f, t("сек", "s"), verification.audioTracks == 0 ? t(" • без audio track", " • no audio track") : " • AAC"))
            .setItems(items, (d, which) -> {
                if (which == 0) IosgramWrappedShare.openChatPicker(this, file, true, caption);
                else if (which == 1) IosgramWrappedShare.openStory(this, file, true, IosgramWrappedCredits.format(IosgramWrappedShare.reelCredits(currentAccount, exportedDeck, exportedAssets), ru(), 900));
                else if (which == 2) IosgramWrappedShare.saveGallery(this, file, true);
                else IosgramWrappedShare.external(getParentActivity(), file, true, caption);
            }).setNegativeButton(t("Позже", "Later"), null).show();
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null) return;
        final int gen = generation, requestAccount = currentAccount;
        final int storeGeneration = IosgramWrappedStore.accountGeneration(requestAccount);
        if (requestCode == REQ_PHOTO && deck != null && !deck.slides.isEmpty()) {
            final IosgramWrappedDeck.Slide slide = deck.slides.get(slideIndex);
            final Uri uri = data.getData();
            try { getParentActivity().getContentResolver().takePersistableUriPermission(uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Throwable ignore) {}
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    IosgramWrappedVisuals.Asset asset = IosgramWrappedVisuals.importUserPhotoBlocking(requestAccount,
                        ApplicationLoader.applicationContext.getContentResolver(), uri, slide.id);
                    Bitmap bitmap = IosgramWrappedVisuals.bitmapForAsset(asset, 1800);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!isRequestCurrent(gen, requestAccount, storeGeneration)) return;
                        slideAssets.put(visualKey(slide), asset); slideBitmaps.put(visualKey(slide), bitmap);
                        rebuildContextRow(slide); atlasView.invalidate();
                    });
                } catch (Throwable e) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (isRequestCurrent(gen, requestAccount, storeGeneration)) {
                            Toast.makeText(getContext(), t("Не удалось прочитать фото (нужен JPEG, PNG или WebP)", "Could not read photo (JPEG, PNG or WebP required)"), Toast.LENGTH_LONG).show();
                        }
                    });
                }
            });
        } else if (requestCode == REQ_AUDIO) {
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    IosgramWrappedReelAudio.importSafBlocking(requestAccount, data);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (isRequestCurrent(gen, requestAccount, storeGeneration)) {
                            Toast.makeText(getContext(), t("Полный трек сохранён для Reel", "Full song cached for Reel"), Toast.LENGTH_SHORT).show();
                            showReelStudio();
                        }
                    });
                } catch (Throwable e) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (isRequestCurrent(gen, requestAccount, storeGeneration)) {
                            Toast.makeText(getContext(), t("Нужен доступный полный аудиофайл длиной от 24 секунд (не streaming preview)", "Choose an accessible full audio file of at least 24 seconds (not a streaming preview)"), Toast.LENGTH_LONG).show();
                        }
                    });
                }
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (atlasView != null) { atlasView.lastTickMs = SystemClock.uptimeMillis(); atlasView.startTicks(); }
    }

    @Override
    public void onPause() {
        IosgramWrappedReelAudio.stopPreview();
        if (atlasView != null) atlasView.stopTicks();
        super.onPause();
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (reelSession != null) {
            if (invoked) { reelSession.cancel(); dismissExportDialog(); reelSession = null; }
            return false;
        }
        if (!controlsVisible) { if (invoked) toggleControls(); return false; }
        return super.onBackPressed(invoked);
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true; generation++;
        dismissExportDialog();
        if (pngProgressDialog != null) { try { pngProgressDialog.dismiss(); } catch (Throwable ignore) {} pngProgressDialog = null; }
        store.removeListener(syncListener);
        IosgramWrappedReelAudio.stopPreview();
        if (reelSession != null) { reelSession.cancel(); reelSession = null; }
        if (atlasView != null) { atlasView.stopTicks(); atlasView.renderer.release(); }
        slideBitmaps.clear(); slideAssets.clear();
        if (getParentActivity() != null) {
            Window window = getParentActivity().getWindow();
            window.setStatusBarColor(oldStatusColor); window.setNavigationBarColor(oldNavColor);
        }
        super.onFragmentDestroy();
    }

    private final IosgramWrappedStore.SyncListener syncListener = new IosgramWrappedStore.SyncListener() {
        @Override public void onSyncProgress(IosgramWrappedStore.SyncState state) {
            if (destroyed || loadingView == null || loadingView.getVisibility() != View.VISIBLE) return;
            loadingSubtitle.setText(t("Покрыто диалогов: ", "Dialogs covered: ") + state.dialogsDone + " / " + state.dialogsTotal
                + "\n" + t("Добавлено сообщений: ", "Messages indexed: ") + state.messagesAdded);
        }
        @Override public void onSyncFinished(int year, int addedMessages, boolean completed) {
            if (!destroyed && (targetYear == year || targetYear <= 0)) loadAtlas(true);
        }
    };

    private float currentFontScale() { return getParentActivity() != null ? getParentActivity().getResources().getConfiguration().fontScale : 1f; }

    private String formatTime(int seconds) { return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60); }
    private String safeShort(String value) { if (value == null) return ""; return value.length() > 28 ? value.substring(0, 27) + "…" : value; }

    private final class AtlasView extends View implements GestureDetector.OnGestureListener {
        final IosgramWrappedCanvas renderer = new IosgramWrappedCanvas();
        final GestureDetector gestures;
        final IosgramWrappedCanvas.State renderState = new IosgramWrappedCanvas.State();
        long lastTickMs, slideElapsedMs, globalTimeMs;
        boolean ticking;
        int tickCounter;

        AtlasView(Context context) {
            super(context);
            setFocusable(true); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            gestures = new GestureDetector(context, this);
            renderState.provider = new IosgramWrappedCanvas.AssetProvider() {
                @Override public Bitmap bitmap(IosgramWrappedDeck.Slide slide) { return slideBitmaps.get(visualKey(slide)); }
                @Override public IosgramWrappedVisuals.Asset asset(IosgramWrappedDeck.Slide slide) { return slideAssets.get(visualKey(slide)); }
            };
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (deck == null || deck.slides.isEmpty() || getWidth() <= 0) return;
            IosgramWrappedDeck.Slide slide = deck.slides.get(slideIndex);
            renderState.index = slideIndex; renderState.total = deck.slides.size();
            renderState.progress = Math.min(1f, slideElapsedMs / (float) Math.max(1, slide.durationMs));
            renderState.timeMs = globalTimeMs; renderState.fontScale = currentFontScale();
            float unit = 1080f / getWidth();
            renderState.topInset = (systemTopInset + dp(68)) * unit;
            renderState.bottomInset = (systemBottomInset + dp(120)) * unit;
            renderer.render(canvas, slide, renderState, getWidth(), getHeight());
        }

        void startTicks() { if (!ticking) { ticking = true; lastTickMs = SystemClock.uptimeMillis(); postOnAnimation(tick); } }
        void stopTicks() { ticking = false; removeCallbacks(tick); }

        private final Runnable tick = new Runnable() {
            @Override public void run() {
                if (!ticking || destroyed) return;
                long now = SystemClock.uptimeMillis();
                long delta = Math.min(100L, Math.max(0, now - lastTickMs)); lastTickMs = now;
                if (!holdPaused && deck != null && !deck.slides.isEmpty()) {
                    globalTimeMs += delta;
                    if (playing) {
                        slideElapsedMs += delta;
                        IosgramWrappedDeck.Slide current = deck.slides.get(slideIndex);
                        if (slideElapsedMs >= current.durationMs) {
                            if (slideIndex + 1 < deck.slides.size()) showSlide(slideIndex + 1, true);
                            else { slideElapsedMs = current.durationMs; playing = false; playButton.setText("▶"); }
                        }
                    }
                }
                invalidate();
                PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
                boolean reduced = false;
                try { reduced = Settings.Global.getFloat(getContext().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f; } catch (Throwable ignore) {}
                long delay = reduced || pm != null && pm.isPowerSaveMode() ? 33L : 16L;
                postOnAnimationDelayed(this, delay);
            }
        };

        @Override public boolean onTouchEvent(MotionEvent event) {
            boolean handled = gestures.onTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                holdPaused = false; lastTickMs = SystemClock.uptimeMillis();
            }
            return handled || super.onTouchEvent(event);
        }
        @Override public boolean onDown(MotionEvent e) { return true; }
        @Override public void onShowPress(MotionEvent e) {}
        @Override public boolean onSingleTapUp(MotionEvent e) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (e.getX() < getWidth() * 0.26f) showSlide(slideIndex - 1, true);
            else if (e.getX() > getWidth() * 0.74f) showSlide(slideIndex + 1, true);
            else toggleControls();
            return true;
        }
        @Override public void onLongPress(MotionEvent e) { holdPaused = true; }
        @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) { return false; }
        @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
            if (Math.abs(velocityX) > 650 && Math.abs(velocityX) > Math.abs(velocityY)) {
                showSlide(slideIndex + (velocityX < 0 ? 1 : -1), true); return true;
            }
            return false;
        }
    }
}
