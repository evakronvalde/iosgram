package org.telegram.ui.iosgram;

import android.os.SystemClock;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Per-account background coordinator running the complete 5-stage upfront Wrapped v3 pipeline
 * with live EMA-smoothed ETA estimation.
 *
 * <p>Survives minimizing/closing {@link IosgramWrappedSheet}: reopening the sheet attaches to the
 * live progress stream seamlessly, and once complete, subsequent opens render immediately offline.
 */
public final class IosgramWrappedCoordinator {

    public static final int STAGE_IDLE = -1;
    public static final int STAGE_SYNC_MESSAGES = 0;  // 0..46%
    public static final int STAGE_COLLECT_CALLS = 1;  // 46..54%
    public static final int STAGE_COLLECT_PEERS = 2;  // 54..72%
    public static final int STAGE_ANALYZE_LLM = 3;    // 72..86%
    public static final int STAGE_FETCH_IMAGES = 4;   // 86..100%
    public static final int STAGE_READY = 5;

    private static final IosgramWrappedCoordinator[] INSTANCES =
        new IosgramWrappedCoordinator[UserConfig.MAX_ACCOUNT_COUNT];

    public static IosgramWrappedCoordinator getInstance(int account) {
        final int idx = Math.max(0, Math.min(UserConfig.MAX_ACCOUNT_COUNT - 1, account));
        synchronized (IosgramWrappedCoordinator.class) {
            if (INSTANCES[idx] == null) {
                INSTANCES[idx] = new IosgramWrappedCoordinator(idx);
            }
            return INSTANCES[idx];
        }
    }

    public static final class ProgressState {
        public final int year;
        public final int stage;
        public final int percent;          // 0..100
        public final String headline;
        public final String detail;
        public final int messagesCount;
        public final long etaSeconds;      // -1 if still estimating
        public final int floodWaitSec;
        public final boolean running;
        public final String error;

        public ProgressState(int year, int stage, int percent, String headline, String detail,
                             int messagesCount, long etaSeconds, int floodWaitSec,
                             boolean running, String error) {
            this.year = year;
            this.stage = stage;
            this.percent = Math.max(0, Math.min(100, percent));
            this.headline = headline != null ? headline : "";
            this.detail = detail != null ? detail : "";
            this.messagesCount = messagesCount;
            this.etaSeconds = etaSeconds;
            this.floodWaitSec = floodWaitSec;
            this.running = running;
            this.error = error;
        }
    }

    public static final class PreparedYear {
        public final int year;
        public final IosgramWrappedStore.PeriodStats stats;
        public final IosgramWrappedCore.SummaryInput input;
        public final IosgramWrappedCore.WrappedSummaryV1 summary;
        public final IosgramWrappedNarrative.WrappedNarrativeV1 narrative;
        public final Map<String, List<String>> cardImagePaths;
        public final Map<String, List<IosgramWrappedCore.ImageCandidate>> cardCandidates;

        PreparedYear(int year, IosgramWrappedStore.PeriodStats stats,
                     IosgramWrappedCore.SummaryInput input,
                     IosgramWrappedCore.WrappedSummaryV1 summary,
                     IosgramWrappedNarrative.WrappedNarrativeV1 narrative,
                     Map<String, List<String>> cardImagePaths,
                     Map<String, List<IosgramWrappedCore.ImageCandidate>> cardCandidates) {
            this.year = year;
            this.stats = stats;
            this.input = input;
            this.summary = summary;
            this.narrative = narrative;
            this.cardImagePaths = cardImagePaths != null ? cardImagePaths : new LinkedHashMap<>();
            this.cardCandidates = cardCandidates != null ? cardCandidates : new LinkedHashMap<>();
        }
    }

    public interface Listener {
        void onProgress(ProgressState state);
        void onReady(PreparedYear prepared);
        void onError(int year, String message);
    }

    private static final String PIPELINE_REV = "28";

    private static final int MODE_NORMAL = 0;
    private static final int MODE_AI_ONLY = 1;
    private static final int MODE_IMAGES_ONLY = 2;
    private static final int MODE_FULL_REBUILD = 3;
    private static final int MODE_ADD_TYPOLOGY = 4;

    private final int account;
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final Object pendingLock = new Object();
    private int pendingYear = -1;
    private int pendingMode = -1;
    private volatile ProgressState lastProgress;
    private volatile int activeYear = -1;
    private volatile PreparedYear lastPrepared;

    private IosgramWrappedCoordinator(int account) {
        this.account = account;
    }

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    public boolean isRunning() {
        return running.get();
    }

    public ProgressState getLastProgress() {
        return lastProgress;
    }

    public PreparedYear getLastPrepared(int year) {
        final PreparedYear p = lastPrepared;
        return (p != null && p.year == year) ? p : null;
    }

    public void cancel() {
        cancelled.set(true);
        IosgramWrappedStore.getInstance(account).pauseSync();
    }

    /** Loads a fully cached year offline if available and fresh (returns null if collection is needed). */
    public PreparedYear loadCachedOffline(int year) {
        return loadCachedOffline(year, false);
    }

