package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.MainTabsActivity$TabFragmentDelegate$CC;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlass;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramMyMusicActivity extends BaseFragment implements IosgramMusicLibrary.Listener, IosgramMusicLikes.Listener, NotificationCenter.NotificationCenterDelegate, MainTabsActivity.TabFragmentDelegate {
    private static final int ID_ALBUM_MORE = 3;
    private static final int ID_DONE = 2;
    private static final int ID_MORE = 1;
    private static final int ID_SAF_MANAGE = 5;
    private static final int ID_SOURCES = 4;
    private static final String KEY_SORT = "music_sort";
    public static final int MODE_ALBUM = 8;
    public static final int MODE_ALBUMS = 3;
    public static final int MODE_ARTIST = 7;
    public static final int MODE_ARTISTS = 2;
    public static final int MODE_DOWNLOADED = 5;
    public static final int MODE_FAVORITES = 6;
    public static final int MODE_LIBRARY = 0;
    public static final int MODE_PICK = 10;
    public static final int MODE_PLAYLIST = 9;
    public static final int MODE_PLAYLISTS = 1;
    public static final int MODE_SAF = 11;
    public static final int MODE_SONGS = 4;
    private static final int PAGE = 100;
    private static final int PINNED_SEARCH_H = 60;
    private static final int T_ARTIST = 4;
    private static final int T_BUTTONS = 6;
    private static final int T_EMPTY = 9;
    private static final int T_FOOTER = 11;
    private static final int T_GAP = 14;
    private static final int T_HEADER = 1;
    private static final int T_HERO = 7;
    private static final int T_MORE = 15;
    private static final int T_NEW_PLAYLIST = 12;
    private static final int T_PLAYLIST = 5;
    private static final int T_RECENT_HEADER = 13;
    private static final int T_ROW = 0;
    private static final int T_SEARCH = 8;
    private static final int T_SONG = 3;
    private static final int T_SORT = 16;
    private static final int T_SPACE = 10;
    private static final int T_TILE = 2;
    private final ArrayList<IosgramMusicBots.Source> activeChatBots;
    private Adapter adapter;
    private final ArrayList<IosgramMusicLibrary.Track> botTracks;
    private final ArrayList<Item> items;
    private GridLayoutManager layoutManager;
    private RecyclerListView listView;
    private MiniPlayer miniPlayer;
    private final int mode;
    private ArrayList<IosgramMusicLibrary.Track> pageTracks;
    private final String param;
    private final long playlistId;
    private String query;
    private boolean rebuildScheduled;
    private int recentTab;
    private final ArrayList<IosgramMusicBots.AlbumHit> remoteAlbums;
    private final Runnable rescanRunnable;
    private SearchField searchField;
    private boolean serverLoading;
    private String serverQuery;
    private final Runnable serverSearchRunnable;
    private final ArrayList<IosgramMusicLibrary.Track> serverTracks;
    private int shownLimit;
    private boolean tabMode;

    /* JADX INFO: renamed from: org.telegram.ui.iosgram.IosgramMyMusicActivity$1, reason: invalid class name */
    class AnonymousClass1 extends ActionBar.ActionBarMenuOnItemClick {
        final /* synthetic */ IosgramMyMusicActivity this$0;

        /* JADX INFO: renamed from: $r8$lambda$-SCcZgkDnzFg09DbCZ2Sneh2Ft0, reason: not valid java name */
        public static /* synthetic */ void m3873$r8$lambda$SCcZgkDnzFg09DbCZ2Sneh2Ft0(AnonymousClass1 r0) {
            r0.lambda$onItemClick$0();
        }

        AnonymousClass1(IosgramMyMusicActivity r1) {
            this.this$0 = r1;
        }

        public void onItemClick(int r2) {
            if (r2 != (-1)) goto L7;
            this.this$0.finishFragment();
            return;
        L7:
            if (r2 != 1) goto L11;
            IosgramMyMusicActivity.m3864$$Nest$mshowPlaylistMenu(this.this$0);
            return;
        L11:
            if (r2 != 2) goto L15;
            this.this$0.finishFragment();
            return;
        L15:
            if (r2 != 3) goto L21;
            IosgramMusicLibrary.Album r3 = IosgramMyMusicActivity.m3858$$Nest$mlib(this.this$0).album(IosgramMyMusicActivity.m3849$$Nest$fgetparam(this.this$0));
            if (r3 == null) goto L28;
            IosgramMyMusicActivity r1 = this.this$0;
            IosgramMyMusicActivity.m3863$$Nest$mshowAlbumMenu(r1, IosgramMyMusicActivity.access$000(r1), r3);
            return;
        L28:
            return;
        L21:
            if (r2 != 4) goto L25;
            IosgramMusicBots.showSourcesSheet(this.this$0, new IosgramMyMusicActivity$1$$ExternalSyntheticLambda0(this));
            return;
        L25:
            if (r2 != 5) goto L29;
            IosgramMyMusicActivity.m3865$$Nest$mshowSafManageMenu(this.this$0);
            return;
        }

        private /* synthetic */ void lambda$onItemClick$0() {
            IosgramMyMusicActivity.m3854$$Nest$fputserverQuery(this.this$0, null);
            IosgramMyMusicActivity.m3862$$Nest$mrebuild(this.this$0);
        }
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        final /* synthetic */ IosgramMyMusicActivity this$0;

        /* synthetic */ Adapter(IosgramMyMusicActivity r1, IosgramMyMusicActivityIA r2) {
            this(r1);
        }

        private Adapter(IosgramMyMusicActivity r1) {
            this.this$0 = r1;
        }

        public boolean isEnabled(RecyclerView.ViewHolder r1) {
            int r0 = r1.getItemViewType();
            if (r0 != 0) goto L5;
            return true;
        L5:
            if (r0 != 2) goto L7;
            return true;
        L7:
            if (r0 != 3) goto L9;
            return true;
        L9:
            if (r0 != 4) goto L11;
            return true;
        L11:
            if (r0 != 5) goto L13;
            return true;
        L13:
            if (r0 != 12) goto L15;
            return true;
        L15:
            if (r0 != 15) goto L17;
            return true;
        L17:
            if (r0 == 16) goto L28;
            return false;
        L28:
            return true;
        }

        public int getItemCount() {
            return IosgramMyMusicActivity.m3846$$Nest$fgetitems(this.this$0).size();
        }

        public int getItemViewType(int r1) {
            return ((Item) IosgramMyMusicActivity.m3846$$Nest$fgetitems(this.this$0).get(r1)).type;
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup r2, int r3) {
            Context r4 = r2.getContext();
            switch(r3) {
                case 0: goto L20;
                case 1: goto L19;
                case 2: goto L18;
                case 3: goto L17;
                case 4: goto L16;
                case 5: goto L15;
                case 6: goto L14;
                case 7: goto L13;
                case 8: goto L12;
                case 9: goto L11;
                case 10: goto L4;
                case 11: goto L10;
                case 12: goto L15;
                case 13: goto L9;
                case 14: goto L7;
                case 15: goto L6;
                case 16: goto L6;
                default: goto L4;
            };
        L4:
            View r1 = new View(r4);
            r1.setLayoutParams(new RecyclerView.LayoutParams(-1, AndroidUtilities.dp(96.0f)));
            return new RecyclerListView.Holder(r1);
        L6:
            View r5 = new LinkCell(this.this$0, r4);
        L21:
            r5.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerListView.Holder(r5);
        L7:
            View r6 = new View(r4);
            r6.setLayoutParams(new RecyclerView.LayoutParams(-1, AndroidUtilities.dp(20.0f)));
            return new RecyclerListView.Holder(r6);
        L9:
            r5 = new RecentHeaderCell(this.this$0, r4);
            goto L21
        L10:
            r5 = new FooterCell(this.this$0, r4);
            goto L21
        L11:
            r5 = new EmptyCell(this.this$0, r4);
            goto L21
        L12:
            AndroidUtilities.removeFromParent(IosgramMyMusicActivity.m3851$$Nest$fgetsearchField(this.this$0));
            r5 = IosgramMyMusicActivity.m3851$$Nest$fgetsearchField(this.this$0);
            goto L21
        L13:
            r5 = new HeroCell(this.this$0, r4);
            goto L21
        L14:
            r5 = new ButtonsCell(this.this$0, r4);
            goto L21
        L15:
            r5 = new PlaylistCell(this.this$0, r4);
            goto L21
        L16:
            r5 = new ArtistCell(this.this$0, r4);
            goto L21
        L17:
            r5 = new SongCell(this.this$0, r4);
            goto L21
        L18:
            r5 = new TileCell(this.this$0, r4);
            goto L21
        L19:
            r5 = new HeaderCell(this.this$0, r4);
            goto L21
        L20:
            r5 = new RowCell(this.this$0, r4);
            goto L21
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r3, int r4) {
            Item r2 = (Item) IosgramMyMusicActivity.m3846$$Nest$fgetitems(this.this$0).get(r4);
            View r5 = r3.itemView;
            switch(r2.type) {
                case 0: goto L29;
                case 1: goto L27;
                case 2: goto L25;
                case 3: goto L23;
                case 4: goto L21;
                case 5: goto L19;
                case 6: goto L4;
                case 7: goto L17;
                case 8: goto L4;
                case 9: goto L15;
                case 10: goto L4;
                case 11: goto L13;
                case 12: goto L11;
                case 13: goto L9;
                case 14: goto L4;
                case 15: goto L7;
                case 16: goto L5;
                default: goto L4;
            };
        L4:
            return;
        L5:
            ((LinkCell) r5).set(IosgramConfig.t("Сортировка: ", "Sort: ") + IosgramMyMusicActivity.m3872$$Nest$smsortName(IosgramMyMusicActivity.m3871$$Nest$smsortMode()).toLowerCase(Locale.getDefault()) + " ▾", false);
            return;
        L7:
            ((LinkCell) r5).set(IosgramConfig.t("Показать ещё", "Show More") + " (" + r2.number + ")", true);
            return;
        L9:
            ((RecentHeaderCell) r5).set(r2.number);
            return;
        L11:
            ((PlaylistCell) r5).setNew(r2.key);
            return;
        L13:
            ((FooterCell) r5).text.setText(r2.text);
            return;
        L15:
            ((EmptyCell) r5).text.setText(r2.text);
            return;
        L17:
            ((HeroCell) r5).set(r2);
            return;
        L19:
            ((PlaylistCell) r5).set(r2);
            return;
        L21:
            ((ArtistCell) r5).set(r2);
            return;
        L23:
            ((SongCell) r5).set(r2);
            return;
        L25:
            ((TileCell) r5).set(r2);
            return;
        L27:
            ((HeaderCell) r5).text.setText(r2.text);
            return;
        L29:
            ((RowCell) r5).set(r2);
        }
    }

    private class ArtistCell extends FrameLayout {
        final CoverView cover;
        boolean divider;
        final TextView name;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        ArtistCell(IosgramMyMusicActivity r11, Context r12) {
            this.this$0 = r11;
            super(r12);
            setWillNotDraw(false);
            CoverView r1 = new CoverView(r11, r12, 24.0f);
            this.cover = r1;
            r1.round = true;
            r1.setPlaceholder(1, false);
            addView(r1, LayoutHelper.createFrame(48, 48.0f, 19, 16.0f, 0.0f, 0.0f, 0.0f));
            TextView r2 = new TextView(r12);
            this.name = r2;
            IosFonts.textViewSetTextSize(r2, 1, 17.0f);
            IosFonts.textViewSetTypeface(r2, IosFonts.medium());
            r2.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r11));
            r2.setSingleLine(true);
            r2.setEllipsize(TextUtils.TruncateAt.END);
            addView(r2, LayoutHelper.createFrame(-1, -2.0f, 19, 78.0f, 0.0f, 44.0f, 0.0f));
            ImageView r3 = new ImageView(r12);
            r3.setScaleType(ImageView.ScaleType.CENTER);
            if (IosgramMyMusicActivity.m3855$$Nest$mdark(r11) == false) goto L5;
            int r13 = -10855842;
        L6:
            r3.setImageDrawable(new IosgramMusicGlyph(12, 16, r13).setStrokeUnits(2.6f));
            addView(r3, LayoutHelper.createFrame(20, 20.0f, 21, 0.0f, 0.0f, 16.0f, 0.0f));
            setBackground(Theme.getSelectorDrawable(false));
            return;
        L5:
            r13 = -3881785;
            goto L6
        }

        void set(Item r4) {
            this.name.setText(r4.text);
            CoverView r0 = this.cover;
            if (r4.track == null) goto L5;
            MessageObject r1 = r4.track.mo();
        L6:
            r0.bind(r1, 48);
            this.divider = r4.divider;
            invalidate();
            return;
        L5:
            r1 = null;
            goto L6
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(64.0f), 1073741824));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r8) {
            if (this.divider == false) goto L6;
            r8.drawLine(AndroidUtilities.dp(78.0f), getHeight() - 1, getWidth(), getHeight() - 1, Theme.dividerPaint);
            return;
        }
    }

    private class ButtonsCell extends LinearLayout {
        final /* synthetic */ IosgramMyMusicActivity this$0;

        public static /* synthetic */ void $r8$lambda$nnJvnNKGW9nuO7MAXKNcxbxp_R0(ButtonsCell r0, boolean r1, View r2) {
            r0.lambda$button$0(r1, r2);
        }

        ButtonsCell(IosgramMyMusicActivity r8, Context r9) {
            this.this$0 = r8;
            super(r9);
            setOrientation(0);
            setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(14.0f));
            addView(button(r9, 5, IosgramConfig.t("Слушать", "Play"), false), LayoutHelper.createLinear(0, 48, 1.0f, 0, 0, 7, 0));
            addView(button(r9, 8, IosgramConfig.t("Перемешать", "Shuffle"), true), LayoutHelper.createLinear(0, 48, 1.0f, 7, 0, 0, 0));
        }

        private View button(Context r11, int r12, String r13, final boolean r14) {
            LinearLayout r0 = new LinearLayout(r11);
            r0.setOrientation(0);
            r0.setGravity(17);
            GradientDrawable r1 = new GradientDrawable();
            r1.setCornerRadius(AndroidUtilities.dp(24.0f));
            r1.setColor(IosgramMyMusicActivity.m3856$$Nest$mfillColor(this.this$0));
            r0.setBackground(r1);
            r0.setClipToOutline(true);
            r0.setOutlineProvider(new AnonymousClass1(this));
            r0.setForeground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, this.this$0.getResourceProvider()), 7));
            ImageView r2 = new ImageView(r11);
            r2.setImageDrawable(new IosgramMusicGlyph(r12, 18, IosgramMyMusicActivity.m3869$$Nest$smaccent()).setStrokeUnits(2.4f));
            r0.addView(r2, LayoutHelper.createLinear(18, 18, 16, 0, 0, 7, 0));
            TextView r15 = new TextView(r11);
            IosFonts.textViewSetTextSize(r15, 1, 17.0f);
            IosFonts.textViewSetTypeface(r15, IosFonts.semibold());
            r15.setTextColor(IosgramMyMusicActivity.m3869$$Nest$smaccent());
            r15.setText(r13);
            r15.setSingleLine(true);
            r0.addView(r15, LayoutHelper.createLinear(-2, -2, 16));
            r0.setOnClickListener(new IosgramMyMusicActivity$ButtonsCell$$ExternalSyntheticLambda0(this, r14));
            return r0;
        }

        private /* synthetic */ void lambda$button$0(boolean r2, View r3) {
            IosgramMyMusicActivity r1 = this.this$0;
            IosgramMyMusicActivity.m3861$$Nest$mplay(r1, IosgramMyMusicActivity.m3848$$Nest$fgetpageTracks(r1), null, Boolean.valueOf(r2));
        }
    }

    private class CoverView extends FrameLayout {
        private String boundKey;
        final BackupImageView image;
        float radiusDp;
        boolean round;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        public static /* synthetic */ void $r8$lambda$EWW05Rw5Cfqm8mYhFZYqKk7P9hM(CoverView r0, String r1, MessageObject r2, int r3, boolean r4) {
            r0.lambda$bind$0(r1, r2, r3, r4);
        }

        /* JADX INFO: renamed from: -$$Nest$fputboundKey, reason: not valid java name */
        static /* bridge */ /* synthetic */ void m3874$$Nest$fputboundKey(CoverView r0, String r1) {
            r0.boundKey = r1;
        }

        CoverView(final IosgramMyMusicActivity r2, Context r3, float r4) {
            this.this$0 = r2;
            super(r3);
            this.radiusDp = r4;
            setOutlineProvider(new AnonymousClass1(this, r2));
            setClipToOutline(true);
            BackupImageView r5 = new BackupImageView(r3);
            this.image = r5;
            r5.getImageReceiver().setCrossfadeDuration(200);
            r5.getImageReceiver().setForceCrossfade(false);
            addView(r5, LayoutHelper.createFrame(-1, -1.0f));
            setPlaceholder(3, false);
        }

        void setPlaceholder(int r7, boolean r8) {
            GradientDrawable.Orientation r1 = GradientDrawable.Orientation.TOP_BOTTOM;
            if (r8 == false) goto L5;
            int[] r4 = {-304012, -384197};
        L9:
            final GradientDrawable r0 = new GradientDrawable(r1, r4);
            if (r8 == false) goto L13;
            int r9 = -1;
        L16:
            final IosgramMusicGlyph r2 = new IosgramMusicGlyph(r7, 24, r9);
            setBackground(new AnonymousClass2(this, r0, r2));
            return;
        L13:
            if (IosgramMyMusicActivity.m3855$$Nest$mdark(this.this$0) == false) goto L15;
            r9 = -7434605;
            goto L16
        L15:
            r9 = -5329230;
            goto L16
        L5:
            r4 = new int[2];
            if (IosgramMyMusicActivity.m3855$$Nest$mdark(this.this$0) == false) goto L8;
            r4[0] = -12961220;
            r4[1] = -13882322;
            goto L9
        L8:
            r4[0] = -1710614;
            r4[1] = -3026474;
            goto L9
        }

        void bindUrl(String r3, String r4) {
            String r0 = "url:" + r3;
            if (r0.equals(this.boundKey) == false) goto L5;
            return;
        L5:
            this.boundKey = r0;
            boolean r1 = TextUtils.isEmpty(r3);
            BackupImageView r2 = this.image;
            if (r1 == false) goto L9;
            r2.clearImage();
            return;
        L9:
            r2.setImage(r3, r4, null);
        }

        void bind(MessageObject r2, int r3) {
            bind(r2, r3, true);
        }

        void bind(final MessageObject r11, final int r12, final boolean r13) {
            String r6 = null;
            if (r11 != null) goto L5;
        L7:
            String r0 = null;
        L8:
            StringBuilder r2 = new StringBuilder();
            String r3 = "";
            if (r11 != null) goto L12;
            String r5 = "";
        L15:
            r2.append(r5);
            if (r0 == null) goto L18;
            String r7 = r0;
        L19:
            r2.append(r7);
            if (r13 == true) goto L22;
            r3 = "|ng";
        L22:
            r2.append(r3);
            final String r4 = r2.toString();
            if (r4.equals(this.boundKey) == false) goto L25;
            return;
        L25:
            this.boundKey = r4;
            if (r11 != null) goto L29;
            this.image.clearImage();
            return;
        L29:
            String r8 = r12 + "_" + r12;
            if (r0 == null) goto L33;
            this.image.setImage(ImageLocation.getForPath(r0), r8, null, null, null, 0, 1, r11);
            return;
        L33:
            TLRPC.Document r9 = r11.getDocument();
            if (r9 == null) goto L36;
            TLRPC.PhotoSize r10 = FileLoader.getClosestPhotoSizeWithSize(r9.thumbs, 360);
        L37:
            String r1 = IosgramCoverCache.get(r11, new IosgramMyMusicActivity$CoverView$$ExternalSyntheticLambda0(this, r4, r11, r12, r13));
            if (r1 == null) goto L41;
            ImageLocation r14 = ImageLocation.getForPath(r1);
        L46:
            String r15 = r12 + "_" + r12;
            boolean r16 = true;
            if (r14 == null) goto L56;
            if (r12 <= 100) goto L50;
            r16 = false;
        L50:
            String r17 = MessageObject.iosgramStrictArtworkUrl(r9, r16);
            boolean r18 = TextUtils.isEmpty(r17);
            ImageLocation r19 = r14;
            BackupImageView r20 = this.image;
            if (r18 == true) goto L54;
            r20.setImage(ImageLocation.getForPath(r17), r15, r19, r15, null, 0, 1, r11);
            return;
        L54:
            r20.setImage(r19, r15, null, null, null, 0, 1, r11);
            return;
        L56:
            if (r13 == false) goto L60;
            if (r12 <= 100) goto L59;
            r16 = false;
        L59:
            r6 = r11.getArtworkUrl(r16);
        L60:
            boolean r21 = TextUtils.isEmpty(r6);
            BackupImageView r22 = this.image;
            if (r21 == true) goto L64;
            r22.setImage(ImageLocation.getForPath(r6), r15, null, null, null, 0, 1, r11);
            return;
        L64:
            r22.clearImage();
            return;
        L41:
            if ((r10 instanceof TLRPC.TL_photoSize) == false) goto L43;
        L45:
            r14 = ImageLocation.getForDocument(r10, r9);
            goto L46
        L43:
            if ((r10 instanceof TLRPC.TL_photoSizeProgressive) == true) goto L45;
            r14 = null;
            goto L46
        L36:
            r10 = null;
            goto L37
        L18:
            r7 = "";
            goto L19
        L12:
            if (r11.getDocument() == null) goto L14;
            r5 = String.valueOf(r11.getDocument().id);
            goto L15
        L14:
            r5 = String.valueOf(r11.getId());
            goto L15
        L5:
            if (r11.getDocument() == null) goto L7;
            r0 = IosgramMusicEdits.cover(r11.getDocument().id);
            goto L8
        }

        private /* synthetic */ void lambda$bind$0(String r2, MessageObject r3, int r4, boolean r5) {
            if (r2.equals(this.boundKey) == false) goto L6;
            this.boundKey = null;
            bind(r3, r4, r5);
            return;
        }
    }

    private class EmptyCell extends FrameLayout {
        final TextView text;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        EmptyCell(IosgramMyMusicActivity r9, Context r10) {
            this.this$0 = r9;
            super(r10);
            TextView r0 = new TextView(r10);
            this.text = r0;
            IosFonts.textViewSetTextSize(r0, 1, 15.0f);
            IosFonts.textViewSetTypeface(r0, IosFonts.regular());
            r0.setTextColor(IosgramMyMusicActivity.m3857$$Nest$mgrayColor(r9));
            r0.setGravity(17);
            r0.setLineSpacing(AndroidUtilities.dp(2.0f), 1.0f);
            addView(r0, LayoutHelper.createFrame(-1, -2.0f, 17, 36.0f, 40.0f, 36.0f, 40.0f));
        }
    }

    private class FooterCell extends FrameLayout {
        final TextView text;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        FooterCell(IosgramMyMusicActivity r9, Context r10) {
            this.this$0 = r9;
            super(r10);
            TextView r0 = new TextView(r10);
            this.text = r0;
            IosFonts.textViewSetTextSize(r0, 1, 14.0f);
            IosFonts.textViewSetTypeface(r0, IosFonts.regular());
            r0.setTextColor(IosgramMyMusicActivity.m3857$$Nest$mgrayColor(r9));
            r0.setGravity(3);
            addView(r0, LayoutHelper.createFrame(-1, -2.0f, 48, 16.0f, 12.0f, 16.0f, 8.0f));
        }
    }

    private class HeaderCell extends FrameLayout {
        final TextView text;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        HeaderCell(IosgramMyMusicActivity r10, Context r11) {
            this.this$0 = r10;
            super(r11);
            TextView r0 = new TextView(r11);
            this.text = r0;
            IosFonts.textViewSetTextSize(r0, 1, 19.0f);
            IosFonts.textViewSetTypeface(r0, IosFonts.bold());
            r0.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r10));
            r0.setSingleLine(true);
            addView(r0, LayoutHelper.createFrame(-1, -2.0f, 83, 20.0f, 20.0f, 16.0f, 8.0f));
        }
    }

    private class HeroCell extends LinearLayout {
        final CoverView cover;
        final TextView sub;
        final /* synthetic */ IosgramMyMusicActivity this$0;
        final TextView title;

        public static /* synthetic */ void $r8$lambda$CvdzKfEPN1nCUDBJvUkbFN59ZaA(HeroCell r0, Item r1, View r2) {
            r0.lambda$set$0(r1, r2);
        }

        HeroCell(IosgramMyMusicActivity r11, Context r12) {
            this.this$0 = r11;
            super(r12);
            setOrientation(1);
            setGravity(1);
            CoverView r1 = new CoverView(r11, r12, 16.0f);
            this.cover = r1;
            r1.setElevation(AndroidUtilities.dp(14.0f));
            addView(r1, new LinearLayout.LayoutParams(0, 0));
            TextView r2 = new TextView(r12);
            this.title = r2;
            IosFonts.textViewSetTextSize(r2, 1, 21.0f);
            IosFonts.textViewSetTypeface(r2, IosFonts.semibold());
            r2.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r11));
            r2.setGravity(17);
            r2.setMaxLines(2);
            r2.setEllipsize(TextUtils.TruncateAt.END);
            addView(r2, LayoutHelper.createLinear(-1, -2, 24.0f, 18.0f, 24.0f, 0.0f));
            TextView r3 = new TextView(r12);
            this.sub = r3;
            IosFonts.textViewSetTextSize(r3, 1, 20.0f);
            IosFonts.textViewSetTypeface(r3, IosFonts.regular());
            r3.setTextColor(IosgramMyMusicActivity.m3869$$Nest$smaccent());
            r3.setGravity(17);
            r3.setSingleLine(true);
            r3.setEllipsize(TextUtils.TruncateAt.END);
            addView(r3, LayoutHelper.createLinear(-1, -2, 24.0f, 1.0f, 24.0f, 4.0f));
            setPadding(0, AndroidUtilities.dp(12.0f), 0, 0);
        }

        void set(final Item r9) {
            IosgramMusicLibrary.Track r0 = r9.track;
            CoverView r1 = this.cover;
            View.OnClickListener r2 = null;
            boolean r3 = true;
            if (r0 == null) goto L5;
            r1.bind(r9.track.mo(), 260, !r9.noGuess);
        L13:
            this.title.setText(r9.text);
            this.sub.setText(r9.sub);
            TextView r4 = this.sub;
            if (IosgramMyMusicActivity.m3847$$Nest$fgetmode(this.this$0) != 8) goto L16;
            r2 = new IosgramMyMusicActivity$HeroCell$$ExternalSyntheticLambda0(this, r9);
        L16:
            r4.setOnClickListener(r2);
            return;
        L5:
            if (r9.glyph != 15) goto L7;
            int r5 = 15;
        L9:
            if (r9.glyph == 15) goto L11;
            r3 = false;
        L11:
            r1.setPlaceholder(r5, r3);
            this.cover.bind(null, 260);
            goto L13
        L7:
            r5 = 0;
            goto L9
        }

        private /* synthetic */ void lambda$set$0(Item r4, View r5) {
            this.this$0.presentFragment(new IosgramMyMusicActivity(7, r4.sub, 0));
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onMeasure(int r3, int r4) {
            int r5 = Math.min(AndroidUtilities.dp(270.0f), (int) (View.MeasureSpec.getSize(r3) * 0.66f));
            LinearLayout.LayoutParams r0 = (LinearLayout.LayoutParams) this.cover.getLayoutParams();
            r0.width = r5;
            r0.height = r5;
            super.onMeasure(r3, 0);
        }
    }

    private static class Item {
        IosgramMusicLibrary.Album album;
        IosgramMusicBots.Source botSource;
        int column;
        boolean divider;
        boolean first;
        int glyph;
        String key;
        boolean last;
        boolean noGuess;
        int number;
        int pageMode;
        IosgramMusicLibrary.Playlist playlist;
        IosgramMusicBots.AlbumHit remoteAlbum;
        String sub;
        String text;
        IosgramMusicLibrary.Track track;
        int type;

        Item(int r1) {
            this.type = r1;
        }
    }

    private class LinkCell extends FrameLayout {
        final TextView text;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        LinkCell(IosgramMyMusicActivity r8, Context r9) {
            this.this$0 = r8;
            super(r9);
            TextView r10 = new TextView(r9);
            this.text = r10;
            IosFonts.textViewSetTextSize(r10, 1, 15.0f);
            IosFonts.textViewSetTypeface(r10, IosFonts.medium());
            r10.setSingleLine(true);
            r10.setEllipsize(TextUtils.TruncateAt.END);
            addView(r10, LayoutHelper.createFrame(-1, -2.0f, 16, 20.0f, 10.0f, 20.0f, 10.0f));
        }

        void set(CharSequence r2, boolean r3) {
            this.text.setText(r2);
            this.text.setTextColor(IosgramMyMusicActivity.m3869$$Nest$smaccent());
            TextView r1 = this.text;
            if (r3 == false) goto L5;
            int r4 = 17;
        L6:
            r1.setGravity(r4);
            return;
        L5:
            r4 = 3;
            goto L6
        }
    }

    private class MiniPlayer extends FrameLayout {
        private final Path clip;
        final CoverView cover;
        final ImageView forward;
        private BlurredBackgroundDrawable glass;
        private boolean glyphSet;
        private boolean pausedShown;
        private final Paint plate;
        final ImageView playPause;
        private float progress;
        private final Paint progressPaint;
        private final RectF rect;
        private final Paint rim;
        final TextView sub;
        final /* synthetic */ IosgramMyMusicActivity this$0;
        final TextView title;
        private final Paint track;

        public static /* synthetic */ void $r8$lambda$CtYzieVboUGjohp7FOPKxyMQxMI(MiniPlayer r0) {
            r0.ensureGlass();
        }

        /* JADX INFO: renamed from: $r8$lambda$P-WrKPK1emCEkaj-BmbjPA-YJYw, reason: not valid java name */
        public static /* synthetic */ void m3875$r8$lambda$PWrKPK1emCEkajBmbjPAYJYw(MiniPlayer r0, View r1) {
            r0.lambda$new$3(r1);
        }

        /* JADX INFO: renamed from: $r8$lambda$i4wTWwxH6g8_MqVtp6PU-Dfn2v8, reason: not valid java name */
        public static /* synthetic */ void m3876$r8$lambda$i4wTWwxH6g8_MqVtp6PUDfn2v8(MiniPlayer r0) {
            r0.lambda$update$4();
        }

        MiniPlayer(final IosgramMyMusicActivity r12, Context r13) {
            this.this$0 = r12;
            super(r13);
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.plate = r0;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.track = r1;
            Paint r2 = new Paint(1);
            IosFonts.onNewPaint(r2);
            this.progressPaint = r2;
            this.rect = new RectF();
            this.clip = new Path();
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.rim = r3;
            setWillNotDraw(false);
            setElevation(AndroidUtilities.dp(6.0f));
            setOutlineProvider(new AnonymousClass1(this, r12));
            CoverView r4 = new CoverView(r12, r13, 12.0f);
            this.cover = r4;
            addView(r4, LayoutHelper.createFrame(42, 42.0f, 19, 11.0f, 0.0f, 0.0f, 0.0f));
            LinearLayout r5 = new LinearLayout(r13);
            r5.setOrientation(1);
            TextView r6 = new TextView(r13);
            this.title = r6;
            IosFonts.textViewSetTextSize(r6, 1, 15.0f);
            IosFonts.textViewSetTypeface(r6, IosFonts.semibold());
            r6.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r12));
            r6.setSingleLine(true);
            r6.setEllipsize(TextUtils.TruncateAt.END);
            r5.addView(r6);
            TextView r7 = new TextView(r13);
            this.sub = r7;
            IosFonts.textViewSetTextSize(r7, 1, 13.0f);
            if (IosFonts.boldText() == false) goto L5;
            Typeface r8 = IosFonts.regular();
        L6:
            IosFonts.textViewSetTypeface(r7, r8);
            r7.setTextColor(IosgramMyMusicActivity.m3857$$Nest$mgrayColor(r12));
            r7.setSingleLine(true);
            r7.setEllipsize(TextUtils.TruncateAt.END);
            r5.addView(r7, LayoutHelper.createLinear(-1, -2, 0.0f, 1.0f, 0.0f, 0.0f));
            addView(r5, LayoutHelper.createFrame(-1, -2.0f, 19, 63.0f, 0.0f, 106.0f, 0.0f));
            ImageView r9 = new ImageView(r13);
            this.playPause = r9;
            r9.setScaleType(ImageView.ScaleType.CENTER);
            r9.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, r12.getResourceProvider()), 1));
            r9.setOnClickListener(new IosgramMyMusicActivity$MiniPlayer$$ExternalSyntheticLambda1());
            addView(r9, LayoutHelper.createFrame(42, 42.0f, 21, 0.0f, 0.0f, 52.0f, 0.0f));
            ImageView r10 = new ImageView(r13);
            this.forward = r10;
            r10.setScaleType(ImageView.ScaleType.CENTER);
            r10.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, r12.getResourceProvider()), 1));
            r10.setImageDrawable(new IosgramMusicGlyph(7, 24, IosgramMyMusicActivity.m3867$$Nest$mtextColor(r12)));
            r10.setOnClickListener(new IosgramMyMusicActivity$MiniPlayer$$ExternalSyntheticLambda2());
            addView(r10, LayoutHelper.createFrame(42, 42.0f, 21, 0.0f, 0.0f, 12.0f, 0.0f));
            setOnClickListener(new IosgramMyMusicActivity$MiniPlayer$$ExternalSyntheticLambda3(this));
            setVisibility(8);
            return;
        L5:
            r8 = IosFonts.medium();
            goto L6
        }

        static /* synthetic */ void lambda$new$1(final View r4) {
            MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
            if (r0 != null) goto L5;
            return;
        L5:
            r4.animate().scaleX(0.86f).scaleY(0.86f).setDuration(80).withEndAction(new IosgramMyMusicActivity$MiniPlayer$$ExternalSyntheticLambda5(r4)).start();
            if (MediaController.getInstance().isMessagePaused() == false) goto L9;
            MediaController.getInstance().playMessage(r0);
            return;
        L9:
            MediaController.getInstance().pauseMessage(r0);
        }

        static /* synthetic */ void lambda$new$0(View r2) {
            r2.animate().scaleX(1.0f).scaleY(1.0f).setDuration(220).setInterpolator(new OvershootInterpolator(2.5f)).start();
        }

        static /* synthetic */ void lambda$new$2(View r0) {
            MediaController.getInstance().playNextMessage();
        }

        private /* synthetic */ void lambda$new$3(View r1) {
            if (this.this$0.getParentActivity() == null) goto L6;
            IosgramNowPlaying.showFull(this.this$0.getParentActivity());
            return;
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            post(new IosgramMyMusicActivity$MiniPlayer$$ExternalSyntheticLambda4(this));
        }

        private void ensureGlass() {
            if (this.glass == null) goto L5;
            return;
        L5:
            if (IosgramMyMusicActivity.access$200(this.this$0) != null) goto L7;
            return;
        L7:
            if (getHeight() <= 0) goto L20;
            this.glass = IosgramMyMusicActivity.access$300(this.this$0).createMenuGlass(this);     // Catch: Throwable -> L10
        L12:
            BlurredBackgroundDrawable r0 = this.glass;
            if (r0 == null) goto L21;
            r0.setRadius(getHeight() / 2.0f);
            this.glass.setPadding(0);
            setBackground(this.glass);
            setElevation(0.0f);
            return;
        L21:
            return;
        L10:
            th = move-exception;
            FileLog.e(th);
            this.glass = null;
            goto L12
        }

        @Override // android.view.View
        protected void onSizeChanged(int r1, int r2, int r3, int r4) {
            super.onSizeChanged(r1, r2, r3, r4);
            BlurredBackgroundDrawable r5 = this.glass;
            if (r5 == null) goto L6;
            r5.setRadius(r2 / 2.0f);
            return;
        L6:
            post(new IosgramMyMusicActivity$MiniPlayer$$ExternalSyntheticLambda4(this));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r13) {
            float r0 = getHeight() / 2.0f;
            this.rect.set(0.0f, 0.0f, getWidth(), getHeight());
            this.clip.rewind();
            this.clip.addRoundRect(this.rect, r0, r0, Path.Direction.CW);
            if (this.glass != null) goto L5;
            int r2 = IosGlass.legacyFill(IosGlass.Kind.PANEL, IosgramMyMusicActivity.m3855$$Nest$mdark(this.this$0), 0);
            this.plate.setColor(r2);
            r13.drawPath(this.clip, this.plate);
            this.rim.setStyle(Paint.Style.STROKE);
            this.rim.setStrokeWidth(Math.max(1, AndroidUtilities.dp(0.8f)));
            this.rim.setColor(IosGlass.legacyRim(r2, IosgramMyMusicActivity.m3855$$Nest$mdark(this.this$0)));
            r13.drawPath(this.clip, this.rim);
        L5:
            float r3 = AndroidUtilities.dp(2.0f);
            float r5 = r0 * 0.7f;
            float r7 = getWidth() - r5;
            float r8 = getHeight() - AndroidUtilities.dp(5.0f);
            Paint r1 = this.track;
            if (IosgramMyMusicActivity.m3855$$Nest$mdark(this.this$0) == false) goto L8;
            int r4 = 536870911;
        L9:
            r1.setColor(r4);
            float r6 = r8 - r3;
            float r9 = r3 / 2.0f;
            r13.drawRoundRect(r5, r6, r7, r8, r9, r9, this.track);
            this.progressPaint.setColor(IosgramMyMusicActivity.m3869$$Nest$smaccent());
            r13.drawRoundRect(r5, r6, ((r7 - r5) * this.progress) + r5, r8, r9, r9, this.progressPaint);
            return;
        L8:
            r4 = 335544320;
            goto L9
        }

        void updateProgress() {
            MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
            float r1 = 0.0f;
            if (r0 == null) goto L6;
            r1 = Math.max(0.0f, Math.min(1.0f, r0.audioProgress));
        L6:
            if (Math.abs(r1 - this.progress) <= 5.0E-4f) goto L9;
            this.progress = r1;
            invalidate();
            return;
        }

        void update() {
            MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
            boolean r1 = true;
            if (r0 != null) goto L5;
        L7:
            boolean r3 = false;
        L8:
            if (r3 == false) goto L20;
            this.title.setText(r0.getMusicTitle());
            this.sub.setText(r0.getMusicAuthor());
            this.cover.bind(r0, 42);
            boolean r2 = MediaController.getInstance().isMessagePaused();
            if (this.glyphSet == true) goto L12;
        L13:
            this.glyphSet = true;
            this.pausedShown = r2;
            ImageView r4 = this.playPause;
            if (r2 == false) goto L16;
            int r5 = 5;
        L17:
            r4.setImageDrawable(new IosgramMusicGlyph(r5, 22, IosgramMyMusicActivity.m3867$$Nest$mtextColor(this.this$0)));
        L18:
            updateProgress();
            goto L20
        L16:
            r5 = 6;
            goto L17
        L12:
            if (r2 == this.pausedShown) goto L18;
        L20:
            if (getVisibility() == 0) goto L22;
            r1 = false;
        L22:
            if (r3 != r1) goto L24;
            return;
        L24:
            if (r3 == false) goto L27;
            setVisibility(0);
            setAlpha(0.0f);
            setScaleX(0.94f);
            setScaleY(0.94f);
            setTranslationY(AndroidUtilities.dp(28.0f));
            animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).translationY(0.0f).setDuration(380).setInterpolator(new OvershootInterpolator(1.1f)).start();
            return;
        L27:
            animate().alpha(0.0f).translationY(AndroidUtilities.dp(28.0f)).setDuration(200).withEndAction(new IosgramMyMusicActivity$MiniPlayer$$ExternalSyntheticLambda0(this)).start();
            return;
        L5:
            if (r0.isMusic() == false) goto L7;
            r3 = true;
            goto L8
        }

        private /* synthetic */ void lambda$update$4() {
            setVisibility(8);
        }
    }

    private interface NameCallback {
        void onName(String r1);
    }

    private class PlaylistCell extends FrameLayout {
        final CoverView cover;
        final TextView name;
        final TextView sub;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        PlaylistCell(IosgramMyMusicActivity r12, Context r13) {
            this.this$0 = r12;
            super(r13);
            setWillNotDraw(false);
            CoverView r1 = new CoverView(r12, r13, 10.0f);
            this.cover = r1;
            addView(r1, LayoutHelper.createFrame(60, 60.0f, 19, 16.0f, 0.0f, 0.0f, 0.0f));
            LinearLayout r2 = new LinearLayout(r13);
            r2.setOrientation(1);
            TextView r3 = new TextView(r13);
            this.name = r3;
            IosFonts.textViewSetTextSize(r3, 1, 17.0f);
            IosFonts.textViewSetTypeface(r3, IosFonts.medium());
            r3.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r12));
            r3.setSingleLine(true);
            r3.setEllipsize(TextUtils.TruncateAt.END);
            r2.addView(r3);
            TextView r4 = new TextView(r13);
            this.sub = r4;
            IosFonts.textViewSetTextSize(r4, 1, 13.0f);
            IosFonts.textViewSetTypeface(r4, IosFonts.regular());
            r4.setTextColor(IosgramMyMusicActivity.m3857$$Nest$mgrayColor(r12));
            r4.setSingleLine(true);
            r2.addView(r4, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
            addView(r2, LayoutHelper.createFrame(-1, -2.0f, 19, 90.0f, 0.0f, 44.0f, 0.0f));
            ImageView r5 = new ImageView(r13);
            r5.setScaleType(ImageView.ScaleType.CENTER);
            if (IosgramMyMusicActivity.m3855$$Nest$mdark(r12) == false) goto L5;
            int r14 = -10855842;
        L6:
            r5.setImageDrawable(new IosgramMusicGlyph(12, 16, r14).setStrokeUnits(2.6f));
            addView(r5, LayoutHelper.createFrame(20, 20.0f, 21, 0.0f, 0.0f, 16.0f, 0.0f));
            setBackground(Theme.getSelectorDrawable(false));
            return;
        L5:
            r14 = -3881785;
            goto L6
        }

        void set(Item r8) {
            this.name.setText(r8.text);
            this.name.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(this.this$0));
            boolean r1 = false;
            this.sub.setVisibility(0);
            this.sub.setText(r8.sub);
            IosgramMusicLibrary.Playlist r0 = r8.playlist;
            CoverView r2 = this.cover;
            MessageObject r4 = null;
            if (r0 == null) goto L5;
            r2.setPlaceholder(0, false);
            ArrayList<IosgramMusicLibrary.Track> r9 = IosgramMyMusicActivity.m3858$$Nest$mlib(this.this$0).tracksOf(r8.playlist);
            CoverView r7 = this.cover;
            if (r9.isEmpty() == true) goto L18;
            r4 = r9.get(0).mo();
        L18:
            r7.bind(r4, 60);
            return;
        L5:
            if (r8.number >= (-1)) goto L7;
            int r3 = 3;
        L9:
            if (r8.number != (-1)) goto L11;
        L12:
            r1 = true;
        L13:
            r2.setPlaceholder(r3, r1);
            this.cover.bind(null, 60);
            return;
        L11:
            if (r8.number != 0) goto L13;
        L7:
            r3 = 15;
            goto L9
        }

        void setNew(String r7) {
            TextView r0 = this.name;
            if ("saf_add".equals(r7) == false) goto L6;
            String r8 = IosgramConfig.t("Подключить папку (SAF)…", "Connect Folder (SAF)…");
        L10:
            r0.setText(r8);
            this.name.setTextColor(IosgramMyMusicActivity.m3869$$Nest$smaccent());
            this.sub.setVisibility(8);
            CoverView.m3874$$Nest$fputboundKey(this.cover, null);
            this.cover.image.clearImage();
            GradientDrawable r9 = new GradientDrawable();
            r9.setColor(IosgramMyMusicActivity.m3856$$Nest$mfillColor(this.this$0));
            this.cover.setBackground(r9);
            ImageView r10 = new ImageView(getContext());
            this.cover.removeAllViews();
            CoverView r1 = this.cover;
            r1.addView(r1.image, LayoutHelper.createFrame(-1, -1.0f));
            r10.setScaleType(ImageView.ScaleType.CENTER);
            r10.setImageDrawable(new IosgramMusicGlyph(9, 28, IosgramMyMusicActivity.m3869$$Nest$smaccent()).setStrokeUnits(2.2f));
            this.cover.addView(r10, LayoutHelper.createFrame(-1, -1.0f));
            return;
        L6:
            if ("add".equals(r7) == false) goto L8;
            String r11 = "Добавить музыку";
            String r2 = "Add Music";
        L9:
            r8 = IosgramConfig.t(r11, r2);
            goto L10
        L8:
            r11 = "Новый плейлист…";
            r2 = "New Playlist…";
            goto L9
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(76.0f), 1073741824));
        }
    }

    private class RecentHeaderCell extends LinearLayout {
        final TextView[] tabs;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        public static /* synthetic */ void $r8$lambda$jfm808SeiNCNGHti33C2p3xD8qw(RecentHeaderCell r0, int r1, View r2) {
            r0.lambda$new$0(r1, r2);
        }

        RecentHeaderCell(IosgramMyMusicActivity r13, Context r14) {
            this.this$0 = r13;
            super(r14);
            this.tabs = new TextView[2];
            setOrientation(0);
            setPadding(AndroidUtilities.dp(20.0f), AndroidUtilities.dp(20.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(8.0f));
            String[] r1 = {IosgramConfig.t("Недавно добавленные", "Recently Added"), IosgramConfig.t("Недавно прослушанные", "Recently Played")};
            final int r2 = 0;
        L3:
            if (r2 >= 2) goto L9;
            TextView r3 = new TextView(r14);
            IosFonts.textViewSetTextSize(r3, 1, 19.0f);
            IosFonts.textViewSetTypeface(r3, IosFonts.bold());
            r3.setSingleLine(true);
            r3.setEllipsize(TextUtils.TruncateAt.END);
            r3.setText(r1[r2]);
            r3.setOnClickListener(new IosgramMyMusicActivity$RecentHeaderCell$$ExternalSyntheticLambda0(this, r2));
            this.tabs[r2] = r3;
            if (r2 != 0) goto L7;
            int r10 = 14;
        L8:
            addView(r3, LayoutHelper.createLinear(-2, -2, 1.0f, 0, 0, r10, 0));
            r2 = r2 + 1;
            goto L3
        L7:
            r10 = 0;
            goto L8
        }

        private /* synthetic */ void lambda$new$0(int r2, View r3) {
            if (IosgramMyMusicActivity.m3850$$Nest$fgetrecentTab(this.this$0) != r2) goto L5;
            return;
        L5:
            IosgramMyMusicActivity.m3853$$Nest$fputrecentTab(this.this$0, r2);
            r3.performHapticFeedback(3);
            IosgramMyMusicActivity.m3862$$Nest$mrebuild(this.this$0);
        }

        void set(int r7) {
            TextView r0 = this.tabs[1];
            if (r7 <= 1) goto L5;
            int r3 = 0;
        L6:
            r0.setVisibility(r3);
            int r1 = 0;
        L8:
            if (r1 >= 2) goto L25;
            LinearLayout.LayoutParams r4 = (LinearLayout.LayoutParams) this.tabs[r1].getLayoutParams();
            if (r7 <= 1) goto L12;
            float r5 = 1.0f;
        L13:
            r4.weight = r5;
            if (r7 <= 1) goto L16;
            int r6 = 0;
        L17:
            r4.width = r6;
            TextView r8 = this.tabs[r1];
            int r9 = IosgramMyMusicActivity.m3850$$Nest$fgetrecentTab(this.this$0);
            IosgramMyMusicActivity r10 = this.this$0;
            if (r1 != r9) goto L21;
            int r11 = IosgramMyMusicActivity.m3867$$Nest$mtextColor(r10);
        L24:
            r8.setTextColor(r11);
            r1 = r1 + 1;
            goto L8
        L21:
            if (IosgramMyMusicActivity.m3855$$Nest$mdark(r10) == false) goto L23;
            r11 = -10855842;
            goto L24
        L23:
            r11 = -4934472;
            goto L24
        L16:
            r6 = -2;
            goto L17
        L12:
            r5 = 0.0f;
            goto L13
        L25:
            requestLayout();
            return;
        L5:
            r3 = 8;
            goto L6
        }
    }

    private class RowCell extends FrameLayout {
        final ImageView chevron;
        boolean divider;
        boolean first;
        final ImageView icon;
        boolean last;
        private final Path path;
        private final Paint plate;
        private final Paint press;
        private ValueAnimator pressAnimator;
        private float pressed;
        private final float[] radii;
        private final RectF rect;
        final TextView text;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        public static /* synthetic */ void $r8$lambda$1COFA3vcLR1Z9emVfRTmeLn50d0(RowCell r0, ValueAnimator r1) {
            r0.lambda$setPressed$0(r1);
        }

        RowCell(IosgramMyMusicActivity r11, Context r12) {
            this.this$0 = r11;
            super(r12);
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.plate = r0;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.press = r1;
            this.path = new Path();
            this.rect = new RectF();
            this.radii = new float[8];
            setWillNotDraw(false);
            ImageView r2 = new ImageView(r12);
            this.icon = r2;
            r2.setScaleType(ImageView.ScaleType.CENTER);
            addView(r2, LayoutHelper.createFrame(30, 30.0f, 19, 30.0f, 0.0f, 0.0f, 0.0f));
            TextView r3 = new TextView(r12);
            this.text = r3;
            IosFonts.textViewSetTextSize(r3, 1, 17.0f);
            IosFonts.textViewSetTypeface(r3, IosFonts.regular());
            r3.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r11));
            r3.setSingleLine(true);
            r3.setEllipsize(TextUtils.TruncateAt.END);
            addView(r3, LayoutHelper.createFrame(-1, -2.0f, 19, 74.0f, 0.0f, 56.0f, 0.0f));
            ImageView r4 = new ImageView(r12);
            this.chevron = r4;
            r4.setScaleType(ImageView.ScaleType.CENTER);
            if (IosgramMyMusicActivity.m3855$$Nest$mdark(r11) == false) goto L5;
            int r13 = -10855842;
        L6:
            r4.setImageDrawable(new IosgramMusicGlyph(12, 14, r13).setStrokeUnits(2.6f));
            addView(r4, LayoutHelper.createFrame(20, 20.0f, 21, 0.0f, 0.0f, 30.0f, 0.0f));
            return;
        L5:
            r13 = -3881785;
            goto L6
        }

        void set(Item r4) {
            this.icon.setImageDrawable(new RowIcon(r4.glyph));
            this.text.setText(r4.text);
            this.divider = r4.divider;
            this.first = r4.first;
            this.last = r4.last;
            invalidate();
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(52.0f), 1073741824));
        }

        @Override // android.view.View
        public void setPressed(boolean r5) {
            boolean r0 = isPressed();
            super.setPressed(r5);
            if (r0 != r5) goto L5;
            return;
        L5:
            ValueAnimator r1 = this.pressAnimator;
            if (r1 == null) goto L8;
            r1.cancel();
        L8:
            float r2 = this.pressed;
            if (r5 == false) goto L11;
            float r3 = 1.0f;
        L12:
            ValueAnimator r4 = ValueAnimator.ofFloat(new float[]{r2, r3});
            this.pressAnimator = r4;
            if (r5 == false) goto L15;
            long r6 = 60;
        L16:
            r4.setDuration(r6);
            this.pressAnimator.addUpdateListener(new IosgramMyMusicActivity$RowCell$$ExternalSyntheticLambda0(this));
            this.pressAnimator.start();
            return;
        L15:
            r6 = 280;
            goto L16
        L11:
            r3 = 0.0f;
            goto L12
        }

        private /* synthetic */ void lambda$setPressed$0(ValueAnimator r1) {
            this.pressed = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r12) {
            float r0 = AndroidUtilities.dp(26.0f);
            this.rect.set(AndroidUtilities.dp(16.0f), 0.0f, getWidth() - AndroidUtilities.dp(16.0f), getHeight());
            if (this.first == false) goto L5;
            float r1 = r0;
        L7:
            if (this.last == true) goto L9;
            r0 = 0.0f;
        L9:
            float[] r3 = this.radii;
            r3[3] = r1;
            r3[2] = r1;
            r3[1] = r1;
            r3[0] = r1;
            r3[7] = r0;
            r3[6] = r0;
            r3[5] = r0;
            r3[4] = r0;
            this.path.rewind();
            this.path.addRoundRect(this.rect, this.radii, Path.Direction.CW);
            this.plate.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, this.this$0.getResourceProvider()));
            r12.drawPath(this.path, this.plate);
            if (this.pressed <= 0.0f) goto L13;
            this.press.setColor(Theme.getColor(Theme.key_listSelector, this.this$0.getResourceProvider()));
            Paint r2 = this.press;
            r2.setAlpha((int) (r2.getAlpha() * this.pressed));
            r12.drawPath(this.path, this.press);
        L13:
            if (this.divider == false) goto L16;
            r12.drawLine(AndroidUtilities.dp(74.0f), getHeight() - 1, getWidth() - AndroidUtilities.dp(16.0f), getHeight() - 1, Theme.dividerPaint);
            return;
        L16:
            return;
        L5:
            r1 = 0.0f;
            goto L7
        }
    }

    private static class RowIcon extends Drawable {
        private final IosgramMusicGlyph glyph;
        private Drawable lib;
        private final Paint p;
        private final RectF r;

        @Override // android.graphics.drawable.Drawable
        public int getOpacity() {
            return -3;
        }

        @Override // android.graphics.drawable.Drawable
        public void setAlpha(int r1) {
        }

        @Override // android.graphics.drawable.Drawable
        public void setColorFilter(ColorFilter r1) {
        }

        RowIcon(int r7) {
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.p = r0;
            this.r = new RectF();
            r0.setColor(IosgramMyMusicActivity.m3870$$Nest$smrowColor(r7));
            if (r7 != 14) goto L5;
            int r3 = 15;
        L6:
            this.glyph = new IosgramMusicGlyph(r3, 18, -1);
            if (r7 == 0) goto L22;
            if (r7 != 1) goto L10;
            int r8 = R$drawable.iosgram_lib_artists;
        L23:
            if (r8 == 0) goto L30;
            Drawable r9 = ContextCompat.getDrawable(ApplicationLoader.applicationContext, r8).mutate();     // Catch: Throwable -> L26
            this.lib = r9;     // Catch: Throwable -> L26
            r9.setColorFilter(new PorterDuffColorFilter(-1, PorterDuff.Mode.SRC_IN));     // Catch: Throwable -> L26
            return;
        L26:
            this.lib = null;
            return;
        L30:
            return;
        L10:
            if (r7 != 2) goto L12;
            r8 = R$drawable.iosgram_lib_albums;
            goto L23
        L12:
            if (r7 != 3) goto L14;
            r8 = R$drawable.iosgram_lib_songs;
            goto L23
        L14:
            if (r7 == 4) goto L18;
            if (r7 == 14) goto L17;
            r8 = 0;
            goto L23
        L17:
            r8 = R$drawable.iosgram_lib_favorites;
            goto L23
        L18:
            r8 = R$drawable.iosgram_lib_downloaded;
            goto L23
        L22:
            r8 = R$drawable.iosgram_lib_playlists;
            goto L23
        L5:
            r3 = r7;
            goto L6
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicWidth() {
            return AndroidUtilities.dp(30.0f);
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicHeight() {
            return AndroidUtilities.dp(30.0f);
        }

        @Override // android.graphics.drawable.Drawable
        public void draw(Canvas r7) {
            this.r.set(getBounds());
            r7.drawRoundRect(this.r, AndroidUtilities.dp(8.0f), AndroidUtilities.dp(8.0f), this.p);
            int r0 = getBounds().centerX();
            int r1 = getBounds().centerY();
            if (this.lib == null) goto L6;
            int r2 = AndroidUtilities.dp(21.0f) / 2;
            this.lib.setBounds(r0 - r2, r1 - r2, r0 + r2, r1 + r2);
            this.lib.draw(r7);
            return;
        L6:
            int r3 = AndroidUtilities.dp(19.0f) / 2;
            this.glyph.setBounds(r0 - r3, r1 - r3, r0 + r3, r1 + r3);
            this.glyph.draw(r7);
        }
    }

    private class SearchField extends FrameLayout {
        final ImageView clear;
        final EditTextBoldCursor edit;
        final /* synthetic */ IosgramMyMusicActivity this$0;

        /* JADX WARN: Multi-variable type inference failed */
        /* JADX WARN: Type inference failed for: r20v0, types: [org.telegram.ui.iosgram.IosgramMyMusicActivity$SearchField] */
        /* JADX WARN: Type inference failed for: r3v0, types: [android.view.View, android.widget.FrameLayout] */
        /* JADX WARN: Type inference failed for: r4v0, types: [android.graphics.drawable.GradientDrawable] */
        /* JADX WARN: Type inference failed for: r4v1, types: [android.graphics.drawable.Drawable] */
        /* JADX WARN: Type inference failed for: r4v10 */
        /* JADX WARN: Type inference failed for: r6v7, types: [org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory] */
        /* JADX WARN: Type inference fix 'apply assigned field type' failed
        java.lang.UnsupportedOperationException: ArgType.getObject(), call class: class jadx.core.dex.instructions.args.ArgType$UnknownArg
        	at jadx.core.dex.instructions.args.ArgType.getObject(ArgType.java:596)
        	at jadx.core.dex.attributes.nodes.ClassTypeVarsAttr.getTypeVarsMapFor(ClassTypeVarsAttr.java:35)
        	at jadx.core.dex.nodes.utils.TypeUtils.replaceClassGenerics(TypeUtils.java:177)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.insertExplicitUseCast(FixTypesVisitor.java:397)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryFieldTypeWithNewCasts(FixTypesVisitor.java:359)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.applyFieldType(FixTypesVisitor.java:309)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
         */
        SearchField(final IosgramMyMusicActivity r21, final Context r22) {
            this.this$0 = r21;
            super(r22);
            ?? r3 = new FrameLayout(r22);
            ?? r4 = new GradientDrawable();
            r4.setCornerRadius(AndroidUtilities.dp(22.0f));
            int r6 = IosGlass.legacyFill(IosGlass.Kind.PANEL, IosgramMyMusicActivity.m3855$$Nest$mdark(r21), 0);
            if (IosgramMyMusicActivity.m3855$$Nest$mdark(r21) == false) goto L5;
            int r7 = -14935010;
        L6:
            r4.setColor(r7);
            r4.setStroke(Math.max(1, AndroidUtilities.dp(0.8f)), IosGlass.legacyRim(r6, IosgramMyMusicActivity.m3855$$Nest$mdark(r21)));
            if (IosgramMyMusicActivity.m3860$$Nest$mpinnedSearch(r21) == true) goto L20;
        L10:
            BlurredBackgroundDrawable r8 = null;
        L11:
            if (r8 == null) goto L13;
            r4 = r8;
        L13:
            r3.setBackground(r4);
            if (r8 == null) goto L16;
            float r5 = 0.0f;
        L17:
            r3.setElevation(r5);
            r3.setOutlineProvider(new AnonymousClass1(this, r21));
            ImageView r9 = new ImageView(r22);
            r9.setImageDrawable(new IosgramMusicGlyph(13, 18, -7434605).setStrokeUnits(2.4f));
            r3.addView(r9, LayoutHelper.createFrame(18, 18.0f, 19, 14.0f, 0.0f, 0.0f, 0.0f));
            EditTextBoldCursor r10 = new EditTextBoldCursor(r22);
            this.edit = r10;
            IosFonts.textViewSetTextSize(r10, 1, 17.0f);
            IosFonts.textViewSetTypeface(r10, IosFonts.regular());
            r10.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r21));
            r10.setHintTextColor(-7434605);
            r10.setHint(IosgramConfig.t("Поиск музыки", "Search Music"));
            r10.setSingleLine(true);
            r10.setBackground(null);
            r10.setPadding(0, 0, 0, 0);
            r10.setCursorColor(IosgramMyMusicActivity.m3869$$Nest$smaccent());
            r10.setCursorSize(AndroidUtilities.dp(19.0f));
            r10.setCursorWidth(1.5f);
            r10.setImeOptions(3);
            r10.setInputType(524289);
            r3.addView(r10, LayoutHelper.createFrame(-1, -1.0f, 3, 40.0f, 0.0f, 38.0f, 0.0f));
            ImageView r11 = new ImageView(r22);
            this.clear = r11;
            r11.setScaleType(ImageView.ScaleType.CENTER);
            GradientDrawable r12 = new GradientDrawable();
            r12.setShape(1);
            r12.setColor(-7434605);
            r11.setBackground(r12);
            r11.setImageDrawable(new AnonymousClass2(this, r21));
            r11.setVisibility(8);
            FrameLayout r13 = new AnonymousClass3(this, r22, r21);
            r13.addView(r11, LayoutHelper.createFrame(20, 20.0f, 21, 0.0f, 0.0f, 12.0f, 0.0f));
            r13.setClickable(true);
            r3.addView(r13, LayoutHelper.createFrame(44, -1, 21));
            addView(r3, LayoutHelper.createFrame(-1, 44.0f, 48, 16.0f, 6.0f, 16.0f, 10.0f));
            r10.addTextChangedListener(new AnonymousClass4(this, r21));
            return;
        L16:
            r5 = AndroidUtilities.dp(2.0f);
            goto L17
        L20:
            r8 = IosgramMyMusicActivity.access$100(r21).factory.create(r3, BlurredBackgroundProviderImpl.mainTabs(r21.getResourceProvider()));     // Catch: Throwable -> L19
            r8.setRadius(AndroidUtilities.dp(22.0f));     // Catch: Throwable -> L19
            r8.setPadding(0);     // Catch: Throwable -> L19
        L5:
            r7 = -1;
            goto L6
        }
    }

    private class SongCell extends FrameLayout {
        final CoverView cover;
        boolean divider;
        final ImageView heart;
        final ImageView more;
        final TextView number;
        boolean numbered;
        final TextView sub;
        final /* synthetic */ IosgramMyMusicActivity this$0;
        final TextView title;
        IosgramMusicLibrary.Track track;

        public static /* synthetic */ void $r8$lambda$ScA6GbA2KQ9og7cHZAeph35uM6w(SongCell r0, View r1) {
            r0.lambda$new$0(r1);
        }

        SongCell(IosgramMyMusicActivity r18, Context r19) {
            this.this$0 = r18;
            super(r19);
            setWillNotDraw(false);
            CoverView r4 = new CoverView(r18, r19, 8.0f);
            this.cover = r4;
            addView(r4, LayoutHelper.createFrame(48, 48.0f, 19, 16.0f, 0.0f, 0.0f, 0.0f));
            TextView r5 = new TextView(r19);
            this.number = r5;
            IosFonts.textViewSetTextSize(r5, 1, 16.0f);
            IosFonts.textViewSetTypeface(r5, IosFonts.regular());
            r5.setTextColor(IosgramMyMusicActivity.m3857$$Nest$mgrayColor(r18));
            r5.setGravity(17);
            addView(r5, LayoutHelper.createFrame(30, -2.0f, 19, 12.0f, 0.0f, 0.0f, 0.0f));
            LinearLayout r6 = new LinearLayout(r19);
            r6.setOrientation(1);
            TextView r8 = new TextView(r19);
            this.title = r8;
            IosFonts.textViewSetTextSize(r8, 1, 16.0f);
            IosFonts.textViewSetTypeface(r8, IosFonts.semibold());
            r8.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r18));
            r8.setSingleLine(true);
            r8.setEllipsize(TextUtils.TruncateAt.END);
            r6.addView(r8);
            TextView r7 = new TextView(r19);
            this.sub = r7;
            IosFonts.textViewSetTextSize(r7, 1, 13.0f);
            IosFonts.textViewSetTypeface(r7, IosFonts.regular());
            r7.setTextColor(IosgramMyMusicActivity.m3857$$Nest$mgrayColor(r18));
            r7.setSingleLine(true);
            r7.setEllipsize(TextUtils.TruncateAt.END);
            r6.addView(r7, LayoutHelper.createLinear(-1, -2, 0.0f, 1.0f, 0.0f, 0.0f));
            addView(r6, LayoutHelper.createFrame(-1, -2.0f, 19, 78.0f, 0.0f, 72.0f, 0.0f));
            ImageView r9 = new ImageView(r19);
            this.heart = r9;
            r9.setScaleType(ImageView.ScaleType.CENTER);
            r9.setImageDrawable(new IosgramMusicGlyph(15, 17, IosgramMyMusicActivity.m3869$$Nest$smaccent()));
            addView(r9, LayoutHelper.createFrame(24, 24.0f, 21, 0.0f, 0.0f, 46.0f, 0.0f));
            ImageView r10 = new ImageView(r19);
            this.more = r10;
            r10.setScaleType(ImageView.ScaleType.CENTER);
            r10.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, r18.getResourceProvider()), 1));
            r10.setOnClickListener(new IosgramMyMusicActivity$SongCell$$ExternalSyntheticLambda0(this));
            addView(r10, LayoutHelper.createFrame(44, 44.0f, 21, 0.0f, 0.0f, 6.0f, 0.0f));
            setBackground(Theme.getSelectorDrawable(false));
        }

        private /* synthetic */ void lambda$new$0(View r3) {
            if (this.track != null) goto L5;
            return;
        L5:
            int r4 = IosgramMyMusicActivity.m3847$$Nest$fgetmode(this.this$0);
            IosgramMyMusicActivity r0 = this.this$0;
            if (r4 != 10) goto L9;
            IosgramMyMusicActivity.m3868$$Nest$mtogglePick(r0, this.track);
            updatePick();
            return;
        L9:
            IosgramMyMusicActivity.m3866$$Nest$mshowTrackMenu(r0, this, this.track);
        }

        void set(Item r8) {
            this.track = r8.track;
            this.divider = r8.divider;
            int r1 = 0;
            if (r8.number <= 0) goto L5;
            boolean r0 = true;
        L6:
            this.numbered = r0;
            CoverView r2 = this.cover;
            if (r0 == false) goto L9;
            int r3 = 8;
        L10:
            r2.setVisibility(r3);
            TextView r4 = this.number;
            if (this.numbered == false) goto L13;
            int r5 = 0;
        L14:
            r4.setVisibility(r5);
            this.number.setText(String.valueOf(r8.number));
            if (this.numbered == true) goto L17;
            this.cover.bind(this.track.mo(), 48);
        L17:
            FrameLayout.LayoutParams r6 = (FrameLayout.LayoutParams) ((ViewGroup) this.title.getParent()).getLayoutParams();
            if (this.numbered == false) goto L20;
            float r7 = 52.0f;
        L21:
            r6.leftMargin = AndroidUtilities.dp(r7);
            this.title.setText(this.track.title);
            boolean r9 = this.track.botFetching;
            TextView r10 = this.sub;
            if (r9 == false) goto L24;
            r10.setText(IosgramConfig.t("Загрузка из @" + this.track.botUsername + "…", "Loading from @" + this.track.botUsername + "…"));
            this.sub.setTextColor(IosgramMyMusicActivity.m3869$$Nest$smaccent());
        L37:
            TextView r11 = this.sub;
            if (this.numbered == true) goto L40;
        L42:
            int r12 = 0;
        L43:
            r11.setVisibility(r12);
            if (IosgramMyMusicActivity.m3847$$Nest$fgetmode(this.this$0) != 10) goto L46;
            updatePick();
        L47:
            ImageView r13 = this.heart;
            if (IosgramMyMusicActivity.m3847$$Nest$fgetmode(this.this$0) != 10) goto L50;
        L53:
            r1 = 8;
        L54:
            r13.setVisibility(r1);
            updatePlaying();
            invalidate();
            return;
        L50:
            if (IosgramMyMusicActivity.m3847$$Nest$fgetmode(this.this$0) == 6) goto L53;
            if (IosgramMusicLikes.isLiked(this.track.mo()) == true) goto L54;
        L46:
            this.more.setImageDrawable(new IosgramMusicGlyph(11, 22, IosgramMyMusicActivity.m3867$$Nest$mtextColor(this.this$0)));
            goto L47
        L40:
            if (IosgramMyMusicActivity.m3847$$Nest$fgetmode(this.this$0) != 8) goto L42;
            r12 = 8;
            goto L43
        L24:
            r10.setTextColor(IosgramMyMusicActivity.m3857$$Nest$mgrayColor(this.this$0));
            StringBuilder r14 = new StringBuilder(this.track.artistOrUnknown());
            if (IosgramMyMusicActivity.m3847$$Nest$fgetmode(this.this$0) == 8) goto L30;
            if (TextUtils.isEmpty(this.track.album) == true) goto L30;
            r14.append(" — ");
            r14.append(this.track.album);
        L30:
            if (TextUtils.isEmpty(this.track.botUsername) == false) goto L32;
        L36:
            this.sub.setText(r14);
            goto L37
        L32:
            if ("bots".equals(r8.key) == false) goto L36;
            if (r14.toString().contains("@" + this.track.botUsername) == true) goto L36;
            r14.append(" · @");
            r14.append(this.track.botUsername);
            goto L36
        L20:
            r7 = 78.0f;
            goto L21
        L13:
            r5 = 8;
            goto L14
        L9:
            r3 = 0;
            goto L10
        L5:
            r0 = false;
            goto L6
        }

        void updatePick() {
            IosgramMusicLibrary.Track r0 = this.track;
            if (r0 != null) goto L5;
            return;
        L5:
            boolean r1 = IosgramMyMusicActivity.m3859$$Nest$mpicked(this.this$0, r0);
            ImageView r4 = this.more;
            if (r1 == false) goto L8;
            int r2 = 10;
        L9:
            r4.setImageDrawable(new IosgramMusicGlyph(r2, 22, IosgramMyMusicActivity.m3869$$Nest$smaccent()).setStrokeUnits(2.4f));
            return;
        L8:
            r2 = 9;
            goto L9
        }

        void updatePlaying() {
            if (this.track == null) goto L24;
            MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
            if (r0 != null) goto L7;
        L11:
            boolean r1 = false;
        L12:
            TextView r2 = this.title;
            if (r1 == false) goto L15;
            int r3 = IosgramMyMusicActivity.m3869$$Nest$smaccent();
        L16:
            r2.setTextColor(r3);
            if (this.numbered == false) goto L25;
            TextView r4 = this.number;
            if (r1 == false) goto L21;
            int r5 = IosgramMyMusicActivity.m3869$$Nest$smaccent();
        L22:
            r4.setTextColor(r5);
            return;
        L21:
            r5 = IosgramMyMusicActivity.m3857$$Nest$mgrayColor(this.this$0);
            goto L22
        L25:
            return;
        L15:
            r3 = IosgramMyMusicActivity.m3867$$Nest$mtextColor(this.this$0);
            goto L16
        L7:
            if (r0.getDocument() == null) goto L11;
            if (r0.getDocument().id != this.track.docId) goto L11;
            r1 = true;
            goto L12
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            if (this.numbered == false) goto L5;
            float r4 = 50.0f;
        L6:
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(r4), 1073741824));
            return;
        L5:
            r4 = 64.0f;
            goto L6
        }

        @Override // android.view.View
        protected void onDraw(Canvas r8) {
            if (this.divider == true) goto L5;
            return;
        L5:
            if (this.numbered == false) goto L7;
            float r0 = 52.0f;
        L8:
            r8.drawLine(AndroidUtilities.dp(r0), getHeight() - 1, getWidth(), getHeight() - 1, Theme.dividerPaint);
            return;
        L7:
            r0 = 78.0f;
            goto L8
        }
    }

    private class TileCell extends LinearLayout {
        int column;
        final CoverView cover;
        final TextView sub;
        final /* synthetic */ IosgramMyMusicActivity this$0;
        final TextView title;

        TileCell(IosgramMyMusicActivity r11, Context r12) {
            this.this$0 = r11;
            super(r12);
            setOrientation(1);
            CoverView r1 = new CoverView(r11, r12, 14.0f);
            this.cover = r1;
            r1.setElevation(AndroidUtilities.dp(1.0f));
            addView(r1, new LinearLayout.LayoutParams(-1, 0));
            TextView r2 = new TextView(r12);
            this.title = r2;
            IosFonts.textViewSetTextSize(r2, 1, 14.0f);
            IosFonts.textViewSetTypeface(r2, IosFonts.medium());
            r2.setTextColor(IosgramMyMusicActivity.m3867$$Nest$mtextColor(r11));
            r2.setSingleLine(true);
            r2.setEllipsize(TextUtils.TruncateAt.END);
            addView(r2, LayoutHelper.createLinear(-1, -2, 0.0f, 7.0f, 0.0f, 0.0f));
            TextView r3 = new TextView(r12);
            this.sub = r3;
            IosFonts.textViewSetTextSize(r3, 1, 14.0f);
            IosFonts.textViewSetTypeface(r3, IosFonts.regular());
            r3.setTextColor(IosgramMyMusicActivity.m3857$$Nest$mgrayColor(r11));
            r3.setSingleLine(true);
            r3.setEllipsize(TextUtils.TruncateAt.END);
            addView(r3, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 16.0f));
        }

        @Override // android.view.View
        public void setPressed(boolean r3) {
            boolean r0 = isPressed();
            super.setPressed(r3);
            if (r0 == r3) goto L14;
            ViewPropertyAnimator r2 = this.cover.animate();
            if (r3 == false) goto L7;
            float r1 = 0.6f;
        L8:
            ViewPropertyAnimator r4 = r2.alpha(r1);
            if (r3 == false) goto L11;
            long r5 = 60;
        L12:
            r4.setDuration(r5).start();
            return;
        L11:
            r5 = 240;
            goto L12
        L7:
            r1 = 1.0f;
            goto L8
        }

        void set(Item r5) {
            int r0 = r5.column;
            this.column = r0;
            if (r0 != 0) goto L5;
            int r1 = AndroidUtilities.dp(16.0f);
        L7:
            if (this.column != 0) goto L9;
            int r2 = AndroidUtilities.dp(7.0f);
        L10:
            setPadding(r1, 0, r2, 0);
            if (r5.remoteAlbum != null) goto L13;
        L15:
            CoverView r3 = this.cover;
            if (r5.track == null) goto L18;
            MessageObject r4 = r5.track.mo();
        L19:
            r3.bind(r4, 180, !r5.noGuess);
        L20:
            this.title.setText(r5.text);
            this.sub.setText(r5.sub);
            return;
        L18:
            r4 = null;
            goto L19
        L13:
            if (TextUtils.isEmpty(r5.remoteAlbum.artworkUrl) == true) goto L15;
            this.cover.bindUrl(r5.remoteAlbum.artworkUrl, "180_180");
            goto L20
        L9:
            r2 = AndroidUtilities.dp(16.0f);
            goto L10
        L5:
            r1 = AndroidUtilities.dp(7.0f);
            goto L7
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            this.cover.getLayoutParams().height = (View.MeasureSpec.getSize(r2) - getPaddingLeft()) - getPaddingRight();
            super.onMeasure(r2, 0);
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$0cSoLWZaVAbK3-4kmzeTTwYDwKI, reason: not valid java name */
    public static /* synthetic */ void m3826$r8$lambda$0cSoLWZaVAbK34kmzeTTwYDwKI(IosgramMyMusicActivity r0) {
        r0.lambda$new$3();
    }

    /* JADX INFO: renamed from: $r8$lambda$49BxJsYG-Gx14pgS9gjrHhnDJL8, reason: not valid java name */
    public static /* synthetic */ void m3827$r8$lambda$49BxJsYGGx14pgS9gjrHhnDJL8(IosgramMyMusicActivity r0, MessageObject r1) {
        r0.lambda$showTrackMenu$14(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$5p3z6_-R8WfSHMTOdqQ_0sBvV_s, reason: not valid java name */
    public static /* synthetic */ void m3828$r8$lambda$5p3z6_R8WfSHMTOdqQ_0sBvV_s(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1) {
        r0.lambda$showPlaylistRowMenu$47(r1);
    }

    public static /* synthetic */ void $r8$lambda$6CAc5emX1krur7Fa9naLqEq2umU(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1) {
        r0.lambda$showPlaylistRowMenu$42(r1);
    }

    public static /* synthetic */ void $r8$lambda$6jCUWziJZgRZB5FiUy8OSe3xzoo(IosgramMyMusicActivity r0, MessageObject r1) {
        r0.lambda$showAddToPlaylist$32(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$6rwJFHfk2INY-ngsGOCOV95-iVo, reason: not valid java name */
    public static /* synthetic */ void m3829$r8$lambda$6rwJFHfk2INYngsGOCOV95iVo(IosgramMyMusicActivity r0, IosgramMusicLibrary.Album r1, AlertDialog r2, int r3) {
        r0.lambda$showAlbumMenu$29(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$9f00_Uul1UnHE0ULJOAT1ho6JPo(IosgramMyMusicActivity r0, IosgramMusicLibrary.Album r1) {
        r0.lambda$showAlbumMenu$26(r1);
    }

    public static /* synthetic */ void $r8$lambda$9o6JRQ2GRUz4AvrGbE38bKbr_Ys(IosgramMyMusicActivity r0, String r1) {
        r0.lambda$onItemClick$12(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$BXLVdeMWTmUT-hQP1JsXUJV3Ymg, reason: not valid java name */
    public static /* synthetic */ void m3830$r8$lambda$BXLVdeMWTmUThQP1JsXUJV3Ymg(IosgramMyMusicActivity r0, int r1) {
        r0.lambda$showSortMenu$10(r1);
    }

    public static /* synthetic */ void $r8$lambda$CAiAjZE2ovufM0EprjMk7jka6b8(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1) {
        r0.lambda$showPlaylistRowMenu$45(r1);
    }

    public static /* synthetic */ void $r8$lambda$CExA14VQdgVRuQ4UcZfK1Jwghi4(IosgramMyMusicActivity r0, String r1) {
        r0.lambda$showPlaylistMenu$40(r1);
    }

    public static /* synthetic */ void $r8$lambda$CjyIIdXdwDSkGPOJeWUqaSimZ78(IosgramMyMusicActivity r0, IosgramMusicLibrary.Album r1) {
        r0.lambda$showAlbumMenu$30(r1);
    }

    public static /* synthetic */ void $r8$lambda$DxneQ6IfiwWSQyyfR8WaoMrgm1Y(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1, MessageObject r2) {
        r0.lambda$showAddToPlaylist$33(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$En6hzaxa-G_aowkpYGkTb2lqI70, reason: not valid java name */
    public static /* synthetic */ void m3831$r8$lambda$En6hzaxaG_aowkpYGkTb2lqI70(IosgramMyMusicActivity r0, MessageObject r1) {
        r0.lambda$showTrackMenu$15(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$FQmO74c4hucWkpLJ-NNAcBbeUw4, reason: not valid java name */
    public static /* synthetic */ void m3832$r8$lambda$FQmO74c4hucWkpLJNNAcBbeUw4(IosgramMyMusicActivity r0, String r1, IosgramMusicBots.SearchBundle r2) {
        r0.lambda$new$0(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$I5ZSlwHnYJ3qtlRwB4_T9ZPNGNk(IosgramMyMusicActivity r0, MessageObject r1) {
        r0.lambda$showTrackMenu$20(r1);
    }

    public static /* synthetic */ void $r8$lambda$Ivw5tUcKzrftjeWewLXrSRpc7zs(IosgramMyMusicActivity r0, IosgramMusicLibrary.Track r1) {
        r0.lambda$showTrackMenu$18(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$L210ayaBJMu45-ujFoy5i1DyoUE, reason: not valid java name */
    public static /* synthetic */ void m3833$r8$lambda$L210ayaBJMu45ujFoy5i1DyoUE(IosgramMyMusicActivity r0, String r1) {
        r0.lambda$onItemClick$11(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$MPlD8fpXawceNDeFUc6R8-aOOqs, reason: not valid java name */
    public static /* synthetic */ void m3834$r8$lambda$MPlD8fpXawceNDeFUc6R8aOOqs(IosgramMyMusicActivity r0) {
        r0.lambda$showSafManageMenu$37();
    }

    public static /* synthetic */ void $r8$lambda$RhA4xgvkHBjiqztDTBVRLNNX59Q(IosgramMyMusicActivity r0, View r1, MessageObject r2) {
        r0.lambda$showTrackMenu$17(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$SaJWH82VY5P1-MMz5S65T2wyzDI, reason: not valid java name */
    public static /* synthetic */ boolean m3835$r8$lambda$SaJWH82VY5P1MMz5S65T2wyzDI(IosgramMyMusicActivity r0, View r1, int r2) {
        return r0.lambda$createView$6(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$T4WwQvyh80_GFokf4Qd_lQRgR3Q(IosgramMyMusicActivity r0) {
        r0.lambda$new$2();
    }

    public static /* synthetic */ void $r8$lambda$TApg6z92sMdYVTnTMGlLXd8kCbY(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1, AlertDialog r2, int r3) {
        r0.lambda$showPlaylistRowMenu$46(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$UW4tf-KwWmun78-iWu3Vg1ZghgQ, reason: not valid java name */
    public static /* synthetic */ void m3836$r8$lambda$UW4tfKwWmun78iWu3Vg1ZghgQ(IosgramMyMusicActivity r0, String r1, ArrayList r2) {
        r0.lambda$new$1(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$X4LXcFu4giOiInI3E_LPkKrli9o(IosgramMyMusicActivity r0, String r1) {
        r0.lambda$showSafManageMenu$38(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$_wPQD06St4haotq9CfGLL-h-7cE, reason: not valid java name */
    public static /* synthetic */ void m3837$r8$lambda$_wPQD06St4haotq9CfGLLh7cE(IosgramMyMusicActivity r0, IosgramMusicLibrary.Album r1) {
        r0.lambda$showAlbumMenu$28(r1);
    }

    public static /* synthetic */ void $r8$lambda$aggSvH4Yo4QkrF7aGStCIED2pjA(IosgramMyMusicActivity r0, IosgramMusicLibrary.Album r1) {
        r0.lambda$showAlbumMenu$24(r1);
    }

    public static /* synthetic */ void $r8$lambda$bSV83AuZ755NszJuTHQERywirDM(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1) {
        r0.lambda$showPlaylistRowMenu$41(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$dQ1H8os-Ge48UkcR-Mv9gEXI0sk, reason: not valid java name */
    public static /* synthetic */ void m3838$r8$lambda$dQ1H8osGe48UkcRMv9gEXI0sk(IosgramMyMusicActivity r0) {
        r0.rebuild();
    }

    public static /* synthetic */ void $r8$lambda$gZDjkFxv5kHgyQsZe8TACRLlUgs(IosgramMyMusicActivity r0) {
        r0.lambda$scheduleRebuild$4();
    }

    public static /* synthetic */ void $r8$lambda$iIhWVi61ogOlxOOI9Ob6Ywlsjkk(IosgramMyMusicActivity r0, IosgramMusicLibrary.Album r1) {
        r0.lambda$showAlbumMenu$25(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$j327MkAO8lIYn-2XpawUxmpyshg, reason: not valid java name */
    public static /* synthetic */ void m3839$r8$lambda$j327MkAO8lIYn2XpawUxmpyshg(IosgramMyMusicActivity r0) {
        r0.lambda$showSafManageMenu$36();
    }

    /* JADX INFO: renamed from: $r8$lambda$n0chABPPcOyaEofZ-Pj4rptbuBk, reason: not valid java name */
    public static /* synthetic */ void m3840$r8$lambda$n0chABPPcOyaEofZPj4rptbuBk(IosgramMyMusicActivity r0, View r1, int r2) {
        r0.lambda$createView$5(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$ow-ydcJE9a36HKeaE2kp2JAjEWQ, reason: not valid java name */
    public static /* synthetic */ void m3841$r8$lambda$owydcJE9a36HKeaE2kp2JAjEWQ(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1, IosgramMusicLibrary.Track r2) {
        r0.lambda$showTrackMenu$22(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$pf7bAazBHWENgqRLdl0JKpCBwzA(IosgramMyMusicActivity r0) {
        r0.lambda$showSafManageMenu$35();
    }

    /* JADX INFO: renamed from: $r8$lambda$r-cGBJyNadvfLYkdr5X3Q4a-TVo, reason: not valid java name */
    public static /* synthetic */ void m3842$r8$lambda$rcGBJyNadvfLYkdr5X3Q4aTVo(IosgramMyMusicActivity r0, IosgramMusicLibrary.Track r1) {
        r0.lambda$showTrackMenu$19(r1);
    }

    public static /* synthetic */ void $r8$lambda$rEsr2FevdUZyypY8ich8otZ5p74(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1) {
        r0.lambda$showPlaylistRowMenu$43(r1);
    }

    public static /* synthetic */ void $r8$lambda$usIPCtr5MB6MZKuK0cPcdgmtx1s(IosgramMyMusicActivity r0) {
        r0.lambda$onActivityResultFragment$34();
    }

    /* JADX INFO: renamed from: $r8$lambda$uyadYACuA2B3-IqK1cKmLvWE5Fk, reason: not valid java name */
    public static /* synthetic */ void m3843$r8$lambda$uyadYACuA2B3IqK1cKmLvWE5Fk(IosgramMyMusicActivity r0, IosgramMusicLibrary.Playlist r1, String r2) {
        r0.lambda$showPlaylistRowMenu$44(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$uzUfErlWzlx2phD2tqsQs0rfA0Y(IosgramMyMusicActivity r0) {
        r0.lambda$play$13();
    }

    public static /* synthetic */ void $r8$lambda$v6C_iyGs7BOLIWtTdugL0tYXc3g(IosgramMyMusicActivity r0, IosgramMusicLibrary.Track r1, MessageObject r2) {
        r0.lambda$showTrackMenu$23(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$x18EwUzCJfw5b0b9NiG68iKO6rc(IosgramMyMusicActivity r0, MessageObject r1, String r2) {
        r0.lambda$showAddToPlaylist$31(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$zRL2B3pHutJx1ynDXE0DABPPEjA(IosgramMyMusicActivity r0, String r1) {
        r0.lambda$showPlaylistMenu$39(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$zTRbufxvieoc-2JXc-vLhHvTfqQ, reason: not valid java name */
    public static /* synthetic */ void m3844$r8$lambda$zTRbufxvieoc2JXcvLhHvTfqQ(IosgramMyMusicActivity r0, IosgramMusicLibrary.Album r1, boolean r2) {
        r0.lambda$showAlbumMenu$27(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$zjW8e-YByfmqoO_hNAeoeU-pgxQ, reason: not valid java name */
    public static /* synthetic */ void m3845$r8$lambda$zjW8eYByfmqoO_hNAeoeUpgxQ(IosgramMyMusicActivity r0, MessageObject r1) {
        r0.lambda$showTrackMenu$21(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetitems, reason: not valid java name */
    static /* bridge */ /* synthetic */ ArrayList m3846$$Nest$fgetitems(IosgramMyMusicActivity r0) {
        return r0.items;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetmode, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3847$$Nest$fgetmode(IosgramMyMusicActivity r0) {
        return r0.mode;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetpageTracks, reason: not valid java name */
    static /* bridge */ /* synthetic */ ArrayList m3848$$Nest$fgetpageTracks(IosgramMyMusicActivity r0) {
        return r0.pageTracks;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetparam, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m3849$$Nest$fgetparam(IosgramMyMusicActivity r0) {
        return r0.param;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetrecentTab, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3850$$Nest$fgetrecentTab(IosgramMyMusicActivity r0) {
        return r0.recentTab;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsearchField, reason: not valid java name */
    static /* bridge */ /* synthetic */ SearchField m3851$$Nest$fgetsearchField(IosgramMyMusicActivity r0) {
        return r0.searchField;
    }

    /* JADX INFO: renamed from: -$$Nest$fputquery, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3852$$Nest$fputquery(IosgramMyMusicActivity r0, String r1) {
        r0.query = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputrecentTab, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3853$$Nest$fputrecentTab(IosgramMyMusicActivity r0, int r1) {
        r0.recentTab = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputserverQuery, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3854$$Nest$fputserverQuery(IosgramMyMusicActivity r0, String r1) {
        r0.serverQuery = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mdark, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3855$$Nest$mdark(IosgramMyMusicActivity r0) {
        return r0.dark();
    }

    /* JADX INFO: renamed from: -$$Nest$mfillColor, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3856$$Nest$mfillColor(IosgramMyMusicActivity r0) {
        return r0.fillColor();
    }

    /* JADX INFO: renamed from: -$$Nest$mgrayColor, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3857$$Nest$mgrayColor(IosgramMyMusicActivity r0) {
        return r0.grayColor();
    }

    /* JADX INFO: renamed from: -$$Nest$mlib, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramMusicLibrary m3858$$Nest$mlib(IosgramMyMusicActivity r0) {
        return r0.lib();
    }

    /* JADX INFO: renamed from: -$$Nest$mpicked, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3859$$Nest$mpicked(IosgramMyMusicActivity r0, IosgramMusicLibrary.Track r1) {
        return r0.picked(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mpinnedSearch, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3860$$Nest$mpinnedSearch(IosgramMyMusicActivity r0) {
        return r0.pinnedSearch();
    }

    /* JADX INFO: renamed from: -$$Nest$mplay, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3861$$Nest$mplay(IosgramMyMusicActivity r0, ArrayList r1, IosgramMusicLibrary.Track r2, Boolean r3) {
        r0.play(r1, r2, r3);
    }

    /* JADX INFO: renamed from: -$$Nest$mrebuild, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3862$$Nest$mrebuild(IosgramMyMusicActivity r0) {
        r0.rebuild();
    }

    /* JADX INFO: renamed from: -$$Nest$mshowAlbumMenu, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3863$$Nest$mshowAlbumMenu(IosgramMyMusicActivity r0, View r1, IosgramMusicLibrary.Album r2) {
        r0.showAlbumMenu(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$mshowPlaylistMenu, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3864$$Nest$mshowPlaylistMenu(IosgramMyMusicActivity r0) {
        r0.showPlaylistMenu();
    }

    /* JADX INFO: renamed from: -$$Nest$mshowSafManageMenu, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3865$$Nest$mshowSafManageMenu(IosgramMyMusicActivity r0) {
        r0.showSafManageMenu();
    }

    /* JADX INFO: renamed from: -$$Nest$mshowTrackMenu, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3866$$Nest$mshowTrackMenu(IosgramMyMusicActivity r0, View r1, IosgramMusicLibrary.Track r2) {
        r0.showTrackMenu(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$mtextColor, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3867$$Nest$mtextColor(IosgramMyMusicActivity r0) {
        return r0.textColor();
    }

    /* JADX INFO: renamed from: -$$Nest$mtogglePick, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3868$$Nest$mtogglePick(IosgramMyMusicActivity r0, IosgramMusicLibrary.Track r1) {
        r0.togglePick(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$smaccent, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3869$$Nest$smaccent() {
        return accent();
    }

    /* JADX INFO: renamed from: -$$Nest$smrowColor, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3870$$Nest$smrowColor(int r0) {
        return rowColor(r0);
    }

    /* JADX INFO: renamed from: -$$Nest$smsortMode, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3871$$Nest$smsortMode() {
        return sortMode();
    }

    /* JADX INFO: renamed from: -$$Nest$smsortName, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m3872$$Nest$smsortName(int r0) {
        return sortName(r0);
    }

    public boolean canParentTabsSlide(MotionEvent r1, boolean r2) {
        return true;
    }

    public /* synthetic */ boolean hasTabBarSearch() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$hasTabBarSearch(this);
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    public /* synthetic */ void onParentTabAppear() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onParentTabAppear(this);
    }

    public /* synthetic */ void onTabBarSearch() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearch(this);
    }

    public /* synthetic */ boolean onTabBarSearchActivated() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchActivated(this);
    }

    public /* synthetic */ void onTabBarSearchDeactivated() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchDeactivated(this);
    }

    public /* synthetic */ void onTabBarSearchQuery(String r1) {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchQuery(this, r1);
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    static /* synthetic */ SimpleActionBar access$000(IosgramMyMusicActivity r0) {
        return r0.simpleActionBar;
    }

    static /* synthetic */ BaseFragmentSimpleGlass access$100(IosgramMyMusicActivity r0) {
        return r0.getBaseSimpleGlass();
    }

    static /* synthetic */ SimpleActionBar access$200(IosgramMyMusicActivity r0) {
        return r0.simpleActionBar;
    }

    static /* synthetic */ SimpleActionBar access$300(IosgramMyMusicActivity r0) {
        return r0.simpleActionBar;
    }

    private static int accent() {
        return IosColors.accent();
    }

    public static String title() {
        return IosgramConfig.t("Моя музыка", "My Music");
    }

    private /* synthetic */ void lambda$new$2() {
        final String r0 = this.serverQuery;
        if (r0 != null) goto L5;
        return;
    L5:
        lib().searchServer(r0, new IosgramMyMusicActivity$$ExternalSyntheticLambda16(this, r0));
    }

    private /* synthetic */ void lambda$new$1(final String r5, ArrayList r6) {
        if (r5.equals(this.serverQuery) == true) goto L5;
        return;
    L5:
        this.serverTracks.clear();
        Iterator r7 = r6.iterator();
    L7:
        if (r7.hasNext() == false) goto L9;
        MessageObject r0 = (MessageObject) r7.next();
        IosgramMusicLibrary.Track r1 = new IosgramMusicLibrary.Track();
        r1.docId = r0.getDocument().id;
        r1.setTransientMo(r0);
        r1.title = r0.getMusicTitle();
        r1.artist = r0.getMusicAuthor(false);
        r1.date = r0.messageOwner.date;
        r1.groupedId = r0.messageOwner.grouped_id;
        this.serverTracks.add(r1);
        goto L7
    L9:
        IosgramMusicBots.search(this.currentAccount, r5, this.serverTracks, new IosgramMyMusicActivity$$ExternalSyntheticLambda8(this, r5));
    }

    private /* synthetic */ void lambda$new$0(String r2, IosgramMusicBots.SearchBundle r3) {
        if (r2.equals(this.serverQuery) == true) goto L5;
        return;
    L5:
        this.serverLoading = false;
        this.botTracks.clear();
        this.botTracks.addAll(r3.botTracks);
        this.remoteAlbums.clear();
        this.remoteAlbums.addAll(r3.albums);
        this.activeChatBots.clear();
        this.activeChatBots.addAll(r3.chatBots);
        rebuild();
    }

    public IosgramMyMusicActivity() {
        this(0, null, 0);
    }

    public IosgramMyMusicActivity(int r2, String r3, long r4) {
        this.query = "";
        this.items = new ArrayList();
        this.pageTracks = new ArrayList();
        this.serverTracks = new ArrayList();
        this.botTracks = new ArrayList();
        this.remoteAlbums = new ArrayList();
        this.activeChatBots = new ArrayList();
        this.serverSearchRunnable = new IosgramMyMusicActivity$$ExternalSyntheticLambda23(this);
        this.rescanRunnable = new IosgramMyMusicActivity$$ExternalSyntheticLambda24(this);
        this.shownLimit = 100;
        this.mode = r2;
        this.param = r3;
        this.playlistId = r4;
    }

    public IosgramMyMusicActivity asTab() {
        this.tabMode = true;
        return this;
    }

    public boolean isTabMode() {
        return this.tabMode;
    }

    public void onParentScrollToTop() {
        RecyclerListView r1 = this.listView;
        if (r1 == null) goto L6;
        r1.smoothScrollToPosition(0);
        return;
    }

    public GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    public GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }

    private boolean pinnedSearch() {
        if (this.mode != 0) goto L6;
        return true;
    L6:
        return false;
    }

    public boolean drawEdgeNavigationBar() {
        if (this.tabMode == false) goto L5;
        return false;
    L5:
        if (super.drawEdgeNavigationBar() == false) goto L10;
        return true;
    L10:
        return false;
    }

    private IosgramMusicLibrary lib() {
        return IosgramMusicLibrary.get(this.currentAccount);
    }

    private boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    private int textColor() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
    }

    private int grayColor() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
    }

    private int fillColor() {
        if (dark() == false) goto L6;
        return -14935010;
    L6:
        return -1052684;
    }

    public boolean onFragmentCreate() {
        lib().addListener(this);
        IosgramMusicLikes.addListener(this);
        NotificationCenter r0 = getNotificationCenter();
        r0.addObserver(this, NotificationCenter.messagePlayingDidStart);
        r0.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        r0.addObserver(this, NotificationCenter.messagePlayingDidReset);
        r0.addObserver(this, NotificationCenter.fileLoaded);
        r0.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        lib().load();
        return super.onFragmentCreate();
    }

    public void onFragmentDestroy() {
        lib().removeListener(this);
        IosgramMusicLikes.removeListener(this);
        NotificationCenter r0 = getNotificationCenter();
        r0.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        r0.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        r0.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        r0.removeObserver(this, NotificationCenter.fileLoaded);
        r0.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        AndroidUtilities.cancelRunOnUIThread(this.serverSearchRunnable);
        super.onFragmentDestroy();
    }

    @Override // org.telegram.ui.iosgram.IosgramMusicLibrary.Listener
    public void onLibraryChanged() {
        scheduleRebuild();
    }

    @Override // org.telegram.ui.iosgram.IosgramMusicLikes.Listener
    public void onLikesChanged() {
        scheduleRebuild();
    }

    private /* synthetic */ void lambda$new$3() {
        lib().rescanFiles();
    }

    public void didReceivedNotification(int r1, int r2, Object... r3) {
        if (r1 != NotificationCenter.fileLoaded) goto L6;
        AndroidUtilities.cancelRunOnUIThread(this.rescanRunnable);
        AndroidUtilities.runOnUIThread(this.rescanRunnable, 1500);
        return;
    L6:
        int r4 = NotificationCenter.messagePlayingProgressDidChanged;
        MiniPlayer r5 = this.miniPlayer;
        if (r1 != r4) goto L11;
        if (r5 == null) goto L22;
        r5.updateProgress();
        return;
    L22:
        return;
    L11:
        if (r5 == null) goto L14;
        r5.update();
    L14:
        if (this.listView == null) goto L26;
        int r6 = 0;
    L17:
        if (r6 >= this.listView.getChildCount()) goto L27;
        View r7 = this.listView.getChildAt(r6);
        if ((r7 instanceof SongCell) == false) goto L21;
        ((SongCell) r7).updatePlaying();
    L21:
        r6 = r6 + 1;
        goto L17
    L27:
        return;
    }

    private void scheduleRebuild() {
        if (this.rebuildScheduled == false) goto L5;
        return;
    L5:
        this.rebuildScheduled = true;
        AndroidUtilities.runOnUIThread(new IosgramMyMusicActivity$$ExternalSyntheticLambda13(this), 120);
    }

    private /* synthetic */ void lambda$scheduleRebuild$4() {
        this.rebuildScheduled = false;
        rebuild();
    }

    private String pageTitle() {
        switch(this.mode) {
            case 1: goto L24;
            case 2: goto L22;
            case 3: goto L20;
            case 4: goto L18;
            case 5: goto L16;
            case 6: goto L14;
            case 7: goto L12;
            case 8: goto L10;
            case 9: goto L10;
            case 10: goto L9;
            case 11: goto L7;
            default: goto L5;
        };
    L10:
        return "";
    L5:
        return title();
    L7:
        return IosgramConfig.t("Локальные папки", "Local Folders");
    L9:
        return IosgramConfig.t("Добавить музыку", "Add Music");
    L12:
        return this.param;
    L14:
        return IosgramConfig.t("Любимые песни", "Favourite Songs");
    L16:
        return IosgramConfig.t("Загружено", "Downloaded");
    L18:
        return IosgramConfig.t("Песни", "Songs");
    L20:
        return IosgramConfig.t("Альбомы", "Albums");
    L22:
        return IosgramConfig.t("Артисты", "Artists");
    L24:
        return IosgramConfig.t("Плейлисты", "Playlists");
    }

    public View createView(final Context r10) {
        setHasOwnBackground(true);
        if (this.tabMode == true) goto L5;
        this.simpleActionBar.setBackButtonImage(R$drawable.ic_ab_back);
    L5:
        this.simpleActionBar.setTitle(pageTitle());
        this.simpleActionBar.setActionBarMenuOnItemClick(new AnonymousClass1(this));
        int r1 = this.mode;
        if (r1 != 9) goto L9;
        this.simpleActionBar.createMenu().addItem(1, R$drawable.ic_ab_other);
    L22:
        FrameLayout r0 = new AnonymousClass2(this, r10);
        r0.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider()));
        this.fragmentView = r0;
        this.searchField = new SearchField(this, r10);
        this.listView = new RecyclerListView(r10);
        GridLayoutManager r2 = new GridLayoutManager(r10, 2);
        this.layoutManager = r2;
        r2.setSpanSizeLookup(new AnonymousClass3(this));
        this.listView.setLayoutManager(this.layoutManager);
        this.listView.setItemAnimator(null);
        this.listView.setVerticalScrollBarEnabled(false);
        this.listView.setSelectorDrawableColor(0);
        RecyclerListView r3 = this.listView;
        Adapter r4 = new Adapter(this, null);
        this.adapter = r4;
        r3.setAdapter(r4);
        this.listView.setOnItemClickListener(new IosgramMyMusicActivity$$ExternalSyntheticLambda9(this));
        this.listView.setOnItemLongClickListener(new IosgramMyMusicActivity$$ExternalSyntheticLambda10(this));
        this.listView.setOnScrollListener(new AnonymousClass4(this));
        r0.addView(this.listView, LayoutHelper.createFrame(-1, -1.0f));
        if (pinnedSearch() == false) goto L25;
        r0.addView(this.searchField, LayoutHelper.createFrame(-1, 60, 48));
    L25:
        MiniPlayer r5 = new MiniPlayer(this, r10);
        this.miniPlayer = r5;
        r0.addView(r5, LayoutHelper.createFrame(-1, 60.0f, 80, 16.0f, 0.0f, 16.0f, 12.0f));
        this.miniPlayer.update();
        if (this.tabMode == false) goto L28;
        ViewCompat.setOnApplyWindowInsetsListener(this.fragmentView, new IosgramMyMusicActivity$$ExternalSyntheticLambda12(this));
    L28:
        rebuild();
        return this.fragmentView;
    L9:
        if (r1 != 11) goto L12;
        this.simpleActionBar.createMenu().addItem(5, R$drawable.ic_ab_other);
        goto L22
    L12:
        if (r1 != 8) goto L15;
        this.simpleActionBar.createMenu().addItem(3, R$drawable.ic_ab_other);
        goto L22
    L15:
        if (r1 != 10) goto L18;
        this.simpleActionBar.createMenu().addItem(2, R$drawable.ic_ab_done);
        goto L22
    L18:
        if (r1 == 0) goto L21;
        if (r1 == 3) goto L21;
        if (r1 != 4) goto L22;
    L21:
        this.simpleActionBar.createMenu().addItem(4, R$drawable.msg_bot);
        goto L22
    }

    private /* synthetic */ void lambda$createView$5(View r1, int r2) {
        onItemClick(r1, r2);
    }

    private /* synthetic */ boolean lambda$createView$6(View r6, int r7) {
        if (r7 >= 0) goto L5;
    L32:
        return false;
    L5:
        if (r7 >= this.items.size()) goto L32;
        Item r8 = this.items.get(r7);
        if (r8.type != 3) goto L13;
        if (this.mode == 10) goto L13;
        showTrackMenu(r6, r8.track);
        return true;
    L13:
        if (r8.type != 5) goto L19;
        if (r8.playlist == null) goto L19;
        showPlaylistRowMenu(r6, r8.playlist);
        return true;
    L19:
        if (r8.type != 2) goto L25;
        if (r8.album == null) goto L25;
        showAlbumMenu(r6, r8.album);
        return true;
    L25:
        if (r8.type != 2) goto L32;
        if (r8.track == null) goto L32;
        if (this.mode == 10) goto L32;
        showTrackMenu(r6, r8.track);
        return true;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public void onInsets(int r5, int r6, int r7, int r8) {
        super.onInsets(r5, r6, r7, r8);
        int r9 = 0;
        if (this.tabMode == false) goto L5;
        int r10 = IosTabBarMetrics.contentBottomInsetAdditionPx(r8);
    L7:
        if (pinnedSearch() == false) goto L9;
        int r0 = AndroidUtilities.dp(60.0f);
    L11:
        if (this.tabMode == true) goto L13;
        if (r0 > 0) goto L13;
    L19:
        if (r0 <= 0) goto L27;
        SearchField r11 = this.searchField;
        if (r11 == null) goto L27;
        if ((r11.getParent() instanceof FrameLayout) == false) goto L27;
        ViewGroup.MarginLayoutParams r12 = (ViewGroup.MarginLayoutParams) this.searchField.getLayoutParams();
        int r13 = (r6 + ActionBar.getCurrentActionBarHeight()) - AndroidUtilities.dp(4.0f);
        if (r12.topMargin == r13) goto L27;
        r12.topMargin = r13;
        this.searchField.setLayoutParams(r12);
    L27:
        MiniPlayer r14 = this.miniPlayer;
        if (r14 == null) goto L31;
        ViewGroup.MarginLayoutParams r15 = (ViewGroup.MarginLayoutParams) r14.getLayoutParams();
        r15.bottomMargin = (r8 + r10) + AndroidUtilities.dp(10.0f);
        this.miniPlayer.setLayoutParams(r15);
        return;
    L31:
        return;
    L13:
        RecyclerListView r1 = this.listView;
        if (r1 == null) goto L19;
        int r2 = ActionBar.getCurrentActionBarHeight() + r0;
        if (this.tabMode == false) goto L18;
        r9 = r10;
    L18:
        BaseFragmentSimpleGlass.setListViewParams(r1, r6, r8, r2, r9 + AndroidUtilities.dp(76.0f));
        goto L19
    L9:
        r0 = 0;
        goto L11
    L5:
        r10 = 0;
        goto L7
    }

    public void onResume() {
        super.onResume();
        lib().refresh(false);
        MiniPlayer r2 = this.miniPlayer;
        if (r2 == null) goto L6;
        r2.update();
        return;
    }

    public void onPause() {
        super.onPause();
        SearchField r0 = this.searchField;
        if (r0 == null) goto L6;
        AndroidUtilities.hideKeyboard(r0.edit);
        return;
    }

    private static int sortMode() {
        return IosgramConfig.prefs().getInt("music_sort", 0);
    }

    private static String sortName(int r1) {
        if (r1 == 1) goto L15;
        if (r1 == 2) goto L13;
        if (r1 == 3) goto L11;
        return IosgramConfig.t("По названию", "By Title");
    L11:
        return IosgramConfig.t("По длительности", "By Duration");
    L13:
        return IosgramConfig.t("По дате добавления", "By Date Added");
    L15:
        return IosgramConfig.t("По артисту", "By Artist");
    }

    static /* synthetic */ int lambda$sortTracks$7(IosgramMusicLibrary.Track r2, IosgramMusicLibrary.Track r3) {
        int r0 = r2.artistOrUnknown().compareToIgnoreCase(r3.artistOrUnknown());
        if (r0 == 0) goto L6;
        return r0;
    L6:
        return String.valueOf(r2.title).compareToIgnoreCase(String.valueOf(r3.title));
    }

    static /* synthetic */ int lambda$sortTracks$8(IosgramMusicLibrary.Track r0, IosgramMusicLibrary.Track r1) {
        return Integer.compare(r1.date, r0.date);
    }

    static /* synthetic */ int lambda$sortTracks$9(IosgramMusicLibrary.Track r2, IosgramMusicLibrary.Track r3) {
        return Double.compare(r3.duration, r2.duration);
    }

    private static void sortTracks(ArrayList<IosgramMusicLibrary.Track> r1, int r2) {
        if (r2 != 1) goto L5;
        Collections.sort(r1, new IosgramMyMusicActivity$$ExternalSyntheticLambda33());
        return;
    L5:
        if (r2 != 2) goto L7;
        Collections.sort(r1, new IosgramMyMusicActivity$$ExternalSyntheticLambda44());
        return;
    L7:
        if (r2 == 3) goto L9;
        return;
    L9:
        Collections.sort(r1, new IosgramMyMusicActivity$$ExternalSyntheticLambda49());
    }

    private void showSortMenu(View r7) {
        ItemOptions r8 = ItemOptions.makeOptions(this, r7);
        int r0 = sortMode();
        final int r2 = 0;
    L4:
        if (r2 >= 4) goto L9;
        if (r2 != r0) goto L7;
        int r3 = R$drawable.checkbig;
    L8:
        r8.add(r3, sortName(r2), new IosgramMyMusicActivity$$ExternalSyntheticLambda28(this, r2));
        r2 = r2 + 1;
        goto L4
    L7:
        r3 = 0;
        goto L8
    L9:
        r8.setGravity(3).show();
    }

    private /* synthetic */ void lambda$showSortMenu$10(int r3) {
        IosgramConfig.prefs().edit().putInt("music_sort", r3).apply();
        this.shownLimit = 100;
        rebuild();
    }

    private boolean matches(IosgramMusicLibrary.Track r4) {
        if (TextUtils.isEmpty(this.query) == false) goto L5;
        return true;
    L5:
        String r3 = this.query.toLowerCase(Locale.ROOT);
        if (r4.title == null) goto L10;
        if (r4.title.toLowerCase(Locale.ROOT).contains(r3) == false) goto L10;
    L17:
        return true;
    L10:
        if (r4.artist == null) goto L14;
        if (r4.artist.toLowerCase(Locale.ROOT).contains(r3) == true) goto L17;
    L14:
        if (r4.album != null) goto L16;
        return false;
    L16:
        if (r4.album.toLowerCase(Locale.ROOT).contains(r3) == true) goto L17;
        return false;
    }

    private void addRow(int r3, String r4, int r5) {
        Item r0 = new Item(0);
        r0.glyph = r3;
        r0.text = r4;
        r0.pageMode = r5;
        r0.divider = true;
        this.items.add(r0);
    }

    private void addHeader(String r3) {
        Item r0 = new Item(1);
        r0.text = r3;
        this.items.add(r0);
    }

    private void addSongs(ArrayList<IosgramMusicLibrary.Track> r6, boolean r7) {
        int r1 = 0;
    L4:
        if (r1 >= r6.size()) goto L13;
        Item r2 = new Item(3);
        r2.track = r6.get(r1);
        if (r7 == false) goto L8;
        int r3 = r1 + 1;
    L9:
        r2.number = r3;
        boolean r4 = true;
        if (r1 < (r6.size() - 1)) goto L12;
        r4 = false;
    L12:
        r2.divider = r4;
        this.items.add(r2);
        r1 = r1 + 1;
        goto L4
    L8:
        r3 = 0;
        goto L9
    }

    private ArrayList<Item> recentTiles(ArrayList<IosgramMusicLibrary.Track> r4, String r5) {
        ArrayList<Item> r3 = new ArrayList();
        Iterator<IosgramMusicLibrary.Track> r6 = r4.iterator();
    L4:
        if (r6.hasNext() == false) goto L6;
        IosgramMusicLibrary.Track r0 = r6.next();
        Item r1 = new Item(2);
        r1.track = r0;
        r1.key = r5;
        r1.text = r0.title;
        r1.sub = r0.artistOrUnknown();
        r3.add(r1);
        goto L4
    L6:
        return r3;
    }

    private void addTiles(ArrayList<Item> r4) {
        int r0 = 0;
    L4:
        if (r0 >= r4.size()) goto L6;
        int r2 = r0 % 2;
        r4.get(r0).column = r2;
        this.items.add(r4.get(r0));
        r0 = r0 + 1;
        goto L4
    }

    private void addButtons() {
        this.items.add(new Item(6));
    }

    private void addEmpty(String r3) {
        Item r0 = new Item(9);
        r0.text = r3;
        this.items.add(r0);
    }

    private void addFooter(ArrayList<IosgramMusicLibrary.Track> r15) {
        if (r15.isEmpty() == false) goto L5;
        return;
    L5:
        Iterator<IosgramMusicLibrary.Track> r0 = r15.iterator();
        long r1 = 0;
    L7:
        if (r0.hasNext() == false) goto L15;
        IosgramMusicLibrary.Track r3 = r0.next();
        double r6 = 0.0d;
        if (r3.duration <= 0.0d) goto L12;
        r6 = r3.duration;
    L14:
        r1 = r1 + ((long) r6);
        goto L7
    L12:
        if (r3.mo() == null) goto L14;
        r6 = r3.mo().getDuration();
        goto L14
    L15:
        Item r2 = new Item(11);
        long r4 = Math.max(1, Math.round(r1 / 60.0d));
        StringBuilder r5 = new StringBuilder();
        r5.append(songsCount(r15.size()));
        r5.append(", ");
        if (r4 < 60) goto L18;
        String r16 = plural((int) (r4 / 60), "час", "часа", "часов", "hour", "hours") + " " + plural((int) (r4 % 60), "минута", "минуты", "минут", "minute", "minutes");
    L19:
        r5.append(r16);
        r2.text = r5.toString();
        this.items.add(r2);
        return;
    L18:
        r16 = plural((int) r4, "минута", "минуты", "минут", "minute", "minutes");
        goto L19
    }

    static String plural(int r3, String r4, String r5, String r6, String r7, String r8) {
        if (IosgramConfig.isRussian() == true) goto L9;
        StringBuilder r9 = new StringBuilder();
        r9.append(r3);
        r9.append(" ");
        if (r3 == 1) goto L7;
        r7 = r8;
    L7:
        r9.append(r7);
        return r9.toString();
    L9:
        int r10 = r3 % 10;
        int r11 = r3 % 100;
        if (r10 != 1) goto L14;
        if (r11 == 11) goto L14;
    L24:
        return r3 + " " + r4;
    L14:
        if (r10 >= 2) goto L16;
    L22:
        r4 = r6;
        goto L24
    L16:
        if (r10 > 4) goto L22;
        if (r11 >= 12) goto L20;
    L21:
        r4 = r5;
        goto L24
    L20:
        if (r11 <= 14) goto L22;
        goto L21
    }

    static String songsCount(int r6) {
        return plural(r6, "песня", "песни", "песен", "song", "songs");
    }

    private void rebuild() {
        if (this.listView != null) goto L5;
        return;
    L5:
        this.items.clear();
        IosgramMusicLibrary r1 = lib();
        ArrayList<IosgramMusicLibrary.Track> r2 = new ArrayList();
        int r3 = this.mode;
        int r15 = 12;
        switch(r3) {
            case 0: goto L193;
            case 1: goto L188;
            case 2: goto L174;
            case 3: goto L157;
            case 4: goto L92;
            case 5: goto L92;
            case 6: goto L92;
            case 7: goto L75;
            case 8: goto L71;
            case 9: goto L8;
            case 10: goto L92;
            case 11: goto L92;
            default: goto L349;
        };
    L8:
        long r5 = this.playlistId;
        if (r5 >= 0) goto L11;
        boolean r4 = true;
    L12:
        if (r4 == false) goto L14;
        IosgramMusicLibrary.Playlist r6 = null;
    L15:
        if (r4 == true) goto L18;
        if (r6 != null) goto L18;
        addEmpty(IosgramConfig.t("Плейлист удалён", "Playlist deleted"));
    L18:
        long r12 = this.playlistId;
        if (r12 != (-2)) goto L22;
        r2.addAll(r1.smartTop25());
    L31:
        Item r7 = new Item(7);
        if (this.playlistId != (-1)) goto L34;
    L36:
        IosgramMusicLibrary.Track r8 = null;
    L37:
        r7.track = r8;
        if (this.playlistId != (-1)) goto L40;
        int r9 = 15;
    L41:
        r7.glyph = r9;
        long r13 = this.playlistId;
        if (r13 != (-1)) goto L45;
        String r10 = IosgramConfig.t("Любимые песни", "Favourite Songs");
    L54:
        r7.text = r10;
        if (r4 == true) goto L57;
    L59:
        String r11 = "Плейлист";
        String r14 = "Playlist";
    L60:
        r7.sub = IosgramConfig.t(r11, r14);
        r7.playlist = r6;
        this.items.add(r7);
        if (r2.isEmpty() == true) goto L63;
        addButtons();
    L63:
        if (r4 == true) goto L65;
        Item r16 = new Item(12);
        r16.key = "add";
        this.items.add(r16);
    L65:
        addSongs(r2, false);
        if (r2.isEmpty() == true) goto L68;
    L70:
        addFooter(r2);
        goto L349
    L68:
        if (this.playlistId != (-1)) goto L70;
        addEmpty(IosgramConfig.t("Нажмите ♥︎ у песни, и она появится здесь.", "Tap ♥︎ on a song to add it here."));
        goto L70
    L57:
        if (this.playlistId >= (-1)) goto L59;
        r11 = "Умный плейлист";
        r14 = "Smart Playlist";
        goto L60
    L45:
        if (r13 != (-2)) goto L48;
        r10 = IosgramConfig.t("Топ-25 хитов", "Top 25 Most Played");
        goto L54
    L48:
        if (r13 != (-3)) goto L51;
        r10 = IosgramConfig.t("Недавно добавленные", "Recently Added");
        goto L54
    L51:
        if (r13 != (-4)) goto L53;
        r10 = IosgramConfig.t("Редко слушаемые", "Rarely Played");
        goto L54
    L53:
        r10 = r6.name;
        goto L54
    L40:
        r9 = 0;
        goto L41
    L34:
        if (r2.isEmpty() == true) goto L36;
        r8 = r2.get(0);
        goto L37
    L22:
        if (r12 != (-3)) goto L25;
        r2.addAll(r1.recentlyAdded(50));
        goto L31
    L25:
        if (r12 != (-4)) goto L27;
        r2.addAll(r1.smartRarelyPlayed(40));
        goto L31
    L27:
        if (r4 == false) goto L29;
        ArrayList<IosgramMusicLibrary.Track> r17 = r1.liked();
    L30:
        r2.addAll(r17);
        goto L31
    L29:
        r17 = r1.tracksOf(r6);
        goto L30
    L14:
        r6 = r1.playlist(r5);
        goto L15
    L11:
        r4 = false;
        goto L12
    L71:
        IosgramMusicLibrary.Album r18 = r1.album(this.param);
        if (r18 != null) goto L74;
        addEmpty(IosgramConfig.t("Альбом не найден", "Album not found"));
        goto L349
    L74:
        r2.addAll(r18.tracks);
        Item r19 = new Item(7);
        r19.track = coverTrack(r18);
        r19.noGuess = true;
        r19.text = r18.title;
        r19.sub = r18.artist;
        this.items.add(r19);
        addButtons();
        addSongs(r2, true);
        addFooter(r2);
        goto L349
    L75:
        r2.addAll(r1.songsOf(this.param));
        ArrayList<Item> r20 = new ArrayList();
        String r21 = IosgramMusicLibrary.artistKey(this.param);
        Iterator<IosgramMusicLibrary.Album> r22 = r1.albums().iterator();
    L77:
        if (r22.hasNext() == false) goto L85;
        IosgramMusicLibrary.Album r23 = r22.next();
        boolean r24 = r23.artist.equalsIgnoreCase(this.param);
        int r110 = 0;
    L79:
        if (r24 == true) goto L83;
        if (r110 >= r23.tracks.size()) goto L77;
        r24 = IosgramMusicLibrary.artistKey(r23.tracks.get(r110).artistOrUnknown()).equals(r21);
        r110 = r110 + 1;
        goto L79
    L83:
        Item r25 = new Item(2);
        r25.album = r23;
        r25.track = coverTrack(r23);
        r25.noGuess = true;
        r25.text = r23.title;
        r25.sub = r23.artist;
        r20.add(r25);
        goto L77
    L85:
        if (r20.isEmpty() == true) goto L88;
        addHeader(IosgramConfig.t("Альбомы", "Albums"));
        addTiles(r20);
        addHeader(IosgramConfig.t("Песни", "Songs"));
    L88:
        if (r2.isEmpty() == true) goto L90;
        addButtons();
    L90:
        addSongs(r2, false);
        addFooter(r2);
        goto L349
    L157:
        this.items.add(new Item(8));
        String r26 = this.query.toLowerCase(Locale.ROOT);
        ArrayList<Item> r27 = new ArrayList();
        Iterator<IosgramMusicLibrary.Album> r28 = r1.albums().iterator();
    L159:
        if (r28.hasNext() == false) goto L167;
        IosgramMusicLibrary.Album r29 = r28.next();
        if (r26.isEmpty() == true) goto L166;
        if (r29.title.toLowerCase(Locale.ROOT).contains(r26) == true) goto L166;
        if (r29.artist.toLowerCase(Locale.ROOT).contains(r26) == false) goto L159;
    L166:
        Item r30 = new Item(2);
        r30.album = r29;
        r30.track = coverTrack(r29);
        r30.noGuess = true;
        r30.text = r29.title;
        r30.sub = r29.artist;
        r27.add(r30);
        goto L159
    L167:
        addTiles(r27);
        if (r27.isEmpty() == false) goto L349;
        if (r26.isEmpty() == false) goto L172;
        String r31 = IosgramConfig.t("Альбомы появятся, когда в чатах будут треки с тегом альбома (после загрузки файла) или альбомы, отправленные одним сообщением.", "Albums appear for tracks with an album tag (after the file is downloaded) or albums sent as one message.");
    L173:
        addEmpty(r31);
        goto L349
    L172:
        r31 = IosgramConfig.t("Ничего не найдено", "No Results");
        goto L173
    L174:
        this.items.add(new Item(8));
        String r32 = this.query.toLowerCase(Locale.ROOT);
        Iterator<String> r33 = r1.artists().iterator();
        int r34 = 0;
    L176:
        if (r33.hasNext() == false) goto L182;
        String r35 = r33.next();
        if (r32.isEmpty() == true) goto L181;
        if (r35.toLowerCase(Locale.ROOT).contains(r32) == false) goto L176;
    L181:
        Item r36 = new Item(4);
        r36.text = r35;
        r36.track = r1.firstSongOf(r35);
        r36.divider = true;
        this.items.add(r36);
        r34 = r34 + 1;
        goto L176
    L182:
        if (r34 != 0) goto L349;
        if (r32.isEmpty() == false) goto L186;
        String r37 = IosgramConfig.t("Нет артистов", "No Artists");
    L187:
        addEmpty(r37);
        goto L349
    L186:
        r37 = IosgramConfig.t("Ничего не найдено", "No Results");
        goto L187
    L188:
        this.items.add(new Item(12));
        Item r38 = new Item(5);
        r38.key = "fav";
        r38.number = -1;
        r38.text = IosgramConfig.t("Любимые песни", "Favourite Songs");
        r38.sub = songsCount(r1.liked().size());
        this.items.add(r38);
        Item r39 = new Item(5);
        r39.key = "smart_top25";
        r39.number = -2;
        r39.text = IosgramConfig.t("Топ-25 хитов", "Top 25 Most Played");
        r39.sub = songsCount(r1.smartTop25().size());
        this.items.add(r39);
        Item r40 = new Item(5);
        r40.key = "smart_recent";
        r40.number = -3;
        r40.text = IosgramConfig.t("Недавно добавленные", "Recently Added");
        r40.sub = songsCount(r1.recentlyAdded(50).size());
        this.items.add(r40);
        Item r41 = new Item(5);
        r41.key = "smart_rare";
        r41.number = -4;
        r41.text = IosgramConfig.t("Редко слушаемые", "Rarely Played");
        r41.sub = songsCount(r1.smartRarelyPlayed(40).size());
        this.items.add(r41);
        Iterator<IosgramMusicLibrary.Playlist> r42 = r1.playlists().iterator();
    L190:
        if (r42.hasNext() == false) goto L349;
        IosgramMusicLibrary.Playlist r43 = r42.next();
        Item r44 = new Item(5);
        r44.playlist = r43;
        r44.text = r43.name;
        r44.sub = songsCount(r1.tracksOf(r43).size());
        this.items.add(r44);
    L349:
        this.items.add(new Item(10));
        int r45 = 0;
    L351:
        if (r45 >= this.items.size()) goto L367;
        Item r46 = this.items.get(r45);
        if (r46.type != 0) goto L366;
        if (r45 != 0) goto L356;
    L358:
        boolean r47 = true;
    L359:
        r46.first = r47;
        if (r45 != (this.items.size() - 1)) goto L362;
    L364:
        boolean r111 = true;
    L365:
        r46.last = r111;
        r46.divider = !r46.last;
        goto L366
    L362:
        if (this.items.get(r45 + 1).type != 0) goto L364;
        r111 = false;
        goto L365
    L356:
        if (this.items.get(r45 - 1).type != 0) goto L358;
        r47 = false;
    L366:
        r45 = r45 + 1;
        goto L351
    L367:
        this.pageTracks = r2;
        this.adapter.notifyDataSetChanged();
        return;
    L92:
        if (r3 != 11) goto L95;
        ArrayList<IosgramMusicLibrary.Track> r48 = r1.safTracks();
    L102:
        if (this.mode == 11) goto L104;
    L106:
        this.items.add(new Item(8));
        Iterator<IosgramMusicLibrary.Track> r49 = r48.iterator();
    L108:
        if (r49.hasNext() == false) goto L112;
        IosgramMusicLibrary.Track r50 = r49.next();
        if (matches(r50) == false) goto L108;
        r2.add(r50);
        goto L108
    L112:
        int r51 = this.mode;
        if (r51 == 10) goto L120;
        if (r51 == 6) goto L117;
    L118:
        sortTracks(r2, sortMode());
        goto L120
    L117:
        if (sortMode() != 0) goto L118;
    L120:
        if (r2.isEmpty() == true) goto L127;
        if (this.mode == 10) goto L127;
        if (TextUtils.isEmpty(this.query) == false) goto L127;
        addButtons();
    L127:
        if (r2.size() <= 1) goto L132;
        if (this.mode == 10) goto L132;
        this.items.add(new Item(16));
    L132:
        if (r2.size() <= (this.shownLimit + 20)) goto L134;
        addSongs(new ArrayList(r2.subList(0, this.shownLimit)), false);
        Item r52 = new Item(15);
        r52.number = r2.size() - this.shownLimit;
        this.items.add(r52);
    L136:
        if (r2.isEmpty() == false) goto L155;
        if (TextUtils.isEmpty(this.query) == true) goto L140;
        addEmpty(IosgramConfig.t("Ничего не найдено", "No Results"));
        goto L349
    L140:
        int r53 = this.mode;
        if (r53 != 11) goto L144;
        addEmpty(IosgramConfig.t("Подключите любую локальную папку с музыкой (MP3, FLAC, M4A, OGG, WAV) через SAF — песни появятся в общей медиатеке.", "Connect any local music folder (MP3, FLAC, M4A, OGG, WAV) via SAF — songs will appear across your library."));
        goto L349
    L144:
        if (r53 != 6) goto L147;
        addEmpty(IosgramConfig.t("Нажмите ♥︎ у песни — в плеере, в меню сообщения или здесь, — и она появится в этом списке.", "Tap ♥︎ on a song — in the player, in the message menu or here — to add it to this list."));
        goto L349
    L147:
        if (r53 != 5) goto L150;
        addEmpty(IosgramConfig.t("Здесь будут песни, файлы которых уже загружены на это устройство.", "Songs downloaded to this device will appear here."));
        goto L349
    L150:
        if (r1.isRefreshing() == false) goto L152;
        String r54 = "Собираем музыку из чатов…";
        String r55 = "Collecting music from your chats…";
    L153:
        addEmpty(IosgramConfig.t(r54, r55));
        goto L349
    L152:
        r54 = "Нет песен";
        r55 = "No Songs";
        goto L153
    L155:
        if (this.mode == 10) goto L349;
        addFooter(r2);
        goto L349
    L134:
        addSongs(r2, false);
        goto L136
    L104:
        if (TextUtils.isEmpty(this.query) == false) goto L106;
        Item r56 = new Item(12);
        r56.key = "saf_add";
        this.items.add(r56);
        goto L106
    L95:
        if (r3 != 5) goto L98;
        r48 = r1.downloaded();
        goto L102
    L98:
        if (r3 != 6) goto L100;
        r48 = r1.liked();
        goto L102
    L100:
        r48 = r1.songs();
        goto L102
    L193:
        if (pinnedSearch() == true) goto L197;
        this.items.add(new Item(8));
    L197:
        if (TextUtils.isEmpty(this.query) == false) goto L199;
        this.serverQuery = null;
        this.serverLoading = false;
        this.serverTracks.clear();
        this.botTracks.clear();
        this.remoteAlbums.clear();
        this.activeChatBots.clear();
        AndroidUtilities.cancelRunOnUIThread(this.serverSearchRunnable);
        ArrayList<IosgramMusicLibrary.Track> r57 = r1.recentlyPlayed(6);
        ArrayList<IosgramMusicLibrary.Track> r58 = new ArrayList();
        Iterator<IosgramMusicLibrary.Track> r112 = r1.recentlyAdded(r57.size() + 12).iterator();
    L319:
        if (r112.hasNext() == false) goto L326;
        IosgramMusicLibrary.Track r113 = r112.next();
        if (r57.contains(r113) == true) goto L325;
        if (r58.size() >= r15) goto L325;
        r58.add(r113);
    L325:
        r15 = 12;
        goto L319
    L326:
        addRow(0, IosgramConfig.t("Плейлисты", "Playlists"), 1);
        addRow(1, IosgramConfig.t("Артисты", "Artists"), 2);
        addRow(2, IosgramConfig.t("Альбомы", "Albums"), 3);
        addRow(3, IosgramConfig.t("Песни", "Songs"), 4);
        this.items.add(new Item(14));
        addRow(14, IosgramConfig.t("Любимые песни", "Favourite Songs"), 6);
        addRow(4, IosgramConfig.t("Загружено", "Downloaded"), 5);
        addRow(2, IosgramConfig.t("Локальные папки (SAF)", "Local Folders (SAF)"), 11);
        ArrayList<Item> r59 = this.items;
        r59.get(r59.size() - 1).divider = false;
        ArrayList<IosgramMusicLibrary.Track> r60 = r1.recommendations(48);
        r60.removeAll(r58);
    L328:
        if (r60.size() <= 12) goto L331;
        r60.remove(r60.size() - 1);
        goto L328
    L331:
        if (r60.isEmpty() == true) goto L334;
        addHeader(IosgramConfig.t("Рекомендации", "Recommended"));
        addTiles(recentTiles(r60, "rec"));
    L334:
        if (r58.isEmpty() == false) goto L344;
        if (r57.isEmpty() == false) goto L344;
        if (r1.isLoaded() == true) goto L340;
    L342:
        addEmpty(IosgramConfig.t("Собираем музыку из чатов…", "Collecting music from your chats…"));
        goto L349
    L340:
        if (r1.isRefreshing() == true) goto L342;
        addEmpty(IosgramConfig.t("Здесь появится музыка из ваших чатов и каналов: всё, что вам присылали и что вы слушали.", "Music from your chats and channels will appear here."));
    L344:
        if (r57.isEmpty() == true) goto L347;
        addHeader(IosgramConfig.t("Недавно прослушанные", "Recently Played"));
        addTiles(recentTiles(r57, "played"));
    L347:
        if (r58.isEmpty() == true) goto L349;
        addHeader(IosgramConfig.t("Недавно добавленные", "Recently Added"));
        addTiles(recentTiles(r58, "added"));
        goto L349
    L199:
        if (this.query.equals(this.serverQuery) == true) goto L201;
        this.serverQuery = this.query;
        this.serverLoading = true;
        this.serverTracks.clear();
        this.botTracks.clear();
        this.remoteAlbums.clear();
        this.activeChatBots.clear();
        AndroidUtilities.cancelRunOnUIThread(this.serverSearchRunnable);
        AndroidUtilities.runOnUIThread(this.serverSearchRunnable, 520);
    L201:
        String r61 = this.query.toLowerCase(Locale.ROOT);
        if (this.botTracks.isEmpty() == true) goto L213;
        addHeader(IosgramConfig.t("Из музыкальных ботов", "From Music Bots"));
        int r62 = 0;
    L205:
        if (r62 >= this.botTracks.size()) goto L211;
        Item r63 = new Item(3);
        r63.track = this.botTracks.get(r62);
        r63.key = "bots";
        if (r62 >= (this.botTracks.size() - 1)) goto L209;
        boolean r114 = true;
    L210:
        r63.divider = r114;
        this.items.add(r63);
        r62 = r62 + 1;
        goto L205
    L209:
        r114 = false;
        goto L210
    L211:
        int r64 = this.botTracks.size();
    L218:
        Iterator<IosgramMusicLibrary.Track> r65 = r1.songs().iterator();
    L220:
        if (r65.hasNext() == false) goto L225;
        IosgramMusicLibrary.Track r115 = r65.next();
        if (matches(r115) == false) goto L220;
        r2.add(r115);
        goto L220
    L225:
        if (r2.isEmpty() == true) goto L227;
        addHeader(IosgramConfig.t("В медиатеке", "In Library"));
        addSongs(r2, false);
        r64 = r64 + r2.size();
    L227:
        ArrayList r66 = new ArrayList();
        Iterator<String> r116 = r1.artists().iterator();
    L229:
        if (r116.hasNext() == false) goto L236;
        String r117 = r116.next();
        if (r117.toLowerCase(Locale.ROOT).contains(r61) == false) goto L234;
        r66.add(r117);
    L234:
        if (r66.size() < 5) goto L229;
    L236:
        if (r66.isEmpty() == true) goto L246;
        addHeader(IosgramConfig.t("Артисты", "Artists"));
        int r118 = 0;
    L239:
        if (r118 >= r66.size()) goto L245;
        Item r119 = new Item(4);
        r119.text = (String) r66.get(r118);
        r119.track = r1.firstSongOf(r119.text);
        if (r118 >= (r66.size() - 1)) goto L243;
        boolean r120 = true;
    L244:
        r119.divider = r120;
        this.items.add(r119);
        r118 = r118 + 1;
        goto L239
    L243:
        r120 = false;
        goto L244
    L245:
        r64 = r64 + r66.size();
    L246:
        ArrayList<Item> r67 = new ArrayList();
        Iterator<IosgramMusicLibrary.Album> r121 = r1.albums().iterator();
    L248:
        if (r121.hasNext() == false) goto L256;
        IosgramMusicLibrary.Album r122 = r121.next();
        if (r122.title.toLowerCase(Locale.ROOT).contains(r61) == true) goto L253;
        if (r122.artist.toLowerCase(Locale.ROOT).contains(r61) == false) goto L248;
    L253:
        Item r68 = new Item(2);
        r68.album = r122;
        r68.track = coverTrack(r122);
        r68.noGuess = true;
        r68.text = r122.title;
        r68.sub = r122.artist;
        r67.add(r68);
        if (r67.size() < 4) goto L248;
    L256:
        if (r67.isEmpty() == true) goto L259;
        addHeader(IosgramConfig.t("Альбомы", "Albums"));
        addTiles(r67);
        r64 = r64 + r67.size();
    L259:
        if (this.remoteAlbums.isEmpty() == true) goto L268;
        addHeader(IosgramConfig.t("Найденные альбомы", "Albums Found"));
        ArrayList<Item> r69 = new ArrayList();
        int r70 = 0;
    L262:
        if (r70 >= Math.min(8, this.remoteAlbums.size())) goto L267;
        IosgramMusicBots.AlbumHit r71 = this.remoteAlbums.get(r70);
        Item r72 = new Item(2);
        r72.remoteAlbum = r71;
        if (r71.telegramTracks.isEmpty() == true) goto L266;
        r72.track = r71.telegramTracks.get(0);
    L266:
        r72.noGuess = true;
        r72.text = r71.title;
        r72.sub = r71.artist;
        r69.add(r72);
        r70 = r70 + 1;
        goto L262
    L267:
        addTiles(r69);
        r64 = r64 + r69.size();
    L268:
        ArrayList r73 = new ArrayList();
        Iterator<IosgramMusicLibrary.Track> r74 = this.serverTracks.iterator();
    L270:
        if (r74.hasNext() == false) goto L277;
        IosgramMusicLibrary.Track r75 = r74.next();
        if (r1.track(r75.docId) == null) goto L275;
        if (r2.contains(r1.track(r75.docId)) == true) goto L270;
    L275:
        r73.add(r75);
        goto L270
    L277:
        if (r73.isEmpty() == true) goto L288;
        addHeader(IosgramConfig.t("В Telegram", "On Telegram"));
        int r76 = 0;
    L280:
        if (r76 >= r73.size()) goto L286;
        Item r77 = new Item(3);
        r77.track = (IosgramMusicLibrary.Track) r73.get(r76);
        r77.key = "server";
        if (r76 >= (r73.size() - 1)) goto L284;
        boolean r78 = true;
    L285:
        r77.divider = r78;
        this.items.add(r77);
        r76 = r76 + 1;
        goto L280
    L284:
        r78 = false;
        goto L285
    L286:
        r64 = r64 + r73.size();
    L291:
        if (this.serverLoading == true) goto L304;
        if (r73.isEmpty() == false) goto L304;
        if (this.botTracks.isEmpty() == false) goto L304;
        if (this.remoteAlbums.isEmpty() == false) goto L304;
        if (this.serverQuery == null) goto L304;
        if (r1.lastSearchError == null) goto L304;
        addEmpty(IosgramConfig.t("Поиск в Telegram недоступен: ", "Telegram search failed: ") + r1.lastSearchError);
        r64 = r64 + 1;
    L315:
        if (r64 != 0) goto L349;
        addEmpty(IosgramConfig.t("Ничего не найдено", "No Results"));
    L304:
        if (this.serverLoading == true) goto L315;
        if (r73.isEmpty() == false) goto L315;
        if (this.botTracks.isEmpty() == false) goto L315;
        if (this.remoteAlbums.isEmpty() == false) goto L315;
        if (this.serverQuery == null) goto L315;
        if (r64 <= 0) goto L315;
        addHeader(IosgramConfig.t("В Telegram", "On Telegram"));
        addEmpty(IosgramConfig.t("В чатах и публичных каналах ничего не найдено", "Nothing in chats and public channels"));
        goto L315
    L288:
        if (this.serverLoading == false) goto L291;
        addEmpty(IosgramConfig.t("Ищем песни и альбомы…", "Searching songs & albums…"));
        r64 = r64 + 1;
        goto L291
    L213:
        if (this.serverLoading == true) goto L215;
    L217:
        r64 = 0;
        goto L218
    L215:
        if (IosgramMusicBots.getSources().isEmpty() == true) goto L217;
        addHeader(IosgramConfig.t("Из музыкальных ботов", "From Music Bots"));
        addEmpty(IosgramConfig.t("Ищем треки в ботах…", "Searching music bots…"));
        r64 = 1;
        goto L218
    }

    private void onItemClick(View r8, int r9) {
        if (r9 >= 0) goto L4;
        return;
    L4:
        if (r9 >= this.items.size()) goto L93;
        Item r10 = this.items.get(r9);
        int r0 = r10.type;
        if (r0 == 0) goto L87;
        if (r0 == 12) goto L77;
        if (r0 == 2) goto L53;
        if (r0 == 3) goto L38;
        if (r0 != 4) goto L16;
        presentFragment(new IosgramMyMusicActivity(7, r10.text, 0));
        return;
    L16:
        if (r0 == 5) goto L26;
        if (r0 != 15) goto L20;
        this.shownLimit += 200;
        rebuild();
        return;
    L20:
        if (r0 != 16) goto L94;
        showSortMenu(r8);
        return;
    L94:
        return;
    L26:
        if (r10.playlist == null) goto L29;
        long r1 = r10.playlist.id;
    L33:
        presentFragment(new IosgramMyMusicActivity(9, null, r1));
        return;
    L29:
        if (r10.number >= 0) goto L31;
        int r11 = r10.number;
    L32:
        r1 = r11;
        goto L33
    L31:
        r11 = -1;
        goto L32
    L38:
        if (this.mode != 10) goto L44;
        togglePick(r10.track);
        if ((r8 instanceof SongCell) == false) goto L95;
        ((SongCell) r8).updatePick();
        return;
    L95:
        return;
    L44:
        if ("bots".equals(r10.key) == false) goto L47;
        ArrayList<IosgramMusicLibrary.Track> r12 = this.botTracks;
    L50:
        play(r12, r10.track, null);
        return;
    L47:
        if ("server".equals(r10.key) == false) goto L49;
        r12 = this.serverTracks;
        goto L50
    L49:
        r12 = this.pageTracks;
        goto L50
    L53:
        if (r10.remoteAlbum == null) goto L57;
        IosgramMusicBots.showRemoteAlbumSheet(this, r10.remoteAlbum, new IosgramMyMusicActivity$$ExternalSyntheticLambda26(this));
        return;
    L57:
        if (r10.album == null) goto L61;
        presentFragment(new IosgramMyMusicActivity(8, r10.album.key, 0));
        return;
    L61:
        if (r10.track != null) goto L63;
        return;
    L63:
        if ("played".equals(r10.key) == false) goto L68;
        if (this.mode != 0) goto L68;
        ArrayList<IosgramMusicLibrary.Track> r13 = lib().recentlyPlayed(60);
    L72:
        if (r13.contains(r10.track) == true) goto L74;
        r13 = new ArrayList(Collections.singletonList(r10.track));
    L74:
        play(r13, r10.track, null);
        return;
    L68:
        if ("rec".equals(r10.key) == false) goto L70;
        r13 = lib().recommendations(40);
        goto L72
    L70:
        r13 = lib().recentlyAdded(200);
        goto L72
    L77:
        if ("saf_add".equals(r10.key) == false) goto L81;
        IosgramSafMusic.requestAddFolder(this);
        return;
    L81:
        if ("add".equals(r10.key) == false) goto L84;
        presentFragment(new IosgramMyMusicActivity(10, null, this.playlistId));
        return;
    L84:
        askPlaylistName(null, null, new IosgramMyMusicActivity$$ExternalSyntheticLambda27(this));
        return;
    L87:
        if (r10.botSource == null) goto L90;
        IosgramMusicBots.dispatchToBotChat(this, r10.botSource, this.query);
        return;
    L90:
        presentFragment(new IosgramMyMusicActivity(r10.pageMode, null, 0));
        return;
    }

    private /* synthetic */ void lambda$onItemClick$11(String r2) {
        SearchField r0 = this.searchField;
        if (r0 != null) goto L5;
        return;
    L5:
        if (r0.edit == null) goto L9;
        this.searchField.edit.setText(r2);
        this.searchField.edit.setSelection(r2.length());
        return;
    }

    private /* synthetic */ void lambda$onItemClick$12(String r5) {
        presentFragment(new IosgramMyMusicActivity(9, null, lib().createPlaylist(r5).id));
    }

    private void play(ArrayList<IosgramMusicLibrary.Track> r4, IosgramMusicLibrary.Track r5, Boolean r6) {
        if (r4 != null) goto L4;
        return;
    L4:
        if (r4.isEmpty() == false) goto L6;
        return;
    L6:
        if (r6 == null) goto L15;
        boolean r1 = r6.booleanValue();
        if (r1 == SharedConfig.shuffleMusic) goto L10;
    L11:
        if (r1 == false) goto L13;
        int r2 = 2;
    L14:
        SharedConfig.setPlaybackOrderType(r2);
        goto L15
    L13:
        r2 = 0;
        goto L14
    L10:
        if (SharedConfig.playOrderReversed == true) goto L11;
    L15:
        if (r5 != null) goto L22;
        if (r6 != null) goto L18;
    L20:
        IosgramMusicLibrary.Track r7 = r4.get(0);
    L21:
        r5 = r7;
        goto L22
    L18:
        if (r6.booleanValue() == false) goto L20;
        r7 = r4.get(Utilities.random.nextInt(r4.size()));
    L22:
        String r8 = null;
        if (r5 != null) goto L25;
        MessageObject r0 = null;
    L30:
        if (r0 != null) goto L32;
    L34:
        if (r5 == null) goto L60;
        if (r0 == null) goto L60;
        if (r0.getDocument() != null) goto L41;
        if (TextUtils.isEmpty(r8) == true) goto L60;
    L41:
        if (TextUtils.isEmpty(r8) == true) goto L53;
        if (r0.getId() >= 0) goto L53;
        if (r8.startsWith("content://") == true) goto L53;
        File r9 = new File(r8);
        if (r9.exists() == true) goto L49;
    L50:
        BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Локальный аудиофайл был перемещён или удалён", "Local audio file was moved or deleted")).show();
        return;
    L49:
        if (r9.length() == 0) goto L50;
    L53:
        if (MediaController.getInstance().iosgramSetPlaylist(IosgramMusicLibrary.messages(r4), r0) == true) goto L56;
        BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Не удалось воспроизвести трек", "Unable to play this track")).show();
        return;
    L56:
        MiniPlayer r3 = this.miniPlayer;
        if (r3 == null) goto L64;
        r3.update();
        return;
    L64:
        return;
    L60:
        BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Исходный аудиофайл недоступен или удалён", "Audio file is unavailable or was deleted")).show();
        return;
    L32:
        if (r0.messageOwner == null) goto L34;
        r8 = r0.messageOwner.attachPath;
        goto L34
    L25:
        if (r5.isBotCallbackTrack() == false) goto L28;
        IosgramMusicBots.resolveAndPlayCallbackTrack(this, r5, new IosgramMyMusicActivity$$ExternalSyntheticLambda25(this));
        return;
    L28:
        r0 = r5.mo();
        goto L30
    }

    private /* synthetic */ void lambda$play$13() {
        Adapter r0 = this.adapter;
        if (r0 == null) goto L5;
        r0.notifyDataSetChanged();
    L5:
        MiniPlayer r1 = this.miniPlayer;
        if (r1 == null) goto L9;
        r1.update();
        return;
    }

    private boolean picked(IosgramMusicLibrary.Track r4) {
        IosgramMusicLibrary.Playlist r3 = lib().playlist(this.playlistId);
        if (r3 != null) goto L5;
        return false;
    L5:
        if (r3.docs.contains(Long.valueOf(r4.docId)) == false) goto L10;
        return true;
    L10:
        return false;
    }

    private void togglePick(IosgramMusicLibrary.Track r5) {
        IosgramMusicLibrary.Playlist r0 = lib().playlist(this.playlistId);
        if (r0 != null) goto L6;
        return;
    L6:
        if (r0.docs.contains(Long.valueOf(r5.docId)) == false) goto L9;
        lib().removeFromPlaylist(r0, r5.docId);
        return;
    L9:
        lib().addToPlaylist(r0, r5.mo());
    }

    private void showTrackMenu(final View r10, final IosgramMusicLibrary.Track r11) {
        if (r11 != null) goto L4;
        return;
    L4:
        if (getParentActivity() == null) goto L53;
        final MessageObject r0 = r11.mo();
        int r1 = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        boolean r2 = IosgramMusicLikes.isLiked(r0);
        MessageObject r3 = MediaController.getInstance().getPlayingMessageObject();
        ItemOptions r4 = ItemOptions.makeOptions(this, r10);
        if (r3 == null) goto L14;
        if (r3.isMusic() == false) goto L14;
        if (r0 == null) goto L14;
        if (MediaController.getInstance().isPlayingMessage(r0) == true) goto L14;
        r4.add(new IosgramMusicGlyph(16, 24, r1), IosgramConfig.t("Воспроизвести далее", "Play Next"), new IosgramMyMusicActivity$$ExternalSyntheticLambda37(this, r0));
        r4.add(new IosgramMusicGlyph(3, 24, r1), IosgramConfig.t("В конец очереди", "Play Later"), new IosgramMyMusicActivity$$ExternalSyntheticLambda38(this, r0));
    L14:
        if (r2 == false) goto L16;
        int r6 = 15;
    L17:
        IosgramMusicGlyph r5 = new IosgramMusicGlyph(r6, 24, r1);
        if (r2 == false) goto L20;
        String r7 = "Убрать из любимых";
        String r8 = "Remove from Favourites";
    L21:
        r4.add(r5, IosgramConfig.t(r7, r8), new IosgramMyMusicActivity$$ExternalSyntheticLambda39(r0));
        r4.add(new IosgramMusicGlyph(0, 24, r1), IosgramConfig.t("Добавить в плейлист…", "Add to a Playlist…"), new IosgramMyMusicActivity$$ExternalSyntheticLambda40(this, r10, r0));
        if (r11.album != null) goto L26;
        if (TextUtils.isEmpty(r11.artist) == false) goto L26;
    L31:
        if (r11.safLocal == true) goto L36;
        if (lib().track(r11.docId) == null) goto L36;
        r4.add(R$drawable.msg_edit, IosgramConfig.t("Изменить…", "Edit…"), new IosgramMyMusicActivity$$ExternalSyntheticLambda42(this, r11));
    L36:
        if (r11.safLocal == true) goto L38;
        r4.add(R$drawable.msg_message, IosgramConfig.t("Показать в чате", "Show in Chat"), new IosgramMyMusicActivity$$ExternalSyntheticLambda43(this, r0));
        r4.add(R$drawable.msg_shareout, IosgramConfig.t("Поделиться песней…", "Share Song…"), new IosgramMyMusicActivity$$ExternalSyntheticLambda45(this, r0));
    L38:
        int r12 = this.mode;
        if (r12 != 9) goto L46;
        if (this.playlistId <= 0) goto L46;
        final IosgramMusicLibrary.Playlist r13 = lib().playlist(this.playlistId);
        if (r13 == null) goto L50;
        r4.add(R$drawable.msg_delete, IosgramConfig.t("Удалить из плейлиста", "Remove from Playlist"), true, new IosgramMyMusicActivity$$ExternalSyntheticLambda46(this, r13, r11));
    L50:
        r4.setGravity(5).show();
        return;
    L46:
        if (r12 == 6) goto L50;
        if (r11.safLocal == true) goto L50;
        r4.add(R$drawable.msg_delete, IosgramConfig.t("Удалить из Моей музыки", "Remove from My Music"), true, new IosgramMyMusicActivity$$ExternalSyntheticLambda47(this, r11, r0));
    L26:
        if (this.mode == 7) goto L31;
        if (TextUtils.isEmpty(r11.artist) == true) goto L31;
        r4.add(new IosgramMusicGlyph(1, 24, r1), IosgramConfig.t("Перейти к артисту", "Go to Artist"), new IosgramMyMusicActivity$$ExternalSyntheticLambda41(this, r11));
        goto L31
    L20:
        r7 = "Нравится";
        r8 = "Love";
        goto L21
    L16:
        r6 = 14;
        goto L17
    }

    private /* synthetic */ void lambda$showTrackMenu$14(MessageObject r3) {
        if (MediaController.getInstance().iosgramPlayNext(r3) == false) goto L6;
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Песня будет следующей", "Will play next")).show();
        return;
    }

    private /* synthetic */ void lambda$showTrackMenu$15(MessageObject r3) {
        if (MediaController.getInstance().iosgramPlayLater(r3) == false) goto L6;
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Добавлено в конец очереди", "Added to end of queue")).show();
        return;
    }

    static /* synthetic */ void lambda$showTrackMenu$16(MessageObject r0) {
        IosgramMusicLikes.toggle(r0);
    }

    private /* synthetic */ void lambda$showTrackMenu$17(View r1, MessageObject r2) {
        showAddToPlaylist(r1, r2);
    }

    private /* synthetic */ void lambda$showTrackMenu$18(IosgramMusicLibrary.Track r5) {
        presentFragment(new IosgramMyMusicActivity(7, r5.artistOrUnknown(), 0));
    }

    private /* synthetic */ void lambda$showTrackMenu$19(IosgramMusicLibrary.Track r4) {
        IosgramMusicEditSheet.editTrack(this, lib().track(r4.docId));
    }

    private /* synthetic */ void lambda$showTrackMenu$20(MessageObject r1) {
        openMessage(r1);
    }

    private /* synthetic */ void lambda$showTrackMenu$21(MessageObject r8) {
        if (getParentActivity() == null) goto L7;
        if (r8 == null) goto L8;
        showDialog(ShareAlert.createShareAlert(getParentActivity(), r8, null, false, null, false));
        return;
    L8:
        return;
    }

    private /* synthetic */ void lambda$showTrackMenu$22(IosgramMusicLibrary.Playlist r3, IosgramMusicLibrary.Track r4) {
        lib().removeFromPlaylist(r3, r4.docId);
    }

    private /* synthetic */ void lambda$showTrackMenu$23(IosgramMusicLibrary.Track r1, MessageObject r2) {
        lib().remove(r1);
        if (IosgramMusicLikes.isLiked(r2) == false) goto L6;
        IosgramMusicLikes.toggle(r2);
        return;
    }

    private void showAlbumMenu(View r8, final IosgramMusicLibrary.Album r9) {
        int r0 = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        ItemOptions r10 = ItemOptions.makeOptions(this, r8);
        r10.add(new IosgramMusicGlyph(5, 24, r0), IosgramConfig.t("Слушать", "Play"), new IosgramMyMusicActivity$$ExternalSyntheticLambda30(this, r9));
        r10.add(new IosgramMusicGlyph(8, 24, r0), IosgramConfig.t("Перемешать", "Shuffle"), new IosgramMyMusicActivity$$ExternalSyntheticLambda31(this, r9));
        r10.add(new IosgramMusicGlyph(4, 24, r0), IosgramConfig.t("Скачать весь альбом", "Download Album"), new IosgramMyMusicActivity$$ExternalSyntheticLambda32(this, r9));
        final boolean r1 = !r9.tracks.isEmpty();
        Iterator<IosgramMusicLibrary.Track> r5 = r9.tracks.iterator();
    L4:
        if (r5.hasNext() == false) goto L9;
        if (IosgramMusicLikes.isLiked(r5.next().mo()) == true) goto L4;
        r1 = false;
    L9:
        if (r1 == false) goto L11;
        int r6 = 15;
    L12:
        IosgramMusicGlyph r7 = new IosgramMusicGlyph(r6, 24, r0);
        if (r1 == false) goto L15;
        String r2 = "Убрать из любимых";
        String r3 = "Remove from Favourites";
    L16:
        r10.add(r7, IosgramConfig.t(r2, r3), new IosgramMyMusicActivity$$ExternalSyntheticLambda34(this, r9, r1));
        r10.add(R$drawable.msg_edit, IosgramConfig.t("Изменить альбом…", "Edit Album…"), new IosgramMyMusicActivity$$ExternalSyntheticLambda35(this, r9));
        r10.add(R$drawable.msg_delete, IosgramConfig.t("Удалить из Моей музыки", "Remove from My Music"), true, new IosgramMyMusicActivity$$ExternalSyntheticLambda36(this, r9));
        r10.setGravity(5).show();
        return;
    L15:
        r2 = "Нравится";
        r3 = "Love";
        goto L16
    L11:
        r6 = 14;
        goto L12
    }

    private /* synthetic */ void lambda$showAlbumMenu$24(IosgramMusicLibrary.Album r3) {
        play(r3.tracks, null, Boolean.FALSE);
    }

    private /* synthetic */ void lambda$showAlbumMenu$25(IosgramMusicLibrary.Album r3) {
        play(r3.tracks, null, Boolean.TRUE);
    }

    private /* synthetic */ void lambda$showAlbumMenu$26(IosgramMusicLibrary.Album r7) {
        Iterator<IosgramMusicLibrary.Track> r8 = r7.tracks.iterator();
        int r1 = 0;
    L4:
        if (r8.hasNext() == false) goto L11;
        IosgramMusicLibrary.Track r2 = r8.next();
        MessageObject r3 = r2.mo();
        if (lib().isDownloaded(r2) == true) goto L4;
        if (r3 == null) goto L4;
        if (r3.getDocument() == null) goto L4;
        FileLoader.getInstance(this.currentAccount).loadFile(r3.getDocument(), r3, 1, 0);
        r1 = r1 + 1;
        goto L4
    L11:
        BulletinFactory r6 = BulletinFactory.of(this);
        int r9 = R$raw.ic_download;
        if (r1 <= 0) goto L14;
        String r0 = IosgramConfig.t("Загрузка альбома начата (" + r1 + ")", "Downloading album (" + r1 + ")");
    L15:
        r6.createSimpleBulletin(r9, r0).show();
        return;
    L14:
        r0 = IosgramConfig.t("Все песни альбома уже загружены", "Album already downloaded");
        goto L15
    }

    private /* synthetic */ void lambda$showAlbumMenu$27(IosgramMusicLibrary.Album r3, boolean r4) {
        Iterator r5 = new ArrayList(r3.tracks).iterator();
    L4:
        if (r5.hasNext() == false) goto L10;
        MessageObject r0 = ((IosgramMusicLibrary.Track) r5.next()).mo();
        if (r0 == null) goto L4;
        if (IosgramMusicLikes.isLiked(r0) != r4) goto L4;
        IosgramMusicLikes.toggle(r0);
        goto L4
    L10:
        BulletinFactory r2 = BulletinFactory.of(this);
        int r6 = R$raw.contact_check;
        if (r4 == false) goto L13;
        String r7 = IosgramConfig.t("Альбом убран из любимых", "Album removed from Favourites");
    L14:
        r2.createSimpleBulletin(r6, r7).show();
        return;
    L13:
        r7 = IosgramConfig.t("Песни альбома добавлены в «Любимые песни»", "Album songs added to Favourite Songs");
        goto L14
    }

    private /* synthetic */ void lambda$showAlbumMenu$28(IosgramMusicLibrary.Album r1) {
        IosgramMusicEditSheet.editAlbum(this, r1);
    }

    private /* synthetic */ void lambda$showAlbumMenu$30(final IosgramMusicLibrary.Album r5) {
        AlertDialog r6 = new AlertDialog.Builder(getParentActivity(), getResourceProvider()).setTitle(IosgramConfig.t("Удалить альбом?", "Remove Album?")).setMessage(IosgramConfig.t("Альбом «" + r5.title + "» пропадёт из Моей музыки. Сами сообщения в чатах останутся.", "“" + r5.title + "” will be removed from My Music. The messages in your chats stay.")).setPositiveButton(IosgramConfig.t("Удалить", "Remove"), new IosgramMyMusicActivity$$ExternalSyntheticLambda19(this, r5)).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).create();
        showDialog(r6);
        View r7 = r6.getButton(-1);
        if ((r7 instanceof TextView) == false) goto L6;
        ((TextView) r7).setTextColor(Theme.getColor(Theme.key_text_RedBold, getResourceProvider()));
        return;
    }

    private /* synthetic */ void lambda$showAlbumMenu$29(IosgramMusicLibrary.Album r2, AlertDialog r3, int r4) {
        ArrayList r5 = new ArrayList(r2.tracks);
        Iterator r6 = r5.iterator();
    L4:
        if (r6.hasNext() == false) goto L10;
        MessageObject r7 = ((IosgramMusicLibrary.Track) r6.next()).mo();
        if (r7 == null) goto L4;
        if (IosgramMusicLikes.isLiked(r7) == false) goto L4;
        IosgramMusicLikes.toggle(r7);
        goto L4
    L10:
        lib().removeAll(r5);
        if (this.mode != 8) goto L21;
        finishFragment();
        return;
    }

    private static IosgramMusicLibrary.Track coverTrack(IosgramMusicLibrary.Album r5) {
        Iterator<IosgramMusicLibrary.Track> r0 = r5.tracks.iterator();
    L3:
        TLRPC.Document r2 = null;
        if (r0.hasNext() == false) goto L17;
        IosgramMusicLibrary.Track r1 = r0.next();
        if (r1.messageOwner == null) goto L8;
        r2 = MessageObject.getDocument(r1.messageOwner);
    L8:
        if (r2 == null) goto L3;
        if (IosgramMusicEdits.cover(r2.id) != null) goto L15;
        TLRPC.PhotoSize r3 = FileLoader.getClosestPhotoSizeWithSize(r2.thumbs, 360);
        if ((r3 instanceof TLRPC.TL_photoSize) == true) goto L15;
        if ((r3 instanceof TLRPC.TL_photoSizeProgressive) == false) goto L3;
    L15:
        return r1;
    L17:
        if (r5.tracks.isEmpty() == false) goto L20;
        return null;
    L20:
        return r5.tracks.get(0);
    }

    void onEdited(String r5) {
        lib().editsChanged();
        if (this.mode != 8) goto L9;
        if (r5 != null) goto L6;
        return;
    L6:
        if (r5.equals(this.param) == true) goto L11;
        presentFragment(new IosgramMyMusicActivity(8, r5, 0), true);
        return;
    L11:
        return;
    }

    private void showAddToPlaylist(View r8, final MessageObject r9) {
        ItemOptions r10 = ItemOptions.makeOptions(this, r8);
        int r0 = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        r10.add(new IosgramMusicGlyph(9, 24, r0), IosgramConfig.t("Новый плейлист…", "New Playlist…"), new IosgramMyMusicActivity$$ExternalSyntheticLambda14(this, r9));
        Iterator<IosgramMusicLibrary.Playlist> r1 = lib().playlists().iterator();
    L4:
        if (r1.hasNext() == false) goto L6;
        final IosgramMusicLibrary.Playlist r2 = r1.next();
        r10.add(new IosgramMusicGlyph(0, 24, r0), r2.name, new IosgramMyMusicActivity$$ExternalSyntheticLambda15(this, r2, r9));
        goto L4
    L6:
        r10.setGravity(5).show();
    }

    private /* synthetic */ void lambda$showAddToPlaylist$32(final MessageObject r2) {
        askPlaylistName(null, null, new IosgramMyMusicActivity$$ExternalSyntheticLambda1(this, r2));
    }

    private /* synthetic */ void lambda$showAddToPlaylist$31(MessageObject r4, String r5) {
        lib().addToPlaylist(lib().createPlaylist(r5), r4);
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Добавлено в «" + r5 + "»", "Added to “" + r5 + "”")).show();
    }

    private /* synthetic */ void lambda$showAddToPlaylist$33(IosgramMusicLibrary.Playlist r4, MessageObject r5) {
        boolean r6 = lib().addToPlaylist(r4, r5);
        BulletinFactory r3 = BulletinFactory.of(this);
        int r0 = R$raw.contact_check;
        if (r6 == false) goto L5;
        String r7 = IosgramConfig.t("Добавлено в «" + r4.name + "»", "Added to “" + r4.name + "”");
    L6:
        r3.createSimpleBulletin(r0, r7).show();
        return;
    L5:
        r7 = IosgramConfig.t("Песня уже в этом плейлисте", "Already in this playlist");
        goto L6
    }

    public void onActivityResultFragment(int r3, int r4, Intent r5) {
        super.onActivityResultFragment(r3, r4, r5);
        if (r3 == 21057) goto L5;
        return;
    L5:
        if (getParentActivity() == null) goto L9;
        IosgramSafMusic.handleActivityResult(getParentActivity(), r3, r4, r5, new IosgramMyMusicActivity$$ExternalSyntheticLambda7(this));
        return;
    }

    private /* synthetic */ void lambda$onActivityResultFragment$34() {
        rebuild();
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Локальная папка подключена", "Local folder connected")).show();
    }

    private void showSafManageMenu() {
        ItemOptions r0 = ItemOptions.makeOptions(this, this.simpleActionBar);
        r0.add(new IosgramMusicGlyph(9, 24, Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider())), IosgramConfig.t("Подключить папку…", "Connect Folder…"), new IosgramMyMusicActivity$$ExternalSyntheticLambda0(this));
        r0.add(R$drawable.msg_retry, IosgramConfig.t("Пересканировать папки", "Rescan Folders"), new IosgramMyMusicActivity$$ExternalSyntheticLambda11(this));
        Iterator<String> r1 = IosgramSafMusic.getFolderUris().iterator();
    L4:
        if (r1.hasNext() == false) goto L9;
        final String r2 = r1.next();
        String r3 = Uri.decode(r2);
        if (r3.length() <= 36) goto L8;
        r3 = "…" + r3.substring(r3.length() - 35);
    L8:
        r0.add(R$drawable.msg_delete, IosgramConfig.t("Отключить ", "Remove ") + r3, true, new IosgramMyMusicActivity$$ExternalSyntheticLambda22(this, r2));
        goto L4
    L9:
        r0.setGravity(5).show();
    }

    private /* synthetic */ void lambda$showSafManageMenu$35() {
        IosgramSafMusic.requestAddFolder(this);
    }

    private /* synthetic */ void lambda$showSafManageMenu$37() {
        IosgramSafMusic.rescanAllFolders(new IosgramMyMusicActivity$$ExternalSyntheticLambda20(this));
    }

    private /* synthetic */ void lambda$showSafManageMenu$36() {
        rebuild();
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Папки обновлены", "Folders rescanned")).show();
    }

    private /* synthetic */ void lambda$showSafManageMenu$38(String r2) {
        IosgramSafMusic.removeFolder(r2, new IosgramMyMusicActivity$$ExternalSyntheticLambda50(this));
    }

    private void showPlaylistMenu() {
        long r0 = this.playlistId;
        if (r0 < 0) goto L5;
        IosgramMusicLibrary.Playlist r1 = lib().playlist(this.playlistId);
        if (r1 != null) goto L19;
        return;
    L19:
        showPlaylistRowMenu(this.simpleActionBar, r1);
        return;
    L5:
        if (r0 != (-1)) goto L8;
        final String r2 = IosgramConfig.t("Любимые песни", "Favourite Songs");
    L14:
        ItemOptions.makeOptions(this, this.simpleActionBar).add(R$drawable.msg_shareout, IosgramConfig.t("Экспорт в .m3u8", "Export as .m3u8"), new IosgramMyMusicActivity$$ExternalSyntheticLambda17(this, r2)).add(R$drawable.msg_shareout, IosgramConfig.t("Экспорт в .json", "Export as .json"), new IosgramMyMusicActivity$$ExternalSyntheticLambda18(this, r2)).setGravity(5).show();
        return;
    L8:
        if (r0 != (-2)) goto L11;
        r2 = IosgramConfig.t("Топ-25 хитов", "Top 25 Most Played");
        goto L14
    L11:
        if (r0 != (-3)) goto L13;
        r2 = IosgramConfig.t("Недавно добавленные", "Recently Added");
        goto L14
    L13:
        r2 = IosgramConfig.t("Редко слушаемые", "Rarely Played");
        goto L14
    }

    private /* synthetic */ void lambda$showPlaylistMenu$39(String r4) {
        IosgramSafMusic.exportPlaylist(getParentActivity(), this.currentAccount, r4, this.pageTracks, false);
    }

    private /* synthetic */ void lambda$showPlaylistMenu$40(String r4) {
        IosgramSafMusic.exportPlaylist(getParentActivity(), this.currentAccount, r4, this.pageTracks, true);
    }

    private void showPlaylistRowMenu(View r5, final IosgramMusicLibrary.Playlist r6) {
        int r0 = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        ItemOptions.makeOptions(this, r5).add(new IosgramMusicGlyph(9, 24, r0), IosgramConfig.t("Добавить музыку", "Add Music"), new IosgramMyMusicActivity$$ExternalSyntheticLambda2(this, r6)).add(R$drawable.msg_shareout, IosgramConfig.t("Экспорт в .m3u8", "Export as .m3u8"), new IosgramMyMusicActivity$$ExternalSyntheticLambda3(this, r6)).add(R$drawable.msg_shareout, IosgramConfig.t("Экспорт в .json", "Export as .json"), new IosgramMyMusicActivity$$ExternalSyntheticLambda4(this, r6)).add(R$drawable.msg_edit, IosgramConfig.t("Переименовать", "Rename"), new IosgramMyMusicActivity$$ExternalSyntheticLambda5(this, r6)).add(R$drawable.msg_delete, IosgramConfig.t("Удалить плейлист", "Delete Playlist"), true, new IosgramMyMusicActivity$$ExternalSyntheticLambda6(this, r6)).setGravity(5).show();
    }

    private /* synthetic */ void lambda$showPlaylistRowMenu$41(IosgramMusicLibrary.Playlist r5) {
        presentFragment(new IosgramMyMusicActivity(10, null, r5.id));
    }

    private /* synthetic */ void lambda$showPlaylistRowMenu$42(IosgramMusicLibrary.Playlist r4) {
        IosgramSafMusic.exportPlaylist(getParentActivity(), this.currentAccount, r4.name, lib().tracksOf(r4), false);
    }

    private /* synthetic */ void lambda$showPlaylistRowMenu$43(IosgramMusicLibrary.Playlist r4) {
        IosgramSafMusic.exportPlaylist(getParentActivity(), this.currentAccount, r4.name, lib().tracksOf(r4), true);
    }

    private /* synthetic */ void lambda$showPlaylistRowMenu$44(IosgramMusicLibrary.Playlist r1, String r2) {
        lib().renamePlaylist(r1, r2);
    }

    private /* synthetic */ void lambda$showPlaylistRowMenu$45(final IosgramMusicLibrary.Playlist r4) {
        askPlaylistName(IosgramConfig.t("Переименовать плейлист", "Rename Playlist"), r4.name, new IosgramMyMusicActivity$$ExternalSyntheticLambda48(this, r4));
    }

    private /* synthetic */ void lambda$showPlaylistRowMenu$47(final IosgramMusicLibrary.Playlist r5) {
        AlertDialog r6 = new AlertDialog.Builder(getParentActivity(), getResourceProvider()).setTitle(IosgramConfig.t("Удалить плейлист?", "Delete Playlist?")).setMessage(IosgramConfig.t("Плейлист «" + r5.name + "» будет удалён. Песни останутся в Моей музыке.", "“" + r5.name + "” will be deleted. The songs stay in My Music.")).setPositiveButton(IosgramConfig.t("Удалить", "Delete"), new IosgramMyMusicActivity$$ExternalSyntheticLambda29(this, r5)).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).create();
        showDialog(r6);
        View r7 = r6.getButton(-1);
        if ((r7 instanceof TextView) == false) goto L6;
        ((TextView) r7).setTextColor(Theme.getColor(Theme.key_text_RedBold, getResourceProvider()));
        return;
    }

    private /* synthetic */ void lambda$showPlaylistRowMenu$46(IosgramMusicLibrary.Playlist r1, AlertDialog r2, int r3) {
        lib().deletePlaylist(r1);
        if (this.mode != 9) goto L6;
        finishFragment();
        return;
    }

    private void askPlaylistName(String r12, String r13, final NameCallback r14) {
        Activity r0 = getParentActivity();
        if (r0 != null) goto L5;
        return;
    L5:
        final EditTextBoldCursor r1 = new EditTextBoldCursor(r0);
        IosFonts.textViewSetTextSize(r1, 1, 17.0f);
        IosFonts.textViewSetTypeface(r1, IosFonts.regular());
        r1.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        r1.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        r1.setHint(IosgramConfig.t("Название плейлиста", "Playlist Name"));
        r1.setSingleLine(true);
        r1.setInputType(16385);
        r1.setImeOptions(6);
        r1.setCursorColor(accent());
        r1.setCursorSize(AndroidUtilities.dp(20.0f));
        r1.setCursorWidth(1.5f);
        GradientDrawable r2 = new GradientDrawable();
        r2.setCornerRadius(AndroidUtilities.dp(10.0f));
        if (Theme.isCurrentThemeDark() == false) goto L8;
        int r5 = -13882322;
    L9:
        r2.setColor(r5);
        r1.setBackground(r2);
        r1.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f));
        if (r13 == null) goto L12;
        r1.setText(r13);
        r1.setSelection(r13.length());
    L12:
        FrameLayout r3 = new FrameLayout(r0);
        r3.addView(r1, LayoutHelper.createFrame(-1, -2.0f, 48, 22.0f, 6.0f, 22.0f, 4.0f));
        final AlertDialog[] r4 = new AlertDialog[1];
        final Runnable r6 = new IosgramMyMusicActivity$$ExternalSyntheticLambda51(r1, r4, r14);
        AlertDialog.Builder r15 = new AlertDialog.Builder(r0, getResourceProvider());
        if (r12 != null) goto L15;
        r12 = IosgramConfig.t("Новый плейлист", "New Playlist");
    L15:
        AlertDialog.Builder r16 = r15.setTitle(r12).setView(r3);
        if (r13 == null) goto L18;
        String r17 = "Готово";
        String r18 = "Done";
    L19:
        final AlertDialog r19 = r16.setPositiveButton(IosgramConfig.t(r17, r18), null).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).create();
        r4[0] = r19;
        r19.setOnShowListener(new IosgramMyMusicActivity$$ExternalSyntheticLambda52(r19, r6, r1));
        r1.setOnEditorActionListener(new IosgramMyMusicActivity$$ExternalSyntheticLambda53(r6));
        showDialog(r19);
        return;
    L18:
        r17 = "Создать";
        r18 = "Create";
        goto L19
    L8:
        r5 = -1052684;
        goto L9
    }

    static /* synthetic */ void lambda$askPlaylistName$48(EditTextBoldCursor r2, AlertDialog[] r3, NameCallback r4) {
        if (r2.getText() != null) goto L5;
        String r0 = "";
    L7:
        if (r0.isEmpty() == false) goto L10;
        AndroidUtilities.shakeViewSpring(r2, -4.0f);
        return;
    L10:
        AlertDialog r5 = r3[0];
        if (r5 == null) goto L14;
        r5.dismiss();
    L14:
        if (r0.length() <= 64) goto L16;
        r0 = r0.substring(0, 64);
    L16:
        r4.onName(r0);
        return;
    L5:
        r0 = r2.getText().toString().trim();
        goto L7
    }

    static /* synthetic */ void lambda$askPlaylistName$50(AlertDialog r0, final Runnable r1, EditTextBoldCursor r2, DialogInterface r3) {
        View r4 = r0.getButton(-1);
        if (r4 == null) goto L5;
        r4.setOnClickListener(new IosgramMyMusicActivity$$ExternalSyntheticLambda21(r1));
    L5:
        r2.requestFocus();
        AndroidUtilities.showKeyboard(r2);
    }

    static /* synthetic */ void lambda$askPlaylistName$49(Runnable r0, View r1) {
        r0.run();
    }

    static /* synthetic */ boolean lambda$askPlaylistName$51(Runnable r0, TextView r1, int r2, KeyEvent r3) {
        if (r2 == 6) goto L9;
        if (r3 != null) goto L6;
        return false;
    L6:
        if (r3.getKeyCode() == 66) goto L9;
        return false;
    L9:
        r0.run();
        return true;
    }

    private void openMessage(MessageObject r5) {
        if (r5 != null) goto L4;
        return;
    L4:
        if (r5.currentAccount != this.currentAccount) goto L15;
        long r0 = r5.getDialogId();
        Bundle r2 = new Bundle();
        if (DialogObject.isEncryptedDialog(r0) == false) goto L9;
        r2.putInt("enc_id", DialogObject.getEncryptedChatId(r0));
    L12:
        r2.putInt("message_id", r5.getId());
        presentFragment(new ChatActivity(r2));
        return;
    L9:
        if (DialogObject.isUserDialog(r0) == false) goto L11;
        r2.putLong("user_id", r0);
        goto L12
    L11:
        r2.putLong("chat_id", -r0);
        goto L12
    }

    private static int rowColor(int r1) {
        if (IosgramAccent.accentIcons() == true) goto L5;
        if (r1 != 0) goto L10;
        return -27392;
    L10:
        if (r1 != 1) goto L14;
        return -53931;
    L14:
        if (r1 != 2) goto L18;
        return -10987818;
    L18:
        if (r1 != 3) goto L22;
        return -16745729;
    L22:
        if (r1 != 14) goto L26;
        return -50384;
    L26:
        if (r1 != 4) goto L30;
        return -13318311;
    L30:
        return accent();
    L5:
        return accent();
    }
}
