package org.telegram.ui.iosgram.assistant;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.util.Base64;
import android.webkit.MimeTypeMap;

import androidx.exifinterface.media.ExifInterface;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Local multimodal image and video utilities for the {@code iOSgram} assistant.
 *
 * <p>Telegram story banner geometry matches {@code StoryEntry} ({@code 1080x1920}, 9:16) and
 * {@code SharedPhotoVideoCell2.onMeasure} ({@code height = 1.25f * width}, i.e. visible {@code 4:5}
 * center crop {@code 1080x1350} with {@code 285 px} top/bottom margins inside the full story, and a
 * {@code 2 dp} grid gap equivalent to roughly {@code 17 px} per {@code 1080 px} tile width).
 */
public final class IosgramAssistantMedia {

    public static final int STORY_W = 1080;
    public static final int STORY_H = 1920;
    public static final int TILE_VISIBLE_H = 1350; // 1080 * 1.25 (4:5 grid crop)
    public static final int TILE_MARGIN_Y = (STORY_H - TILE_VISIBLE_H) / 2; // 285 px
    public static final int TILE_GAP_PX = 17; // ~2 dp on a ~390 dp phone width across 3 columns

    public static final String MODE_PROFILE_FIT = "profile_fit";
    public static final String MODE_PROFILE_WIDE = "profile_wide";
    public static final String MODE_FULL_9_16 = "full_9_16";
    public static final String MODE_SQUARE_1_1 = "square_1_1";

    private IosgramAssistantMedia() {
    }

    public static final class BannerResult {
        /** Files ordered visually left-to-right, top-to-bottom (for preview grid). */
        public final ArrayList<String> visualPaths = new ArrayList<>();
        /** 1-based publication order label for each visual cell (e.g. "3", "2", "1"). */
        public final ArrayList<Integer> publishOrder = new ArrayList<>();
        /** Files ordered in the exact order to publish (bottom-right first when rightFirst=true). */
        public final ArrayList<String> publishPaths = new ArrayList<>();
        public final ArrayList<String> publishLabels = new ArrayList<>();
        public int cols;
        public int rows;
        public int outW;
        public int outH;
        public int canvasW;
        public int canvasH;
        public String mode;
        public boolean gapCompensated;
        public boolean rightFirst;
    }

    public static final class ImageInfo {
        public final int width;
        public final int height;
        public final long sizeBytes;
        public final String ext;

        public ImageInfo(int width, int height, long sizeBytes, String ext) {
            this.width = width;
            this.height = height;
            this.sizeBytes = sizeBytes;
            this.ext = ext;
        }
    }

    public static final class CopiedUri {
        public final File file;
        public final String displayName;
        public final String mime;
        public final int mediaType;

        public CopiedUri(File file, String displayName, String mime, int mediaType) {
            this.file = file;
            this.displayName = displayName;
            this.mime = mime;
            this.mediaType = mediaType;
        }
    }

