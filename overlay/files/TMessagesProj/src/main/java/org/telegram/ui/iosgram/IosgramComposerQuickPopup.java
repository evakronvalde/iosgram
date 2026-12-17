package org.telegram.ui.iosgram;

import org.telegram.tgnet.tl.TL_stories;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Size;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import androidx.core.view.inputmethod.InputContentInfoCompat;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessageSuggestionParams;
import org.telegram.messenger.SendMessageChatArguments;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories.StoryItem;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.ios.IosFonts;

public final class IosgramComposerQuickPopup {

    public interface StickerPickCallback {
        void onPick(TLRPC.Document document);
    }

    private IosgramComposerQuickPopup() {
    }

    public static final class GalleryEntry {
        public final long durationMs;
        public final long id;
        public final boolean isVideo;
        public final String path;
        public final Uri uri;

        GalleryEntry(long j, String str, Uri uri, boolean z, long j2) {
            this.id = j;
            this.path = str;
            this.uri = uri;
            this.isVideo = z;
            this.durationMs = j2;
        }
    }

    public static boolean showRecentStickers(View view, int i, final StickerPickCallback stickerPickCallback) {
        if (view != null && view.getContext() != null) {
            ArrayList recentStickers = MediaDataController.getInstance(i).getRecentStickers(0);
            if (recentStickers == null || recentStickers.isEmpty()) {
                MediaDataController.getInstance(i).loadRecents(0, false, true, false);
            } else {
                try {
                    view.performHapticFeedback(0);
                } catch (Throwable unused) {
                }
                Context context = view.getContext();
                int iMin = Math.min(5, recentStickers.size());
                LinearLayout linearLayoutCreateGlassCard = createGlassCard(context);
                final PopupWindow[] popupWindowArr = new PopupWindow[1];
                int i2 = 0;
                while (i2 < iMin) {
                    final TLRPC.Document document = (TLRPC.Document) recentStickers.get(i2);
                    FrameLayout frameLayout = new FrameLayout(context);
                    BackupImageView backupImageView = new BackupImageView(context);
                    backupImageView.setAspectFit(true);
                    backupImageView.setLayerNum(7);
                    TLRPC.PhotoSize closestPhotoSizeWithSize = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 90);
                    SvgHelper.SvgDrawable svgThumb = DocumentObject.getSvgThumb(document.thumbs, Theme.key_windowBackgroundGray, 0.5f);
                    if (svgThumb != null) {
                        backupImageView.setImage(ImageLocation.getForDocument(document), "56_56", svgThumb, 0, "recent");
                    } else {
                        backupImageView.setImage(ImageLocation.getForDocument(document), "56_56", ImageLocation.getForDocument(closestPhotoSizeWithSize, document), "56_56_b", 0, "recent");
                    }
                    frameLayout.addView((View) backupImageView, (ViewGroup.LayoutParams) LayoutHelper.createFrame(52, 52, 17));
                    frameLayout.setBackground(Theme.createRadSelectorDrawable(579373192, AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f)));
                    frameLayout.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramComposerQuickPopup$$ExternalSyntheticLambda4
                        @Override // android.view.View.OnClickListener
                        public final void onClick(View view2) {
                            IosgramComposerQuickPopup.lambda_showRecentStickers_0(popupWindowArr, stickerPickCallback, document, view2);
                        }
                    });
                    linearLayoutCreateGlassCard.addView(frameLayout, LayoutHelper.createLinear(58, 58, i2 == 0 ? GlassRim.LIGHT_TOP : 4.0f, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
                    i2++;
                }
                popupWindowArr[0] = showAboveAnchor(view, linearLayoutCreateGlassCard, true);
                return true;
            }
        }
        return false;
    }

    static void lambda_showRecentStickers_0(PopupWindow[] popupWindowArr, StickerPickCallback stickerPickCallback, TLRPC.Document document, View view) {
        try {
            view.performHapticFeedback(3);
        } catch (Throwable unused) {
        }
        PopupWindow popupWindow = popupWindowArr[0];
        if (popupWindow != null) {
            popupWindow.dismiss();
        }
        if (stickerPickCallback != null) {
            stickerPickCallback.onPick(document);
        }
    }

    public static boolean showRecentGallery(final View view, final int i, final long j, final Runnable runnable) {
        if (view == null || view.getContext() == null) {
            return false;
        }
        try {
            view.performHapticFeedback(0);
        } catch (Throwable unused) {
        }
        final Context context = view.getContext();
        Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramComposerQuickPopup$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                IosgramComposerQuickPopup.lambda_showRecentGallery_3(context, runnable, i, j, view);
            }
        });
        return true;
    }

    static void lambda_showRecentGallery_3(final Context context, final Runnable runnable, final int i, final long j, final View view) {
        final ArrayList<GalleryEntry> arrayListQueryRecentGallery = queryRecentGallery(context, 5);
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramComposerQuickPopup$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                IosgramComposerQuickPopup.lambda_showRecentGallery_2(arrayListQueryRecentGallery, runnable, context, i, j, view);
            }
        });
    }

    static void lambda_showRecentGallery_2(ArrayList arrayList, Runnable runnable, Context context, final int i, final long j, View view) {
        if (arrayList.isEmpty()) {
            if (runnable != null) {
                runnable.run();
                return;
            }
            return;
        }
        LinearLayout linearLayoutCreateGlassCard = createGlassCard(context);
        final PopupWindow[] popupWindowArr = new PopupWindow[1];
        for (int i2 = 0; i2 < arrayList.size(); i2++) {
            final GalleryEntry galleryEntry = (GalleryEntry) arrayList.get(i2);
            FrameLayout frameLayout = new FrameLayout(context);
            frameLayout.setClipToOutline(true);
            frameLayout.setOutlineProvider(new ViewOutlineProvider() { // from class: org.telegram.ui.iosgram.IosgramComposerQuickPopup.1
                @Override // android.view.ViewOutlineProvider
                public void getOutline(View view2, Outline outline) {
                    outline.setRoundRect(0, 0, view2.getWidth(), view2.getHeight(), AndroidUtilities.dp(11.0f));
                }
            });
            ImageView imageView = new ImageView(context);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            imageView.setBackgroundColor(Theme.isCurrentThemeDark() ? -13882322 : -1710614);
            frameLayout.addView(imageView, LayoutHelper.createFrame(-1, -1.0f));
            loadThumbAsync(context, galleryEntry, imageView);
            float f = 6.0f;
            if (galleryEntry.isVideo) {
                TextView textView = new TextView(context);
                IosFonts.textViewSetTypeface(textView, IosFonts.semibold());
                IosFonts.textViewSetTextSize(textView, 1, 10.0f);
                textView.setTextColor(-1);
                textView.setPadding(AndroidUtilities.dp(4.0f), AndroidUtilities.dp(1.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(1.0f));
                GradientDrawable gradientDrawable = new GradientDrawable();
                gradientDrawable.setCornerRadius(AndroidUtilities.dp(6.0f));
                gradientDrawable.setColor(-1728053248);
                textView.setBackground(gradientDrawable);
                long jMax = Math.max(1L, galleryEntry.durationMs / 1000);
                textView.setText(String.format(Locale.US, "%d:%02d", Long.valueOf(jMax / 60), Long.valueOf(jMax % 60)));
                frameLayout.addView(textView, LayoutHelper.createFrame(-2, -2.0f, 85, 3.0f, 3.0f, 3.0f, 3.0f));
            }
            frameLayout.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramComposerQuickPopup$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    IosgramComposerQuickPopup.lambda_showRecentGallery_1(popupWindowArr, i, j, galleryEntry, view2);
                }
            });
            if (i2 == 0) {
                f = GlassRim.LIGHT_TOP;
            }
            linearLayoutCreateGlassCard.addView(frameLayout, LayoutHelper.createLinear(58, 58, f, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
        }
        popupWindowArr[0] = showAboveAnchor(view, linearLayoutCreateGlassCard, true);
    }

    static void lambda_showRecentGallery_1(PopupWindow[] popupWindowArr, int i, long j, GalleryEntry galleryEntry, View view) {
        try {
            view.performHapticFeedback(3);
        } catch (Throwable unused) {
        }
        PopupWindow popupWindow = popupWindowArr[0];
        if (popupWindow != null) {
            popupWindow.dismiss();
        }
        sendGalleryEntry(i, j, galleryEntry);
    }

    private static void sendGalleryEntry(int i, long j, GalleryEntry galleryEntry) {
        ArrayList arrayList = new ArrayList(1);
        SendMessagesHelper.SendingMediaInfo sendingMediaInfo = new SendMessagesHelper.SendingMediaInfo();
        if (!TextUtils.isEmpty(galleryEntry.path) && new File(galleryEntry.path).exists()) {
            sendingMediaInfo.path = galleryEntry.path;
        } else {
            sendingMediaInfo.uri = galleryEntry.uri;
        }
        sendingMediaInfo.isVideo = galleryEntry.isVideo;
        arrayList.add(sendingMediaInfo);
        SendMessagesHelper.prepareSendingMedia(AccountInstance.getInstance(i), arrayList, j, (MessageObject) null, (MessageObject) null, (TL_stories.StoryItem) null, (ChatActivity.ReplyQuote) null, false, false, (MessageObject) null, true, 0, 0, 0, false, (InputContentInfoCompat) null, (SendMessageChatArguments) null, 0L, false, 0L, 0L, (MessageSuggestionParams) null);
    }

    private static void loadThumbAsync(final Context context, final GalleryEntry galleryEntry, final ImageView imageView) {
        Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramComposerQuickPopup$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                IosgramComposerQuickPopup.lambda_loadThumbAsync_5(galleryEntry, context, imageView);
            }
        });
    }

    static void lambda_loadThumbAsync_5(GalleryEntry galleryEntry, Context context, final ImageView imageView) {
        Bitmap thumbnail;
        Bitmap bitmap = null;
        try {
            if (Build.VERSION.SDK_INT >= 29 && galleryEntry.uri != null) {
                thumbnail = context.getContentResolver().loadThumbnail(galleryEntry.uri, new Size(AndroidUtilities.dp(96.0f), AndroidUtilities.dp(96.0f)), (CancellationSignal) null);
            } else if (galleryEntry.isVideo) {
                thumbnail = MediaStore.Video.Thumbnails.getThumbnail(context.getContentResolver(), galleryEntry.id, 1, null);
            } else {
                thumbnail = MediaStore.Images.Thumbnails.getThumbnail(context.getContentResolver(), galleryEntry.id, 1, null);
            }
            bitmap = thumbnail;
        } catch (Throwable unused) {
        }
        if (bitmap != null) {
            final Bitmap bitmapFinal = bitmap;
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramComposerQuickPopup$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    imageView.setImageBitmap(bitmapFinal);
                }
            });
        }
    }
    // 33e: clean rewrite from bytecode (jadx duplicated the cursor branch)
    private static ArrayList<GalleryEntry> queryRecentGallery(Context context, int limit) {
        final ArrayList<GalleryEntry> list = new ArrayList<>(limit);
        try {
            final org.telegram.utils.gallery.GallerySnapshot snap = org.telegram.utils.gallery.GalleryStore.getInstance().snapshot();
            final org.telegram.utils.gallery.GalleryAlbum album = snap != null ? snap.allMedia : null;
            if (album != null && album.items != null && album.items.length > 0) {
                final int n = Math.min(limit, album.items.length);
                for (int k = 0; k < n; k++) {
                    final org.telegram.utils.gallery.GalleryItem e = album.items[k];
                    if (e == null || TextUtils.isEmpty(e.path)) continue;
                    android.net.Uri uri = e.video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                    if (e.id > 0) {
                        uri = ContentUris.withAppendedId(uri, e.id);
                    } else {
                        uri = android.net.Uri.fromFile(new java.io.File(e.path));
                    }
                    list.add(new GalleryEntry(e.id, e.path, uri, e.video, e.duration * 1000L));
                }
            }
            if (list.isEmpty()) {
                try (android.database.Cursor c = context.getContentResolver().query(MediaStore.Files.getContentUri("external"),
                        new String[]{"_id", "_data", "media_type", "duration"}, "media_type IN (1,3)", null, "date_added DESC")) {
                    if (c != null) {
                        while (c.moveToNext() && list.size() < limit) {
                            final long id = c.getLong(0);
                            final String path = c.getString(1);
                            final boolean video = c.getInt(2) == 3;
                            final long duration = c.getLong(3);
                            final android.net.Uri base = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                            list.add(new GalleryEntry(id, path, ContentUris.withAppendedId(base, id), video, duration));
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return list;
    }

    private static LinearLayout createGlassCard(Context context) {
        boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(7.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(7.0f));
            // Authentic iOS 26 Liquid Glass capsule card (IosGlass fill + IosGlassForeground directional rim)
            final org.telegram.ui.ios.IosLiquidPillDrawable glassBg = org.telegram.ui.ios.IosLiquidPillDrawable.card(zIsCurrentThemeDark, 20f);
            linearLayout.setBackground(glassBg);
            linearLayout.setElevation(AndroidUtilities.dp(8.0f));
            return linearLayout;
    }

    private static PopupWindow showAboveAnchor(View view, View view2, boolean z) {
        FrameLayout frameLayout = new FrameLayout(view.getContext());
        frameLayout.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(8.0f));
        frameLayout.addView(view2, LayoutHelper.createFrame(-2, -2.0f));
        frameLayout.measure(View.MeasureSpec.makeMeasureSpec(AndroidUtilities.displaySize.x, Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.displaySize.y, Integer.MIN_VALUE));
        PopupWindow popupWindow = new PopupWindow((View) frameLayout, -2, -2, true);
        popupWindow.setBackgroundDrawable(new ColorDrawable(0));
        popupWindow.setOutsideTouchable(true);
        int[] iArr = new int[2];
        view.getLocationInWindow(iArr);
        int measuredWidth = frameLayout.getMeasuredWidth();
        int measuredHeight = frameLayout.getMeasuredHeight();
        int iMax = z ? Math.max(AndroidUtilities.dp(4.0f), iArr[0] - AndroidUtilities.dp(6.0f)) : Math.min((AndroidUtilities.displaySize.x - measuredWidth) - AndroidUtilities.dp(4.0f), ((iArr[0] + view.getWidth()) - measuredWidth) + AndroidUtilities.dp(6.0f));
        int iMax2 = Math.max(AndroidUtilities.dp(48.0f), (iArr[1] - measuredHeight) + AndroidUtilities.dp(2.0f));
        view2.setScaleX(0.86f);
        view2.setScaleY(0.86f);
        view2.setAlpha(GlassRim.LIGHT_TOP);
        popupWindow.showAtLocation(view, 51, iMax, iMax2);
        view2.animate().scaleX(1.0f).scaleY(1.0f).alpha(1.0f).setDuration(150L).start();
        return popupWindow;
    }
}
