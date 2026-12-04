package org.telegram.ui.iosgram;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Size;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLoader$7$;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramComposerQuickPopup {

    public static final class GalleryEntry {
        public final long durationMs;
        public final long id;
        public final boolean isVideo;
        public final String path;
        public final Uri uri;

        GalleryEntry(long r1, String r3, Uri r4, boolean r5, long r6) {
            this.id = r1;
            this.path = r3;
            this.uri = r4;
            this.isVideo = r5;
            this.durationMs = r6;
        }
    }

    public interface StickerPickCallback {
        void onPick(TLRPC.Document r1);
    }

    private IosgramComposerQuickPopup() {
    }

    public static boolean showRecentStickers(View r19, int r20, final StickerPickCallback r21) {
        if (r19 != null) goto L5;
    L25:
        return false;
    L5:
        if (r19.getContext() == null) goto L25;
        ArrayList r2 = MediaDataController.getInstance(r20).getRecentStickers(0);
        if (r2 != null) goto L9;
    L24:
        MediaDataController.getInstance(r20).loadRecents(0, false, true, false);
        goto L25
    L9:
        if (r2.isEmpty() == true) goto L24;
        r19.performHapticFeedback(0);     // Catch: Throwable -> L26
    L11:
        Context r4 = r19.getContext();
        int r5 = Math.min(5, r2.size());
        LinearLayout r6 = createGlassCard(r4);
        final PopupWindow[] r7 = new PopupWindow[1];
        int r8 = 0;
    L12:
        if (r8 >= r5) goto L22;
        final TLRPC.Document r9 = (TLRPC.Document) r2.get(r8);
        FrameLayout r10 = new FrameLayout(r4);
        BackupImageView r11 = new BackupImageView(r4);
        r11.setAspectFit(true);
        r11.setLayerNum(7);
        TLRPC.PhotoSize r12 = FileLoader.getClosestPhotoSizeWithSize(r9.thumbs, 90);
        SvgHelper.SvgDrawable r14 = DocumentObject.getSvgThumb(r9.thumbs, Theme.key_windowBackgroundGray, 0.5f);
        if (r14 == null) goto L16;
        r11.setImage(ImageLocation.getForDocument(r9), "56_56", r14, 0, "recent");
    L17:
        r10.addView(r11, LayoutHelper.createFrame(52, 52, 17));
        r10.setBackground(Theme.createRadSelectorDrawable(579373192, AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f)));
        r10.setOnClickListener(new IosgramComposerQuickPopup$$ExternalSyntheticLambda4(r7, r21, r9));
        if (r8 != 0) goto L20;
        float r13 = 0.0f;
    L21:
        r6.addView(r10, LayoutHelper.createLinear(58, 58, r13, 0.0f, 0.0f, 0.0f));
        r8 = r8 + 1;
        goto L12
    L20:
        r13 = 4.0f;
        goto L21
    L16:
        r11.setImage(ImageLocation.getForDocument(r9), "56_56", ImageLocation.getForDocument(r12, r9), "56_56_b", 0, "recent");
        goto L17
    L22:
        r7[0] = showAboveAnchor(r19, r6, true);
        return true;
    }

    static /* synthetic */ void lambda$showRecentStickers$0(PopupWindow[] r1, StickerPickCallback r2, TLRPC.Document r3, View r4) {
        r4.performHapticFeedback(3);     // Catch: Throwable -> L10
    L4:
        PopupWindow r5 = r1[0];
        if (r5 == null) goto L7;
        r5.dismiss();
    L7:
        if (r2 == null) goto L13;
        r2.onPick(r3);
        return;
    }

    public static boolean showRecentGallery(final View r9, final int r10, final long r11, final Runnable r13) {
        if (r9 != null) goto L5;
    L9:
        return false;
    L5:
        if (r9.getContext() == null) goto L9;
        r9.performHapticFeedback(0);     // Catch: Throwable -> L10
    L7:
        final Context r3 = r9.getContext();
        Utilities.globalQueue.postRunnable(new IosgramComposerQuickPopup$$ExternalSyntheticLambda5(r3, r13, r10, r11, r9));
        return true;
    }

    static /* synthetic */ void lambda$showRecentGallery$3(final Context r9, final Runnable r10, final int r11, final long r12, final View r14) {
        final ArrayList<GalleryEntry> r2 = queryRecentGallery(r9, 5);
        AndroidUtilities.runOnUIThread(new IosgramComposerQuickPopup$$ExternalSyntheticLambda3(r2, r10, r9, r11, r12, r14));
    }

    static /* synthetic */ void lambda$showRecentGallery$2(ArrayList r21, Runnable r22, Context r23, final int r24, final long r25, View r27) {
        if (r21.isEmpty() == false) goto L7;
        if (r22 == null) goto L26;
        r22.run();
        return;
    L26:
        return;
    L7:
        LinearLayout r1 = createGlassCard(r23);
        final PopupWindow[] r4 = new PopupWindow[1];
        int r10 = 0;
    L9:
        if (r10 >= r21.size()) goto L21;
        final GalleryEntry r8 = (GalleryEntry) r21.get(r10);
        FrameLayout r12 = new FrameLayout(r23);
        r12.setClipToOutline(true);
        r12.setOutlineProvider(new AnonymousClass1());
        ImageView r3 = new ImageView(r23);
        r3.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (Theme.isCurrentThemeDark() == false) goto L13;
        int r5 = -13882322;
    L14:
        r3.setBackgroundColor(r5);
        r12.addView(r3, LayoutHelper.createFrame(-1, -1.0f));
        loadThumbAsync(r23, r8, r3);
        float r13 = 6.0f;
        if (r8.isVideo == false) goto L17;
        TextView r6 = new TextView(r23);
        IosFonts.textViewSetTypeface(r6, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r6, 1, 10.0f);
        r6.setTextColor(-1);
        r6.setPadding(AndroidUtilities.dp(4.0f), AndroidUtilities.dp(1.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(1.0f));
        GradientDrawable r7 = new GradientDrawable();
        r7.setCornerRadius(AndroidUtilities.dp(6.0f));
        r7.setColor(-1728053248);
        r6.setBackground(r7);
        long r9 = Math.max(1, r8.durationMs / 1000);
        r6.setText(String.format(Locale.US, "%d:%02d", new Object[]{Long.valueOf(r9 / 60), Long.valueOf(r9 % 60)}));
        r12.addView(r6, LayoutHelper.createFrame(-2, -2.0f, 85, 3.0f, 3.0f, 3.0f, 3.0f));
    L17:
        r12.setOnClickListener(new IosgramComposerQuickPopup$$ExternalSyntheticLambda0(r4, r24, r25, r8));
        if (r10 != 0) goto L20;
        r13 = 0.0f;
    L20:
        r1.addView(r12, LayoutHelper.createLinear(58, 58, r13, 0.0f, 0.0f, 0.0f));
        r10 = r10 + 1;
        goto L9
    L13:
        r5 = -1710614;
        goto L14
    L21:
        r4[0] = showAboveAnchor(r27, r1, false);
    }

    static /* synthetic */ void lambda$showRecentGallery$1(PopupWindow[] r1, int r2, long r3, GalleryEntry r5, View r6) {
        r6.performHapticFeedback(3);     // Catch: Throwable -> L9
    L4:
        PopupWindow r4 = r1[0];
        if (r4 == null) goto L7;
        r4.dismiss();
    L7:
        sendGalleryEntry(r2, r3, r5);
    }

    private static void sendGalleryEntry(int r26, long r27, GalleryEntry r29) {
        ArrayList r1 = new ArrayList(1);
        SendMessagesHelper.SendingMediaInfo r2 = new SendMessagesHelper.SendingMediaInfo();
        if (TextUtils.isEmpty(r29.path) == false) goto L5;
    L7:
        r2.uri = r29.uri;
    L8:
        r2.isVideo = r29.isVideo;
        r1.add(r2);
        SendMessagesHelper.prepareSendingMedia(AccountInstance.getInstance(r26), r1, r27, null, null, null, null, false, false, null, true, 0, 0, 0, false, null, null, 0, false, 0, 0, null);
        return;
    L5:
        if (new File(r29.path).exists() == false) goto L7;
        r2.path = r29.path;
        goto L8
    }

    private static void loadThumbAsync(final Context r2, final GalleryEntry r3, final ImageView r4) {
        Utilities.globalQueue.postRunnable(new IosgramComposerQuickPopup$$ExternalSyntheticLambda1(r3, r2, r4));
    }

    static /* synthetic */ void lambda$loadThumbAsync$5(GalleryEntry r5, Context r6, final ImageView r7) {
        final Bitmap r0 = null;
        if (Build.VERSION.SDK_INT < 29) goto L9;
        if (r5.uri == null) goto L9;
        Bitmap r8 = ImageLoader$7$.ExternalSyntheticApiModelOutline0.m(r6.getContentResolver(), r5.uri, new Size(AndroidUtilities.dp(96.0f), AndroidUtilities.dp(96.0f)), null);     // Catch: Throwable -> L16
    L12:
        r0 = r8;
    L9:
        if (r5.isVideo == false) goto L11;
        r8 = MediaStore.Video.Thumbnails.getThumbnail(r6.getContentResolver(), r5.id, 1, null);     // Catch: Throwable -> L16
        goto L12
    L11:
        r8 = MediaStore.Images.Thumbnails.getThumbnail(r6.getContentResolver(), r5.id, 1, null);     // Catch: Throwable -> L16
    L13:
        if (r0 == null) goto L18;
        AndroidUtilities.runOnUIThread(new IosgramComposerQuickPopup$$ExternalSyntheticLambda2(r7, r0));
        return;
    }

    static /* synthetic */ void lambda$loadThumbAsync$4(ImageView r0, Bitmap r1) {
        r0.setImageBitmap(r1);
    }

    private static ArrayList<GalleryEntry> queryRecentGallery(Context r14, int r15) {
        ArrayList<GalleryEntry> r1 = new ArrayList(r15);
        if (MediaController.allMediaAlbumEntry != null) goto L6;
    L27:
        Cursor r16 = r14.getContentResolver().query(MediaStore.Files.getContentUri("external"), new String[]{"_id", "_data", "media_type", "duration"}, "media_type IN (1,3)", null, "date_added DESC");     // Catch: Throwable -> L54
        if (r16 != null) goto L55;
    L51:
        if (r16 == null) goto L53;
        r16.close();     // Catch: Throwable -> L54
    L55:
        if (r16.moveToNext() == false) goto L51;
        if (r1.size() >= r15) goto L51;
        long r4 = r16.getLong(0);     // Catch: Throwable -> L42
        String r6 = r16.getString(1);     // Catch: Throwable -> L42
        int r3 = r16.getInt(2);     // Catch: Throwable -> L42
        long r9 = r16.getLong(3);     // Catch: Throwable -> L42
        if (r3 != 3) goto L36;
        boolean r8 = true;
    L37:
        if (r8 == false) goto L39;
        Uri r0 = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;     // Catch: Throwable -> L42
    L40:
        r1.add(new GalleryEntry(r4, r6, ContentUris.withAppendedId(r0, r4), r8, r9));     // Catch: Throwable -> L42
        goto L55
    L39:
        r0 = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;     // Catch: Throwable -> L42
        goto L40
    L36:
        r8 = false;
        goto L37
    L42:
        th = move-exception;
        if (r16 == null) goto L68;
        r16.close();     // Catch: Throwable -> L47
        goto L53
    L69:
        throw th;     // Catch: Throwable -> L54
    L47:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L54
        throw th;     // Catch: Throwable -> L54
    L68:
        throw th;     // Catch: Throwable -> L54
    L6:
        if (MediaController.allMediaAlbumEntry.photos == null) goto L27;
        if (MediaController.allMediaAlbumEntry.photos.isEmpty() == true) goto L27;
        int r2 = Math.min(r15, MediaController.allMediaAlbumEntry.photos.size());     // Catch: Throwable -> L54
        int r5 = 0;
    L10:
        if (r5 >= r2) goto L26;
        MediaController.PhotoEntry r7 = MediaController.allMediaAlbumEntry.photos.get(r5);     // Catch: Throwable -> L54
        if (r7 == null) goto L24;
        if (TextUtils.isEmpty(r7.path) == true) goto L24;
        if (r7.isVideo == false) goto L18;
        Uri r10 = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;     // Catch: Throwable -> L54
    L20:
        if (r7.imageId <= 0) goto L22;
        Uri r11 = ContentUris.withAppendedId(r10, r7.imageId);     // Catch: Throwable -> L54
    L23:
        r1.add(new GalleryEntry(r7.imageId, r7.path, r11, r7.isVideo, 1000 * ((long) r7.duration)));     // Catch: Throwable -> L54
        goto L24
    L22:
        r11 = Uri.fromFile(new File(r7.path));     // Catch: Throwable -> L54
        goto L23
    L18:
        r10 = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;     // Catch: Throwable -> L54
    L24:
        r5 = r5 + 1;     // Catch: Throwable -> L54
        goto L10
    L26:
        if (r1.isEmpty() == true) goto L27;
    L53:
        return r1;
    }

    private static LinearLayout createGlassCard(Context r6) {
        boolean r0 = Theme.isCurrentThemeDark();
        LinearLayout r1 = new LinearLayout(r6);
        r1.setOrientation(0);
        r1.setGravity(16);
        r1.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(7.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(7.0f));
        GradientDrawable r2 = new GradientDrawable();
        r2.setCornerRadius(AndroidUtilities.dp(20.0f));
        if (r0 == false) goto L5;
        int r3 = -266001112;
    L6:
        r2.setColor(r3);
        int r4 = AndroidUtilities.dp(0.8f);
        if (r0 == false) goto L9;
        int r5 = 872415231;
    L10:
        r2.setStroke(r4, r5);
        r1.setBackground(r2);
        r1.setElevation(AndroidUtilities.dp(8.0f));
        return r1;
    L9:
        r5 = 520093696;
        goto L10
    L5:
        r3 = -184549377;
        goto L6
    }

    private static PopupWindow showAboveAnchor(View r8, View r9, boolean r10) {
        FrameLayout r0 = new FrameLayout(r8.getContext());
        r0.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(8.0f));
        r0.addView(r9, LayoutHelper.createFrame(-2, -2.0f));
        r0.measure(View.MeasureSpec.makeMeasureSpec(AndroidUtilities.displaySize.x, Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.displaySize.y, Integer.MIN_VALUE));
        PopupWindow r1 = new PopupWindow(r0, -2, -2, true);
        r1.setBackgroundDrawable(new ColorDrawable(0));
        r1.setOutsideTouchable(true);
        int[] r2 = new int[2];
        r8.getLocationInWindow(r2);
        int r5 = r0.getMeasuredWidth();
        int r3 = r0.getMeasuredHeight();
        if (r10 == false) goto L5;
        int r11 = Math.max(AndroidUtilities.dp(4.0f), r2[0] - AndroidUtilities.dp(6.0f));
    L6:
        int r4 = Math.max(AndroidUtilities.dp(48.0f), (r2[1] - r3) + AndroidUtilities.dp(2.0f));
        r9.setScaleX(0.86f);
        r9.setScaleY(0.86f);
        r9.setAlpha(0.0f);
        r1.showAtLocation(r8, 51, r11, r4);
        r9.animate().scaleX(1.0f).scaleY(1.0f).alpha(1.0f).setDuration(150).start();
        return r1;
    L5:
        r11 = Math.min((AndroidUtilities.displaySize.x - r5) - AndroidUtilities.dp(4.0f), ((r2[0] + r8.getWidth()) - r5) + AndroidUtilities.dp(6.0f));
        goto L6
    }
}