    /** Loads a cached year; when {@code allowStale} is true, returns a valid saved narrative even if pipeline_rev or pending dialogs differ. */
    public PreparedYear loadCachedOffline(int year, boolean allowStale) {
        final IosgramWrappedStore base = IosgramWrappedStore.getInstance(account);
        final IosgramWrappedV3Store v3 = IosgramWrappedV3Store.getInstance(account);
        final IosgramWrappedV3Store.CachedRun run = v3.loadRun(year);
        if (run == null || run.narrative == null || run.narrative.cards.isEmpty()) return null;
        if (!allowStale) {
            if (!PIPELINE_REV.equals(v3.getMeta("pipeline_rev_" + year))) return null;
            if (base.getPendingDialogsCount(year) > 0) return null;
        }
        final IosgramWrappedStore.PeriodStats stats = base.loadYear(year);
        if (stats == null || stats.sentMessages == 0) return null;
        applyFrozenMusicSnapshot(v3, year, stats);
        final IosgramWrappedCore.SummaryInput input = v3.buildSummaryInput(year, stats);
        final IosgramWrappedCore.WrappedSummaryV1 summary = IosgramWrappedCore.SummaryBuilder.build(input);
        final PreparedYear p = new PreparedYear(year, stats, input, summary, run.narrative,
            run.cardImagePaths, run.cardCandidates);
        lastPrepared = p;
        return p;
    }

    /** Starts the complete 5-stage upfront pipeline if not already running for {@code year}. */
    public void startPrepare(int year, boolean forceFullRebuild) {
        startPrepareInternal(year, forceFullRebuild ? MODE_FULL_REBUILD : MODE_NORMAL);
    }

    /** Rebuilds ONLY deep context + AI narrative, preserving existing cached moodboard images (for VPN split). */
    public void startPrepareAiOnly(int year) {
        startPrepareInternal(year, MODE_AI_ONLY);
    }

    /** Re-fetches ONLY moodboard images & artist/track art caches without calling LLM (for VPN split). */
    public void startRefreshImagesOnly(int year) {
        startPrepareInternal(year, MODE_IMAGES_ONLY);
    }

    /** Appends missing New Year vibe & typology cards to an existing saved run without overwriting anything. */
    public void startAppendTypology(int year) {
        startPrepareInternal(year, MODE_ADD_TYPOLOGY);
    }

    private void startPrepareInternal(int year, int mode) {
        if (running.get() && activeYear == year && mode == MODE_NORMAL) {
            final ProgressState st = lastProgress;
            if (st != null) emitProgress(st);
            return;
        }
        if (running.get()) {
            synchronized (pendingLock) {
                pendingYear = year;
                pendingMode = mode;
            }
            cancel();
            return;
        }
        if (!running.compareAndSet(false, true)) {
            synchronized (pendingLock) {
                pendingYear = year;
                pendingMode = mode;
            }
            return;
        }
        activeYear = year;
        cancelled.set(false);

        final boolean ru = IosgramConfig.isRussian();
        final Thread worker = new Thread(() -> runPipeline(year, mode, ru), "iosgram-wrapped-v3-" + account);
        worker.setPriority(Thread.NORM_PRIORITY - 1);
        worker.start();
    }

