package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramMusicEditSheet extends IosgramSheet implements NotificationCenter.NotificationCenterDelegate {
    private static final int REQ_COVER = 7702;
    private final IosgramMusicLibrary.Album album;
    private EditTextBoldCursor albumField;
    private final ArrayList<IosgramMusicLibrary.Track> albumTracks;
    private EditTextBoldCursor artistField;
    private boolean coverCleared;
    private final BackupImageView coverImage;
    private final IosgramMyMusicActivity fragment;
    private String newCover;
    private final HashSet<Long> removedTracks;
    private EditTextBoldCursor titleField;
    private final IosgramMusicLibrary.Track track;
    private LinearLayout tracksCard;

    private static class MaxHeightScroll extends ScrollView {
        MaxHeightScroll(Context r1) {
            super(r1);
            setVerticalScrollBarEnabled(false);
            setOverScrollMode(2);
        }

        @Override // android.widget.ScrollView, android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec((int) (AndroidUtilities.displaySize.y * 0.62f), Integer.MIN_VALUE));
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$-A-bJrrym3vmpAxqrBY845ulWXc, reason: not valid java name */
    public static /* synthetic */ void m3815$r8$lambda$AbJrrym3vmpAxqrBY845ulWXc(IosgramMusicEditSheet r0, View r1) {
        r0.lambda$new$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$4aA6yBmhN90AqRrzubhlXM2ayPs(IosgramMusicEditSheet r0, View r1) {
        r0.lambda$rebuildTracks$5(r1);
    }

    public static /* synthetic */ void $r8$lambda$6UvJ5tHMp5pW3rYDuRQga2DwfCg(IosgramMusicEditSheet r0, View r1) {
        r0.lambda$addReset$3(r1);
    }

    public static /* synthetic */ void $r8$lambda$Am650pkNSQG3NHOvS7LSnzCnnic(IosgramMusicEditSheet r0, Uri r1) {
        r0.lambda$didReceivedNotification$9(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$AxXLgWy0uOWOUQLXc-Z6KPaaggA, reason: not valid java name */
    public static /* synthetic */ void m3816$r8$lambda$AxXLgWy0uOWOUQLXcZ6KPaaggA(IosgramMusicEditSheet r0, IosgramMusicLibrary.Track r1, View r2) {
        r0.lambda$rebuildTracks$4(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$FQHihZ9lTVZeE4Rg03j411O4G7s(IosgramMusicEditSheet r0, View r1) {
        r0.lambda$new$1(r1);
    }

    public static /* synthetic */ void $r8$lambda$bRPbVtKxRU8rP_galeO_cKkdlQI(IosgramMusicEditSheet r0, String r1, String r2, String r3, String r4, String r5, IosgramMusicEdits.Edit r6) {
        r0.lambda$save$12(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$i7MJDsAXg7keeK2Gb55b5cF_MOU(IosgramMusicEditSheet r0, ArrayList r1, HashSet r2, IosgramSheet r3, View r4) {
        r0.lambda$showSongPicker$7(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$pDWa9z6R3dMFSad8wCtt2iCR8Oc(IosgramMusicEditSheet r0, String r1) {
        r0.lambda$didReceivedNotification$8(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$pX1Eoc2X5G_k9t-ixEpZCb0QPEY, reason: not valid java name */
    public static /* synthetic */ void m3817$r8$lambda$pX1Eoc2X5G_k9tixEpZCb0QPEY(IosgramMusicEditSheet r0, String r1, String r2, IosgramMusicLibrary.Track r3, IosgramMusicEdits.Edit r4) {
        r0.lambda$save$14(r1, r2, r3, r4);
    }

    /* JADX INFO: renamed from: $r8$lambda$rr4MQFo5Z2Ku9Yrk-HiHouxfCT8, reason: not valid java name */
    public static /* synthetic */ void m3818$r8$lambda$rr4MQFo5Z2Ku9YrkHiHouxfCT8(IosgramMusicEditSheet r0, View r1) {
        r0.lambda$new$2(r1);
    }

    public static void editTrack(IosgramMyMusicActivity r2, IosgramMusicLibrary.Track r3) {
        if (r2 == null) goto L8;
        if (r3 != null) goto L5;
        return;
    L5:
        if (r2.getParentActivity() == null) goto L10;
        new IosgramMusicEditSheet(r2, r3, null).show();
        return;
    L10:
        return;
    }

    public static void editAlbum(IosgramMyMusicActivity r2, IosgramMusicLibrary.Album r3) {
        if (r2 == null) goto L10;
        if (r3 != null) goto L5;
        return;
    L5:
        if (r3.tracks.isEmpty() == false) goto L7;
        return;
    L7:
        if (r2.getParentActivity() == null) goto L13;
        new IosgramMusicEditSheet(r2, null, r3).show();
        return;
    L13:
        return;
    }

    private IosgramMusicEditSheet(IosgramMyMusicActivity r21, IosgramMusicLibrary.Track r22, IosgramMusicLibrary.Album r23) {
        Activity r1 = r21.getParentActivity();
        if (r23 == null) goto L5;
        String r2 = "Изменить альбом";
        String r3 = "Edit Album";
    L6:
        super(r1, IosgramConfig.t(r2, r3));
        ArrayList<IosgramMusicLibrary.Track> r4 = new ArrayList();
        this.albumTracks = r4;
        this.removedTracks = new HashSet();
        this.fragment = r21;
        this.track = r22;
        this.album = r23;
        Context r5 = getContext();
        if (r23 == null) goto L9;
        r4.addAll(r23.tracks);
    L9:
        MaxHeightScroll r6 = new MaxHeightScroll(r5);
        LinearLayout r8 = new LinearLayout(r5);
        r8.setOrientation(1);
        r6.addView(r8);
        this.content.addView(r6, LayoutHelper.createLinear(-1, -2));
        FrameLayout r7 = new FrameLayout(r5);
        r7.setOutlineProvider(new AnonymousClass1(this));
        r7.setClipToOutline(true);
        GradientDrawable.Orientation r9 = GradientDrawable.Orientation.TOP_BOTTOM;
        if (dark() == false) goto L12;
        int[] r10 = {-12961220, -13882322};
    L13:
        r7.setBackground(new GradientDrawable(r9, r10));
        ImageView r11 = new ImageView(r5);
        r11.setScaleType(ImageView.ScaleType.CENTER);
        if (dark() == false) goto L16;
        int r12 = -7434605;
    L17:
        r11.setImageDrawable(new IosgramMusicGlyph(3, 44, r12));
        r7.addView(r11, LayoutHelper.createFrame(-1, -1.0f));
        View r13 = new BackupImageView(r5);
        this.coverImage = r13;
        r13.getImageReceiver().setCrossfadeDuration(220);
        r7.addView(r13, LayoutHelper.createFrame(-1, -1.0f));
        r7.setOnClickListener(new IosgramMusicEditSheet$$ExternalSyntheticLambda10(this));
        r8.addView(r7, LayoutHelper.createLinear(132, 132, 1, 0, 4, 0, 0));
        TextView r14 = new TextView(r5);
        IosFonts.textViewSetTypeface(r14, IosFonts.regular());
        IosFonts.textViewSetTextSize(r14, 1, 16.0f);
        r14.setTextColor(IosColors.accent());
        r14.setGravity(17);
        r14.setText(IosgramConfig.t("Изменить обложку", "Change Cover"));
        r14.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f));
        r14.setOnClickListener(new IosgramMusicEditSheet$$ExternalSyntheticLambda11(this));
        r8.addView(r14, LayoutHelper.createLinear(-2, -2, 1, 0, 2, 0, 10));
        bindCover();
        LinearLayout r15 = card(r5);
        if (r22 == null) goto L22;
        IosgramMusicEdits.Edit r16 = IosgramMusicEdits.get(r22.docId);
        this.titleField = field(r5, r15, IosgramConfig.t("Название", "Title"), r22.title, true);
        this.artistField = field(r5, r15, IosgramConfig.t("Исполнитель", "Artist"), r22.artist, true);
        this.albumField = field(r5, r15, IosgramConfig.t("Альбом", "Album"), r22.album, false);
        r8.addView(r15, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
        if (r16 == null) goto L23;
        addReset(r5, r8);
    L23:
        ButtonWithCounterView r17 = new ButtonWithCounterView(r5, null);
        r17.setText(IosgramConfig.t("Сохранить", "Save"), false);
        r17.setRoundRadius(14);
        r17.setOnClickListener(new IosgramMusicEditSheet$$ExternalSyntheticLambda12(this));
        this.content.addView(r17, LayoutHelper.createLinear(-1, 50, 16.0f, 14.0f, 16.0f, 16.0f));
        return;
    L22:
        this.titleField = field(r5, r15, IosgramConfig.t("Название альбома", "Album Title"), r23.title, true);
        this.artistField = field(r5, r15, IosgramConfig.t("Исполнитель альбома", "Album Artist"), r23.artist, false);
        r8.addView(r15, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
        r8.addView(sectionTitle(r5, IosgramConfig.t("Песни альбома", "Album Songs")), LayoutHelper.createLinear(-1, -2, 16.0f, 22.0f, 16.0f, 0.0f));
        LinearLayout r18 = card(r5);
        this.tracksCard = r18;
        r8.addView(r18, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
        rebuildTracks();
        goto L23
    L16:
        r12 = -5329230;
        goto L17
    L12:
        r10 = new int[]{-1710614, -3026474};
        goto L13
    L5:
        r2 = "Изменить песню";
        r3 = "Edit Song";
        goto L6
    }

    private /* synthetic */ void lambda$new$0(View r1) {
        pickCover();
    }

    private /* synthetic */ void lambda$new$1(View r1) {
        pickCover();
    }

    private /* synthetic */ void lambda$new$2(View r1) {
        save();
    }

    private static LinearLayout card(Context r2) {
        LinearLayout r0 = new LinearLayout(r2);
        r0.setOrientation(1);
        GradientDrawable r3 = new GradientDrawable();
        r3.setCornerRadius(AndroidUtilities.dp(14.0f));
        r3.setColor(cardColor());
        r0.setBackground(r3);
        return r0;
    }

    private EditTextBoldCursor field(final Context r10, LinearLayout r11, String r12, String r13, final boolean r14) {
        FrameLayout r0 = new AnonymousClass2(this, r10, r14);
        TextView r9 = new TextView(r10);
        IosFonts.textViewSetTypeface(r9, IosFonts.regular());
        IosFonts.textViewSetTextSize(r9, 1, 12.0f);
        r9.setTextColor(secondaryText());
        r9.setText(r12);
        r0.addView(r9, LayoutHelper.createFrame(-1, -2.0f, 51, 16.0f, 8.0f, 16.0f, 0.0f));
        EditTextBoldCursor r15 = new EditTextBoldCursor(r10);
        IosFonts.textViewSetTypeface(r15, IosFonts.regular());
        IosFonts.textViewSetTextSize(r15, 1, 17.0f);
        r15.setTextColor(textColor());
        r15.setHintTextColor(secondaryText());
        r15.setHint(r12);
        r15.setSingleLine(true);
        r15.setInputType(8193);
        r15.setBackground(null);
        r15.setPadding(0, 0, 0, 0);
        r15.setCursorColor(IosColors.accent());
        r15.setCursorSize(AndroidUtilities.dp(19.0f));
        r15.setCursorWidth(1.5f);
        if (r13 == null) goto L5;
        r15.setText(r13);
    L5:
        r0.addView(r15, LayoutHelper.createFrame(-1, 28.0f, 51, 16.0f, 26.0f, 16.0f, 8.0f));
        r11.addView(r0, LayoutHelper.createLinear(-1, 62));
        return r15;
    }

    private void addReset(Context r5, LinearLayout r6) {
        TextView r0 = new TextView(r5);
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        IosFonts.textViewSetTextSize(r0, 1, 16.0f);
        r0.setTextColor(-50384);
        r0.setGravity(17);
        r0.setText(IosgramConfig.t("Вернуть исходные данные", "Restore Original"));
        r0.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(4.0f));
        r0.setOnClickListener(new IosgramMusicEditSheet$$ExternalSyntheticLambda4(this));
        r6.addView(r0, LayoutHelper.createLinear(-1, -2));
    }

    private /* synthetic */ void lambda$addReset$3(View r3) {
        IosgramMusicEdits.reset(this.track.docId);
        dismiss();
        this.fragment.onEdited(null);
    }

    private void rebuildTracks() {
        this.tracksCard.removeAllViews();
        final Context r1 = getContext();
        int r3 = 0;
    L4:
        if (r3 >= this.albumTracks.size()) goto L13;
        final IosgramMusicLibrary.Track r4 = this.albumTracks.get(r3);
        final boolean r10 = this.removedTracks.contains(Long.valueOf(r4.docId));
        LinearLayout r11 = new LinearLayout(r1);
        r11.setOrientation(0);
        r11.setGravity(16);
        r11.addView(new AnonymousClass3(this, r1, r10), LayoutHelper.createLinear(44, 44, 16, 6, 0, 0, 0));
        TextView r12 = new TextView(r1);
        IosFonts.textViewSetTypeface(r12, IosFonts.regular());
        IosFonts.textViewSetTextSize(r12, 1, 16.0f);
        if (r10 == false) goto L8;
        int r8 = secondaryText();
    L9:
        r12.setTextColor(r8);
        r12.setSingleLine(true);
        r12.setEllipsize(TextUtils.TruncateAt.END);
        StringBuilder r9 = new StringBuilder();
        r3 = r3 + 1;
        r9.append(r3);
        r9.append(".  ");
        r9.append(r4.title);
        r12.setText(r9.toString());
        if (r10 == false) goto L12;
        r12.setPaintFlags(r12.getPaintFlags() | 16);
    L12:
        r11.addView(r12, LayoutHelper.createLinear(0, -2, 1.0f, 16, 4, 0, 16, 0));
        r11.setOnClickListener(new IosgramMusicEditSheet$$ExternalSyntheticLambda1(this, r4));
        this.tracksCard.addView(r11, LayoutHelper.createLinear(-1, 48));
        goto L4
    L8:
        r8 = textColor();
        goto L9
    L13:
        TextView r5 = new TextView(r1);
        IosFonts.textViewSetTypeface(r5, IosFonts.regular());
        IosFonts.textViewSetTextSize(r5, 1, 16.0f);
        r5.setTextColor(IosColors.accent());
        r5.setGravity(16);
        r5.setText(IosgramConfig.t("Добавить песни…", "Add Songs…"));
        r5.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        r5.setOnClickListener(new IosgramMusicEditSheet$$ExternalSyntheticLambda2(this));
        this.tracksCard.addView(r5, LayoutHelper.createLinear(-1, 48));
    }

    private /* synthetic */ void lambda$rebuildTracks$4(IosgramMusicLibrary.Track r3, View r4) {
        if (this.removedTracks.remove(Long.valueOf(r3.docId)) == true) goto L5;
        this.removedTracks.add(Long.valueOf(r3.docId));
    L5:
        rebuildTracks();
    }

    private /* synthetic */ void lambda$rebuildTracks$5(View r1) {
        showSongPicker();
    }

    private void showSongPicker() {
        Context r1 = getContext();
        final IosgramSheet r2 = new IosgramSheet(r1, IosgramConfig.t("Добавить песни", "Add Songs"));
        HashSet r3 = new HashSet();
        Iterator<IosgramMusicLibrary.Track> r4 = this.albumTracks.iterator();
    L4:
        if (r4.hasNext() == false) goto L6;
        r3.add(Long.valueOf(r4.next().docId));
        goto L4
    L6:
        final ArrayList<IosgramMusicLibrary.Track> r5 = IosgramMusicLibrary.get(this.fragment.getCurrentAccount()).songs();
        final HashSet r6 = new HashSet();
        MaxHeightScroll r7 = new MaxHeightScroll(r1);
        LinearLayout r8 = card(r1);
        r7.addView(r8);
        Iterator<IosgramMusicLibrary.Track> r9 = r5.iterator();
    L8:
        if (r9.hasNext() == false) goto L16;
        final IosgramMusicLibrary.Track r10 = r9.next();
        if (r3.contains(Long.valueOf(r10.docId)) == true) goto L8;
        LinearLayout r11 = new LinearLayout(r1);
        r11.setOrientation(1);
        r11.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(7.0f), AndroidUtilities.dp(48.0f), AndroidUtilities.dp(7.0f));
        TextView r12 = new TextView(r1);
        IosFonts.textViewSetTypeface(r12, IosFonts.regular());
        IosFonts.textViewSetTextSize(r12, 1, 16.0f);
        r12.setTextColor(textColor());
        r12.setSingleLine(true);
        r12.setEllipsize(TextUtils.TruncateAt.END);
        r12.setText(r10.title);
        r11.addView(r12);
        TextView r13 = new TextView(r1);
        IosFonts.textViewSetTypeface(r13, IosFonts.regular());
        IosFonts.textViewSetTextSize(r13, 1, 13.0f);
        r13.setTextColor(secondaryText());
        r13.setSingleLine(true);
        r13.setEllipsize(TextUtils.TruncateAt.END);
        StringBuilder r14 = new StringBuilder();
        r14.append(r10.artistOrUnknown());
        if (TextUtils.isEmpty(r10.album) == false) goto L14;
        String r15 = "";
    L15:
        r14.append(r15);
        r13.setText(r14.toString());
        r11.addView(r13);
        FrameLayout r16 = new FrameLayout(r1);
        r16.addView(r11, LayoutHelper.createFrame(-1, -2.0f));
        final ImageView r17 = new ImageView(r1);
        r17.setScaleType(ImageView.ScaleType.CENTER);
        r17.setImageDrawable(new IosgramMusicGlyph(10, 20, IosColors.accent()).setStrokeUnits(2.4f));
        r17.setVisibility(4);
        r16.addView(r17, LayoutHelper.createFrame(28, 28.0f, 21, 0.0f, 0.0f, 14.0f, 0.0f));
        r16.setOnClickListener(new IosgramMusicEditSheet$$ExternalSyntheticLambda8(r6, r10, r17));
        r8.addView(r16, LayoutHelper.createLinear(-1, -2));
        goto L8
    L14:
        r15 = " — " + r10.album;
        goto L15
    L16:
        r2.content.addView(r7, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
        ButtonWithCounterView r18 = new ButtonWithCounterView(r1, null);
        r18.setText(IosgramConfig.t("Добавить", "Add"), false);
        r18.setRoundRadius(14);
        r18.setOnClickListener(new IosgramMusicEditSheet$$ExternalSyntheticLambda9(this, r5, r6, r2));
        r2.content.addView(r18, LayoutHelper.createLinear(-1, 50, 16.0f, 14.0f, 16.0f, 16.0f));
        r2.show();
    }

    static /* synthetic */ void lambda$showSongPicker$6(HashSet r2, IosgramMusicLibrary.Track r3, ImageView r4, View r5) {
        if (r2.remove(Long.valueOf(r3.docId)) == true) goto L6;
        r2.add(Long.valueOf(r3.docId));
    L6:
        if (r2.contains(Long.valueOf(r3.docId)) == false) goto L8;
        int r6 = 0;
    L9:
        r4.setVisibility(r6);
        return;
    L8:
        r6 = 4;
        goto L9
    }

    private /* synthetic */ void lambda$showSongPicker$7(ArrayList r3, HashSet r4, IosgramSheet r5, View r6) {
        Iterator r7 = r3.iterator();
    L4:
        if (r7.hasNext() == false) goto L8;
        IosgramMusicLibrary.Track r8 = (IosgramMusicLibrary.Track) r7.next();
        if (r4.contains(Long.valueOf(r8.docId)) == false) goto L4;
        this.albumTracks.add(r8);
        goto L4
    L8:
        r5.dismiss();
        rebuildTracks();
    }

    private MessageObject coverMessage() {
        IosgramMusicLibrary.Track r0 = this.track;
        if (r0 != null) goto L5;
        Iterator<IosgramMusicLibrary.Track> r1 = this.albumTracks.iterator();
    L8:
        if (r1.hasNext() == false) goto L14;
        IosgramMusicLibrary.Track r2 = r1.next();
        if (this.removedTracks.contains(Long.valueOf(r2.docId)) == true) goto L8;
        return r2.mo();
    L14:
        if (this.albumTracks.isEmpty() == false) goto L18;
        return null;
    L18:
        return this.albumTracks.get(0).mo();
    L5:
        return r0.mo();
    }

    private void bindCover() {
        MessageObject r9 = coverMessage();
        String r0 = this.newCover;
        if (r0 == null) goto L6;
        this.coverImage.setImage(ImageLocation.getForPath(r0), "264_264", null, null, null, 0, 1, r9);
        return;
    L6:
        if (r9 != null) goto L8;
    L28:
        this.coverImage.clearImage();
        return;
    L8:
        if (r9.getDocument() == null) goto L28;
        if (this.coverCleared == false) goto L12;
        String r1 = null;
    L13:
        if (r1 == null) goto L16;
        String r2 = r1;
        this.coverImage.setImage(ImageLocation.getForPath(r2), "264_264", null, null, null, 0, 1, r9);
        return;
    L16:
        TLRPC.Document r3 = r9.getDocument();
        TLRPC.PhotoSize r4 = FileLoader.getClosestPhotoSizeWithSize(r3.thumbs, 360);
        if ((r4 instanceof TLRPC.TL_photoSize) == false) goto L19;
    L26:
        this.coverImage.setImage(ImageLocation.getForDocument(r4, r3), "264_264", null, null, null, 0, 1, r9);
        return;
    L19:
        if ((r4 instanceof TLRPC.TL_photoSizeProgressive) == true) goto L26;
        String r5 = r9.getArtworkUrl(false);
        boolean r6 = TextUtils.isEmpty(r5);
        BackupImageView r7 = this.coverImage;
        if (r6 == true) goto L24;
        r7.setImage(ImageLocation.getForPath(r5), "264_264", null, null, null, 0, 1, r9);
        return;
    L24:
        r7.clearImage();
        return;
    L12:
        r1 = IosgramMusicEdits.cover(r9.getDocument().id);
        goto L13
    }

    private void pickCover() {
        Activity r0 = this.fragment.getParentActivity();
        if (r0 != null) goto L9;
        return;
    L9:
        Intent r1 = new Intent("android.intent.action.GET_CONTENT");     // Catch: Throwable -> L7
        r1.setType("image/*");     // Catch: Throwable -> L7
        r1.addCategory("android.intent.category.OPENABLE");     // Catch: Throwable -> L7
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.onActivityResultReceived);     // Catch: Throwable -> L7
        r0.startActivityForResult(Intent.createChooser(r1, IosgramConfig.t("Обложка", "Cover")), 7702);     // Catch: Throwable -> L7
        return;
    L7:
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
    }

    public void didReceivedNotification(int r1, int r2, Object... r3) {
        if (r1 == NotificationCenter.onActivityResultReceived) goto L5;
        return;
    L5:
        if (r3.length < 3) goto L21;
        Object r4 = r3[0];
        if ((r4 instanceof Integer) == true) goto L9;
        return;
    L9:
        if (((Integer) r4).intValue() != 7702) goto L23;
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
        Object r5 = r3[1];
        if ((r5 instanceof Integer) == true) goto L13;
        return;
    L13:
        if (((Integer) r5).intValue() != (-1)) goto L25;
        Object r6 = r3[2];
        if ((r6 instanceof Intent) == false) goto L26;
        final Uri r7 = ((Intent) r6).getData();
        if (r7 == null) goto L27;
        Utilities.globalQueue.postRunnable(new IosgramMusicEditSheet$$ExternalSyntheticLambda3(this, r7));
        return;
    L27:
        return;
    L26:
        return;
    L25:
        return;
    L23:
        return;
    }

    private /* synthetic */ void lambda$didReceivedNotification$9(Uri r2) {
        final String r3 = IosgramMusicEdits.importCover(r2);
        AndroidUtilities.runOnUIThread(new IosgramMusicEditSheet$$ExternalSyntheticLambda14(this, r3));
    }

    private /* synthetic */ void lambda$didReceivedNotification$8(String r1) {
        if (r1 != null) goto L4;
        return;
    L4:
        this.newCover = r1;
        this.coverCleared = false;
        bindCover();
    }

    public void dismiss() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
        AndroidUtilities.hideKeyboard(this.titleField);
        super.dismiss();
    }

    private static String text(EditTextBoldCursor r1) {
        if (r1 != null) goto L4;
        return "";
    L4:
        if (r1.getText() != null) goto L6;
        return "";
    L6:
        return r1.getText().toString().trim();
    }

    private static String originalTitle(IosgramMusicLibrary.Track r4) {
        final IosgramMusicEdits.Edit r0 = IosgramMusicEdits.get(r4.docId);
        IosgramMusicEdits.reset(r4.docId);
        MessageObject r1 = r4.mo();
        if (r1 == null) goto L5;
        String r2 = r1.getMusicTitle();
    L6:
        if (r0 == null) goto L8;
        IosgramMusicEdits.update(r4.docId, new IosgramMusicEditSheet$$ExternalSyntheticLambda13(r0));
    L8:
        return r2;
    L5:
        r2 = r4.title;
        goto L6
    }

    static /* synthetic */ void lambda$originalTitle$10(IosgramMusicEdits.Edit r0, IosgramMusicEdits.Edit r1) {
        copy(r0, r1);
    }

    private static String originalArtist(IosgramMusicLibrary.Track r4) {
        final IosgramMusicEdits.Edit r0 = IosgramMusicEdits.get(r4.docId);
        IosgramMusicEdits.reset(r4.docId);
        MessageObject r1 = r4.mo();
        if (r1 == null) goto L5;
        String r2 = r1.getMusicAuthor(false);
    L6:
        if (r0 == null) goto L8;
        IosgramMusicEdits.update(r4.docId, new IosgramMusicEditSheet$$ExternalSyntheticLambda5(r0));
    L8:
        return r2;
    L5:
        r2 = r4.artist;
        goto L6
    }

    static /* synthetic */ void lambda$originalArtist$11(IosgramMusicEdits.Edit r0, IosgramMusicEdits.Edit r1) {
        copy(r0, r1);
    }

    private static void copy(IosgramMusicEdits.Edit r1, IosgramMusicEdits.Edit r2) {
        r2.title = r1.title;
        r2.artist = r1.artist;
        r2.album = r1.album;
        r2.albumArtist = r1.albumArtist;
        r2.cover = r1.cover;
        r2.ungroup = r1.ungroup;
    }

    private void save() {
        final String r3 = text(this.titleField);
        if (r3.isEmpty() == false) goto L6;
        AndroidUtilities.shakeViewSpring(this.titleField, -4.0f);
        return;
    L6:
        IosgramMusicLibrary.Track r0 = this.track;
        EditTextBoldCursor r1 = this.artistField;
        if (r0 == null) goto L9;
        final String r5 = text(r1);
        final String r7 = text(this.albumField);
        final String r4 = originalTitle(this.track);
        final String r6 = originalArtist(this.track);
        final IosgramMusicEditSheet r2 = this;
        IosgramMusicEdits.update(this.track.docId, new IosgramMusicEditSheet$$ExternalSyntheticLambda0(r2, r3, r4, r5, r6, r7));
        String r10 = null;
    L25:
        r2.dismiss();
        r2.fragment.onEdited(r10);
        return;
    L9:
        r2 = this;
        final String r11 = text(r1);
        Iterator<IosgramMusicLibrary.Track> r8 = r2.albumTracks.iterator();
    L11:
        if (r8.hasNext() == false) goto L17;
        final IosgramMusicLibrary.Track r9 = r8.next();
        if (r2.removedTracks.contains(Long.valueOf(r9.docId)) == true) goto L14;
        IosgramMusicEdits.update(r9.docId, new IosgramMusicEditSheet$$ExternalSyntheticLambda7(r2, r3, r11, r9));
        goto L11
    L14:
        IosgramMusicEdits.update(r9.docId, new IosgramMusicEditSheet$$ExternalSyntheticLambda6());
        goto L11
    L17:
        if (r11.isEmpty() == false) goto L24;
        Iterator<IosgramMusicLibrary.Track> r12 = r2.albumTracks.iterator();
    L20:
        if (r12.hasNext() == false) goto L24;
        IosgramMusicLibrary.Track r13 = r12.next();
        if (r2.removedTracks.contains(Long.valueOf(r13.docId)) == true) goto L20;
        r11 = r13.artistOrUnknown();
    L24:
        r10 = IosgramMusicLibrary.makeAlbumKey(r3, r11);
        goto L25
    }

    private /* synthetic */ void lambda$save$12(String r2, String r3, String r4, String r5, String r6, IosgramMusicEdits.Edit r7) {
        if (r2.equals(r3) == false) goto L5;
        r2 = null;
    L5:
        r7.title = r2;
        String r8 = "";
        if (r5 != null) goto L9;
        r5 = "";
    L9:
        if (r4.equals(r5) == false) goto L11;
        r4 = null;
    L11:
        r7.artist = r4;
        if (this.track.album == null) goto L15;
        r8 = this.track.album;
    L15:
        if (TextUtils.equals(r6, r8) == true) goto L17;
    L19:
        r7.album = r6;
        String r9 = this.newCover;
        if (r9 == null) goto L24;
        r7.cover = r9;
        return;
    L24:
        if (this.coverCleared == false) goto L27;
        r7.cover = null;
        return;
    L27:
        return;
    L17:
        if (r7.album != null) goto L19;
        r6 = null;
        goto L19
    }

    static /* synthetic */ void lambda$save$13(IosgramMusicEdits.Edit r1) {
        r1.album = "";
        r1.albumArtist = null;
        r1.ungroup = true;
    }

    private /* synthetic */ void lambda$save$14(String r2, String r3, IosgramMusicLibrary.Track r4, IosgramMusicEdits.Edit r5) {
        r5.album = r2;
        r5.ungroup = false;
        if (r3.isEmpty() == false) goto L5;
    L6:
        r3 = null;
    L7:
        r5.albumArtist = r3;
        String r6 = this.newCover;
        if (r6 == null) goto L12;
        r5.cover = r6;
        return;
    L12:
        if (this.coverCleared == false) goto L15;
        r5.cover = null;
        return;
    L15:
        return;
    L5:
        if (r3.equalsIgnoreCase(r4.artistOrUnknown()) == false) goto L7;
        goto L6
    }
}
