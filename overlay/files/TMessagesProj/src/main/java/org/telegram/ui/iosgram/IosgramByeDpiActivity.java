package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Phase 9 #6: Full iOS 26 Inset Grouped configuration screen for the embedded ByeDPI
 * ({@code hufrea/byedpi}, {@code ciadpi} v0.17.3, {@code libiosgramdpi.so}) DPI-bypass core.
 *
 * Features:
 * <ul>
 *   <li>Live engine status, port, version, and last native {@code parse_args} / socket error.</li>
 *   <li>Engine mode selector (Embedded ByeDPI, Java TLS/OOB fallbacks, Off).</li>
 *   <li>14 curated &amp; verified RF/TSPU {@code ciadpi} presets (long-press any preset to copy/edit its CLI flags).</li>
 *   <li>Custom user {@code ciadpi} CLI strategy editor (accepts quoted args and pasted full commands).</li>
 *   <li>One-tap live connectivity test (YouTube Music, YouTube API, SoundCloud, Bandcamp).</li>
 *   <li>One-tap automatic strategy picker that starts real {@code ciadpi} per preset and selects the fastest working one.</li>
 *   <li>IPv4-only ({@code -X}), DNS-over-HTTPS sinkhole fallback, and proxy-all-external-hosts toggles.</li>
 * </ul>
 */
public class IosgramByeDpiActivity extends UniversalFragment {

    private static final int ID_STATUS = 1;
    private static final int ID_MODE = 2;
    private static final int ID_TEST_NOW = 3;
    private static final int ID_AUTO_PICK = 4;
    private static final int ID_RESTART = 5;
    private static final int ID_CUSTOM_ENABLE = 6;
    private static final int ID_CUSTOM_EDIT = 7;
    private static final int ID_IPV4_ONLY = 8;
    private static final int ID_DOH_FALLBACK = 9;
    private static final int ID_PROXY_ALL = 10;
    private static final int ID_PRESET_BASE = 100;

    private static final String[] TEST_URLS = {
        "https://music.youtube.com/generate_204",
        "https://youtubei.googleapis.com/generate_204",
        "https://soundcloud.com/robots.txt",
        "https://bandcamp.com/robots.txt"
    };

    private static final String[] AUTO_PICK_URLS = {
        "https://music.youtube.com/generate_204",
        "https://youtubei.googleapis.com/generate_204",
        "https://soundcloud.com/robots.txt"
    };

    private final Runnable onChanged;
    private int bottomInsetPx;
    private boolean busyTesting;
    private boolean busyAutoPick;
    private String liveTestSummary = "";
    private final AtomicBoolean autoPickCancel = new AtomicBoolean(false);
    private final java.util.HashMap<String, String> presetProbeBadges = new java.util.HashMap<>();

    public IosgramByeDpiActivity() {
        this(null);
    }