    private void runPipeline(int year, int mode, boolean ru) {
        final long startMs = SystemClock.elapsedRealtime();
        final IosgramWrappedStore base = IosgramWrappedStore.getInstance(account);
        final IosgramWrappedV3Store v3 = IosgramWrappedV3Store.getInstance(account);
        final EtaTracker eta = new EtaTracker(startMs);
        final boolean forceChatResync = mode == MODE_FULL_REBUILD;
        final boolean forceAiRebuild = mode == MODE_AI_ONLY || mode == MODE_FULL_REBUILD;
        final boolean imagesOnly = mode == MODE_IMAGES_ONLY;
        final boolean addTypology = mode == MODE_ADD_TYPOLOGY;

        try {
            final long uid = UserConfig.getInstance(account).getClientUserId();
            v3.checkOwnerIsolation(uid);

            // Snapshot existing cached images BEFORE deleteAiOnly so AI-only regen never wipes them
            final IosgramWrappedV3Store.CachedRun preRun = v3.loadRun(year);
            final Map<String, List<String>> preservedPaths = preRun != null ? preRun.cardImagePaths : null;
            final Map<String, List<IosgramWrappedCore.ImageCandidate>> preservedCands = preRun != null ? preRun.cardCandidates : null;

            if (addTypology && preRun != null && preRun.narrative != null && !preRun.narrative.cards.isEmpty()) {
                final IosgramWrappedStore.PeriodStats stats = base.loadYear(year);
                applyFrozenMusicSnapshot(v3, year, stats);
                final int msgs = stats != null ? stats.sentMessages : preRun.sentCount;
                final List<String> missing = IosgramWrappedNarrative.missingTypologyCardIds(preRun.narrative);
                final IosgramWrappedCore.SummaryInput input = v3.buildSummaryInput(year, stats);
                final IosgramWrappedCore.WrappedSummaryV1 summary = IosgramWrappedCore.SummaryBuilder.build(input);
                if (!missing.isEmpty()) {
                    emitProgress(new ProgressState(year, STAGE_ANALYZE_LLM, 20,
                        ru ? "Добавляем новогоднюю типологию…" : "Adding New Year typology…",
                        ru ? "Существующий анализ останется без изменений" : "Existing summary stays untouched",
                        msgs, -1L, 0, true, null));
                    final List<IosgramWrappedNarrative.CardNarrative> added = IosgramWrappedLlm.generateTypologyAddon(
                        missing, input, summary, ru, cancelled, status -> emitProgress(new ProgressState(
                            year, STAGE_ANALYZE_LLM, 48,
                            ru ? "Добавляем новогоднюю типологию…" : "Adding New Year typology…",
                            status, msgs, -1L, 0, true, null)));
                    if (cancelled.get()) { finishCancelled(year, ru); return; }

                    final IosgramWrappedNarrative.WrappedNarrativeV1 delta = new IosgramWrappedNarrative.WrappedNarrativeV1();
                    delta.year = year;
                    for (IosgramWrappedNarrative.CardNarrative nc : added) {
                        if (nc != null && preRun.narrative.findCard(nc.id) == null) {
                            preRun.narrative.cards.add(nc);
                            delta.cards.add(nc);
                        }
                    }

                    final Map<String, List<String>> mergedPaths = new LinkedHashMap<>(preRun.cardImagePaths);
                    final Map<String, List<IosgramWrappedCore.ImageCandidate>> mergedCands = new LinkedHashMap<>(preRun.cardCandidates);
                    if (!delta.cards.isEmpty()) {
                        emitProgress(new ProgressState(year, STAGE_FETCH_IMAGES, 68,
                            ru ? "Подбираем фото для новых карточек…" : "Finding photos for new cards…",
                            "", msgs, -1L, 0, true, null));
                        final IosgramWrappedImageResolver.ResolveOutcome imgOut =
                            IosgramWrappedImageResolver.resolveAll(account, year, delta, cancelled, (done, total, detail) -> {
                                final int pct = 70 + Math.round(25f * Math.min(1f, (float) done / Math.max(1, total)));
                                emitProgress(new ProgressState(year, STAGE_FETCH_IMAGES, pct,
                                    ru ? "Подбираем фото для новых карточек…" : "Finding photos for new cards…",
                                    done + " / " + total + (!TextUtils.isEmpty(detail) ? (" — " + detail) : ""),
                                    msgs, eta.estimate(pct, 0), 0, true, null));
                            });
                        if (cancelled.get()) { finishCancelled(year, ru); return; }
                        mergedPaths.putAll(imgOut.cardPaths);
                        mergedCands.putAll(imgOut.cardCandidates);
                    }
                    v3.saveRun(year, preRun.summaryHash, preRun.summaryJson, preRun.provider, preRun.model,
                        preRun.sentCount, preRun.narrative, mergedPaths, mergedCands);
                    final PreparedYear prepared = new PreparedYear(year, stats, input, summary,
                        preRun.narrative, mergedPaths, mergedCands);
                    lastPrepared = prepared;
                    emitProgress(new ProgressState(year, STAGE_READY, 100,
                        ru ? "Типология добавлена!" : "Typology added!", "", msgs, 0L, 0, false, null));
                    emitReady(prepared);
                    return;
                }
                final PreparedYear prepared = new PreparedYear(year, stats, input, summary,
                    preRun.narrative, preRun.cardImagePaths, preRun.cardCandidates);
                lastPrepared = prepared;
                emitProgress(new ProgressState(year, STAGE_READY, 100,
                    ru ? "Готово!" : "Ready!", "", msgs, 0L, 0, false, null));
                emitReady(prepared);
                return;
            }

            if (imagesOnly && preRun != null && preRun.narrative != null && !preRun.narrative.cards.isEmpty()) {
                final IosgramWrappedStore.PeriodStats stats = base.loadYear(year);
                applyFrozenMusicSnapshot(v3, year, stats);
                final int msgs = stats != null ? stats.sentMessages : preRun.sentCount;
                emitProgress(new ProgressState(year, STAGE_FETCH_IMAGES, 12,
                    ru ? "Обновляем фото и обложки…" : "Refreshing photos & artwork…",
                    ru ? "Очищаем кеш и ищем заново (ИИ сохранён)" : "Clearing image cache (AI kept)",
                    msgs, -1L, 0, true, null));
                IosgramWrappedImageResolver.resetSessionFlags();
                v3.clearImageQueryCache();
                IosgramWrappedImageResolver.clearMediaForYear(year);
                IosgramWrappedArtLoader.clearCache();
                IosgramWrappedSecrets.setLastImageDiag("");
                if (cancelled.get()) { finishCancelled(year, ru); return; }

                final IosgramWrappedImageResolver.ResolveOutcome imgOut =
                    IosgramWrappedImageResolver.resolveAll(account, year, preRun.narrative, cancelled, (done, total, detail) -> {
                        final int pct = 15 + Math.round(82f * Math.min(1f, (float) done / Math.max(1, total)));
                        emitProgress(new ProgressState(year, STAGE_FETCH_IMAGES, pct,
                            ru ? "Обновляем фото и обложки…" : "Refreshing photos & artwork…",
                            done + " / " + total + (!TextUtils.isEmpty(detail) ? (" — " + detail) : ""),
                            msgs, eta.estimate(pct, 0), 0, true, null));
                    });
                if (cancelled.get()) { finishCancelled(year, ru); return; }

                final IosgramWrappedCore.SummaryInput input = v3.buildSummaryInput(year, stats);
                final IosgramWrappedCore.WrappedSummaryV1 summary = IosgramWrappedCore.SummaryBuilder.build(input);
                v3.saveRun(year, preRun.summaryHash, preRun.summaryJson, preRun.provider, preRun.model,
                    preRun.sentCount, preRun.narrative, imgOut.cardPaths, imgOut.cardCandidates);
                final PreparedYear prepared = new PreparedYear(year, stats, input, summary,
                    preRun.narrative, imgOut.cardPaths, imgOut.cardCandidates);
                lastPrepared = prepared;
                emitProgress(new ProgressState(year, STAGE_READY, 100,
                    ru ? "Фото обновлены!" : "Photos refreshed!", "", msgs, 0L, 0, false, null));
                emitReady(prepared);
                return;
            }

            // Never wipe an existing AI summary automatically on pipeline revision bump;
            // only explicit user-triggered AI or full rebuilds replace saved AI runs.
            if (forceChatResync) {
                v3.setMeta("music_snapshot_" + year, "");
            }
            if (forceChatResync || forceAiRebuild) {
                v3.deleteAiOnly(year);
            }

            // ---- Stage 0: Sync messages (0..46%) ----
            final IosgramWrappedStore.PeriodStats initial = base.loadYear(year);
            final boolean needSync = forceChatResync
                || initial == null
                || initial.sentMessages == 0
                || base.getPendingDialogsCount(year) > 0
                || TextUtils.isEmpty(v3.getMeta("full_sync_done_" + year));

            final int[] liveMsgs = new int[]{initial != null ? initial.sentMessages : 0};
            if (needSync && !cancelled.get()) {
                emitProgress(new ProgressState(year, STAGE_SYNC_MESSAGES, 2,
                    ru ? "Собираем переписки за " + year : "Collecting chats for " + year,
                    ru ? "Подключаемся к Telegram…" : "Connecting to Telegram…",
                    liveMsgs[0], -1L, 0, true, null));

                final CountDownLatch syncLatch = new CountDownLatch(1);
                final IosgramWrappedStore.SyncListener sl = new IosgramWrappedStore.SyncListener() {
                    @Override
                    public void onSyncProgress(IosgramWrappedStore.SyncState st) {
                        if (cancelled.get()) return;
                        final int tot = Math.max(1, st.dialogsTotal);
                        final int done = Math.min(tot, st.dialogsDone);
                        final float frac = (float) done / tot;
                        final int pct = Math.min(44, Math.max(2, Math.round(frac * 44f)));
                        final int msgs = liveMsgs[0] + st.messagesAdded;
                        final long rem = eta.estimate(pct, st.floodWaitSec);
                        final String det = done + " / " + tot + (ru ? " чатов" : " chats")
                            + (!TextUtils.isEmpty(st.currentName) ? (" — " + st.currentName) : "");
                        emitProgress(new ProgressState(year, STAGE_SYNC_MESSAGES, pct,
                            ru ? "Собираем переписки за " + year : "Collecting chats for " + year,
                            det, msgs, rem, st.floodWaitSec, true, null));
                    }

                    @Override
                    public void onSyncFinished(int y, int addedMessages, boolean completed) {
                        liveMsgs[0] += addedMessages;
                        syncLatch.countDown();
                    }
                };
                base.addListener(sl);
                try {
                    if (!base.isSyncing()) {
                        base.startSync(year, true);
                    }
                    // Wait until complete or cancelled (up to 45 minutes for huge accounts)
                    while (!cancelled.get()) {
                        if (syncLatch.await(1500L, TimeUnit.MILLISECONDS)) break;
                        if (!base.isSyncing()) break;
                    }
                } finally {
                    base.removeListener(sl);
                }
                if (!cancelled.get() && base.getPendingDialogsCount(year) == 0) {
                    v3.setMeta("full_sync_done_" + year, "1");
                }
            }
            if (cancelled.get()) { finishCancelled(year, ru); return; }

            // Backfill v3 habits/phrases/entities from local cache4.db if upgrading from older DB
            emitProgress(new ProgressState(year, STAGE_SYNC_MESSAGES, 45,
                ru ? "Индексируем стиль и фразы…" : "Indexing writing style & phrases…",
                "", liveMsgs[0], eta.estimate(45, 0), 0, true, null));
            v3.backfillV3FromLocalIfNeeded(year, cancelled, null);
            if (cancelled.get()) { finishCancelled(year, ru); return; }

            // ---- Stage 1: Calls (46..54%) ----
            emitProgress(new ProgressState(year, STAGE_COLLECT_CALLS, 47,
                ru ? "Считаем звонки и созвоны…" : "Counting Telegram calls…",
                "", liveMsgs[0], eta.estimate(47, 0), 0, true, null));
            v3.collectCallsBlocking(year, cancelled, (done, total, items, detail) -> {
                final int pct = 47 + Math.round(7f * Math.min(1f, (float) done / Math.max(1, total)));
                emitProgress(new ProgressState(year, STAGE_COLLECT_CALLS, pct,
                    ru ? "Считаем звонки и созвоны…" : "Counting Telegram calls…",
                    ru ? ("Найдено: " + items) : ("Found: " + items),
                    liveMsgs[0], eta.estimate(pct, 0), 0, true, null));
            });
            if (cancelled.get()) { finishCancelled(year, ru); return; }

            // ---- Stage 2: Bidirectional top-10 DMs (54..72%) ----
            final IosgramWrappedStore.PeriodStats stats = base.loadYear(year);
            if (stats != null) liveMsgs[0] = stats.sentMessages;
            emitProgress(new ProgressState(year, STAGE_COLLECT_PEERS, 55,
                ru ? "Изучаем общие темы с близкими…" : "Profiling top conversations…",
                ru ? "Только локально, без сохранения текстов" : "Locally only, zero raw texts stored",
                liveMsgs[0], eta.estimate(55, 0), 0, true, null));
            if (stats != null && !stats.topPeople.isEmpty()) {
                v3.collectTopPeersBidirectionalBlocking(year, stats.topPeople, cancelled, (done, total, items, detail) -> {
                    final int pct = 55 + Math.round(17f * Math.min(1f, (float) done / Math.max(1, total)));
                    emitProgress(new ProgressState(year, STAGE_COLLECT_PEERS, pct,
                        ru ? "Изучаем общие темы с близкими…" : "Profiling top conversations…",
                        done + " / " + total + (!TextUtils.isEmpty(detail) ? (" — " + detail) : ""),
                        liveMsgs[0] + items, eta.estimate(pct, 0), 0, true, null));
                });
            }
            if (cancelled.get()) { finishCancelled(year, ru); return; }

            // Phase 28 deep context (phrases/entities cleanup, gender, signature words, peer & own-channel analysis, quote pool)
            emitProgress(new ProgressState(year, STAGE_COLLECT_PEERS, 70,
                ru ? "Анализируем стиль, канал и цитаты…" : "Analyzing style, channel & quotes…",
                ru ? "Ищем фирменные слова и лучшие моменты" : "Finding signature words & standout moments",
                liveMsgs[0], eta.estimate(70, 0), 0, true, null));
            v3.rebuildDeepContextBlocking(year, stats, forceChatResync, cancelled, null);
            if (cancelled.get()) { finishCancelled(year, ru); return; }

            // ---- Stage 3: Local analytics + LLM narrative (72..86%) ----
            emitProgress(new ProgressState(year, STAGE_ANALYZE_LLM, 73,
                ru ? "Собираем смысловой портрет года…" : "Building your year's story…",
                ru ? "Строим персонализированное досье" : "Compiling personalized summary & evidence",
                liveMsgs[0], eta.estimate(73, 0), 0, true, null));

            if (!forceChatResync && preRun != null && preRun.narrative != null && !preRun.narrative.cards.isEmpty()) {
                applyFrozenMusicSnapshot(v3, year, stats);
            }
            final IosgramWrappedCore.SummaryInput input = v3.buildSummaryInput(year, stats);
            final IosgramWrappedCore.WrappedSummaryV1 summary = IosgramWrappedCore.SummaryBuilder.build(input);

            final IosgramWrappedV3Store.CachedRun existing = v3.loadRun(year);
            IosgramWrappedNarrative.WrappedNarrativeV1 narrative;
            String provider = "local";
            String model = "local-deterministic";
            Map<String, List<String>> paths = (mode == MODE_AI_ONLY || (!forceChatResync && preservedPaths != null && hasAnyExistingImage(preservedPaths)))
                ? preservedPaths : null;
            Map<String, List<IosgramWrappedCore.ImageCandidate>> cands = (paths != null) ? preservedCands : null;

            final boolean canReuseRun = !forceChatResync && !forceAiRebuild && existing != null
                && existing.narrative != null && !existing.narrative.cards.isEmpty()
                && (summary.summaryHash.equals(existing.summaryHash)
                    || (existing.sentCount > 0 && Math.abs(input.sentMessages - existing.sentCount) * 10 <= existing.sentCount))
                && (!"local".equals(existing.provider)
                    || !IosgramWrappedSecrets.isAiEnabled()
                    || !IosgramWrappedSecrets.hasAnyLlmKey());

            if (canReuseRun) {
                narrative = existing.narrative;
                provider = existing.provider;
                model = existing.model;
                paths = existing.cardImagePaths;
                cands = existing.cardCandidates;
                if (v3.loadUserQuotes(year).isEmpty()) {
                    v3.applyAutoQuotesFromNarrative(year, narrative);
                }
            } else {
                final IosgramWrappedLlm.GenerationResult gen = IosgramWrappedLlm.generate(
                    input, summary, ru, cancelled, msg -> emitProgress(new ProgressState(
                        year, STAGE_ANALYZE_LLM, 80,
                        ru ? "Собираем смысловой портрет года…" : "Building your year's story…",
                        msg, liveMsgs[0], eta.estimate(80, 0), 0, true, null)));
                narrative = gen.narrative;
                provider = gen.providerId;
                model = gen.modelId;
                v3.applyAutoQuotesFromNarrative(year, narrative);
            }
            if (cancelled.get()) { finishCancelled(year, ru); return; }

            // ---- Stage 4: Dynamic non-stock images (86..100%) ----
            // On explicit AI-only regen, keep previously downloaded photos and skip network image fetches.
            final boolean needImages = (mode != MODE_AI_ONLY)
                && (forceChatResync || paths == null || paths.isEmpty() || !hasAnyExistingImage(paths));
            if (needImages) {
                emitProgress(new ProgressState(year, STAGE_FETCH_IMAGES, 87,
                    ru ? "Подбираем визуалы и мудборды…" : "Curating moodboard visuals…",
                    ru ? "Ищем живые фото без стоков" : "Searching authentic non-stock visuals",
                    liveMsgs[0], eta.estimate(87, 0), 0, true, null));
                final IosgramWrappedImageResolver.ResolveOutcome imgOut =
                    IosgramWrappedImageResolver.resolveAll(account, year, narrative, cancelled, (done, total, detail) -> {
                        final int pct = 87 + Math.round(12f * Math.min(1f, (float) done / Math.max(1, total)));
                        emitProgress(new ProgressState(year, STAGE_FETCH_IMAGES, pct,
                            ru ? "Подбираем визуалы и мудборды…" : "Curating moodboard visuals…",
                            done + " / " + total + (!TextUtils.isEmpty(detail) ? (" — " + detail) : ""),
                            liveMsgs[0], eta.estimate(pct, 0), 0, true, null));
                    });
                paths = imgOut.cardPaths;
                cands = imgOut.cardCandidates;
            }

            if (cancelled.get()) { finishCancelled(year, ru); return; }

            if (paths == null) paths = new java.util.LinkedHashMap<>();
            if (cands == null) cands = new java.util.LinkedHashMap<>();
            // Persist atomically for instant offline opens
            v3.saveRun(year, summary.summaryHash, summary.json, provider, model, input.sentMessages, narrative, paths, cands);
            if (stats != null && stats.musicSummary != null) {
                final String existingSnap = v3.getMeta("music_snapshot_" + year);
                if (forceChatResync || TextUtils.isEmpty(existingSnap)) {
                    final String snapJson = serializeMusicSummary(stats.musicSummary);
                    if (!TextUtils.isEmpty(snapJson)) {
                        v3.setMeta("music_snapshot_" + year, snapJson);
                    }
                }
            }
            v3.setMeta("pipeline_rev_" + year, PIPELINE_REV);

            final PreparedYear prepared = new PreparedYear(year, stats, input, summary, narrative, paths, cands);
            lastPrepared = prepared;
            emitProgress(new ProgressState(year, STAGE_READY, 100,
                ru ? "Готово!" : "Ready!", "", liveMsgs[0], 0L, 0, false, null));
            emitReady(prepared);
        } catch (Throwable t) {
            FileLog.e(t);
            emitError(year, ru ? "Не удалось собрать итоги: " + t.getMessage() : "Failed to prepare Wrapped: " + t.getMessage());
        } finally {
            running.set(false);
            final int nextYear;
            final int nextMode;
            synchronized (pendingLock) {
                nextYear = pendingYear;
                nextMode = pendingMode;
                pendingYear = -1;
                pendingMode = -1;
            }
            if (nextYear > 0 && nextMode >= 0) {
                startPrepareInternal(nextYear, nextMode);
            }
        }
    }

