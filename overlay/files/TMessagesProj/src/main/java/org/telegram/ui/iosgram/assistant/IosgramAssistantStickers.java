package org.telegram.ui.iosgram.assistant;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentationResult;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.video.WebmEncoder;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.telegram.tlgen.*;

/**
 * Local sticker & custom-emoji studio with direct MTProto pack management (no {@code @Stickers}):
 * <ul>
 *   <li>ML Kit foreground subject segmentation (background removal).</li>
 *   <li>Static sticker ({@code 512x512} WebP) and custom emoji ({@code 100x100} WebP) preparation
 *       with optional white contour outline and rounded corners.</li>
 *   <li>Animated VP9 WebM stickers ({@code <=255 KB}) and emoji ({@code <=64 KB}) from video/round
 *       notes, text (kinetic bounce/wave/pulse/shake/zoom), or photos using {@link WebmEncoder#encodeFrames}.</li>
 *   <li>Direct {@code TL_stickers_createStickerSet}, {@code TL_stickers_addStickerToSet},
 *       {@code TL_messages_getMyStickers}, and {@code TL_stickers_checkShortName}.</li>
 *   <li>Exporting a set of sticker files to a ZIP archive.</li>
 * </ul>
 */
public final class IosgramAssistantStickers {

    public static final int MAX_STICKER_WEBM_BYTES = 255 * 1024;
    public static final int MAX_EMOJI_WEBM_BYTES = 64 * 1024;

    private IosgramAssistantStickers() {
    }

    /** Removes the background using ML Kit Subject Segmentation (blocking; call off UI thread). */
    public static Bitmap removeBackground(Bitmap src) {
        if (src == null) return null;
        SubjectSegmenter segmenter = null;
        try {
            final SubjectSegmenterOptions opts = new SubjectSegmenterOptions.Builder()
                .enableForegroundBitmap()
                .build();
            segmenter = SubjectSegmentation.getClient(opts);
            final InputImage img = InputImage.fromBitmap(src, 0);
            final SubjectSegmentationResult res = Tasks.await(segmenter.process(img), 25, TimeUnit.SECONDS);
            final Bitmap fg = res != null ? res.getForegroundBitmap() : null;
            if (fg != null) return fg.copy(Bitmap.Config.ARGB_8888, true);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (segmenter != null) try { segmenter.close(); } catch (Throwable ignore) {}
        }
        return null;
    }