    public static ImageInfo probeImage(String path) {
        if (TextUtils.isEmpty(path)) return new ImageInfo(0, 0, 0, "");
        final File f = new File(path);
        if (!f.exists()) return new ImageInfo(0, 0, 0, "");
        final BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, opts);
        int w = Math.max(0, opts.outWidth);
        int h = Math.max(0, opts.outHeight);
        final int rot = readExifRotation(path);
        if (rot == 90 || rot == 270) {
            final int tmp = w;
            w = h;
            h = tmp;
        }
        String ext = extensionOf(path);
        if (ext.isEmpty() && opts.outMimeType != null) {
            if (opts.outMimeType.contains("png")) ext = "png";
            else if (opts.outMimeType.contains("webp")) ext = "webp";
            else ext = "jpg";
        }
        return new ImageInfo(w, h, f.length(), ext);
    }

    public static int readExifRotation(String path) {
        try {
            final ExifInterface exif = new ExifInterface(path);
            final int ori = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (ori == ExifInterface.ORIENTATION_ROTATE_90) return 90;
            if (ori == ExifInterface.ORIENTATION_ROTATE_180) return 180;
            if (ori == ExifInterface.ORIENTATION_ROTATE_270) return 270;
        } catch (Throwable ignore) {
        }
        return 0;
    }

    public static Bitmap decodeScaled(String path, int maxSide) {
        if (TextUtils.isEmpty(path)) return null;
        final File f = new File(path);
        if (!f.exists() || f.length() <= 0) return null;
        try {
            final BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (longest / (sample * 2) >= maxSide) {
                sample *= 2;
            }
            final BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp = BitmapFactory.decodeFile(path, opts);
            if (bmp == null) return null;
            final int rot = readExifRotation(path);
            if (rot != 0) {
                final Matrix m = new Matrix();
                m.postRotate(rot);
                final Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                if (rotated != bmp) bmp.recycle();
                bmp = rotated;
            }
            if (Math.max(bmp.getWidth(), bmp.getHeight()) > maxSide) {
                final float scale = maxSide / (float) Math.max(bmp.getWidth(), bmp.getHeight());
                final int nw = Math.max(1, Math.round(bmp.getWidth() * scale));
                final int nh = Math.max(1, Math.round(bmp.getHeight() * scale));
                final Bitmap scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true);
                if (scaled != bmp) bmp.recycle();
                bmp = scaled;
            }
            return bmp;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Builds a blurred background copy cheaply by downscaling before calling native stackBlurBitmap. */
    public static Bitmap makeBlurBackdrop(Bitmap src, int targetW, int targetH, int radius) {
        final int smallW = Math.max(24, Math.min(240, targetW / 6));
        final int smallH = Math.max(24, Math.min(240, targetH / 6));
        final Bitmap small = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(small);
        drawCenterCrop(c, src, new RectF(0, 0, smallW, smallH));
        try {
            Utilities.stackBlurBitmap(small, Math.max(4, Math.min(50, radius)));
        } catch (Throwable ignore) {
        }
        final Bitmap full = Bitmap.createScaledBitmap(small, targetW, targetH, true);
        if (full != small) small.recycle();
        return full;
    }

    private static void drawCenterCrop(Canvas canvas, Bitmap src, RectF dst) {
        drawCropAligned(canvas, src, dst, 0.5f, 0.5f);
    }

    private static void drawCropAligned(Canvas canvas, Bitmap src, RectF dst, float alignX, float alignY) {
        final float sw = src.getWidth();
        final float sh = src.getHeight();
        final float dw = dst.width();
        final float dh = dst.height();
        if (sw <= 0 || sh <= 0 || dw <= 0 || dh <= 0) return;
        final float scale = Math.max(dw / sw, dh / sh);
        final float scaledW = sw * scale;
        final float scaledH = sh * scale;
        final float ax = Math.max(0f, Math.min(1f, alignX));
        final float ay = Math.max(0f, Math.min(1f, alignY));
        final float left = dst.left + (dw - scaledW) * ax;
        final float top = dst.top + (dh - scaledH) * ay;
        final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        canvas.drawBitmap(src, null, new RectF(left, top, left + scaledW, top + scaledH), p);
    }

    private static void drawCenterFit(Canvas canvas, Bitmap src, RectF dst) {
        final float sw = src.getWidth();
        final float sh = src.getHeight();
        final float dw = dst.width();
        final float dh = dst.height();
        if (sw <= 0 || sh <= 0 || dw <= 0 || dh <= 0) return;
        final float scale = Math.min(dw / sw, dh / sh);
        final float scaledW = sw * scale;
        final float scaledH = sh * scale;
        final float left = dst.left + (dw - scaledW) * 0.5f;
        final float top = dst.top + (dh - scaledH) * 0.5f;
        final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        canvas.drawBitmap(src, null, new RectF(left, top, left + scaledW, top + scaledH), p);
    }

    public static BannerResult sliceBanner(String srcPath, int cols, int rows, String mode,
                                           boolean compensateGap, boolean rightFirst) {
        return sliceBanner(srcPath, cols, rows, mode, compensateGap, rightFirst, 0.5f);
    }

    public static BannerResult sliceBanner(String srcPath, int cols, int rows, String mode,
                                           boolean compensateGap, boolean rightFirst, float offsetY) {
        final int safeCols = Math.max(2, Math.min(3, cols));
        final int safeRows = Math.max(1, Math.min(3, rows));
        final String safeMode = (MODE_PROFILE_WIDE.equals(mode) || MODE_FULL_9_16.equals(mode) || MODE_SQUARE_1_1.equals(mode))
            ? mode : MODE_PROFILE_FIT;

        final Bitmap src = decodeScaled(srcPath, 3600);
        if (src == null) return null;

        final BannerResult res = new BannerResult();
        res.cols = safeCols;
        res.rows = safeRows;
        res.mode = safeMode;
        res.gapCompensated = compensateGap;
        res.rightFirst = rightFirst;

        try {
            final int gap = compensateGap ? TILE_GAP_PX : 0;
            final int outW = STORY_W;
            final int outH = MODE_SQUARE_1_1.equals(safeMode) ? STORY_W : STORY_H;
            final int visH = MODE_SQUARE_1_1.equals(safeMode)
                ? STORY_W
                : (MODE_FULL_9_16.equals(safeMode) ? STORY_H : TILE_VISIBLE_H);
            final int totalW = safeCols * outW + (safeCols - 1) * gap;
            final int totalH = safeRows * visH + (safeRows - 1) * gap;
            res.outW = outW;
            res.outH = outH;
            res.canvasW = totalW;
            res.canvasH = totalH;

            // Scale down workspace only if 3x3 full 9:16 would exceed ~45 MP to stay OOM-safe
            final float masterRatio = totalW / (float) totalH;
            final int masterW;
            final int masterH;
            if ((long) totalW * totalH > 18_000_000L) {
                final float shrink = (float) Math.sqrt(18_000_000.0 / ((double) totalW * totalH));
                masterW = Math.max(safeCols * 300, Math.round(totalW * shrink));
                masterH = Math.max(safeRows * 300, Math.round(masterW / masterRatio));
            } else {
                masterW = totalW;
                masterH = totalH;
            }

            // Full-strip blurred backdrop for seamless edges across tiles when padding is needed
            final Bitmap fullBlur;
            if (MODE_PROFILE_FIT.equals(safeMode) || MODE_PROFILE_WIDE.equals(safeMode)) {
                fullBlur = makeBlurBackdrop(src, Math.max(300, masterW / 2), Math.max(300, Math.round((masterW / 2f) * ((safeRows * outH) / (float) totalW))), 24);
            } else {
                fullBlur = null;
            }

            // Compute source rect for center-crop or fit
            final Bitmap master = Bitmap.createBitmap(masterW, masterH, Bitmap.Config.ARGB_8888);
            final Canvas mc = new Canvas(master);
            if (MODE_PROFILE_WIDE.equals(safeMode)) {
                final Bitmap stripBg = makeBlurBackdrop(src, masterW, masterH, 22);
                mc.drawBitmap(stripBg, 0, 0, null);
                stripBg.recycle();
                drawCenterFit(mc, src, new RectF(0, 0, masterW, masterH));
            } else {
                drawCropAligned(mc, src, new RectF(0, 0, masterW, masterH), 0.5f, offsetY);
            }

            final long ts = System.currentTimeMillis();
            final int total = safeCols * safeRows;
            final File dir = IosgramAssistantConfig.mediaDir();
            final String[] visPaths = new String[total];
            final int[] pubOrder = new int[total];
            final String[] pubPaths = new String[total];
            final String[] pubLabels = new String[total];

            final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            final Paint dimPaint = new Paint();
            dimPaint.setColor(0x28000000);

            for (int r = 0; r < safeRows; r++) {
                for (int c = 0; c < safeCols; c++) {
                    final int visIdx = r * safeCols + c;
                    final int orderIdx = rightFirst ? (total - 1 - visIdx) : visIdx; // 0-based publish index
                    final int orderNum = orderIdx + 1;

                    final float sx0 = (c * (outW + gap)) * (masterW / (float) totalW);
                    final float sy0 = (r * (visH + gap)) * (masterH / (float) totalH);
                    final float sx1 = sx0 + outW * (masterW / (float) totalW);
                    final float sy1 = sy0 + visH * (masterH / (float) totalH);
                    final Rect srcRect = new Rect(
                        Math.max(0, Math.round(sx0)),
                        Math.max(0, Math.round(sy0)),
                        Math.min(masterW, Math.round(sx1)),
                        Math.min(masterH, Math.round(sy1))
                    );

                    final Bitmap tile = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
                    final Canvas tc = new Canvas(tile);
                    if (MODE_SQUARE_1_1.equals(safeMode) || MODE_FULL_9_16.equals(safeMode)) {
                        tc.drawBitmap(master, srcRect, new Rect(0, 0, outW, outH), bmpPaint);
                    } else {
                        // Place exact 1080x1350 visible profile strip in the center (y=285..1635)
                        // and fill the 285px top/bottom bars with a continuous blurred extension.
                        if (fullBlur != null) {
                            final int bx0 = Math.round((c / (float) safeCols) * fullBlur.getWidth());
                            final int bx1 = Math.max(bx0 + 1, Math.round(((c + 1) / (float) safeCols) * fullBlur.getWidth()));
                            final int by0 = Math.round((r / (float) safeRows) * fullBlur.getHeight());
                            final int by1 = Math.max(by0 + 1, Math.round(((r + 1) / (float) safeRows) * fullBlur.getHeight()));
                            tc.drawBitmap(fullBlur, new Rect(bx0, by0, bx1, by1), new Rect(0, 0, outW, outH), bmpPaint);
                            tc.drawRect(0, 0, outW, outH, dimPaint);
                        } else {
                            tc.drawColor(Color.BLACK);
                        }
                        tc.drawBitmap(master, srcRect, new Rect(0, TILE_MARGIN_Y, outW, TILE_MARGIN_Y + TILE_VISIBLE_H), bmpPaint);
                    }

                    final String posTag = positionTagEn(safeCols, safeRows, r, c);
                    final File outFile = new File(dir, "banner_" + ts + "_" + orderNum + "_of_" + total + "_" + posTag + ".jpg");
                    saveJpeg(tile, outFile, 95);
                    tile.recycle();

                    final String abs = outFile.getAbsolutePath();
                    visPaths[visIdx] = abs;
                    pubOrder[visIdx] = orderNum;
                    pubPaths[orderIdx] = abs;
                    pubLabels[orderIdx] = positionLabel(safeCols, safeRows, r, c);
                }
            }

            master.recycle();
            if (fullBlur != null) fullBlur.recycle();

            Collections.addAll(res.visualPaths, visPaths);
            for (int v : pubOrder) res.publishOrder.add(v);
            Collections.addAll(res.publishPaths, pubPaths);
            Collections.addAll(res.publishLabels, pubLabels);
            return res;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    private static String positionTagEn(int cols, int rows, int r, int c) {
        final String h = cols == 2 ? (c == 0 ? "left" : "right") : (c == 0 ? "left" : (c == 1 ? "center" : "right"));
        if (rows == 1) return h;
        final String v = rows == 2 ? (r == 0 ? "top" : "bottom") : (r == 0 ? "top" : (r == 1 ? "mid" : "bottom"));
        return v + "_" + h;
    }

    public static String positionLabel(int cols, int rows, int r, int c) {
        final String h;
        if (cols == 2) {
            h = c == 0 ? IosgramConfig.t("левая", "left") : IosgramConfig.t("правая", "right");
        } else {
            h = c == 0 ? IosgramConfig.t("левая", "left")
                : (c == 1 ? IosgramConfig.t("центр", "center") : IosgramConfig.t("правая", "right"));
        }
        if (rows == 1) return h;
        final String v;
        if (rows == 2) {
            v = r == 0 ? IosgramConfig.t("верх", "top") : IosgramConfig.t("низ", "bottom");
        } else {
            v = r == 0 ? IosgramConfig.t("верх", "top")
                : (r == 1 ? IosgramConfig.t("середина", "mid") : IosgramConfig.t("низ", "bottom"));
        }
        return v + ", " + h;
    }

    public static String modeTitle(String mode) {
        if (MODE_PROFILE_WIDE.equals(mode)) return IosgramConfig.t("вписать целиком с размытием", "fit whole image with blur");
        if (MODE_FULL_9_16.equals(mode)) return IosgramConfig.t("полный экран 9:16", "full screen 9:16");
        if (MODE_SQUARE_1_1.equals(mode)) return IosgramConfig.t("квадраты 1:1 (для постов)", "squares 1:1 (for posts)");
        return IosgramConfig.t("для профиля 4:5 внутри 9:16", "profile 4:5 inside 9:16");
    }

    public static File cropAspect(String srcPath, int outW, int outH, boolean blurFit, String tag) {
        final Bitmap src = decodeScaled(srcPath, Math.max(outW, outH) + 600);
        if (src == null) return null;
        try {
            final Bitmap out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(out);
            if (blurFit) {
                final Bitmap bg = makeBlurBackdrop(src, outW, outH, 24);
                c.drawBitmap(bg, 0, 0, null);
                bg.recycle();
                final Paint dim = new Paint();
                dim.setColor(0x28000000);
                c.drawRect(0, 0, outW, outH, dim);
                drawCenterFit(c, src, new RectF(0, 0, outW, outH));
            } else {
                drawCenterCrop(c, src, new RectF(0, 0, outW, outH));
            }
            final File f = new File(IosgramAssistantConfig.mediaDir(), "img_" + tag + "_" + System.currentTimeMillis() + ".jpg");
            saveJpeg(out, f, 94);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    public static File makeSticker(String srcPath, boolean roundCorners) {
        final Bitmap src = decodeScaled(srcPath, 1024);
        if (src == null) return null;
        try {
            final int sw = src.getWidth();
            final int sh = src.getHeight();
            final float scale = 512f / Math.max(sw, sh);
            final int dw = Math.max(1, Math.min(512, Math.round(sw * scale)));
            final int dh = Math.max(1, Math.min(512, Math.round(sh * scale)));
            final Bitmap out = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(out);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            if (roundCorners) {
                final float r = Math.min(dw, dh) * 0.14f;
                final RectF rect = new RectF(0, 0, dw, dh);
                c.drawRoundRect(rect, r, r, p);
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            }
            c.drawBitmap(src, null, new Rect(0, 0, dw, dh), p);
            final File f = new File(IosgramAssistantConfig.mediaDir(), "sticker_" + System.currentTimeMillis() + ".png");
            savePng(out, f);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    public static File makeCircleAvatar(String srcPath) {
        final Bitmap src = decodeScaled(srcPath, 1280);
        if (src == null) return null;
        try {
            final int size = Math.min(1024, Math.max(512, Math.min(src.getWidth(), src.getHeight())));
            final Bitmap sq = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            final Canvas sc = new Canvas(sq);
            drawCenterCrop(sc, src, new RectF(0, 0, size, size));

            final Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(out);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            c.drawCircle(size * 0.5f, size * 0.5f, size * 0.5f, p);
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            c.drawBitmap(sq, 0, 0, p);
            sq.recycle();

            final File f = new File(IosgramAssistantConfig.mediaDir(), "avatar_" + System.currentTimeMillis() + ".png");
            savePng(out, f);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    public static File applyFilter(String srcPath, String filter) {
        final Bitmap src = decodeScaled(srcPath, 1920);
        if (src == null) return null;
        try {
            final Bitmap out;
            if ("blur".equals(filter)) {
                out = src.copy(Bitmap.Config.ARGB_8888, true);
                Utilities.stackBlurBitmap(out, Math.max(12, Math.min(60, Math.max(out.getWidth(), out.getHeight()) / 28)));
            } else if ("polaroid".equals(filter)) {
                final int side = Math.min(1200, Math.max(600, Math.min(src.getWidth(), src.getHeight())));
                final int pad = Math.round(side * 0.065f);
                final int bottomPad = Math.round(side * 0.24f);
                out = Bitmap.createBitmap(side + pad * 2, side + pad + bottomPad, Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(out);
                c.drawColor(0xFFFAFAFA);
                final RectF inner = new RectF(pad, pad, pad + side, pad + side);
                drawCenterCrop(c, src, inner);
                final Paint border = new Paint();
                border.setStyle(Paint.Style.STROKE);
                border.setColor(0x18000000);
                border.setStrokeWidth(2f);
                c.drawRect(inner, border);
            } else {
                out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(out);
                final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                final ColorMatrix cm = buildColorMatrix(filter);
                if (cm != null) p.setColorFilter(new ColorMatrixColorFilter(cm));
                c.drawBitmap(src, 0, 0, p);
                if ("fade".equals(filter)) {
                    final Paint wash = new Paint();
                    wash.setColor(0x1C1E2230);
                    c.drawRect(0, 0, out.getWidth(), out.getHeight(), wash);
                }
            }
            final File f = new File(IosgramAssistantConfig.mediaDir(), "flt_" + filter + "_" + System.currentTimeMillis() + ".jpg");
            saveJpeg(out, f, 94);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    private static ColorMatrix buildColorMatrix(String filter) {
        if ("bw".equals(filter)) {
            final ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(0f);
            final ColorMatrix contrast = new ColorMatrix(new float[]{
                1.18f, 0, 0, 0, -18f,
                0, 1.18f, 0, 0, -18f,
                0, 0, 1.18f, 0, -18f,
                0, 0, 0, 1, 0
            });
            cm.postConcat(contrast);
            return cm;
        }
        if ("sepia".equals(filter)) {
            return new ColorMatrix(new float[]{
                0.393f, 0.769f, 0.189f, 0, 0,
                0.349f, 0.686f, 0.168f, 0, 0,
                0.272f, 0.534f, 0.131f, 0, 0,
                0, 0, 0, 1, 0
            });
        }
        if ("warm".equals(filter)) {
            return new ColorMatrix(new float[]{
                1.12f, 0, 0, 0, 8f,
                0, 1.03f, 0, 0, 2f,
                0, 0, 0.88f, 0, -6f,
                0, 0, 0, 1, 0
            });
        }
        if ("cool".equals(filter)) {
            return new ColorMatrix(new float[]{
                0.90f, 0, 0, 0, -4f,
                0, 1.02f, 0, 0, 2f,
                0, 0, 1.14f, 0, 8f,
                0, 0, 0, 1, 0
            });
        }
        if ("vivid".equals(filter)) {
            final ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(1.42f);
            final ColorMatrix c = new ColorMatrix(new float[]{
                1.08f, 0, 0, 0, -6f,
                0, 1.08f, 0, 0, -6f,
                0, 0, 1.08f, 0, -6f,
                0, 0, 0, 1, 0
            });
            cm.postConcat(c);
            return cm;
        }
        if ("fade".equals(filter)) {
            final ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(0.76f);
            final ColorMatrix c = new ColorMatrix(new float[]{
                0.88f, 0, 0, 0, 20f,
                0, 0.88f, 0, 0, 18f,
                0, 0, 0.90f, 0, 16f,
                0, 0, 0, 1, 0
            });
            cm.postConcat(c);
            return cm;
        }
        if ("invert".equals(filter)) {
            return new ColorMatrix(new float[]{
                -1, 0, 0, 0, 255,
                0, -1, 0, 0, 255,
                0, 0, -1, 0, 255,
                0, 0, 0, 1, 0
            });
        }
        return null;
    }

    public static File transform(String srcPath, String op) {
        final Bitmap src = decodeScaled(srcPath, 2400);
        if (src == null) return null;
        try {
            final Matrix m = new Matrix();
            if ("rot90".equals(op)) m.postRotate(90);
            else if ("rot180".equals(op)) m.postRotate(180);
            else if ("rot270".equals(op)) m.postRotate(270);
            else if ("fliph".equals(op)) m.postScale(-1, 1);
            else if ("flipv".equals(op)) m.postScale(1, -1);
            final Bitmap out = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
            final File f = new File(IosgramAssistantConfig.mediaDir(), "tr_" + op + "_" + System.currentTimeMillis() + ".jpg");
            saveJpeg(out, f, 95);
            if (out != src) out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    @SuppressWarnings("deprecation")
    public static File convertFormat(String srcPath, String fmt, int quality) {
        final Bitmap src = decodeScaled(srcPath, 2560);
        if (src == null) return null;
        try {
            final String cleanFmt = fmt == null ? "jpg" : fmt.toLowerCase(Locale.US);
            final String ext;
            final Bitmap.CompressFormat cf;
            if ("png".equals(cleanFmt)) {
                ext = "png";
                cf = Bitmap.CompressFormat.PNG;
            } else if ("webp".equals(cleanFmt)) {
                ext = "webp";
                cf = Build.VERSION.SDK_INT >= 30 ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
            } else {
                ext = "jpg";
                cf = Bitmap.CompressFormat.JPEG;
            }
            final File f = new File(IosgramAssistantConfig.mediaDir(), "conv_" + System.currentTimeMillis() + "." + ext);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                if (cf == Bitmap.CompressFormat.JPEG && src.hasAlpha()) {
                    final Bitmap flat = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
                    try {
                        final Canvas c = new Canvas(flat);
                        c.drawColor(Color.WHITE);
                        c.drawBitmap(src, 0, 0, null);
                        flat.compress(cf, Math.max(40, Math.min(100, quality)), fos);
                    } finally {
                        flat.recycle();
                    }
                } else {
                    src.compress(cf, Math.max(40, Math.min(100, quality)), fos);
                }
            }
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    public static File extractVideoFrame(String videoPath, long timeUs) {
        if (TextUtils.isEmpty(videoPath)) return null;
        final MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(videoPath);
            Bitmap bmp = mmr.getFrameAtTime(Math.max(0L, timeUs), MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (bmp == null) bmp = mmr.getFrameAtTime();
            if (bmp == null) return null;
            final File f = new File(IosgramAssistantConfig.mediaDir(), "frame_" + System.currentTimeMillis() + ".jpg");
            saveJpeg(bmp, f, 94);
            bmp.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            try { mmr.release(); } catch (Throwable ignore) {}
        }
    }

    public static int[] extractPalette(String srcPath, int count) {
        final Bitmap bmp = decodeScaled(srcPath, 120);
        if (bmp == null) return new int[0];
        try {
            final Map<Integer, Integer> hist = new LinkedHashMap<>();
            final int w = bmp.getWidth();
            final int h = bmp.getHeight();
            for (int y = 0; y < h; y += 2) {
                for (int x = 0; x < w; x += 2) {
                    final int px = bmp.getPixel(x, y);
                    if (Color.alpha(px) < 128) continue;
                    final int r = Color.red(px) & 0xE0;
                    final int g = Color.green(px) & 0xE0;
                    final int b = Color.blue(px) & 0xE0;
                    final int bucket = Color.rgb(r, g, b);
                    final Integer prev = hist.get(bucket);
                    hist.put(bucket, prev == null ? 1 : prev + 1);
                }
            }
            final List<Map.Entry<Integer, Integer>> entries = new ArrayList<>(hist.entrySet());
            Collections.sort(entries, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            final ArrayList<Integer> picked = new ArrayList<>();
            for (Map.Entry<Integer, Integer> en : entries) {
                final int c = en.getKey();
                boolean distinct = true;
                for (int prev : picked) {
                    final int dr = Color.red(c) - Color.red(prev);
                    final int dg = Color.green(c) - Color.green(prev);
                    final int db = Color.blue(c) - Color.blue(prev);
                    if (dr * dr + dg * dg + db * db < 2800) {
                        distinct = false;
                        break;
                    }
                }
                if (distinct) {
                    picked.add(c);
                    if (picked.size() >= count) break;
                }
            }
            final int[] out = new int[picked.size()];
            for (int i = 0; i < picked.size(); i++) out[i] = picked.get(i);
            return out;
        } catch (Throwable e) {
            FileLog.e(e);
            return new int[0];
        } finally {
            bmp.recycle();
        }
    }

    public static String encodeForVisionBase64(String srcPath, int maxSide) {
        final Bitmap bmp = decodeScaled(srcPath, maxSide);
        if (bmp == null) return null;
        try {
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos);
            return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            bmp.recycle();
        }
    }

    public static CopiedUri copyFromUri(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return null;
        File dest = null;
        try {
            final ContentResolver cr = ctx.getContentResolver();
            String mime = cr.getType(uri);
            String name = "";
            Cursor c = null;
            try {
                c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
                if (c != null && c.moveToFirst()) {
                    name = c.getString(0);
                }
            } catch (Throwable ignore) {
            } finally {
                if (c != null) try { c.close(); } catch (Throwable ignore) {}
            }
            String ext = extensionOf(name);
            if (ext.isEmpty() && !TextUtils.isEmpty(mime)) {
                final String guessed = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                if (!TextUtils.isEmpty(guessed)) ext = guessed.toLowerCase(Locale.US);
            }
            if (ext.isEmpty()) ext = extensionOf(uri.getPath());
            if (TextUtils.isEmpty(mime) && !ext.isEmpty()) {
                mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            }
            final int mediaType = classifyMediaType(mime, ext);
            if (TextUtils.isEmpty(name)) {
                name = "attach_" + System.currentTimeMillis() + (ext.isEmpty() ? "" : "." + ext);
            }
            final String safeExt = ext.isEmpty() ? "" : "." + ext;
            dest = new File(IosgramAssistantConfig.mediaDir(), "in_" + System.currentTimeMillis() + "_" + (Math.abs(name.hashCode()) % 10000) + safeExt);
            try (InputStream in = cr.openInputStream(uri); FileOutputStream out = new FileOutputStream(dest)) {
                if (in == null) return null;
                final byte[] buf = new byte[32768];
                long total = 0L;
                int r;
                while ((r = in.read(buf)) >= 0) {
                    out.write(buf, 0, r);
                    total += r;
                    if (total > 80L * 1024L * 1024L) {
                        throw new IllegalStateException("File too large (>80 MB)");
                    }
                }
            }
            return new CopiedUri(dest, name, mime == null ? "" : mime, mediaType);
        } catch (Throwable e) {
            FileLog.e(e);
            if (dest != null && dest.exists()) {
                // Remove partially written file (e.g., >80 MB abort) so it does not linger in mediaDir.
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
            }
            return null;
        }
    }

    public static int classifyMediaType(String mime, String ext) {
        final String m = mime == null ? "" : mime.toLowerCase(Locale.US);
        final String e = ext == null ? "" : ext.toLowerCase(Locale.US);
        if (m.startsWith("image/") || Arrays.asList("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic").contains(e)) {
            return IosgramAssistantModels.MEDIA_IMAGE;
        }
        if (m.startsWith("audio/") || Arrays.asList("mp3", "m4a", "flac", "wav", "aac", "ogg", "opus").contains(e)) {
            return IosgramAssistantModels.MEDIA_AUDIO;
        }
        if (m.startsWith("video/") || Arrays.asList("mp4", "mkv", "mov", "webm", "avi", "3gp").contains(e)) {
            return IosgramAssistantModels.MEDIA_VIDEO;
        }
        return IosgramAssistantModels.MEDIA_FILE;
    }

    public static String extensionOf(String pathOrName) {
        if (TextUtils.isEmpty(pathOrName)) return "";
        final int slash = Math.max(pathOrName.lastIndexOf('/'), pathOrName.lastIndexOf('\\'));
        final int dot = pathOrName.lastIndexOf('.');
        if (dot > slash && dot < pathOrName.length() - 1) {
            final String e = pathOrName.substring(dot + 1).toLowerCase(Locale.US);
            if (e.length() <= 6) return e;
        }
        return "";
    }

    public static void saveJpeg(Bitmap bmp, File out, int quality) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(out)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, fos);
        }
    }

    public static void savePng(Bitmap bmp, File out) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(out)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        }
    }

    @SuppressWarnings("deprecation")
    public static void saveWebp(Bitmap bmp, File out, int quality, boolean lossless) throws Exception {
        final Bitmap.CompressFormat fmt;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            fmt = lossless ? Bitmap.CompressFormat.WEBP_LOSSLESS : Bitmap.CompressFormat.WEBP_LOSSY;
        } else {
            fmt = Bitmap.CompressFormat.WEBP;
        }
        try (FileOutputStream fos = new FileOutputStream(out)) {
            bmp.compress(fmt, Math.max(10, Math.min(100, quality)), fos);
        }
    }

    /** Creates a smooth rounded cover square JPEG (600x600) suitable for ID3 APIC embedding. */
    public static byte[] buildSquareCoverJpeg(String imagePath, int size, int quality) {
        final Bitmap src = decodeScaled(imagePath, size * 2);
        if (src == null) return null;
        try {
            final Bitmap sq = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(sq);
            drawCenterCrop(c, src, new RectF(0, 0, size, size));
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            sq.compress(Bitmap.CompressFormat.JPEG, quality, bos);
            sq.recycle();
            return bos.toByteArray();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    public static String renderPaletteHtml(int[] colors) {
        final StringBuilder sb = new StringBuilder();
        sb.append("<div style='display:flex;height:92px;border-radius:16px;overflow:hidden;margin-bottom:14px;'>");
        for (int c : colors) {
            final String hex = String.format(Locale.US, "#%06X", c & 0xFFFFFF);
            sb.append("<div style='flex:1;background:").append(hex).append(";'></div>");
        }
        sb.append("</div>");
        for (int c : colors) {
            final String hex = String.format(Locale.US, "#%06X", c & 0xFFFFFF);
            final int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            sb.append("<div style='display:flex;align-items:center;justify-content:space-between;padding:10px 12px;border-radius:12px;margin-bottom:8px;background:var(--card);'>")
                .append("<div style='display:flex;align-items:center;gap:12px;'>")
                .append("<div style='width:34px;height:34px;border-radius:10px;background:").append(hex).append(";border:1px solid rgba(128,128,128,.25);'></div>")
                .append("<span style='font-weight:600;font-family:monospace;font-size:15px;'>").append(hex).append("</span>")
                .append("</div>")
                .append("<span style='opacity:.65;font-size:13px;'>rgb(").append(r).append(", ").append(g).append(", ").append(b).append(")</span>")
                .append("</div>");
        }
        return sb.toString();
    }

    /** Utility gradient paint helper shared by story card renderer. */
    static void drawLinearGradient(Canvas c, int w, int h, int topColor, int bottomColor) {
        final Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, 0, h, topColor, bottomColor, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
    }

    static File ensureLocalCopy(File src, String prefix) {
        if (src == null || !src.exists()) return null;
        final File dir = IosgramAssistantConfig.mediaDir();
        if (src.getAbsolutePath().startsWith(dir.getAbsolutePath())) return src;
        final String ext = extensionOf(src.getName());
        final File dest = new File(dir, prefix + "_" + System.currentTimeMillis() + (ext.isEmpty() ? "" : "." + ext));
        try {
            if (org.telegram.messenger.AndroidUtilities.copyFile(src, dest)) {
                return dest;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return src;
    }
}
