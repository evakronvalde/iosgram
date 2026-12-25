package org.telegram.ui.iosgram.music;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SectionsScrollView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramMusicGlyph;
import org.telegram.ui.iosgram.IosgramMusicLibrary;
import org.telegram.ui.iosgram.IosgramMusicSourcesActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen Apple Music–style pure-black pages for remote catalog albums, playlists, and artists,
 * matching the local {@code MODE_ALBUM} reference (pure {@code #000000} / {@code #FFFFFF} surface,
 * elevated cover artwork, two {@code 48dp} rounded action buttons, expandable description, flat
 * hairline-divided rows, and top-right save action — zero gray sheet cards or middle dots).
 */
public final class IosgramMusicCatalogSheets {

    private static final int ID_SAVE = 1;

    private IosgramMusicCatalogSheets() {
    }

    private static int accentColor() {
        return IosColors.accent();
    }

    private static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    private static int pageBg() {
        return isDark() ? 0xFF000000 : 0xFFFFFFFF;
    }

    private static int buttonFill() {
        return isDark() ? 0xFF1C1C1E : 0xFFEFEFF4;
    }

    private static int placeholderBg() {
        return isDark() ? 0xFF1C1C1E : 0xFFE5E5EA;
    }

    private static int textPrimary() {
        return isDark() ? 0xFFFFFFFF : 0xFF000000;
    }

    private static int textSecondary() {
        return isDark() ? 0x99EBEBF5 : 0x993C3C43;
    }

    private static int hairlineColor() {
        return isDark() ? 0x26FFFFFF : 0x1A000000;
    }

    private static GradientDrawable roundedRect(int color, float radiusDp) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    /** Clean Russian/English pluralization for track counts (1 трек, 2 трека, 5 треков, 152 трека). */
    public static String formatTrackCount(int count) {
        final int n = Math.max(0, count);
        if (!IosgramConfig.isRussian()) {
            return n == 1 ? "1 track" : (n + " tracks");
        }
        final int mod100 = n % 100;
        final int mod10 = n % 10;
        final String word;
        if (mod100 >= 11 && mod100 <= 14) {
            word = "треков";
        } else if (mod10 == 1) {
            word = "трек";
        } else if (mod10 >= 2 && mod10 <= 4) {
            word = "трека";
        } else {
            word = "треков";
        }
        return n + " " + word;
    }

    public static String formatDuration(int sec) {
        if (sec <= 0) return "";
        final int h = sec / 3600;
        final int m = (sec % 3600) / 60;
        final int s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    public static String formatTotalDuration(List<IosgramMusicTrack> tracks) {
        if (tracks == null || tracks.isEmpty()) return "";
        int total = 0;
        for (IosgramMusicTrack t : tracks) {
            if (t != null && t.durationSec > 0) total += t.durationSec;
        }
        if (total <= 0) return "";
        final int mins = Math.max(1, total / 60);
        if (mins >= 60) {
            final int h = mins / 60;
            final int rm = mins % 60;
            return IosgramConfig.t(h + " ч " + rm + " мин", h + " hr " + rm + " min");
        }
        return IosgramConfig.t(mins + " мин", mins + " min");
    }

    private static String cleanText(String s) {
        if (TextUtils.isEmpty(s)) return "";
        final String t = s.trim();
        return "null".equalsIgnoreCase(t) ? "" : t.replace(" · ", ", ").replace(" • ", ", ");
    }

    public static void playNativeTracks(BaseFragment parent, int account, List<IosgramMusicTrack> tracks, int startIndex, Boolean shuffle) {
        if (tracks == null || tracks.isEmpty()) return;
        if (shuffle != null) {
            if (shuffle != SharedConfig.shuffleMusic || SharedConfig.playOrderReversed) {
                SharedConfig.setPlaybackOrderType(shuffle ? 2 : 0);
            }
        }
        final long uid = UserConfig.getInstance(account).getClientUserId();
        final ArrayList<MessageObject> playlist = new ArrayList<>(tracks.size());
        for (IosgramMusicTrack tr : tracks) {
            if (tr == null) continue;
            IosgramMusicProviders.registerTrack(tr);
            playlist.add(new MessageObject(account, tr.buildSyntheticMessage(uid), false, false));
        }
        if (playlist.isEmpty()) return;
        final int idx;
        if (shuffle != null && shuffle) {
            idx = Utilities.random.nextInt(playlist.size());
        } else {
            idx = Math.max(0, Math.min(startIndex, playlist.size() - 1));
        }
        final MessageObject target = playlist.get(idx);
        if (!MediaController.getInstance().iosgramSetPlaylist(playlist, target) && parent != null) {
            BulletinFactory.of(parent).createErrorBulletin(
                IosgramConfig.t("Не удалось воспроизвести трек", "Unable to play this track")).show();
        }
    }

    private static BackupImageView makeArtwork(Context ctx, String url, int sizePxHint, float radiusDp, boolean round) {
        final BackupImageView iv = new BackupImageView(ctx);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                final float r = round ? view.getWidth() / 2f : dp(radiusDp);
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        iv.setClipToOutline(true);
        iv.setBackgroundColor(placeholderBg());
        if (!TextUtils.isEmpty(url)) {
            loadArtworkUrl(iv, url, Math.max(96, sizePxHint));
        }
        return iv;
    }

    /** Loads artwork via Telegram ImageLoader and falls back to ByeDPI-aware HTTP if ImageLoader fails (e.g. artist avatars on RU ISPs). */
    private static void loadArtworkUrl(BackupImageView iv, String url, int px) {
        if (iv == null || TextUtils.isEmpty(url)) return;
        final String normUrl = url.startsWith("//") ? ("https:" + url) : url;
        iv.setTag(normUrl);
        iv.setImage(normUrl, px + "_" + px, null);
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            if (!normUrl.equals(iv.getTag())) return;
            if (iv.getImageReceiver() != null && iv.getImageReceiver().hasBitmapImage()) return;
            org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
                java.net.HttpURLConnection conn = null;
                try {
                    conn = org.telegram.ui.iosgram.IosgramHttp.open(normUrl, 4500, 6000);
                    conn.setRequestMethod("GET");
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", IosgramMusicNet.DEFAULT_UA);
                    final int code = conn.getResponseCode();
                    if (code >= 200 && code < 300) {
                        final java.io.InputStream is = conn.getInputStream();
                        final java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                        final byte[] buf = new byte[8192];
                        int total = 0, n;
                        while ((n = is.read(buf)) > 0 && total < 2_500_000) {
                            bos.write(buf, 0, n);
                            total += n;
                        }
                        final byte[] data = bos.toByteArray();
                        if (data.length > 0) {
                            final android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
                            opts.inJustDecodeBounds = true;
                            android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, opts);
                            int sample = 1;
                            final int maxDim = Math.max(opts.outWidth, opts.outHeight);
                            final int target = Math.max(240, px);
                            while (maxDim / sample > target * 2) sample *= 2;
                            opts.inJustDecodeBounds = false;
                            opts.inSampleSize = sample;
                            final android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, opts);
                            if (bmp != null) {
                                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                                    if (normUrl.equals(iv.getTag())) {
                                        iv.setImageBitmap(bmp);
                                    } else {
                                        bmp.recycle();
                                    }
                                });
                            }
                        }
                    }
                } catch (Throwable ignore) {
                } finally {
                    if (conn != null) {
                        try { conn.disconnect(); } catch (Throwable ignore) {}
                    }
                }
            });
        }, 1400L);
    }

    /** Reference Apple Music 48dp #1C1C1E / #EFEFF4 rounded button with accent icon + semibold label. */
    private static View makeAppleActionButton(Context ctx, int glyph, String label, Runnable onClick) {
        final LinearLayout btn = new LinearLayout(ctx);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(roundedRect(buttonFill(), 12));
        btn.setPadding(dp(12), 0, dp(12), 0);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });

        final int acc = accentColor();
        final ImageView icon = new ImageView(ctx);
        icon.setImageDrawable(new IosgramMusicGlyph(glyph, 16, acc));
        btn.addView(icon, LayoutHelper.createLinear(16, 16, 0, 0, 7, 0));

        final TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        tv.setTypeface(IosFonts.semibold());
        tv.setTextColor(acc);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        btn.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        return btn;
    }

    /** Expandable description text (3 lines collapsed with tap-to-expand / tap-to-collapse). */
    private static View makeExpandableDescription(Context ctx, String text) {
        final String cleaned = cleanText(text);
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(6), dp(20), dp(4));
        if (TextUtils.isEmpty(cleaned)) {
            box.setVisibility(View.GONE);
            return box;
        }
        final boolean[] expanded = {false};
        final TextView descTv = new TextView(ctx);
        descTv.setText(cleaned);
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        descTv.setTypeface(IosFonts.regular());
        descTv.setTextColor(textSecondary());
        descTv.setLineSpacing(dp(2.5f), 1f);
        descTv.setMaxLines(3);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TextView toggleTv = new TextView(ctx);
        toggleTv.setText(IosgramConfig.t("ещё", "more"));
        toggleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        toggleTv.setTypeface(IosFonts.medium());
        toggleTv.setTextColor(accentColor());
        toggleTv.setVisibility(View.GONE);
        box.addView(toggleTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END, 0, 2, 0, 0));

        descTv.post(() -> {
            final android.text.Layout l = descTv.getLayout();
            if (l != null && (l.getLineCount() > 3 || (l.getLineCount() == 3 && l.getEllipsisCount(2) > 0))) {
                toggleTv.setVisibility(View.VISIBLE);
            }
        });

        final View.OnClickListener flip = v -> {
            if (toggleTv.getVisibility() != View.VISIBLE && !expanded[0]) return;
            expanded[0] = !expanded[0];
            descTv.setMaxLines(expanded[0] ? Integer.MAX_VALUE : 3);
            descTv.setEllipsize(expanded[0] ? null : TextUtils.TruncateAt.END);
            toggleTv.setText(expanded[0]
                ? IosgramConfig.t("свернуть", "less")
                : IosgramConfig.t("ещё", "more"));
        };
        box.setOnClickListener(flip);
        descTv.setOnClickListener(flip);
        toggleTv.setOnClickListener(flip);
        return box;
    }

    private static View makePreviewBadge(Context ctx, int previewSec) {
        final TextView badge = new TextView(ctx);
        final String label = previewSec > 0 && previewSec != 30
            ? (previewSec + " " + IosgramConfig.t("с", "s"))
            : LocaleController.getString(R.string.IosMusicPreviewShort);
        badge.setText(label);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f);
        badge.setTypeface(IosFonts.semibold());
        badge.setTextColor(isDark() ? 0xFFFFB340 : 0xFFC76A00);
        badge.setBackground(roundedRect(isDark() ? 0x33FF9F0A : 0x22FF9500, 6));
        badge.setPadding(dp(5), dp(1.5f), dp(5), dp(1.5f));
        badge.setSingleLine(true);
        return badge;
    }

    private static View makeHairline(Context ctx, int leftInsetDp) {
        final View line = new View(ctx);
        line.setBackgroundColor(hairlineColor());
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.leftMargin = dp(leftInsetDp);
        line.setLayoutParams(lp);
        return line;
    }

    private static View makeTrackRow(Context ctx, int number, boolean showCover, IosgramMusicTrack tr,
                                     boolean showArtistSub, boolean divider, Runnable onClick) {
        final LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);

        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(showCover ? 58 : 50));
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        row.setBackground(Theme.getSelectorDrawable(false));
        row.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });

        if (showCover) {
            final BackupImageView cov = makeArtwork(ctx, tr.coverUrl, 96, 6, false);
            row.addView(cov, LayoutHelper.createLinear(44, 44, 0, 0, 12, 0));
        } else {
            final TextView numTv = new TextView(ctx);
            numTv.setText(String.valueOf(number));
            numTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            numTv.setTypeface(IosFonts.regular());
            numTv.setTextColor(textSecondary());
            numTv.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            row.addView(numTv, LayoutHelper.createLinear(24, LayoutHelper.WRAP_CONTENT, 0, 0, 12, 0));
        }

        final LinearLayout mid = new LinearLayout(ctx);
        mid.setOrientation(LinearLayout.VERTICAL);

        final TextView titleTv = new TextView(ctx);
        titleTv.setText(tr.title);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleTv.setTypeface(IosFonts.regular());
        titleTv.setTextColor(textPrimary());
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        org.telegram.ui.ios.IosMarquee.enableOnce(titleTv);
        mid.addView(titleTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (showArtistSub && !TextUtils.isEmpty(tr.artist)) {
            final TextView subTv = new TextView(ctx);
            subTv.setText(cleanText(tr.artist));
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            subTv.setTypeface(IosFonts.regular());
            subTv.setTextColor(textSecondary());
            subTv.setSingleLine(true);
            subTv.setEllipsize(TextUtils.TruncateAt.END);
            org.telegram.ui.ios.IosMarquee.enableOnce(subTv);
            mid.addView(subTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
        }
        row.addView(mid, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        if (tr.isPreview) {
            row.addView(makePreviewBadge(ctx, tr.previewDurationSec),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        }

        final String dur = formatDuration(tr.durationSec);
        if (!dur.isEmpty()) {
            final TextView durTv = new TextView(ctx);
            durTv.setText(dur);
            durTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            durTv.setTypeface(IosFonts.regular());
            durTv.setTextColor(textSecondary());
            row.addView(durTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }

        wrap.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        if (divider) {
            wrap.addView(makeHairline(ctx, showCover ? 72 : 52));
        }
        return wrap;
    }

    private static View makeErrorBlock(Context ctx, BaseFragment host, String providerId,
                                       IosgramMusicProvider.ErrorKind kind, String message, Runnable onRetry) {
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(roundedRect(buttonFill(), 14));
        box.setPadding(dp(20), dp(18), dp(20), dp(18));

        final TextView tv = new TextView(ctx);
        tv.setText(!TextUtils.isEmpty(message) ? message : IosgramConfig.t("Список пуст", "Empty list"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        tv.setTypeface(IosFonts.regular());
        tv.setTextColor(textSecondary());
        tv.setGravity(Gravity.CENTER);
        box.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        final LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER);

        final TextView retry = new TextView(ctx);
        retry.setText(IosgramConfig.t("Повторить", "Retry"));
        retry.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        retry.setTypeface(IosFonts.semibold());
        retry.setTextColor(accentColor());
        retry.setBackground(roundedRect(isDark() ? 0xFF2C2C2E : 0xFFE2E2E8, 10));
        retry.setPadding(dp(16), dp(9), dp(16), dp(9));
        retry.setOnClickListener(v -> {
            if (onRetry != null) onRetry.run();
        });
        btns.addView(retry, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        final IosgramMusicProvider prov = IosgramMusicProviders.get(providerId);
        if (prov != null && prov.supportsAuth()
                && (kind == IosgramMusicProvider.ErrorKind.AUTH_REQUIRED || kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED)) {
            final TextView authBtn = new TextView(ctx);
            authBtn.setText(IosgramConfig.t("Войти", "Sign in"));
            authBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            authBtn.setTypeface(IosFonts.semibold());
            authBtn.setTextColor(0xFFFFFFFF);
            authBtn.setBackground(roundedRect(accentColor(), 10));
            authBtn.setPadding(dp(16), dp(9), dp(16), dp(9));
            authBtn.setOnClickListener(v -> showTokenDialog(host, prov, onRetry));
            btns.addView(authBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 10, 0, 0, 0));
        } else if (kind == IosgramMusicProvider.ErrorKind.PROXY_BLOCKED
                || kind == IosgramMusicProvider.ErrorKind.NETWORK_RESET
                || kind == IosgramMusicProvider.ErrorKind.TIMEOUT) {
            final TextView srcBtn = new TextView(ctx);
            srcBtn.setText(IosgramConfig.t("Источники", "Sources"));
            srcBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            srcBtn.setTypeface(IosFonts.semibold());
            srcBtn.setTextColor(accentColor());
            srcBtn.setBackground(roundedRect(isDark() ? 0xFF2C2C2E : 0xFFE2E2E8, 10));
            srcBtn.setPadding(dp(16), dp(9), dp(16), dp(9));
            srcBtn.setOnClickListener(v -> host.presentFragment(new IosgramMusicSourcesActivity()));
            btns.addView(srcBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 10, 0, 0, 0));
        }
        box.addView(btns, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        return box;
    }

    /** Opens a pure-black full-screen album or playlist page matching local {@code MODE_ALBUM}. */
    public static void showAlbumOrPlaylist(BaseFragment parent, int account, IosgramMusicAlbum stub) {
        if (parent == null || stub == null) return;
        parent.presentFragment(new RemoteAlbumFragment(account, stub));
    }

    /** Opens a pure-black full-screen artist page with Top Tracks, Albums, and Singles/EP shelves. */
    public static void showArtist(BaseFragment parent, int account, IosgramMusicArtist stub) {
        if (parent == null || stub == null) return;
        parent.presentFragment(new RemoteArtistFragment(account, stub));
    }

    /** Full-screen pure-black Album / Playlist fragment mirroring local {@code MODE_ALBUM}. */
    private static final class RemoteAlbumFragment extends BaseFragment {
        private final int account;
        private IosgramMusicAlbum current;
        private boolean destroyed;
        private boolean loadingMore;
        private SectionsScrollView scroll;
        private LinearLayout root;
        private int lastTopInset;
        private int lastBottomInset;

        RemoteAlbumFragment(int account, IosgramMusicAlbum stub) {
            this.account = account;
            this.current = stub;
        }

        @Override
        protected boolean useSimpleActionBar() {
            return true;
        }

        @Override
        protected SectionsScrollView getScrollViewForSimpleGlass() {
            return scroll;
        }

        @Override
        public boolean isSupportEdgeToEdge() {
            return true;
        }

        @Override
        protected int getSimpleGlassBackgroundColor() {
            return pageBg();
        }

        @Override
        public boolean isLightStatusBar() {
            return !isDark();
        }

        @Override
        public void onFragmentDestroy() {
            destroyed = true;
            super.onFragmentDestroy();
        }

        @Override
        public void onInsets(int left, int top, int right, int bottom) {
            lastTopInset = top;
            lastBottomInset = bottom;
            super.onInsets(left, top, right, bottom);
            applyInsets();
        }

        private org.telegram.ui.iosgram.IosgramMyMusicActivity.FloatingMiniPlayer miniPlayer;

        private void applyInsets() {
            if (miniPlayer != null) miniPlayer.applyBottomInset(lastBottomInset);
            final int extra = (miniPlayer != null && miniPlayer.isPlayerVisible()) ? dp(78) : 0;
            if (root != null) {
                root.setPadding(0, lastTopInset + ActionBar.getCurrentActionBarHeight() + dp(6), 0, lastBottomInset + dp(36) + extra);
            }
        }

        @Override
        public void onResume() {
            super.onResume();
            if (miniPlayer != null) miniPlayer.update();
        }

        private void saveToLibrary() {
            if (current == null || current.tracks.isEmpty()) return;
            IosgramMusicProviders.saveTracksToLibrary(current.tracks);
            if (current.tracks.size() > 1) {
                final IosgramMusicLibrary lib = IosgramMusicLibrary.get(account);
                final IosgramMusicLibrary.Playlist pl = lib.createPlaylist(
                    !TextUtils.isEmpty(current.title) ? current.title : IosgramConfig.t("Плейлист", "Playlist"));
                final long uid = UserConfig.getInstance(account).getClientUserId();
                for (IosgramMusicTrack tr : current.tracks) {
                    lib.addToPlaylist(pl, new MessageObject(account, tr.buildSyntheticMessage(uid), false, false));
                }
            }
            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_download,
                LocaleController.formatString(R.string.IosMusicSavedTracksCount, current.tracks.size())).show();
        }

        @Override
        public View createView(Context context) {
            setHasOwnBackground(true);
            simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
            simpleActionBar.setTitle("");
            final SimpleActionBarMenu menu = simpleActionBar.createMenu();
            menu.addItem(ID_SAVE, R.drawable.msg_add);
            simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        finishFragment();
                    } else if (id == ID_SAVE) {
                        saveToLibrary();
                    }
                }
            });

            final FrameLayout frame = new FrameLayout(context);
            frame.setBackgroundColor(pageBg());
            fragmentView = frame;

            root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setGravity(Gravity.CENTER_HORIZONTAL);

            scroll = new SectionsScrollView(context, root, getResourceProvider(), false);
            scroll.setDrawBackground(false);
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(false);
            applyInsets();

            // Responsive square cover matching HeroCell: min(270dp, 66% width), radius 16dp, elev 14dp
            final BackupImageView art = makeArtwork(context, current.coverUrl, 540, 16, false);
            final FrameLayout artWrap = new FrameLayout(context) {
                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    final int w = MeasureSpec.getSize(widthMeasureSpec);
                    final int side = Math.min(dp(270), Math.max(dp(180), (int) (w * 0.66f)));
                    final int exact = MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY);
                    art.measure(exact, exact);
                    setMeasuredDimension(w, side);
                }

                @Override
                protected void onLayout(boolean changed, int l, int t, int r, int b) {
                    final int side = art.getMeasuredWidth();
                    final int x = ((r - l) - side) / 2;
                    art.layout(x, 0, x + side, side);
                }
            };
            art.setElevation(dp(14));
            artWrap.setClipChildren(false);
            artWrap.addView(art);
            artWrap.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.setClipChildren(false);
            root.addView(artWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 18));

            final TextView titleTv = new TextView(context);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
            titleTv.setTypeface(IosFonts.semibold());
            titleTv.setTextColor(textPrimary());
            titleTv.setGravity(Gravity.CENTER);
            titleTv.setMaxLines(2);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            titleTv.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(titleTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 2));

            final TextView artistTv = new TextView(context);
            artistTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
            artistTv.setTypeface(IosFonts.regular());
            artistTv.setTextColor(accentColor());
            artistTv.setGravity(Gravity.CENTER);
            artistTv.setSingleLine(true);
            artistTv.setEllipsize(TextUtils.TruncateAt.END);
            org.telegram.ui.ios.IosMarquee.enableOnce(artistTv);
            artistTv.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(artistTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 4));

            final TextView metaTv = new TextView(context);
            metaTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            metaTv.setTypeface(IosFonts.medium());
            metaTv.setTextColor(textSecondary());
            metaTv.setGravity(Gravity.CENTER);
            metaTv.setSingleLine(true);
            metaTv.setEllipsize(TextUtils.TruncateAt.END);
            metaTv.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(metaTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 14));

            final LinearLayout actions = new LinearLayout(context);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(dp(16), 0, dp(16), dp(12));
            actions.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            final FrameLayout descSlot = new FrameLayout(context);
            descSlot.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(descSlot, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

            final LinearLayout body = new LinearLayout(context);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            scroll.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            frame.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            final org.telegram.utils.glass.BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
            miniPlayer = org.telegram.ui.iosgram.IosgramMyMusicActivity.FloatingMiniPlayer.attach(
                this, frame, sg != null ? sg.factory : null, this::applyInsets);
            applyInsets();

            final Runnable[] reload = new Runnable[1];
            final Utilities.Callback<IosgramMusicProviders.AlbumFetchResult>[] render = new Utilities.Callback[1];

            final Runnable bindHeader = () -> {
                final IosgramMusicAlbum al = current;
                if (!TextUtils.isEmpty(al.coverUrl)) {
                    art.setImage(al.coverUrl, "540_540", null);
                }
                titleTv.setText(cleanText(al.title));
                final String artist = cleanText(al.artist);
                artistTv.setText(artist);
                artistTv.setVisibility(TextUtils.isEmpty(artist) ? View.GONE : View.VISIBLE);
                if (!TextUtils.isEmpty(al.artistId)) {
                    artistTv.setOnClickListener(v -> showArtist(this, account,
                        new IosgramMusicArtist(al.providerId, al.artistId, artist, "", null, "")));
                } else {
                    artistTv.setOnClickListener(null);
                }
                final StringBuilder ms = new StringBuilder();
                ms.append(al.isPlaylist()
                    ? LocaleController.getString(R.string.IosMusicPlaylistKind)
                    : LocaleController.getString(R.string.IosMusicAlbumKind));
                final String year = cleanText(al.year);
                if (!TextUtils.isEmpty(year)) ms.append(", ").append(year);
                final String provName = IosgramMusicProviders.displayNameFor(al.providerId);
                if (!TextUtils.isEmpty(provName)) ms.append(", ").append(provName);
                metaTv.setText(ms.toString().toUpperCase(Locale.getDefault()));

                descSlot.removeAllViews();
                final String desc = cleanText(al.description);
                if (!TextUtils.isEmpty(desc)) {
                    descSlot.addView(makeExpandableDescription(context, desc),
                        LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                }
            };

            render[0] = res -> {
                if (destroyed) return;
                loadingMore = false;
                if (res != null && res.album != null) current = res.album;
                final IosgramMusicAlbum al = current;
                bindHeader.run();

                actions.removeAllViews();
                final boolean hasTracks = !al.tracks.isEmpty();
                if (hasTracks) {
                    actions.setVisibility(View.VISIBLE);
                    actions.addView(makeAppleActionButton(context, IosgramMusicGlyph.PLAY,
                        IosgramConfig.t("Слушать", "Play"),
                        () -> playNativeTracks(this, account, al.tracks, 0, false)),
                        LayoutHelper.createLinear(0, 48, 1f, 0, 0, 10, 0));
                    actions.addView(makeAppleActionButton(context, IosgramMusicGlyph.SHUFFLE,
                        LocaleController.getString(R.string.IosMusicShufflePlay),
                        () -> playNativeTracks(this, account, al.tracks, 0, true)),
                        LayoutHelper.createLinear(0, 48, 1f));
                } else {
                    actions.setVisibility(View.GONE);
                }

                body.removeAllViews();
                if (hasTracks) {
                    final boolean isPl = al.isPlaylist();
                    body.addView(makeHairline(context, isPl ? 72 : 52));
                    for (int i = 0; i < al.tracks.size(); i++) {
                        final int idx = i;
                        final IosgramMusicTrack tr = al.tracks.get(i);
                        final int num = tr.trackNum > 0 ? tr.trackNum : (i + 1);
                        final boolean showSub = isPl || (!TextUtils.isEmpty(tr.artist) && !tr.artist.equalsIgnoreCase(al.artist));
                        body.addView(makeTrackRow(context, num, isPl, tr, showSub, true,
                            () -> playNativeTracks(this, account, al.tracks, idx, null)),
                            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                    }
                    if (al.hasMoreTracks && !TextUtils.isEmpty(al.nextCursor)) {
                        final TextView moreBtn = new TextView(context);
                        moreBtn.setText(LocaleController.getString(R.string.IosMusicLoadMore));
                        moreBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                        moreBtn.setTypeface(IosFonts.medium());
                        moreBtn.setTextColor(accentColor());
                        moreBtn.setGravity(Gravity.CENTER);
                        moreBtn.setBackground(roundedRect(buttonFill(), 12));
                        moreBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
                        moreBtn.setOnClickListener(v -> {
                            if (loadingMore) return;
                            loadingMore = true;
                            moreBtn.setText(LocaleController.getString(R.string.IosMusicLoadingMore));
                            IosgramMusicProviders.fetchAlbumDetailedAsync(al, true, render[0]);
                        });
                        body.addView(moreBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 16, 16, 4));
                    }

                    final int totalCount = Math.max(al.trackCount, al.tracks.size());
                    final StringBuilder footer = new StringBuilder();
                    footer.append(formatTrackCount(totalCount));
                    final String durTotal = formatTotalDuration(al.tracks);
                    if (!durTotal.isEmpty()) footer.append(", ").append(durTotal);
                    final TextView footTv = new TextView(context);
                    footTv.setText(footer);
                    footTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                    footTv.setTypeface(IosFonts.regular());
                    footTv.setTextColor(textSecondary());
                    footTv.setPadding(dp(16), dp(14), dp(16), dp(8));
                    body.addView(footTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                } else {
                    final IosgramMusicProvider.ErrorKind kind = res != null ? res.errorKind : IosgramMusicProvider.ErrorKind.NONE;
                    final String err = res != null && !TextUtils.isEmpty(res.errorMessage)
                        ? res.errorMessage
                        : IosgramConfig.t("Список треков пуст", "Tracklist is empty");
                    body.addView(makeErrorBlock(context, this, al.providerId, kind, err, reload[0]),
                        LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 12, 16, 12));
                }
            };

            reload[0] = () -> {
                if (destroyed) return;
                bindHeader.run();
                if (current.tracks.isEmpty()) {
                    body.removeAllViews();
                    final FrameLayout spin = new FrameLayout(context);
                    spin.setPadding(0, dp(36), 0, dp(36));
                    spin.addView(new ProgressBar(context), LayoutHelper.createFrame(28, 28, Gravity.CENTER));
                    body.addView(spin, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                }
                IosgramMusicProviders.fetchAlbumDetailedAsync(current, false, render[0]);
            };

            reload[0].run();
            return fragmentView;
        }
    }

    /** Full-screen pure-black Artist fragment matching the same Apple Music design language. */
    private static final class RemoteArtistFragment extends BaseFragment {
        private final int account;
        private IosgramMusicArtist current;
        private boolean destroyed;
        private SectionsScrollView scroll;
        private LinearLayout root;
        private int lastTopInset;
        private int lastBottomInset;

        RemoteArtistFragment(int account, IosgramMusicArtist stub) {
            this.account = account;
            this.current = stub;
        }

        @Override
        protected boolean useSimpleActionBar() {
            return true;
        }

        @Override
        protected SectionsScrollView getScrollViewForSimpleGlass() {
            return scroll;
        }

        @Override
        public boolean isSupportEdgeToEdge() {
            return true;
        }

        @Override
        protected int getSimpleGlassBackgroundColor() {
            return pageBg();
        }

        @Override
        public boolean isLightStatusBar() {
            return !isDark();
        }

        @Override
        public void onFragmentDestroy() {
            destroyed = true;
            super.onFragmentDestroy();
        }

        @Override
        public void onInsets(int left, int top, int right, int bottom) {
            lastTopInset = top;
            lastBottomInset = bottom;
            super.onInsets(left, top, right, bottom);
            applyInsets();
        }

        private org.telegram.ui.iosgram.IosgramMyMusicActivity.FloatingMiniPlayer miniPlayer;

        private void applyInsets() {
            if (miniPlayer != null) miniPlayer.applyBottomInset(lastBottomInset);
            final int extra = (miniPlayer != null && miniPlayer.isPlayerVisible()) ? dp(78) : 0;
            if (root != null) {
                root.setPadding(0, lastTopInset + ActionBar.getCurrentActionBarHeight() + dp(8), 0, lastBottomInset + dp(36) + extra);
            }
        }

        @Override
        public void onResume() {
            super.onResume();
            if (miniPlayer != null) miniPlayer.update();
        }

        private void addReleaseShelf(Context ctx, LinearLayout body, String heading, List<IosgramMusicAlbum> list) {
            if (list == null || list.isEmpty()) return;
            final TextView hdr = new TextView(ctx);
            hdr.setText(heading);
            hdr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
            hdr.setTypeface(IosFonts.bold());
            hdr.setTextColor(textPrimary());
            hdr.setPadding(dp(16), dp(22), dp(16), dp(10));
            body.addView(hdr, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            final HorizontalScrollView hScroll = new HorizontalScrollView(ctx);
            hScroll.setHorizontalScrollBarEnabled(false);
            hScroll.setClipToPadding(false);
            hScroll.setPadding(dp(16), 0, dp(16), dp(4));

            final LinearLayout shelf = new LinearLayout(ctx);
            shelf.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < list.size(); i++) {
                final IosgramMusicAlbum al = list.get(i);
                final LinearLayout card = new LinearLayout(ctx);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setOnClickListener(v -> showAlbumOrPlaylist(this, account, al));

                final BackupImageView cov = makeArtwork(ctx, al.coverUrl, 300, 12, false);
                card.addView(cov, LayoutHelper.createLinear(144, 144, 0, 0, 0, 7));

                final TextView at = new TextView(ctx);
                at.setText(cleanText(al.title));
                at.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                at.setTypeface(IosFonts.medium());
                at.setTextColor(textPrimary());
                at.setSingleLine(true);
                at.setEllipsize(TextUtils.TruncateAt.END);
                org.telegram.ui.ios.IosMarquee.enableOnce(at);
                card.addView(at, LayoutHelper.createLinear(144, LayoutHelper.WRAP_CONTENT));

                final StringBuilder asb = new StringBuilder();
                final String year = cleanText(al.year);
                if (!TextUtils.isEmpty(year)) {
                    asb.append(year);
                } else {
                    asb.append(al.isPlaylist()
                        ? LocaleController.getString(R.string.IosMusicPlaylistKind)
                        : LocaleController.getString(R.string.IosMusicAlbumKind));
                    if (al.trackCount > 0) asb.append(", ").append(formatTrackCount(al.trackCount));
                }
                final TextView as = new TextView(ctx);
                as.setText(asb);
                as.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                as.setTypeface(IosFonts.regular());
                as.setTextColor(textSecondary());
                as.setSingleLine(true);
                as.setEllipsize(TextUtils.TruncateAt.END);
                card.addView(as, LayoutHelper.createLinear(144, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));

                shelf.addView(card, LayoutHelper.createLinear(144, LayoutHelper.WRAP_CONTENT, 0, 0, i < list.size() - 1 ? 12 : 0, 0));
            }
            hScroll.addView(shelf, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            body.addView(hScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        @Override
        public View createView(Context context) {
            setHasOwnBackground(true);
            simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
            simpleActionBar.setTitle("");
            simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) finishFragment();
                }
            });

            final FrameLayout frame = new FrameLayout(context);
            frame.setBackgroundColor(pageBg());
            fragmentView = frame;

            root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setGravity(Gravity.CENTER_HORIZONTAL);
            root.setClipChildren(false);

            scroll = new SectionsScrollView(context, root, getResourceProvider(), false);
            scroll.setDrawBackground(false);
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(false);
            applyInsets();

            final BackupImageView avatar = makeArtwork(context, current.avatarUrl, 360, 90, true);
            avatar.setElevation(dp(12));
            avatar.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(avatar, LayoutHelper.createLinear(168, 168, Gravity.CENTER_HORIZONTAL, 0, 6, 0, 16));

            final TextView nameTv = new TextView(context);
            nameTv.setText(cleanText(current.name));
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
            nameTv.setTypeface(IosFonts.bold());
            nameTv.setTextColor(textPrimary());
            nameTv.setGravity(Gravity.CENTER);
            nameTv.setMaxLines(2);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            nameTv.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(nameTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 4));

            final TextView subTv = new TextView(context);
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            subTv.setTypeface(IosFonts.regular());
            subTv.setTextColor(textSecondary());
            subTv.setGravity(Gravity.CENTER);
            subTv.setSingleLine(true);
            subTv.setEllipsize(TextUtils.TruncateAt.END);
            subTv.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(subTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 14));

            final LinearLayout actions = new LinearLayout(context);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(dp(16), 0, dp(16), dp(8));
            actions.setVisibility(View.GONE);
            actions.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            final FrameLayout descSlot = new FrameLayout(context);
            descSlot.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(descSlot, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            final LinearLayout body = new LinearLayout(context);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setTag(RecyclerListView.TAG_NOT_SECTION);
            root.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            scroll.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            frame.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            final org.telegram.utils.glass.BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
            miniPlayer = org.telegram.ui.iosgram.IosgramMyMusicActivity.FloatingMiniPlayer.attach(
                this, frame, sg != null ? sg.factory : null, this::applyInsets);
            applyInsets();

            final Runnable[] load = new Runnable[1];
            load[0] = () -> {
                if (destroyed) return;
                body.removeAllViews();
                final FrameLayout spin = new FrameLayout(context);
                spin.setPadding(0, dp(36), 0, dp(36));
                spin.addView(new ProgressBar(context), LayoutHelper.createFrame(28, 28, Gravity.CENTER));
                body.addView(spin, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                IosgramMusicProviders.fetchArtistDetailedAsync(current, res -> {
                    if (destroyed) return;
                    if (res != null && res.artist != null) current = res.artist;
                    final IosgramMusicArtist ar = current;
                    if (!TextUtils.isEmpty(ar.avatarUrl)) {
                        loadArtworkUrl(avatar, ar.avatarUrl, 360);
                    } else if (!ar.albums.isEmpty() && !TextUtils.isEmpty(ar.albums.get(0).coverUrl)) {
                        loadArtworkUrl(avatar, ar.albums.get(0).coverUrl, 360);
                    } else if (!ar.topTracks.isEmpty() && !TextUtils.isEmpty(ar.topTracks.get(0).coverUrl)) {
                        loadArtworkUrl(avatar, ar.topTracks.get(0).coverUrl, 360);
                    }
                    nameTv.setText(cleanText(ar.name));
                    final StringBuilder sb = new StringBuilder();
                    final String cleanSub = cleanText(ar.subtitle);
                    if (!TextUtils.isEmpty(cleanSub)) sb.append(cleanSub);
                    final String prov = IosgramMusicProviders.displayNameFor(ar.providerId);
                    if (!TextUtils.isEmpty(prov)) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(prov);
                    }
                    subTv.setText(sb);
                    subTv.setVisibility(sb.length() > 0 ? View.VISIBLE : View.GONE);

                    descSlot.removeAllViews();
                    final String desc = cleanText(ar.description);
                    if (!TextUtils.isEmpty(desc)) {
                        descSlot.addView(makeExpandableDescription(context, desc),
                            LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                    }

                    actions.removeAllViews();
                    if (!ar.topTracks.isEmpty()) {
                        actions.setVisibility(View.VISIBLE);
                        actions.addView(makeAppleActionButton(context, IosgramMusicGlyph.PLAY,
                            IosgramConfig.t("Слушать", "Play"),
                            () -> playNativeTracks(this, account, ar.topTracks, 0, false)),
                            LayoutHelper.createLinear(0, 48, 1f, 0, 0, 10, 0));
                        actions.addView(makeAppleActionButton(context, IosgramMusicGlyph.SHUFFLE,
                            LocaleController.getString(R.string.IosMusicShufflePlay),
                            () -> playNativeTracks(this, account, ar.topTracks, 0, true)),
                            LayoutHelper.createLinear(0, 48, 1f));
                    } else {
                        actions.setVisibility(View.GONE);
                    }

                    body.removeAllViews();
                    if (!ar.topTracks.isEmpty()) {
                        final TextView hdr = new TextView(context);
                        hdr.setText(IosgramConfig.t("Популярные треки", "Top Tracks"));
                        hdr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
                        hdr.setTypeface(IosFonts.bold());
                        hdr.setTextColor(textPrimary());
                        hdr.setPadding(dp(16), dp(14), dp(16), dp(8));
                        body.addView(hdr, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                        body.addView(makeHairline(context, 72));
                        for (int i = 0; i < ar.topTracks.size(); i++) {
                            final int idx = i;
                            final IosgramMusicTrack tr = ar.topTracks.get(i);
                            body.addView(makeTrackRow(context, i + 1, true, tr, true, true,
                                () -> playNativeTracks(this, account, ar.topTracks, idx, null)),
                                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                        }
                    }

                    addReleaseShelf(context, body, IosgramConfig.t("Альбомы", "Albums"), ar.albums);
                    addReleaseShelf(context, body, IosgramConfig.t("Синглы и EP", "Singles & EP"), ar.singles);

                    if (ar.topTracks.isEmpty() && ar.albums.isEmpty() && ar.singles.isEmpty()) {
                        final IosgramMusicProvider.ErrorKind kind = res != null ? res.errorKind : IosgramMusicProvider.ErrorKind.NONE;
                        final String err = res != null && !TextUtils.isEmpty(res.errorMessage)
                            ? res.errorMessage
                            : LocaleController.getString(R.string.IosMusicArtistEmpty);
                        body.addView(makeErrorBlock(context, this, ar.providerId, kind, err, load[0]),
                            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 12, 16, 12));
                    }
                });
            };

            load[0].run();
            return fragmentView;
        }
    }

    /** Shared encrypted Keystore token entry dialog for both Sources settings and inline search error cards. */
    public static void showTokenDialog(BaseFragment parent, IosgramMusicProvider provider, Runnable onSaved) {
        if (parent == null || parent.getParentActivity() == null || provider == null || !provider.supportsAuth()) return;
        final Context ctx = parent.getParentActivity();
        final Theme.ResourcesProvider rp = parent.getResourceProvider();
        final boolean alreadySet = IosgramMusicProviders.hasToken(provider.id());
        final EditTextBoldCursor edit = new EditTextBoldCursor(ctx);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setHint(alreadySet
            ? IosgramConfig.t("Сохранён в Keystore — введите новый для замены", "Saved in Keystore — enter new to replace")
            : (provider.requiresToken() ? "access_token / OAuth…" : IosgramConfig.t("Необязательно", "Optional")));
        edit.setSingleLine(true);
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, rp));

        final FrameLayout wrap = new FrameLayout(ctx);
        wrap.setPadding(dp(20), dp(12), dp(20), dp(4));
        wrap.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final String authErr = IosgramMusicProviders.getLastAuthError(provider.id());
        String msg = provider.tokenHint(IosgramConfig.isRussian());
        if (!TextUtils.isEmpty(authErr)) {
            msg = msg + "\n\n" + IosgramConfig.t("Последняя ошибка: ", "Last error: ") + authErr;
        }

        final AlertDialog.Builder b = new AlertDialog.Builder(ctx, rp);
        b.setTitle(provider.displayName());
        b.setMessage(msg);
        b.setView(wrap);
        b.setPositiveButton(IosgramConfig.t("Сохранить", "Save"), (d, w) -> {
            AndroidUtilities.hideKeyboard(edit);
            final String entered = edit.getText() != null ? edit.getText().toString().trim() : "";
            if (entered.isEmpty() && alreadySet) return;
            final boolean ok = IosgramMusicProviders.setToken(provider.id(), entered);
            if (!ok && !entered.isEmpty()) {
                BulletinFactory.of(parent).createErrorBulletin(
                    IosgramConfig.t("Ошибка шифрования в Android Keystore", "Android Keystore encryption error")).show();
                return;
            }
            if (onSaved != null) onSaved.run();
        });
        if (alreadySet) {
            b.setNeutralButton(IosgramConfig.t("Очистить", "Clear"), (d, w) -> {
                IosgramMusicProviders.setToken(provider.id(), "");
                if (onSaved != null) onSaved.run();
            });
        }
        b.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        parent.showDialog(b.create());
    }
}