    public void regenerateCardAsync(int year, String cardId, Utilities.Callback<PreparedYear> onDone) {
        final PreparedYear cur = getLastPrepared(year);
        if (cur == null) {
            AndroidUtilities.runOnUIThread(() -> { if (onDone != null) onDone.run(null); });
            return;
        }
        final boolean ru = IosgramConfig.isRussian();
        IosgramWrappedLlm.runTldrAsync(() -> {
            try {
                final IosgramWrappedNarrative.CardNarrative updated = IosgramWrappedLlm.regenerateSingleCard(
                    cardId, cur.input, cur.summary, ru, cancelled);
                if (updated != null) {
                    synchronized (cur) {
                        for (int i = 0; i < cur.narrative.cards.size(); i++) {
                            if (cur.narrative.cards.get(i).id.equals(cardId)) {
                                cur.narrative.cards.set(i, updated);
                                break;
                            }
                        }
                        final String sm = cur.narrative.sourceMode != null ? cur.narrative.sourceMode : "local";
                        final IosgramWrappedV3Store v3 = IosgramWrappedV3Store.getInstance(account);
                        v3.saveRun(year, cur.summary.summaryHash, cur.summary.json,
                            sm.replace("ai_", ""), cur.narrative.modelUsed,
                            cur.input.sentMessages, cur.narrative, cur.cardImagePaths, cur.cardCandidates);
                        lastPrepared = cur;
                    }
                }
                AndroidUtilities.runOnUIThread(() -> { if (onDone != null) onDone.run(cur); });
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() -> { if (onDone != null) onDone.run(null); });
            }
        });
    }

    public void replaceCardImageAsync(int year, String cardId, int slotIndex,
                                      IosgramWrappedCore.ImageCandidate candidate,
                                      Utilities.Callback<String> onDone) {
        Utilities.globalQueue.postRunnable(() -> {
            final String path = IosgramWrappedImageResolver.downloadCandidateBlocking(account, year, candidate);
            if (!TextUtils.isEmpty(path)) {
                final PreparedYear cur = getLastPrepared(year);
                final List<String> list;
                if (cur != null) {
                    synchronized (cur) {
                        final List<String> prev = cur.cardImagePaths.get(cardId);
                        list = prev != null ? new ArrayList<>(prev) : new ArrayList<>();
                        while (list.size() <= slotIndex) list.add("");
                        list.set(slotIndex, path);
                        cur.cardImagePaths.put(cardId, list);
                    }
                } else {
                    list = new ArrayList<>();
                    while (list.size() <= slotIndex) list.add("");
                    list.set(slotIndex, path);
                }
                IosgramWrappedV3Store.getInstance(account).updateCardImages(year, cardId, list);
            }
            AndroidUtilities.runOnUIThread(() -> { if (onDone != null) onDone.run(path); });
        });
    }

    private static boolean hasAnyExistingImage(Map<String, List<String>> paths) {
        for (List<String> list : paths.values()) {
            if (list == null) continue;
            for (String p : list) {
                if (!TextUtils.isEmpty(p) && new java.io.File(p).exists()) return true;
            }
        }
        return false;
    }

    private void finishCancelled(int year, boolean ru) {
        final ProgressState st = new ProgressState(year, STAGE_IDLE, 0,
            ru ? "Сбор остановлен" : "Preparation paused", "", 0, -1L, 0, false, null);
        lastProgress = st;
        emitProgress(st);
    }

    private void emitProgress(ProgressState st) {
        lastProgress = st;
        AndroidUtilities.runOnUIThread(() -> {
            for (Listener l : listeners) l.onProgress(st);
        });
    }

    private void emitReady(PreparedYear p) {
        AndroidUtilities.runOnUIThread(() -> {
            for (Listener l : listeners) l.onReady(p);
        });
    }

    private void emitError(int year, String msg) {
        AndroidUtilities.runOnUIThread(() -> {
            for (Listener l : listeners) l.onError(year, msg);
        });
    }

    /** EMA-smoothed ETA estimator across weighted pipeline percentage. */
    private static final class EtaTracker {
        private final long startMs;
        private double emaSecPerPct = -1.0;
        private int lastPct;
        private long lastMs;

        EtaTracker(long startMs) {
            this.startMs = startMs;
            this.lastMs = startMs;
        }

        long estimate(int pct, int floodWaitSec) {
            final long now = SystemClock.elapsedRealtime();
            if (pct <= 1 || now - startMs < 1500L) return floodWaitSec > 0 ? floodWaitSec : -1L;
            if (pct > lastPct && now > lastMs) {
                final double inst = ((now - lastMs) / 1000.0) / (pct - lastPct);
                final double clamped = Math.max(0.05, Math.min(25.0, inst));
                emaSecPerPct = (emaSecPerPct < 0.0) ? clamped : (emaSecPerPct * 0.72 + clamped * 0.28);
                lastPct = pct;
                lastMs = now;
            }
            if (emaSecPerPct < 0.0) {
                final double avg = ((now - startMs) / 1000.0) / pct;
                return Math.max(0L, Math.round(avg * (100 - pct)) + floodWaitSec);
            }
            return Math.max(0L, Math.round(emaSecPerPct * (100 - pct)) + floodWaitSec);
        }
    }

    private static void applyFrozenMusicSnapshot(IosgramWrappedV3Store v3, int year, IosgramWrappedStore.PeriodStats stats) {
        if (v3 == null || stats == null) return;
        try {
            final String snap = v3.getMeta("music_snapshot_" + year);
            if (TextUtils.isEmpty(snap)) return;
            final IosgramWrappedMusic.MusicYearSummary parsed = deserializeMusicSummary(snap);
            if (parsed != null) {
                stats.musicSummary = parsed;
            }
        } catch (Throwable ignore) {
        }
    }

    private static JSONArray serializeTracks(List<IosgramWrappedMusic.TrackRank> list) throws Exception {
        final JSONArray a = new JSONArray();
        if (list == null) return a;
        for (IosgramWrappedMusic.TrackRank tr : list) {
            if (tr == null) continue;
            final JSONObject o = new JSONObject();
            o.put("k", tr.key);
            o.put("t", tr.title);
            o.put("a", tr.artist);
            o.put("g", tr.genre);
            o.put("d", tr.durationSec);
            o.put("ps", tr.primarySource);
            o.put("pc", tr.playCount);
            o.put("cc", tr.chatCount);
            o.put("l", tr.liked);
            o.put("ip", tr.inProfile);
            o.put("sc", tr.score);
            a.put(o);
        }
        return a;
    }

    private static List<IosgramWrappedMusic.TrackRank> deserializeTracks(JSONArray a) {
        final List<IosgramWrappedMusic.TrackRank> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            final JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            out.add(new IosgramWrappedMusic.TrackRank(
                o.optString("k", ""), o.optString("t", ""), o.optString("a", ""),
                o.optString("g", ""), o.optInt("d", 0), o.optInt("ps", 0),
                o.optInt("pc", 0), o.optInt("cc", 0), o.optBoolean("l", false),
                o.optBoolean("ip", false), o.optInt("sc", 0)));
        }
        return out;
    }

    private static String serializeMusicSummary(IosgramWrappedMusic.MusicYearSummary m) {
        if (m == null) return "";
        try {
            final JSONObject o = new JSONObject();
            o.put("v", 1);
            o.put("ppc", m.playerPlaysCount);
            o.put("put", m.playerUniqueTracks);
            o.put("ltc", m.likedTracksCount);
            o.put("ptc", m.profileTracksCount);
            o.put("cas", m.chatAudioSentCount);
            o.put("slt", m.safLocalTracksCount);
            o.put("tem", m.totalEstimatedMinutes);
            o.put("pcs", m.playerCountsAreCumulativeSnapshot);
            o.put("hdm", m.hasDatedMonthlyHistory);
            final JSONArray mo = new JSONArray();
            if (m.datedEventsByMonth != null) {
                for (int i = 0; i < 12; i++) mo.put(i < m.datedEventsByMonth.length ? m.datedEventsByMonth[i] : 0);
            }
            o.put("mo", mo);
            o.put("tt", serializeTracks(m.topTracks));
            o.put("pl", serializeTracks(m.profileAndLikedTracks));
            o.put("sc", serializeTracks(m.sharedChatTracks));
            o.put("pt", serializeTracks(m.playerTracks));
            final JSONArray ta = new JSONArray();
            if (m.topArtists != null) {
                for (IosgramWrappedMusic.ArtistRank ar : m.topArtists) {
                    if (ar == null) continue;
                    ta.put(new JSONObject().put("a", ar.artist).put("u", ar.uniqueTracks)
                        .put("ti", ar.totalInteractions).put("ps", ar.primarySource));
                }
            }
            o.put("ta", ta);
            final JSONArray ma = new JSONArray();
            if (m.mentionedArtists != null) {
                for (IosgramWrappedMusic.MentionedArtist x : m.mentionedArtists) {
                    if (x == null) continue;
                    ma.put(new JSONObject().put("a", x.artist).put("c", x.mentionCount).put("g", x.genre));
                }
            }
            o.put("ma", ma);
            final JSONArray tg = new JSONArray();
            if (m.topGenres != null) {
                for (IosgramWrappedMusic.GenreRank g : m.topGenres) {
                    if (g == null) continue;
                    tg.put(new JSONObject().put("g", g.genre).put("c", g.count).put("sp", g.sharePercent));
                }
            }
            o.put("tg", tg);
            final JSONArray ts = new JSONArray();
            if (m.tasteShifts != null) {
                for (IosgramWrappedMusic.MusicPeriodShift s : m.tasteShifts) {
                    if (s == null) continue;
                    ts.put(new JSONObject().put("q", s.quarterIndex).put("ru", s.periodLabelRu)
                        .put("en", s.periodLabelEn).put("top", s.topArtistOrTrack)
                        .put("g", s.topGenre).put("ec", s.eventCount).put("ps", s.primarySource));
                }
            }
            o.put("ts", ts);
            return o.toString();
        } catch (Throwable ignore) {
            return "";
        }
    }

    private static IosgramWrappedMusic.MusicYearSummary deserializeMusicSummary(String json) {
        if (TextUtils.isEmpty(json)) return null;
        try {
            final JSONObject o = new JSONObject(json);
            if (o.optInt("v", 0) != 1) return null;
            final int[] mo = new int[12];
            final JSONArray maArr = o.optJSONArray("mo");
            if (maArr != null) {
                for (int i = 0; i < Math.min(12, maArr.length()); i++) mo[i] = maArr.optInt(i, 0);
            }
            final List<IosgramWrappedMusic.ArtistRank> ta = new ArrayList<>();
            final JSONArray taArr = o.optJSONArray("ta");
            if (taArr != null) {
                for (int i = 0; i < taArr.length(); i++) {
                    final JSONObject x = taArr.optJSONObject(i);
                    if (x != null) ta.add(new IosgramWrappedMusic.ArtistRank(
                        x.optString("a", ""), x.optInt("u", 0), x.optInt("ti", 0), x.optInt("ps", 0)));
                }
            }
            final List<IosgramWrappedMusic.MentionedArtist> ma = new ArrayList<>();
            final JSONArray mentArr = o.optJSONArray("ma");
            if (mentArr != null) {
                for (int i = 0; i < mentArr.length(); i++) {
                    final JSONObject x = mentArr.optJSONObject(i);
                    if (x != null) ma.add(new IosgramWrappedMusic.MentionedArtist(
                        x.optString("a", ""), x.optInt("c", 0), x.optString("g", "")));
                }
            }
            final List<IosgramWrappedMusic.GenreRank> tg = new ArrayList<>();
            final JSONArray tgArr = o.optJSONArray("tg");
            if (tgArr != null) {
                for (int i = 0; i < tgArr.length(); i++) {
                    final JSONObject x = tgArr.optJSONObject(i);
                    if (x != null) tg.add(new IosgramWrappedMusic.GenreRank(
                        x.optString("g", ""), x.optInt("c", 0), x.optInt("sp", 0)));
                }
            }
            final List<IosgramWrappedMusic.MusicPeriodShift> ts = new ArrayList<>();
            final JSONArray tsArr = o.optJSONArray("ts");
            if (tsArr != null) {
                for (int i = 0; i < tsArr.length(); i++) {
                    final JSONObject x = tsArr.optJSONObject(i);
                    if (x != null) ts.add(new IosgramWrappedMusic.MusicPeriodShift(
                        x.optInt("q", 0), x.optString("ru", ""), x.optString("en", ""),
                        x.optString("top", ""), x.optString("g", ""), x.optInt("ec", 0), x.optInt("ps", 0)));
                }
            }
            return new IosgramWrappedMusic.MusicYearSummary(
                o.optInt("ppc", 0), o.optInt("put", 0), o.optInt("ltc", 0),
                o.optInt("ptc", 0), o.optInt("cas", 0), o.optInt("slt", 0),
                o.optInt("tem", 0), o.optBoolean("pcs", false), o.optBoolean("hdm", false),
                mo,
                deserializeTracks(o.optJSONArray("tt")),
                deserializeTracks(o.optJSONArray("pl")),
                deserializeTracks(o.optJSONArray("sc")),
                deserializeTracks(o.optJSONArray("pt")),
                ta, ma, tg, ts);
        } catch (Throwable ignore) {
            return null;
        }
    }
}
