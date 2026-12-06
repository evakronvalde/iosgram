package org.telegram.ui.iosgram.music;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Color;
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
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramMusicLibrary;
import org.telegram.ui.iosgram.IosgramMusicSourcesActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Interactive iOS-styled bottom sheets for remote music catalog items:
 * <ul>
 *   <li>Album &amp; Playlist sheets with cover art, metadata, Play All / Shuffle / Save actions,
 *       numbered tracklists with honest {@code 30s} preview badges, pagination, and typed error/retry states;</li>
 *   <li>Artist page sheets with circular avatar, top tracks, albums/releases drill-down, and error/retry states;</li>
 *   <li>Shared Keystore-backed provider token dialog accessible directly from inline search error cards.</li>
 * </ul>
 */
public final class IosgramMusicCatalogSheets {

    private IosgramMusicCatalogSheets() {
    }

    private static int accentColor() {
        return IosColors.accent();
    }

    private static int bgColor(Theme.ResourcesProvider rp) {
        return Theme.getColor(Theme.key_dialogBackground, rp);
    }

    private static int cardColor(Theme.ResourcesProvider rp) {
        final int bg = bgColor(rp);
        final int gray = Theme.getColor(Theme.key_windowBackgroundGray, rp);
        if (Theme.isCurrentThemeDark()) {
            return androidx.core.graphics.ColorUtils.blendARGB(bg, 0xFFFFFFFF, 0.08f);
        }
        return androidx.core.graphics.ColorUtils.blendARGB(bg, gray, 0.72f);
    }

    private static int textPrimary(Theme.ResourcesProvider rp) {
        return Theme.getColor(Theme.key_dialogTextBlack, rp);
    }

    private static int textSecondary(Theme.ResourcesProvider rp) {
        return Theme.getColor(Theme.key_dialogTextGray3, rp);
    }