    public IosgramByeDpiActivity(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    public static String title() {
        return t("Обход блокировок (ByeDPI)", "DPI Bypass (ByeDPI)");
    }

    @Override
    public boolean onFragmentCreate() {
        Bulletin.addDelegate(this, new Bulletin.Delegate() {
            @Override
            public int getBottomOffset(int tag) {
                return bottomInsetPx + dp(8);
            }
        });
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        autoPickCancel.set(true);
        Bulletin.removeDelegate(this);
        super.onFragmentDestroy();
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        bottomInsetPx = bottom;
        super.onInsets(left, top, right, bottom);
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return title();
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        // Warm up ByeDPI asynchronously so live port status shows immediately when AUTO is enabled
        if (IosgramConfig.musicDpiBypassMode() == IosgramDpiBypass.MODE_AUTO && !IosgramDpiBypass.isByeDpiActive()) {
            Utilities.globalQueue.postRunnable(() -> {
                IosgramDpiBypass.ensureByeDpiPort();
                AndroidUtilities.runOnUIThread(this::refreshList);
            });
        }
        return fragmentView;
    }

    private void refreshList() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private static UItem icon(UItem item, int resId) {
        item.iconResId = resId;
        return item;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final int mode = IosgramConfig.musicDpiBypassMode();
        final boolean isByeDpi = mode == IosgramDpiBypass.MODE_AUTO;
        final boolean running = IosgramDpiBypass.isByeDpiActive();
        final int port = IosgramDpiBypass.activePort();
        final String lastErr = IosgramDpiBypass.lastError();
        final String version = IosgramDpiBypass.engineVersion();

        items.add(UItem.asHeader(t("Состояние", "Status")));
        final String statusVal;
        if (mode == IosgramDpiBypass.MODE_OFF) {
            statusVal = t("Выкл.", "Off");
        } else if (!isByeDpi) {
            statusVal = t("Java-режим", "Java mode");
        } else if (running && port > 0) {
            statusVal = "127.0.0.1:" + port + " ✓";
        } else if (!TextUtils.isEmpty(lastErr)) {
            statusVal = t("Ошибка", "Error");
        } else {
            statusVal = t("Запуск…", "Starting…");
        }
        items.add(UItem.asButton(ID_STATUS, R.drawable.ios_item_list_icons_proxy,
            version.startsWith("ciadpi ") ? "ciadpi 0.17.3" : version, statusVal));
        items.add(UItem.asButton(ID_MODE, R.drawable.ios_item_list_icons_settings,
            t("Режим", "Mode"),
            IosgramDpiBypass.modeLabel(mode)));

        if (isByeDpi) {
            items.add(UItem.asButton(ID_TEST_NOW, R.drawable.ios_item_list_icons_view,
                busyTesting ? t("Проверяем…", "Testing…") : t("Проверить стратегию", "Test Strategy"),
                busyTesting ? "…" : "").accent());
            items.add(UItem.asButton(ID_AUTO_PICK, R.drawable.ios_item_list_icons_speed,
                busyAutoPick ? t("Остановить", "Stop") : t("Автоподбор", "Auto-Pick"),
                busyAutoPick ? t("Идёт…", "Running…") : (IosgramDpiBypass.presets().length + " " + t("шт.", "presets"))).accent());
        }

        final StringBuilder statusNote = new StringBuilder();
        if (!TextUtils.isEmpty(lastErr) && isByeDpi && !running) {
            statusNote.append(t("Ошибка ядра: ", "Engine error: ")).append(lastErr).append("\n\n");
        }
        if (!TextUtils.isEmpty(liveTestSummary)) {
            statusNote.append(liveTestSummary).append("\n\n");
        }
        statusNote.append(t(
            "Встроенный ByeDPI (ciadpi) работает локально без root и VPN, через HTTP CONNECT (127.0.0.1). Нажмите на строку статуса, чтобы перезапустить ядро. Telegram WS-прокси не затрагивается.",
            "Embedded ByeDPI (ciadpi) runs locally without root or VPN over HTTP CONNECT (127.0.0.1). Tap the status row to restart the engine. Telegram WS-Proxy stays untouched."));
        items.add(UItem.asShadow(statusNote.toString()));

        if (isByeDpi) {
            final boolean useCustom = IosgramConfig.byeDpiUseCustomArgs();
            final String customArgs = IosgramConfig.byeDpiCustomArgs();

            items.add(UItem.asHeader(t("Своя стратегия", "Custom Strategy")));
            items.add(icon(UItem.asCheck(ID_CUSTOM_ENABLE,
                t("Своя команда", "Custom Command")),
                R.drawable.ios_item_list_icons_key).setChecked(useCustom));
            final String customPreview;
            if (TextUtils.isEmpty(customArgs)) {
                customPreview = t("Не задана", "Not set");
            } else if (customArgs.length() > 22) {
                customPreview = customArgs.substring(0, 21) + "…";
            } else {
                customPreview = customArgs;
            }
            items.add(UItem.asButton(ID_CUSTOM_EDIT, R.drawable.ios_item_list_icons_richtext,
                t("Аргументы", "Arguments"),
                customPreview));
            items.add(UItem.asShadow(t(
                "Подойдёт любая строка из ByeDPIAndroid, ByeByeDPI или hufrea/byedpi. Флаги -i и -p подставляются автоматически.",
                "Paste any flag string from ByeDPIAndroid, ByeByeDPI, or hufrea/byedpi. Flags -i and -p are added automatically.")));

            items.add(UItem.asHeader(t("Пресеты", "Presets")));
            final IosgramDpiBypass.Preset[] presets = IosgramDpiBypass.presets();
            final String activeId = IosgramConfig.byeDpiPresetId();
            for (int i = 0; i < presets.length; i++) {
                final IosgramDpiBypass.Preset p = presets[i];
                final boolean selected = !useCustom && p.id.equals(activeId);
                final String badge = presetProbeBadges.get(p.id);
                final String rightVal;
                if (selected && !TextUtils.isEmpty(badge)) {
                    rightVal = "✓ " + badge;
                } else if (selected) {
                    rightVal = "✓";
                } else if (!TextUtils.isEmpty(badge)) {
                    rightVal = badge;
                } else {
                    rightVal = "";
                }
                items.add(UItem.asButton(ID_PRESET_BASE + i, p.name(), rightVal));
            }
            items.add(UItem.asShadow(t(
                "Нажатие применяет пресет. Удержание открывает аргументы для просмотра или копирования.",
                "Tap to apply a preset. Long-press to inspect or copy its flags.")));

            items.add(UItem.asHeader(t("Параметры", "Options")));
            items.add(icon(UItem.asCheck(ID_IPV4_ONLY,
                t("Только IPv4 (-X)", "IPv4 Only (-X)")),
                R.drawable.ios_item_list_icons_data).setChecked(IosgramConfig.byeDpiIpv4Only()));
            items.add(icon(UItem.asCheck(ID_DOH_FALLBACK,
                t("DoH при подмене DNS", "DoH DNS Fallback")),
                R.drawable.ios_item_list_icons_language).setChecked(IosgramConfig.byeDpiDohEnabled()));
            items.add(UItem.asShadow(t(
                "«Только IPv4» обходит сломанный IPv6 у операторов. «DoH» подставляет чистый IP при подмене DNS (SNI и проверка сертификата сохраняются).",
                "«IPv4 Only» avoids broken mobile IPv6 routes. «DoH» resolves clean IPv4 addresses if your ISP poisons DNS (TLS SNI and certs stay verified).")));
        }
    }

    private void showModeDialog() {
        final Context ctx = getParentActivity();
        if (ctx == null) return;
        final int[] modes = {
            IosgramDpiBypass.MODE_AUTO,
            IosgramDpiBypass.MODE_OOB_SPLIT,
            IosgramDpiBypass.MODE_RECORD_SPLIT,
            IosgramDpiBypass.MODE_TCP_SPLIT,
            IosgramDpiBypass.MODE_OFF
        };
        final int cur = IosgramConfig.musicDpiBypassMode();
        final CharSequence[] labels = new CharSequence[modes.length];
        for (int i = 0; i < modes.length; i++) {
            labels[i] = (modes[i] == cur ? "✓ " : "") + IosgramDpiBypass.modeLabel(modes[i]);
        }
        showDialog(new AlertDialog.Builder(ctx, getResourceProvider())
            .setTitle(t("Режим обхода DPI", "DPI Bypass Mode"))
            .setItems(labels, (d, which) -> {
                if (which < 0 || which >= modes.length) return;
                IosgramConfig.setMusicDpiBypassMode(modes[which]);
                Utilities.globalQueue.postRunnable(() -> {
                    if (modes[which] == IosgramDpiBypass.MODE_AUTO) {
                        IosgramDpiBypass.restartByeDpi();
                    } else {
                        IosgramDpiBypass.stopByeDpi();
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        if (onChanged != null) onChanged.run();
                        refreshList();
                    });
                });
            })
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .create());
    }