    /** Prepares a static WebP sticker (512px) or custom emoji (100px) from an image file. */
    public static File prepareStatic(String srcPath, boolean isEmoji, boolean cutout, boolean outline, boolean roundCorners) {
        if (TextUtils.isEmpty(srcPath)) return null;
        Bitmap src = IosgramAssistantCreative.decodeSampled(srcPath, isEmoji ? 320 : 1024);
        if (src == null) return null;
        try {
            if (cutout) {
                final Bitmap fg = removeBackground(src);
                if (fg != null) {
                    src.recycle();
                    src = trimTransparent(fg);
                    if (src != fg) fg.recycle();
                }
            } else if (roundCorners) {
                final Bitmap rb = applyRounding(src, Math.min(src.getWidth(), src.getHeight()) * 0.14f);
                src.recycle();
                src = rb;
            }

            final int target = isEmoji ? 100 : 512;
            final int pad = outline ? (isEmoji ? 6 : 24) : (isEmoji ? 2 : 8);
            final float scale = Math.min((float) (target - pad * 2) / src.getWidth(), (float) (target - pad * 2) / src.getHeight());
            final int dw = Math.max(1, Math.round(src.getWidth() * scale));
            final int dh = Math.max(1, Math.round(src.getHeight() * scale));

            final int outW = isEmoji ? 100 : 512;
            final int outH = isEmoji ? 100 : Math.min(512, Math.max(256, dh + pad * 2));
            final Bitmap out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(out);
            final float left = (outW - dw) * 0.5f;
            final float top = (outH - dh) * 0.5f;
            final Bitmap scaled = Bitmap.createScaledBitmap(src, dw, dh, true);
            try {
                if (outline) {
                    drawWhiteOutline(c, scaled, left, top, isEmoji ? 3.5f : 14f);
                }
                c.drawBitmap(scaled, left, top, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
            } finally {
                if (scaled != src) scaled.recycle();
            }

            final File f = new File(IosgramAssistantConfig.mediaDir(), (isEmoji ? "emoji_" : "sticker_") + System.currentTimeMillis() + ".webp");
            IosgramAssistantMedia.saveWebp(out, f, 92, false);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    /** Creates an animated VP9 WebM sticker/emoji from a video or round video note (<= 3 seconds). */
    public static File videoToWebm(String videoPath, boolean isEmoji, boolean circleCrop) {
        if (TextUtils.isEmpty(videoPath)) return null;
        MediaMetadataRetriever mmr = null;
        try {
            mmr = new MediaMetadataRetriever();
            mmr.setDataSource(videoPath);
            final String durStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            final long durMs = durStr != null ? Math.max(400L, Long.parseLong(durStr)) : 2000L;
            final long clipMs = Math.min(durMs, 2900L);
            final int fps = isEmoji ? 20 : 18;
            final int totalFrames = Math.max(8, Math.min(54, (int) Math.round(clipMs * fps / 1000.0)));
            final int size = isEmoji ? 100 : 512;
            final int maxBytes = isEmoji ? MAX_EMOJI_WEBM_BYTES : MAX_STICKER_WEBM_BYTES;
            final File out = new File(IosgramAssistantConfig.mediaDir(), (isEmoji ? "aemoji_" : "asticker_") + System.currentTimeMillis() + ".webm");

            final MediaMetadataRetriever retriever = mmr;
            final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Paint srcInPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            srcInPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));

            final boolean ok = WebmEncoder.encodeFrames(out, size, size, fps, totalFrames, maxBytes, (canvas, frame) -> {
                final long us = (frame * clipMs * 1000L) / Math.max(1, totalFrames - 1);
                Bitmap fr = null;
                try {
                    fr = retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST);
                    if (fr == null) fr = retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                } catch (Throwable ignore) {
                }
                if (fr == null) return;
                try {
                    final float sc = Math.max((float) size / fr.getWidth(), (float) size / fr.getHeight());
                    final float sw = size / sc;
                    final float sh = size / sc;
                    final int sx = Math.max(0, Math.round((fr.getWidth() - sw) * 0.5f));
                    final int sy = Math.max(0, Math.round((fr.getHeight() - sh) * 0.5f));
                    final Rect srcR = new Rect(sx, sy, Math.min(fr.getWidth(), sx + Math.round(sw)), Math.min(fr.getHeight(), sy + Math.round(sh)));
                    final RectF dstR = new RectF(0, 0, size, size);
                    if (circleCrop) {
                        final int save = canvas.saveLayer(dstR, null);
                        maskPaint.setColor(Color.WHITE);
                        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.49f, maskPaint);
                        canvas.drawBitmap(fr, srcR, dstR, srcInPaint);
                        canvas.restoreToCount(save);
                    } else {
                        canvas.drawBitmap(fr, srcR, dstR, bmpPaint);
                    }
                } finally {
                    fr.recycle();
                }
            });
            return (ok && out.exists() && out.length() > 256) ? out : null;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (mmr != null) try { mmr.release(); } catch (Throwable ignore) {}
        }
    }

    /** Creates a kinetic animated VP9 WebM sticker/emoji from text (effects: bounce, pulse, shake, wave, rainbow). */
    public static File textToAnimatedWebm(String text, String fontId, int color, String effect, boolean isEmoji) {
        if (TextUtils.isEmpty(text)) return null;
        final int size = isEmoji ? 100 : 512;
        final int fps = 24;
        final int frames = 48; // 2.0s smooth seamless loop
        final int maxBytes = isEmoji ? MAX_EMOJI_WEBM_BYTES : MAX_STICKER_WEBM_BYTES;
        final File out = new File(IosgramAssistantConfig.mediaDir(), "atxt_" + System.currentTimeMillis() + ".webm");
        final Typeface tf = IosgramAssistantCreative.loadFont(fontId);
        final String clean = text.trim();
        final String eff = TextUtils.isEmpty(effect) ? "bounce" : effect.toLowerCase(Locale.US);

        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(tf);
        float fontSize = isEmoji ? 44f : (clean.length() <= 6 ? 128f : 78f);
        while (fontSize > (isEmoji ? 14f : 24f)) {
            tp.setTextSize(fontSize);
            final StaticLayout test = StaticLayout.Builder.obtain(clean, 0, clean.length(), tp, Math.round(size * 0.84f))
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
            if (test.getLineCount() <= 4 && test.getHeight() <= size * 0.72f) break;
            fontSize -= isEmoji ? 2f : 4f;
        }
        final StaticLayout sl = StaticLayout.Builder.obtain(clean, 0, clean.length(), tp, Math.round(size * 0.84f))
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
        final float strokeW = Math.max(isEmoji ? 2.5f : 10f, fontSize * 0.16f);
        final float[] hsv = new float[]{0f, 0.85f, 1f};

        final boolean ok = WebmEncoder.encodeFrames(out, size, size, fps, frames, maxBytes, (canvas, frame) -> {
            final double t = (2.0 * Math.PI * frame) / frames;
            float dx = 0f, dy = 0f, scale = 1f, rot = 0f;
            int fill = color | 0xFF000000;
            switch (eff) {
                case "pulse":
                    scale = 0.88f + 0.18f * (float) Math.sin(t);
                    break;
                case "shake":
                    dx = size * 0.04f * (float) Math.sin(t * 4.0);
                    rot = 6f * (float) Math.cos(t * 4.0);
                    break;
                case "wave":
                    rot = 8f * (float) Math.sin(t);
                    dy = size * 0.05f * (float) Math.cos(t);
                    break;
                case "rainbow":
                    hsv[0] = (float) ((frame * 360.0 / frames) % 360.0);
                    fill = Color.HSVToColor(hsv);
                    scale = 0.94f + 0.08f * (float) Math.sin(t);
                    break;
                case "bounce":
                default:
                    dy = -size * 0.09f * Math.abs((float) Math.sin(t));
                    scale = 1f + 0.06f * (float) Math.cos(t * 2.0);
                    break;
            }
            canvas.save();
            canvas.translate(size * 0.5f + dx, size * 0.5f + dy);
            canvas.rotate(rot);
            canvas.scale(scale, scale);
            canvas.translate(-sl.getWidth() * 0.5f, -sl.getHeight() * 0.5f);
            tp.setStyle(Paint.Style.STROKE);
            tp.setStrokeWidth(strokeW);
            tp.setStrokeJoin(Paint.Join.ROUND);
            tp.setColor(Color.BLACK);
            sl.draw(canvas);
            tp.setStyle(Paint.Style.FILL);
            tp.setColor(fill);
            sl.draw(canvas);
            canvas.restore();
        });
        return (ok && out.exists() && out.length() > 256) ? out : null;
    }

    /** Creates an animated VP9 WebM sticker/emoji from a still photo (pulse/wobble/zoom). */
    public static File photoToAnimatedWebm(String imagePath, String effect, boolean isEmoji) {
        final Bitmap src = IosgramAssistantCreative.decodeSampled(imagePath, isEmoji ? 128 : 512);
        if (src == null) return null;
        try {
            final int size = isEmoji ? 100 : 512;
            final int fps = 20;
            final int frames = 40;
            final int maxBytes = isEmoji ? MAX_EMOJI_WEBM_BYTES : MAX_STICKER_WEBM_BYTES;
            final File out = new File(IosgramAssistantConfig.mediaDir(), "aphoto_" + System.currentTimeMillis() + ".webm");
            final float baseScale = Math.min((float) (size * 0.84f) / src.getWidth(), (float) (size * 0.84f) / src.getHeight());
            final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            final String eff = TextUtils.isEmpty(effect) ? "pulse" : effect.toLowerCase(Locale.US);
            final boolean ok = WebmEncoder.encodeFrames(out, size, size, fps, frames, maxBytes, (canvas, frame) -> {
                final double t = (2.0 * Math.PI * frame) / frames;
                float sc = baseScale;
                float rot = 0f;
                if ("wobble".equals(eff)) {
                    rot = 10f * (float) Math.sin(t * 2.0);
                } else if ("zoom".equals(eff)) {
                    sc = baseScale * (0.84f + 0.24f * (0.5f - 0.5f * (float) Math.cos(t)));
                } else {
                    sc = baseScale * (0.90f + 0.14f * (float) Math.sin(t * 2.0));
                }
                canvas.save();
                canvas.translate(size * 0.5f, size * 0.5f);
                canvas.rotate(rot);
                canvas.scale(sc, sc);
                canvas.drawBitmap(src, -src.getWidth() * 0.5f, -src.getHeight() * 0.5f, p);
                canvas.restore();
            });
            return (ok && out.exists() && out.length() > 256) ? out : null;
        } finally {
            src.recycle();
        }
    }

    // ---- Direct MTProto sticker/emoji pack management ----

    public interface PackCallback {
        void onResult(boolean ok, String shortName, String message);
    }

    public static void listMyPacks(int account, Utilities.Callback<ArrayList<TLGen_StickerSetCovered>> cb) {
        final TLMethod_messages_getMyStickers req = new TLMethod_messages_getMyStickers();
        req.offset_id = 0;
        req.limit = 40;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
            final ArrayList<TLGen_StickerSetCovered> list = new ArrayList<>();
            if (response instanceof TLGen_messages_MyStickers) {
                final TLGen_messages_MyStickers ms = (TLGen_messages_MyStickers) response;
                if (ms.sets != null) list.addAll(ms.sets);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (cb != null) cb.run(list);
            });
        });
    }

    /** Uploads {@code filePath} (.webp or .webm) and either creates a new pack or adds to an existing {@code shortName}. */
    public static void publishSticker(int account, String filePath, String emoji, boolean isEmojiPack,
                                      String existingShortName, String newTitle, PackCallback cb) {
        if (TextUtils.isEmpty(filePath) || !new File(filePath).exists()) {
            deliver(cb, false, "", IosgramConfig.t("Файл стикера не найден.", "Sticker file not found."));
            return;
        }
        final String em = TextUtils.isEmpty(emoji) ? "\u2B50" : emoji.trim();
        final boolean isWebm = filePath.toLowerCase(Locale.US).endsWith(".webm");
        FileLoader.getInstance(account).uploadFile(filePath, inputFile -> {
            if (inputFile == null) {
                deliver(cb, false, "", IosgramConfig.t("Не удалось загрузить файл на сервер Telegram.", "Failed to upload file to Telegram."));
                return;
            }
            final TLMethod_messages_uploadMedia up = new TLMethod_messages_uploadMedia();
            up.peer = new TLGen_InputPeer_inputPeerSelf();
            final TLRPC.TL_inputMediaUploadedDocument doc = new TLRPC.TL_inputMediaUploadedDocument();
            doc.file = inputFile;
            doc.mime_type = isWebm ? "video/webm" : "image/webp";
            final TLRPC.TL_documentAttributeFilename fn = new TLRPC.TL_documentAttributeFilename();
            fn.file_name = isWebm ? "sticker.webm" : "sticker.webp";
            doc.attributes.add(fn);
            final TLRPC.TL_documentAttributeSticker st = new TLRPC.TL_documentAttributeSticker();
            st.alt = em;
            st.stickerset = new TLGen_InputStickerSet_inputStickerSetEmpty();
            doc.attributes.add(st);
            up.media = doc;

            ConnectionsManager.getInstance(account).sendRequest(up, (resp, err) -> {
                if (err != null || !(resp instanceof TLRPC.TL_messageMediaDocument) || ((TLRPC.TL_messageMediaDocument) resp).document == null) {
                    deliver(cb, false, "", "uploadMedia: " + (err != null ? err.text : "unknown"));
                    return;
                }
                final TLRPC.Document uploaded = ((TLRPC.TL_messageMediaDocument) resp).document;
                final TLRPC.TL_inputStickerSetItem item = MediaDataController.getInputStickerSetItem(uploaded, em);

                if (!TextUtils.isEmpty(existingShortName)) {
                    final TLMethod_stickers_addStickerToSet add = new TLMethod_stickers_addStickerToSet();
                    final TLGen_InputStickerSet_inputStickerSetShortName iss = new TLGen_InputStickerSet_inputStickerSetShortName();
                    iss.short_name = existingShortName.trim();
                    add.stickerset = iss;
                    add.sticker = item;
                    ConnectionsManager.getInstance(account).sendRequest(add, (r2, e2) -> {
                        if (e2 != null) {
                            deliver(cb, false, existingShortName, formatStickerError(e2.text));
                        } else {
                            deliver(cb, true, existingShortName, IosgramConfig.t(
                                "Добавлено в пак `t.me/" + (isEmojiPack ? "addemoji/" : "addstickers/") + existingShortName + "`!",
                                "Added to pack `t.me/" + (isEmojiPack ? "addemoji/" : "addstickers/") + existingShortName + "`!"
                            ));
                        }
                    });
                } else {
                    final String title = TextUtils.isEmpty(newTitle)
                        ? IosgramConfig.t(isEmojiPack ? "Мои эмодзи" : "Мои стикеры", isEmojiPack ? "My Emoji" : "My Stickers")
                        : newTitle.trim();
                    final long uid = AccountInstance.getInstance(account).getUserConfig().getClientUserId();
                    final String shortName = "ig_" + Long.toHexString(Math.abs(uid)) + "_" + Long.toHexString(System.currentTimeMillis() & 0xFFFFF);
                    final TLMethod_stickers_createStickerSet create = new TLMethod_stickers_createStickerSet();
                    create.user_id = new TLGen_InputUser_inputUserSelf();
                    create.title = title;
                    create.short_name = shortName;
                    create.emojis = isEmojiPack;
                    create.stickers.add(item);
                    create.software = "android";
                    create.flags |= org.telegram.tgnet.TLObject.FLAG_3;
                    ConnectionsManager.getInstance(account).sendRequest(create, (r2, e2) -> {
                        if (e2 != null) {
                            deliver(cb, false, "", formatStickerError(e2.text));
                        } else {
                            deliver(cb, true, shortName, IosgramConfig.t(
                                "Пак **" + title + "** создан!\nСсылка: https://t.me/" + (isEmojiPack ? "addemoji/" : "addstickers/") + shortName,
                                "Pack **" + title + "** created!\nLink: https://t.me/" + (isEmojiPack ? "addemoji/" : "addstickers/") + shortName
                            ));
                        }
                    });
                }
            });
        });
    }

    private static String formatStickerError(String code) {
        if (code == null) return "Unknown error";
        if (code.contains("STICKER_PNG_DIMENSIONS") || code.contains("STICKER_VIDEO_DIMENSIONS")) {
            return IosgramConfig.t("Неверный размер стикера (" + code + ").", "Invalid sticker dimensions (" + code + ").");
        }
        if (code.contains("STICKER_VIDEO_BIG")) {
            return IosgramConfig.t("Файл WebM превышает лимит размера Telegram (256 КБ / 64 КБ).", "WebM exceeds Telegram size limit (256 KB / 64 KB).");
        }
        if (code.contains("PACK_SHORT_NAME_OCCUPIED")) {
            return IosgramConfig.t("Имя пака занято, попробуй ещё раз.", "Pack short name is occupied; please retry.");
        }
        if (code.contains("STICKERS_TOO_MUCH")) {
            return IosgramConfig.t("В этом паке уже максимум стикеров (120).", "This pack already has the maximum number of stickers (120).");
        }
        return "Telegram: " + code;
    }

    private static void deliver(PackCallback cb, boolean ok, String sn, String msg) {
        if (cb == null) return;
        AndroidUtilities.runOnUIThread(() -> cb.onResult(ok, sn, msg));
    }

    /** Packs a list of local sticker files into a ZIP archive. */
    public static File zipFiles(List<File> files, String baseName) {
        if (files == null || files.isEmpty()) return null;
        final File out = new File(IosgramAssistantConfig.mediaDir(), IosgramAssistantFonts.sanitizeFilename(baseName, "pack") + "_" + System.currentTimeMillis() + ".zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
            final byte[] buf = new byte[16384];
            int idx = 1;
            for (File f : files) {
                if (f == null || !f.exists()) continue;
                final String ext = IosgramAssistantMedia.extensionOf(f.getName());
                zos.putNextEntry(new ZipEntry(String.format(Locale.US, "sticker_%03d.%s", idx++, ext.isEmpty() ? "webp" : ext)));
                try (FileInputStream fis = new FileInputStream(f)) {
                    int n;
                    while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
                }
                zos.closeEntry();
            }
            return out.exists() && out.length() > 32 ? out : null;
        } catch (Throwable e) {
            if (out.exists()) out.delete();
            FileLog.e(e);
            return null;
        }
    }

    // ---- Bitmap helpers ----

    private static void drawWhiteOutline(Canvas c, Bitmap src, float x, float y, float radius) {
        final Bitmap alpha = src.extractAlpha();
        try {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE);
            p.setMaskFilter(new BlurMaskFilter(radius, BlurMaskFilter.Blur.SOLID));
            // Multi-pass ring gives crisp opaque white sticker contour without relying on SW layer
            final int steps = 12;
            for (int i = 0; i < steps; i++) {
                final double ang = (2.0 * Math.PI * i) / steps;
                c.drawBitmap(alpha, x + (float) Math.cos(ang) * radius * 0.72f, y + (float) Math.sin(ang) * radius * 0.72f, p);
            }
        } finally {
            alpha.recycle();
        }
    }

    private static Bitmap applyRounding(Bitmap src, float radius) {
        final Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(out);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        c.drawRoundRect(new RectF(0, 0, src.getWidth(), src.getHeight()), radius, radius, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, 0, 0, p);
        return out;
    }

    private static Bitmap trimTransparent(Bitmap src) {
        final int w = src.getWidth();
        final int h = src.getHeight();
        final int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            final int row = y * w;
            for (int x = 0; x < w; x++) {
                if ((px[row + x] >>> 24) > 20) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < minX || maxY < minY) return src;
        return Bitmap.createBitmap(src, minX, minY, maxX - minX + 1, maxY - minY + 1);
    }
}