    private static GradientDrawable pillDrawable(int color, float radiusDp) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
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
        MediaController.getInstance().setPlaylist(playlist, target, 0, false, null);
    }

    private static BackupImageView makeArtwork(Context ctx, String url, int sizeDp, float radiusDp, boolean round) {
        final BackupImageView iv = new BackupImageView(ctx);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                final float r = round ? view.getWidth() / 2f : dp(radiusDp);
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        iv.setClipToOutline(true);
        iv.setBackgroundColor(Theme.isCurrentThemeDark() ? 0xFF3A3A3C : 0xFFE5E5EA);
        if (!TextUtils.isEmpty(url)) {
            final int px = Math.max(96, sizeDp * 2);
            iv.setImage(url, px + "_" + px, null);
        }
        return iv;
    }

    private static TextView makeActionButton(Context ctx, String label, int bg, int fg, Runnable onClick) {
        final TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        btn.setTypeface(IosFonts.semibold());
        btn.setTextColor(fg);
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setBackground(pillDrawable(bg, 12));
        btn.setPadding(dp(14), dp(10), dp(14), dp(10));
        btn.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });
        return btn;
    }

    private static View makePreviewBadge(Context ctx, int previewSec, Theme.ResourcesProvider rp) {
        final TextView badge = new TextView(ctx);
        final String label = previewSec > 0 && previewSec != 30
            ? (previewSec + " " + IosgramConfig.t("с", "s"))
            : LocaleController.getString(R.string.IosMusicPreviewShort);
        badge.setText(label);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f);
        badge.setTypeface(IosFonts.semibold());
        final boolean dark = Theme.isCurrentThemeDark();
        badge.setTextColor(dark ? 0xFFFFB340 : 0xFFC76A00);
        badge.setBackground(pillDrawable(dark ? 0x33FF9F0A : 0x22FF9500, 6));
        badge.setPadding(dp(5), dp(1.5f), dp(5), dp(1.5f));
        badge.setSingleLine(true);
        return badge;
    }

    private static View makeTrackRow(Context ctx, int number, IosgramMusicTrack tr, boolean divider, Theme.ResourcesProvider rp, Runnable onClick) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        row.setBackground(Theme.getSelectorDrawable(false));
        row.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });

        final TextView numTv = new TextView(ctx);
        numTv.setText(String.valueOf(number));
        numTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        numTv.setTypeface(IosFonts.regular());
        numTv.setTextColor(textSecondary(rp));
        numTv.setGravity(Gravity.CENTER);
        row.addView(numTv, LayoutHelper.createLinear(28, LayoutHelper.WRAP_CONTENT, 0, 0, 10, 0));

        final LinearLayout mid = new LinearLayout(ctx);
        mid.setOrientation(LinearLayout.VERTICAL);

        final TextView titleTv = new TextView(ctx);
        titleTv.setText(tr.title);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        titleTv.setTypeface(IosFonts.medium());
        titleTv.setTextColor(textPrimary(rp));
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        org.telegram.ui.ios.IosMarquee.enableOnce(titleTv);
        mid.addView(titleTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (!TextUtils.isEmpty(tr.artist)) {
            final TextView subTv = new TextView(ctx);
            subTv.setText(tr.artist);
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subTv.setTypeface(IosFonts.regular());
            subTv.setTextColor(textSecondary(rp));
            subTv.setSingleLine(true);
            subTv.setEllipsize(TextUtils.TruncateAt.END);
            org.telegram.ui.ios.IosMarquee.enableOnce(subTv);
            mid.addView(subTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1.5f, 0, 0));
        }
        row.addView(mid, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        if (tr.isPreview) {
            row.addView(makePreviewBadge(ctx, tr.previewDurationSec, rp),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        }

        final String dur = formatDuration(tr.durationSec);
        if (!dur.isEmpty()) {
            final TextView durTv = new TextView(ctx);
            durTv.setText(dur);
            durTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            durTv.setTypeface(IosFonts.regular());
            durTv.setTextColor(textSecondary(rp));
            row.addView(durTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }

        if (!divider) return row;

        final LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final View line = new View(ctx);
        line.setBackgroundColor(Theme.isCurrentThemeDark() ? 0x1FFFFFFF : 0x14000000);
        wrap.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 54, 0, 16, 0));
        return wrap;
    }

    private static TextView makeGlassPillButton(Context ctx, String label, boolean primary, Theme.ResourcesProvider rp, Runnable onClick) {
        final boolean dark = Theme.isCurrentThemeDark();
        final TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        tv.setTypeface(IosFonts.semibold());
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setTextColor(primary ? (dark ? Color.WHITE : accentColor()) : textPrimary(rp));
        tv.setBackground(org.telegram.ui.ios.IosLiquidPillDrawable.actionCapsule(primary, dark));
        tv.setPadding(dp(18), dp(11), dp(18), dp(11));
        if (onClick != null) {
            tv.setOnClickListener(v -> onClick.run());
        }
        return tv;
    }

    private static View makeErrorBlock(Context ctx, BaseFragment parent, String providerId,
                                       IosgramMusicProvider.ErrorKind kind, String message,
                                       Theme.ResourcesProvider rp, Runnable onRetry, Runnable onDismiss) {
        final boolean dark = Theme.isCurrentThemeDark();
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(new org.telegram.ui.ios.IosLiquidPillDrawable(false, dark, 0, 24));
        box.setPadding(dp(22), dp(24), dp(22), dp(22));

        final boolean isAuth = kind == IosgramMusicProvider.ErrorKind.AUTH_REQUIRED || kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED;
        final boolean isOffline = kind == IosgramMusicProvider.ErrorKind.OFFLINE;
        final boolean isNet = kind == IosgramMusicProvider.ErrorKind.NETWORK_RESET || kind == IosgramMusicProvider.ErrorKind.PROXY_BLOCKED || kind == IosgramMusicProvider.ErrorKind.TIMEOUT;
        final int glyphRes = isAuth ? R.drawable.ios_item_list_icons_key
            : (isOffline || isNet ? R.drawable.ios_item_list_icons_proxy : R.drawable.ios_chat_list_search_music);
        final int tint = isAuth ? 0xFFFF9F0A : (isNet ? accentColor() : 0xFF8E8E93);

        final FrameLayout badge = new FrameLayout(ctx);
        badge.setBackground(new org.telegram.ui.ios.IosLiquidPillDrawable(true, dark, tint, 26));
        final android.widget.ImageView iv = new android.widget.ImageView(ctx);
        iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        iv.setImageResource(glyphRes);
        iv.setColorFilter(dark ? Color.WHITE : tint, android.graphics.PorterDuff.Mode.SRC_IN);
        badge.addView(iv, LayoutHelper.createFrame(24, 24, Gravity.CENTER));
        box.addView(badge, LayoutHelper.createLinear(50, 50, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 12));

        final String provName = IosgramMusicProviders.displayNameFor(providerId);
        final TextView title = new TextView(ctx);
        title.setText(isAuth ? IosgramConfig.t("Нужна авторизация", "Sign In Required")
            : isOffline ? IosgramConfig.t("Нет подключения", "No Connection")
            : isNet ? (provName + " " + IosgramConfig.t("не отвечает", "Unavailable"))
            : IosgramConfig.t("Список пуст", "Nothing Here"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.5f);
        title.setTypeface(IosFonts.semibold());
        title.setTextColor(textPrimary(rp));
        title.setGravity(Gravity.CENTER);
        box.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 5));

        final TextView msg = new TextView(ctx);
        msg.setText(!TextUtils.isEmpty(message) ? message : LocaleController.getString(R.string.IosMusicTracklistEmpty));
        msg.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        msg.setTypeface(IosFonts.regular());
        msg.setTextColor(textSecondary(rp));
        msg.setGravity(Gravity.CENTER);
        msg.setLineSpacing(dp(2.5f), 1f);
        box.addView(msg, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

        final LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER);
        if (onRetry != null) {
            btns.addView(makeGlassPillButton(ctx, LocaleController.getString(R.string.IosMusicRetry), true, rp, onRetry),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 5, 0, 5, 0));
        }
        final IosgramMusicProvider prov = IosgramMusicProviders.get(providerId);
        if (isAuth && prov != null && prov.supportsAuth() && parent != null) {
            btns.addView(makeGlassPillButton(ctx, LocaleController.getString(R.string.IosMusicConfigureToken), false, rp,
                () -> showTokenDialog(parent, prov, onRetry)),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 5, 0, 5, 0));
        } else if (isNet && parent != null) {
            btns.addView(makeGlassPillButton(ctx, LocaleController.getString(R.string.IosMusicOpenSources), false, rp, () -> {
                    if (onDismiss != null) onDismiss.run();
                    parent.presentFragment(new IosgramMusicSourcesActivity(onRetry));
                }),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 5, 0, 5, 0));
        }
        if (btns.getChildCount() > 0) {
            box.addView(btns, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        return box;
    }

    /** Shows an Apple Music / iOS 26 styled bottom sheet for a remote album or playlist. */
    public static void showAlbumOrPlaylist(BaseFragment parent, int account, IosgramMusicAlbum stub) {
        if (parent == null || parent.getParentActivity() == null || stub == null) return;
        final Context ctx = parent.getParentActivity();
        final Theme.ResourcesProvider rp = parent.getResourceProvider();
        final boolean dark = Theme.isCurrentThemeDark();

        final BottomSheet.Builder builder = new BottomSheet.Builder(ctx, false, rp);
        builder.setApplyBottomPadding(false);

        final ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);

        final LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, dp(10), 0, dp(28));

        // Grabber handle
        final View handle = new View(ctx);
        handle.setBackground(pillDrawable(dark ? 0x44FFFFFF : 0x2E000000, 3));
        root.addView(handle, LayoutHelper.createLinear(36, 5, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 18));

        // Centered editorial hero artwork + shadow frame
        final FrameLayout artWrap = new FrameLayout(ctx);
        artWrap.setElevation(dp(12));
        artWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(18));
            }
        });
        artWrap.setClipToOutline(true);
        final BackupImageView art = makeArtwork(ctx, stub.coverUrl, 178, 18, false);
        artWrap.addView(art, LayoutHelper.createFrame(178, 178));
        root.addView(artWrap, LayoutHelper.createLinear(178, 178, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        // Centered metadata stack
        final LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.CENTER_HORIZONTAL);
        meta.setPadding(dp(22), 0, dp(22), dp(14));

        final TextView kindTv = new TextView(ctx);
        kindTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        kindTv.setTypeface(IosFonts.semibold());
        kindTv.setTextColor(dark ? 0xD9FFFFFF : accentColor());
        kindTv.setBackground(new org.telegram.ui.ios.IosLiquidPillDrawable(false, dark, accentColor(), -1));
        kindTv.setPadding(dp(11), dp(4), dp(11), dp(4));
        meta.addView(kindTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));

        final TextView titleTv = new TextView(ctx);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
        titleTv.setTypeface(IosFonts.bold());
        titleTv.setTextColor(textPrimary(rp));
        titleTv.setGravity(Gravity.CENTER);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(titleTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 3));

        final TextView artistTv = new TextView(ctx);
        artistTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        artistTv.setTypeface(IosFonts.medium());
        artistTv.setTextColor(accentColor());
        artistTv.setGravity(Gravity.CENTER);
        artistTv.setSingleLine(true);
        artistTv.setEllipsize(TextUtils.TruncateAt.END);
        org.telegram.ui.ios.IosMarquee.enableOnce(artistTv);
        meta.addView(artistTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        final TextView statsTv = new TextView(ctx);
        statsTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        statsTv.setTypeface(IosFonts.regular());
        statsTv.setTextColor(textSecondary(rp));
        statsTv.setGravity(Gravity.CENTER);
        meta.addView(statsTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        root.addView(meta, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TextView descTv = new TextView(ctx);
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        descTv.setTypeface(IosFonts.regular());
        descTv.setTextColor(textSecondary(rp));
        descTv.setGravity(Gravity.CENTER);
        descTv.setLineSpacing(dp(2), 1f);
        descTv.setMaxLines(3);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        descTv.setPadding(dp(16), 0, dp(16), dp(12));
        descTv.setVisibility(View.GONE);
        root.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Action bar
        final LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(dp(16), 0, dp(16), dp(14));
        root.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Dynamic body container (loading / tracks / pagination / error)
        final LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        scroll.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, insets) -> {
            final int navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            root.setPadding(0, dp(10), 0, dp(24) + navBottom);
            return insets;
        });

        builder.setCustomView(scroll);
        final BottomSheet sheet = builder.create();
        sheet.setBackgroundColor(bgColor(rp));
        final boolean[] dismissed = {false};
        final boolean[] loadingMore = {false};
        sheet.setOnDismissListener(d -> dismissed[0] = true);

        final IosgramMusicAlbum[] current = {stub};
        final Runnable[] loadInitial = new Runnable[1];
        final Runnable[] renderHeader = {() -> {
            final IosgramMusicAlbum al = current[0];
            final String kindStr = al.isPlaylist()
                ? LocaleController.getString(R.string.IosMusicPlaylistKind)
                : LocaleController.getString(R.string.IosMusicAlbumKind);
            final StringBuilder kb = new StringBuilder(kindStr).append(", ").append(IosgramMusicProviders.displayNameFor(al.providerId));
            if (!TextUtils.isEmpty(al.year)) kb.append(", ").append(al.year);
            kindTv.setText(kb);
            titleTv.setText(!TextUtils.isEmpty(al.title) ? al.title : kindStr);
            artistTv.setText(al.artist);
            artistTv.setVisibility(TextUtils.isEmpty(al.artist) ? View.GONE : View.VISIBLE);
            if (!TextUtils.isEmpty(al.coverUrl)) {
                art.setImage(al.coverUrl, "360_360", null);
            }
            final int count = al.tracks.isEmpty() ? al.trackCount : Math.max(al.trackCount, al.tracks.size());
            final String durStr = formatTotalDuration(al.tracks);
            final StringBuilder sb = new StringBuilder();
            if (count > 0) sb.append(count).append(' ').append(IosgramConfig.t("треков", "tracks"));
            if (!durStr.isEmpty()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(durStr);
            }
            statsTv.setText(sb);
            statsTv.setVisibility(sb.length() > 0 ? View.VISIBLE : View.GONE);
            if (!TextUtils.isEmpty(al.description)) {
                descTv.setText(al.description);
                descTv.setVisibility(View.VISIBLE);
            } else {
                descTv.setVisibility(View.GONE);
            }
        }};

        final Utilities.Callback<IosgramMusicProviders.AlbumFetchResult>[] renderBody = new Utilities.Callback[1];
        renderBody[0] = res -> {
            if (dismissed[0]) return;
            loadingMore[0] = false;
            if (res != null && res.album != null) current[0] = res.album;
            final IosgramMusicAlbum al = current[0];
            renderHeader[0].run();

            actions.removeAllViews();
            final boolean hasTracks = !al.tracks.isEmpty();
            actions.setVisibility(hasTracks ? View.VISIBLE : View.GONE);
            if (hasTracks) {
                actions.addView(makeGlassPillButton(ctx, "▶  " + LocaleController.getString(R.string.IosMusicFullPlay), true, rp, () -> {
                        playNativeTracks(parent, account, al.tracks, 0, false);
                        sheet.dismiss();
                    }), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.15f, 0, 0, 8, 0));
                actions.addView(makeGlassPillButton(ctx, LocaleController.getString(R.string.IosMusicShufflePlay), false, rp, () -> {
                        playNativeTracks(parent, account, al.tracks, 0, true);
                        sheet.dismiss();
                    }), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));
                actions.addView(makeGlassPillButton(ctx, "+", false, rp, () -> {
                        IosgramMusicProviders.saveTracksToLibrary(al.tracks);
                        if (al.tracks.size() > 1) {
                            final IosgramMusicLibrary lib = IosgramMusicLibrary.get(account);
                            final IosgramMusicLibrary.Playlist pl = lib.createPlaylist(
                                !TextUtils.isEmpty(al.title) ? al.title : IosgramConfig.t("Плейлист", "Playlist"));
                            final long uid = UserConfig.getInstance(account).getClientUserId();
                            for (IosgramMusicTrack tr : al.tracks) {
                                lib.addToPlaylist(pl, new MessageObject(account, tr.buildSyntheticMessage(uid), false, false));
                            }
                        }
                        sheet.dismiss();
                        BulletinFactory.of(parent).createSimpleBulletin(R.raw.ic_download,
                            LocaleController.formatString(R.string.IosMusicSavedTracksCount, al.tracks.size())).show();
                    }), LayoutHelper.createLinear(44, LayoutHelper.WRAP_CONTENT));
            }

            body.removeAllViews();
            if (hasTracks) {
                final LinearLayout trackCard = new LinearLayout(ctx);
                trackCard.setOrientation(LinearLayout.VERTICAL);
                trackCard.setBackground(pillDrawable(cardColor(rp), 20));
                trackCard.setClipToOutline(true);
                trackCard.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(20));
                    }
                });
                for (int i = 0; i < al.tracks.size(); i++) {
                    final int idx = i;
                    final IosgramMusicTrack tr = al.tracks.get(i);
                    final int num = tr.trackNum > 0 ? tr.trackNum : (i + 1);
                    trackCard.addView(makeTrackRow(ctx, num, tr, i < al.tracks.size() - 1, rp, () -> {
                        playNativeTracks(parent, account, al.tracks, idx, null);
                        sheet.dismiss();
                    }), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                }
                body.addView(trackCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 4, 16, 0));
                if (al.hasMoreTracks && !TextUtils.isEmpty(al.nextCursor)) {
                    final TextView moreBtn = makeGlassPillButton(ctx,
                        LocaleController.getString(R.string.IosMusicLoadMore), false, rp, null);
                    moreBtn.setOnClickListener(v -> {
                        if (loadingMore[0]) return;
                        loadingMore[0] = true;
                        moreBtn.setText(LocaleController.getString(R.string.IosMusicLoadingMore));
                        IosgramMusicProviders.fetchAlbumDetailedAsync(al, true, renderBody[0]);
                    });
                    body.addView(moreBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 14, 16, 4));
                }
            } else {
                final IosgramMusicProvider.ErrorKind kind = res != null ? res.errorKind : IosgramMusicProvider.ErrorKind.NONE;
                final String err = res != null && !TextUtils.isEmpty(res.errorMessage)
                    ? res.errorMessage
                    : LocaleController.getString(R.string.IosMusicTracklistEmpty);
                body.addView(makeErrorBlock(ctx, parent, al.providerId, kind, err, rp, loadInitial[0], sheet::dismiss),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 8, 16, 8));
            }
        };

        loadInitial[0] = () -> {
            if (dismissed[0]) return;
            renderHeader[0].run();
            body.removeAllViews();
            final LinearLayout loading = new LinearLayout(ctx);
            loading.setOrientation(LinearLayout.VERTICAL);
            loading.setGravity(Gravity.CENTER);
            loading.setPadding(dp(16), dp(28), dp(16), dp(28));
            loading.addView(new ProgressBar(ctx), LayoutHelper.createLinear(28, 28));
            final TextView lt = new TextView(ctx);
            lt.setText(LocaleController.getString(R.string.IosMusicLoadingTracklist));
            lt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            lt.setTextColor(textSecondary(rp));
            loading.addView(lt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
            body.addView(loading, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            IosgramMusicProviders.fetchAlbumDetailedAsync(current[0], false, renderBody[0]);
        };

        sheet.show();
        loadInitial[0].run();
    }

    /** Shows an Apple Music / iOS 26 styled bottom sheet for a remote artist/channel. */
    public static void showArtist(BaseFragment parent, int account, IosgramMusicArtist stub) {
        if (parent == null || parent.getParentActivity() == null || stub == null) return;
        final Context ctx = parent.getParentActivity();
        final Theme.ResourcesProvider rp = parent.getResourceProvider();
        final boolean dark = Theme.isCurrentThemeDark();

        final BottomSheet.Builder builder = new BottomSheet.Builder(ctx, false, rp);
        builder.setApplyBottomPadding(false);

        final ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);

        final LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, dp(10), 0, dp(28));

        final View handle = new View(ctx);
        handle.setBackground(pillDrawable(dark ? 0x44FFFFFF : 0x2E000000, 3));
        root.addView(handle, LayoutHelper.createLinear(36, 5, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 18));

        // Centered circular avatar with subtle specular ring & elevation
        final FrameLayout avatarWrap = new FrameLayout(ctx);
        avatarWrap.setElevation(dp(10));
        avatarWrap.setPadding(dp(2), dp(2), dp(2), dp(2));
        avatarWrap.setBackground(new org.telegram.ui.ios.IosLiquidPillDrawable(false, dark, 0, 62));
        final BackupImageView avatar = makeArtwork(ctx, stub.avatarUrl, 116, 58, true);
        avatarWrap.addView(avatar, LayoutHelper.createFrame(116, 116, Gravity.CENTER));
        root.addView(avatarWrap, LayoutHelper.createLinear(120, 120, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 14));

        final LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.CENTER_HORIZONTAL);
        meta.setPadding(dp(22), 0, dp(22), dp(16));

        final TextView kindTv = new TextView(ctx);
        kindTv.setText(LocaleController.getString(R.string.IosMusicArtistKind) + ", " + IosgramMusicProviders.displayNameFor(stub.providerId));
        kindTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        kindTv.setTypeface(IosFonts.semibold());
        kindTv.setTextColor(dark ? 0xD9FFFFFF : accentColor());
        kindTv.setBackground(new org.telegram.ui.ios.IosLiquidPillDrawable(false, dark, accentColor(), -1));
        kindTv.setPadding(dp(11), dp(4), dp(11), dp(4));
        meta.addView(kindTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));

        final TextView nameTv = new TextView(ctx);
        nameTv.setText(stub.name);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 23);
        nameTv.setTypeface(IosFonts.bold());
        nameTv.setTextColor(textPrimary(rp));
        nameTv.setGravity(Gravity.CENTER);
        nameTv.setMaxLines(2);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(nameTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 3));

        final TextView subTv = new TextView(ctx);
        subTv.setText(stub.subtitle);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        subTv.setTypeface(IosFonts.regular());
        subTv.setTextColor(textSecondary(rp));
        subTv.setGravity(Gravity.CENTER);
        subTv.setMaxLines(2);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        subTv.setVisibility(TextUtils.isEmpty(stub.subtitle) ? View.GONE : View.VISIBLE);
        meta.addView(subTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        root.addView(meta, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        scroll.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, insets) -> {
            final int navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            root.setPadding(0, dp(10), 0, dp(28) + navBottom);
            return insets;
        });

        builder.setCustomView(scroll);
        final BottomSheet sheet = builder.create();
        sheet.setBackgroundColor(bgColor(rp));
        final boolean[] dismissed = {false};
        sheet.setOnDismissListener(d -> dismissed[0] = true);

        final IosgramMusicArtist[] current = {stub};
        final Runnable[] load = new Runnable[1];
        load[0] = () -> {
            if (dismissed[0]) return;
            body.removeAllViews();
            final LinearLayout loading = new LinearLayout(ctx);
            loading.setOrientation(LinearLayout.VERTICAL);
            loading.setGravity(Gravity.CENTER);
            loading.setPadding(dp(16), dp(28), dp(16), dp(28));
            loading.addView(new ProgressBar(ctx), LayoutHelper.createLinear(28, 28));
            body.addView(loading, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            IosgramMusicProviders.fetchArtistDetailedAsync(current[0], res -> {
                if (dismissed[0]) return;
                if (res != null && res.artist != null) current[0] = res.artist;
                final IosgramMusicArtist ar = current[0];
                if (!TextUtils.isEmpty(ar.avatarUrl)) avatar.setImage(ar.avatarUrl, "240_240", null);
                if (!TextUtils.isEmpty(ar.name)) nameTv.setText(ar.name);
                if (!TextUtils.isEmpty(ar.subtitle)) {
                    subTv.setText(ar.subtitle);
                    subTv.setVisibility(View.VISIBLE);
                }
                body.removeAllViews();
                if (!ar.topTracks.isEmpty()) {
                    final LinearLayout ctaRow = new LinearLayout(ctx);
                    ctaRow.setOrientation(LinearLayout.HORIZONTAL);
                    ctaRow.setPadding(dp(16), 0, dp(16), dp(16));
                    ctaRow.addView(makeGlassPillButton(ctx, "▶  " + LocaleController.getString(R.string.IosMusicFullPlay), true, rp, () -> {
                        playNativeTracks(parent, account, ar.topTracks, 0, false);
                        sheet.dismiss();
                    }), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.15f, 0, 0, 8, 0));
                    ctaRow.addView(makeGlassPillButton(ctx, LocaleController.getString(R.string.IosMusicShufflePlay), false, rp, () -> {
                        playNativeTracks(parent, account, ar.topTracks, 0, true);
                        sheet.dismiss();
                    }), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
                    body.addView(ctaRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                    final TextView sh = new TextView(ctx);
                    sh.setText(LocaleController.getString(R.string.IosMusicTopTracks));
                    sh.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
                    sh.setTypeface(IosFonts.bold());
                    sh.setTextColor(textPrimary(rp));
                    sh.setPadding(dp(20), dp(2), dp(20), dp(8));
                    body.addView(sh);

                    final LinearLayout trackCard = new LinearLayout(ctx);
                    trackCard.setOrientation(LinearLayout.VERTICAL);
                    trackCard.setBackground(pillDrawable(cardColor(rp), 20));
                    trackCard.setClipToOutline(true);
                    trackCard.setOutlineProvider(new ViewOutlineProvider() {
                        @Override
                        public void getOutline(View view, Outline outline) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(20));
                        }
                    });
                    for (int i = 0; i < ar.topTracks.size(); i++) {
                        final int idx = i;
                        final IosgramMusicTrack tr = ar.topTracks.get(i);
                        trackCard.addView(makeTrackRow(ctx, i + 1, tr, i < ar.topTracks.size() - 1, rp, () -> {
                            playNativeTracks(parent, account, ar.topTracks, idx, null);
                            sheet.dismiss();
                        }), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                    }
                    body.addView(trackCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
                }
                if (!ar.albums.isEmpty()) {
                    final TextView ah = new TextView(ctx);
                    ah.setText(LocaleController.getString(R.string.IosMusicDiscography));
                    ah.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
                    ah.setTypeface(IosFonts.bold());
                    ah.setTextColor(textPrimary(rp));
                    ah.setPadding(dp(20), dp(20), dp(20), dp(10));
                    body.addView(ah);

                    final android.widget.HorizontalScrollView hScroll = new android.widget.HorizontalScrollView(ctx);
                    hScroll.setHorizontalScrollBarEnabled(false);
                    hScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
                    final LinearLayout shelf = new LinearLayout(ctx);
                    shelf.setOrientation(LinearLayout.HORIZONTAL);
                    shelf.setPadding(dp(16), dp(2), dp(16), dp(8));

                    for (int i = 0; i < ar.albums.size(); i++) {
                        final IosgramMusicAlbum al = ar.albums.get(i);
                        final LinearLayout card = new LinearLayout(ctx);
                        card.setOrientation(LinearLayout.VERTICAL);
                        card.setOnClickListener(v -> {
                            sheet.dismiss();
                            showAlbumOrPlaylist(parent, account, al);
                        });
                        final FrameLayout covWrap = new FrameLayout(ctx);
                        covWrap.setElevation(dp(4));
                        covWrap.setClipToOutline(true);
                        covWrap.setOutlineProvider(new ViewOutlineProvider() {
                            @Override
                            public void getOutline(View view, Outline outline) {
                                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
                            }
                        });
                        covWrap.addView(makeArtwork(ctx, al.coverUrl, 132, 14, false), LayoutHelper.createFrame(132, 132));
                        card.addView(covWrap, LayoutHelper.createLinear(132, 132, 0, 0, 0, 7));

                        final TextView at = new TextView(ctx);
                        at.setText(al.title);
                        at.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                        at.setTypeface(IosFonts.semibold());
                        at.setTextColor(textPrimary(rp));
                        at.setSingleLine(true);
                        at.setEllipsize(TextUtils.TruncateAt.END);
                        org.telegram.ui.ios.IosMarquee.enableOnce(at);
                        card.addView(at, LayoutHelper.createLinear(132, LayoutHelper.WRAP_CONTENT));

                        final StringBuilder asb = new StringBuilder();
                        asb.append(al.isPlaylist()
                            ? LocaleController.getString(R.string.IosMusicPlaylistKind)
                            : LocaleController.getString(R.string.IosMusicAlbumKind));
                        if (!TextUtils.isEmpty(al.year)) asb.append(", ").append(al.year);
                        else if (al.trackCount > 0) asb.append(", ").append(al.trackCount);
                        final TextView as = new TextView(ctx);
                        as.setText(asb);
                        as.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                        as.setTypeface(IosFonts.regular());
                        as.setTextColor(textSecondary(rp));
                        as.setSingleLine(true);
                        as.setEllipsize(TextUtils.TruncateAt.END);
                        card.addView(as, LayoutHelper.createLinear(132, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));

                        shelf.addView(card, LayoutHelper.createLinear(132, LayoutHelper.WRAP_CONTENT, 0, 0, i < ar.albums.size() - 1 ? 12 : 0, 0));
                    }
                    hScroll.addView(shelf, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    body.addView(hScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                }
                if (ar.topTracks.isEmpty() && ar.albums.isEmpty()) {
                    final IosgramMusicProvider.ErrorKind kind = res != null ? res.errorKind : IosgramMusicProvider.ErrorKind.NONE;
                    final String err = res != null && !TextUtils.isEmpty(res.errorMessage)
                        ? res.errorMessage
                        : LocaleController.getString(R.string.IosMusicArtistEmpty);
                    body.addView(makeErrorBlock(ctx, parent, ar.providerId, kind, err, rp, load[0], sheet::dismiss),
                        LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 8, 16, 8));
                }
            });
        };

        sheet.show();
        load[0].run();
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