    private void showCustomStrategyDialog(String prefill) {
        final Context ctx = getParentActivity();
        if (ctx == null) return;
        final Theme.ResourcesProvider rp = getResourceProvider();

        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));

        final EditTextBoldCursor edit = new EditTextBoldCursor(ctx);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setMinLines(2);
        edit.setMaxLines(6);
        edit.setTypeface(IosFonts.get(IosFonts.Design.MONO, IosFonts.Weight.REGULAR, false));
        edit.setTextSize(13.5f);
        edit.setHint("-s0 -o1 -d1 -r1+s -At,r,s -f-1 -t5 -n www.google.com");
        edit.setText(prefill != null ? prefill : IosgramConfig.byeDpiCustomArgs());
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, rp));
        box.addView(edit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TextView hint = new TextView(ctx);
        hint.setTypeface(IosFonts.regular());
        hint.setTextSize(12f);
        hint.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, rp));
        hint.setPadding(0, dp(8), 0, 0);
        hint.setText(t(
            "Ключи: -s split, -d disorder, -o oob, -q disoob, -r tlsrec, -f fake, -t ttl, -n fake-sni, -M mod-http, -A auto (t/r/s/n), -K proto (t/h/u), -H hosts, -Y drop-sack, -S md5sig, -Q fake-tls-mod.",
            "Flags: -s split, -d disorder, -o oob, -q disoob, -r tlsrec, -f fake, -t ttl, -n fake-sni, -M mod-http, -A auto (t/r/s/n), -K proto (t/h/u), -H hosts, -Y drop-sack, -S md5sig, -Q fake-tls-mod."));
        box.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final AlertDialog.Builder b = new AlertDialog.Builder(ctx, rp)
            .setTitle(t("Своя стратегия ciadpi", "Custom ciadpi Strategy"))
            .setView(box)
            .setPositiveButton(t("Применить", "Apply"), (d, w) -> {
                final String raw = edit.getText() != null ? edit.getText().toString().trim() : "";
                if (raw.isEmpty()) {
                    IosgramConfig.setByeDpiCustomArgs("");
                    IosgramConfig.setByeDpiUseCustomArgs(false);
                    restartAsync(t("Возвращён пресет", "Switched back to preset"));
                    return;
                }
                final List<String> toks = IosgramDpiBypass.tokenizeArgs(raw);
                if (toks.isEmpty()) {
                    BulletinFactory.of(this).createErrorBulletin(
                        t("Пустая строка аргументов", "No ciadpi arguments found")).show();
                    return;
                }
                IosgramConfig.setByeDpiCustomArgs(raw);
                IosgramConfig.setByeDpiUseCustomArgs(true);
                restartAsync(t("Своя стратегия применена", "Custom strategy applied"));
            })
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        if (!TextUtils.isEmpty(IosgramConfig.byeDpiCustomArgs())) {
            b.setNeutralButton(t("Сбросить", "Clear"), (d, w) -> {
                IosgramConfig.setByeDpiCustomArgs("");
                IosgramConfig.setByeDpiUseCustomArgs(false);
                restartAsync(t("Своя стратегия очищена", "Custom strategy cleared"));
            });
        }
        showDialog(b.create());
    }

    private void restartAsync(String okMsg) {
        Utilities.globalQueue.postRunnable(() -> {
            final int port = IosgramDpiBypass.restartByeDpi();
            final String err = IosgramDpiBypass.lastError();
            AndroidUtilities.runOnUIThread(() -> {
                if (onChanged != null) onChanged.run();
                refreshList();
                if (getParentActivity() == null) return;
                if (port > 0) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                        okMsg + " (127.0.0.1:" + port + ")").show();
                } else {
                    BulletinFactory.of(this).createErrorBulletin(
                        t("Ошибка запуска ByeDPI: ", "ByeDPI start failed: ") + (TextUtils.isEmpty(err) ? "?" : err)).show();
                }
            });
        });
    }

    private void runLiveTest() {
        if (busyTesting || busyAutoPick) return;
        busyTesting = true;
        liveTestSummary = t("Проверяем доступность YouTube Music, YouTube API, SoundCloud и Bandcamp…",
            "Testing YouTube Music, YouTube API, SoundCloud, and Bandcamp…");
        refreshList();
        Utilities.globalQueue.postRunnable(() -> {
            int port = IosgramDpiBypass.ensureByeDpiPort();
            if (port <= 0) {
                port = IosgramDpiBypass.restartByeDpi();
            }
            if (port <= 0) {
                final String err = IosgramDpiBypass.lastError();
                AndroidUtilities.runOnUIThread(() -> {
                    busyTesting = false;
                    liveTestSummary = t("Не удалось запустить ByeDPI: ", "ByeDPI failed to start: ") + err;
                    refreshList();
                });
                return;
            }
            final StringBuilder sb = new StringBuilder();
            sb.append(t("Результат проверки (порт ", "Probe result (port ")).append(port).append("):\n");
            int okCount = 0;
            IosgramDpiBypass.setProbeMode(true);
            try {
                for (String u : TEST_URLS) {
                    final IosgramDpiBypass.ProbeResult r = IosgramDpiBypass.probeUrlViaPort(u, port, 2200, 3);
                    if (r.ok) {
                        okCount++;
                        sb.append("✓ ").append(r.host).append(" — HTTP ").append(r.httpCode)
                            .append(" (").append(r.elapsedMs).append(" ms")
                            .append(r.usedDoh ? ", DoH" : "").append(")\n");
                    } else {
                        sb.append("✕ ").append(r.host).append(" — ")
                            .append(!TextUtils.isEmpty(r.error) ? r.error : t("таймаут", "timeout"))
                            .append(" (").append(r.elapsedMs).append(" ms)\n");
                    }
                }
            } finally {
                IosgramDpiBypass.setProbeMode(false);
            }
            final int finalOk = okCount;
            final String resultText = sb.toString().trim();
            AndroidUtilities.runOnUIThread(() -> {
                busyTesting = false;
                liveTestSummary = resultText;
                refreshList();
                if (getParentActivity() != null) {
                    if (finalOk == TEST_URLS.length) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                            t("Все сайты доступны (" + finalOk + "/" + TEST_URLS.length + ")",
                                "All sites reachable (" + finalOk + "/" + TEST_URLS.length + ")")).show();
                    } else if (finalOk > 0) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                            t("Доступно " + finalOk + " из " + TEST_URLS.length + " — попробуйте «Автоподбор»",
                                finalOk + " of " + TEST_URLS.length + " reachable — try Auto-Pick")).show();
                    } else {
                        BulletinFactory.of(this).createErrorBulletin(
                            t("Стратегия не подошла — запустите «Автоподбор лучшей стратегии»",
                                "Strategy blocked — tap Auto-Pick Best Strategy")).show();
                    }
                }
            });
        });
    }

    private void runAutoPick() {
        if (busyAutoPick) {
            autoPickCancel.set(true);
            return;
        }
        if (busyTesting) return;
        busyAutoPick = true;
        autoPickCancel.set(false);
        presetProbeBadges.clear();
        final IosgramDpiBypass.Preset[] presets = IosgramDpiBypass.presets();
        liveTestSummary = t("Автоподбор: проверяем пресет 1 / " + presets.length + "…",
            "Auto-pick: probing preset 1 / " + presets.length + "…");
        refreshList();

        Utilities.globalQueue.postRunnable(() -> {
            final boolean ipv4 = IosgramConfig.byeDpiIpv4Only();
            IosgramDpiBypass.Preset bestPreset = null;
            int bestOk = -1;
            long bestMs = Long.MAX_VALUE;

            IosgramDpiBypass.setProbeMode(true);
            try {
                for (int i = 0; i < presets.length; i++) {
                    if (autoPickCancel.get()) break;
                    final IosgramDpiBypass.Preset p = presets[i];
                    final int idx = i + 1;
                    AndroidUtilities.runOnUIThread(() -> {
                        liveTestSummary = t("Автоподбор (" + idx + "/" + presets.length + "): " + p.name() + "…",
                            "Auto-pick (" + idx + "/" + presets.length + "): " + p.name() + "…");
                        refreshList();
                    });

                    final int port = IosgramDpiBypass.startByeDpiWithStrategy(p.args, ipv4);
                    if (port <= 0) {
                        presetProbeBadges.put(p.id, "ERR");
                        continue;
                    }
                    int ok = 0;
                    long sumMs = 0L;
                    String lastFailCode = "";
                    final boolean isAutoChain = p.args != null && (p.args.contains("-A") || p.args.contains("--auto"));
                    final int attempts = isAutoChain ? 4 : 2;
                    int tried = 0;
                    for (String u : AUTO_PICK_URLS) {
                        if (autoPickCancel.get()) break;
                        tried++;
                        final IosgramDpiBypass.ProbeResult r = IosgramDpiBypass.probeUrlViaPort(u, port, 2200, attempts);
                        if (r.ok) {
                            ok++;
                            sumMs += r.elapsedMs;
                        } else {
                            lastFailCode = IosgramDpiBypass.shortProbeErrorCode(r.error);
                            if (!isAutoChain && tried >= 2 && ok == 0) {
                                break;
                            }
                        }
                    }
                    if (autoPickCancel.get()) break;
                    final long avgMs = ok > 0 ? (sumMs / ok) : 9999L;
                    final String failBadge = TextUtils.isEmpty(lastFailCode)
                        ? ("0/" + AUTO_PICK_URLS.length)
                        : ("0/" + AUTO_PICK_URLS.length + " " + lastFailCode);
                    presetProbeBadges.put(p.id, ok > 0 ? (ok + "/" + AUTO_PICK_URLS.length + ", " + avgMs + "ms") : failBadge);
                    if (ok > bestOk || (ok == bestOk && ok > 0 && avgMs < bestMs)) {
                        bestOk = ok;
                        bestMs = avgMs;
                        bestPreset = p;
                    }
                    AndroidUtilities.runOnUIThread(this::refreshList);
                    if (ok == AUTO_PICK_URLS.length && avgMs < 550L) {
                        break;
                    }
                }
            } finally {
                IosgramDpiBypass.setProbeMode(false);
            }

            final boolean cancelled = autoPickCancel.get();
            final IosgramDpiBypass.Preset winner = bestPreset;
            final int winOk = bestOk;
            final long winMs = bestMs;
            if (!cancelled && winner != null && winOk > 0) {
                IosgramConfig.setByeDpiPresetId(winner.id);
                IosgramConfig.setByeDpiUseCustomArgs(false);
                IosgramDpiBypass.restartByeDpi();
            } else {
                IosgramDpiBypass.restartByeDpi();
            }

            AndroidUtilities.runOnUIThread(() -> {
                busyAutoPick = false;
                if (cancelled) {
                    liveTestSummary = t("Автоподбор остановлен.", "Auto-pick stopped.");
                } else if (winner != null && winOk > 0) {
                    liveTestSummary = String.format(Locale.US,
                        t("Выбрана лучшая стратегия: %s (%d/%d сайтов, ~%d ms)",
                            "Best strategy selected: %s (%d/%d sites, ~%d ms)"),
                        winner.name(), winOk, AUTO_PICK_URLS.length, winMs);
                    if (getParentActivity() != null) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                            t("Применено: ", "Applied: ") + winner.name()).show();
                    }
                } else {
                    liveTestSummary = t(
                        "Ни один стандартный пресет не ответил на оба тестовых сайта. Попробуйте ввести свою стратегию ciadpi для вашего оператора или проверьте DNS/интернет.",
                        "No preset passed the live probes. Try entering a custom ciadpi strategy for your ISP or check network/DNS.");
                }
                if (onChanged != null) onChanged.run();
                refreshList();
            });
        });
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        switch (item.id) {
            case ID_STATUS:
                if (IosgramConfig.musicDpiBypassMode() == IosgramDpiBypass.MODE_AUTO) {
                    restartAsync(t("ByeDPI перезапущен", "ByeDPI restarted"));
                }
                return;
            case ID_MODE:
                showModeDialog();
                return;
            case ID_TEST_NOW:
                runLiveTest();
                return;
            case ID_AUTO_PICK:
                runAutoPick();
                return;
            case ID_RESTART:
                restartAsync(t("ByeDPI перезапущен", "ByeDPI restarted"));
                return;
            case ID_CUSTOM_ENABLE: {
                final boolean next = !IosgramConfig.byeDpiUseCustomArgs();
                if (next && TextUtils.isEmpty(IosgramConfig.byeDpiCustomArgs())) {
                    showCustomStrategyDialog(IosgramDpiBypass.activePreset().args);
                    return;
                }
                IosgramConfig.setByeDpiUseCustomArgs(next);
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
                restartAsync(next ? t("Включена своя стратегия", "Custom strategy enabled")
                    : t("Включён пресет", "Preset enabled"));
                return;
            }
            case ID_CUSTOM_EDIT:
                showCustomStrategyDialog(null);
                return;
            case ID_IPV4_ONLY: {
                final boolean next = !IosgramConfig.byeDpiIpv4Only();
                IosgramConfig.setByeDpiIpv4Only(next);
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
                restartAsync(next ? t("Включён режим только IPv4 (-X)", "IPv4-only (-X) enabled")
                    : t("IPv6 разрешён", "IPv6 enabled"));
                return;
            }
            case ID_DOH_FALLBACK: {
                final boolean next = !IosgramConfig.byeDpiDohEnabled();
                IosgramConfig.setByeDpiDohEnabled(next);
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
                refreshList();
                return;
            }
            case ID_PROXY_ALL: {
                final boolean next = !IosgramConfig.byeDpiProxyAllHosts();
                IosgramConfig.setByeDpiProxyAllHosts(next);
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
                refreshList();
                return;
            }
        }
        final IosgramDpiBypass.Preset[] presets = IosgramDpiBypass.presets();
        if (item.id >= ID_PRESET_BASE && item.id < ID_PRESET_BASE + presets.length) {
            final IosgramDpiBypass.Preset p = presets[item.id - ID_PRESET_BASE];
            IosgramConfig.setByeDpiPresetId(p.id);
            IosgramConfig.setByeDpiUseCustomArgs(false);
            liveTestSummary = p.name() + "\n" + p.description() + "\n" + p.args;
            restartAsync(p.name());
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        final IosgramDpiBypass.Preset[] presets = IosgramDpiBypass.presets();
        if (item != null && item.id >= ID_PRESET_BASE && item.id < ID_PRESET_BASE + presets.length) {
            final IosgramDpiBypass.Preset p = presets[item.id - ID_PRESET_BASE];
            try { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); } catch (Throwable ignore) {}
            final Context ctx = getParentActivity();
            if (ctx == null) return true;
            showDialog(new AlertDialog.Builder(ctx, getResourceProvider())
                .setTitle(p.name())
                .setMessage(p.description() + "\n\n" + p.args)
                .setPositiveButton(t("Редактировать как свою", "Edit as Custom"), (d, w) -> showCustomStrategyDialog(p.args))
                .setNeutralButton(t("Копировать", "Copy"), (d, w) -> {
                    AndroidUtilities.addToClipboard(p.args);
                    BulletinFactory.of(this).createCopyBulletin(t("Стратегия скопирована", "Strategy copied")).show();
                })
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create());
            return true;
        }
        return false;
    }
}
