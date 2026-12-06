package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

import java.io.InputStream;
import java.util.ArrayList;

/**
 * #80 U8: «Тема из картинки». The user picks a picture; its dominant colours give several ready palettes (light and
 * dark), every colour of the chosen one can be edited, and the result is saved as a full theme: a new accent of the
 * builtin day («Blue») or night («Night») theme with the accent, own bubbles (gradient), incoming colour and a
 * two-colour background, applied right away and listed in the theme carousel like any other own theme.
 */
public class IosgramThemeFromImage extends IosgramSheet {

    public static final int REQUEST_CODE = 8806;

    /** One palette: what a theme needs. */
    static final class Variant {
        boolean dark;
        int accent, out1, out2, in, bg1, bg2;

        Variant copy() {
            final Variant v = new Variant();
            v.dark = dark;
            v.accent = accent;
            v.out1 = out1;
            v.out2 = out2;
            v.in = in;
            v.bg1 = bg1;
            v.bg2 = bg2;
            return v;
        }
    }

    private final BaseFragment fragment;
    private ArrayList<Variant> variants;
    private Variant edit;
    private final LinearLayout variantRow;
    private final LinearLayout swatches;
    private final PreviewView bigPreview;
    private ImageView thumbView;
    private final LinearLayout recentRow;
    private String currentId;

    // ---- #95: recent pictures (kept even when no theme was saved; duplicates are not added twice) ----

    private static final int RECENT_MAX = 12;
    private static final String RECENT_KEY = "theme_images";

    private static java.io.File recentDir() {
        final java.io.File d = new java.io.File(org.telegram.messenger.ApplicationLoader.getFilesDirFixed(), "iosgram_theme_images");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static ArrayList<String> recentIds() {
        final ArrayList<String> out = new ArrayList<>();
        final String v = IosgramConfig.prefs().getString(RECENT_KEY, "");
        if (v == null || v.isEmpty()) return out;
        for (String id : v.split(",")) {
            if (!id.isEmpty() && new java.io.File(recentDir(), id + ".jpg").exists()) out.add(id);
        }
        return out;
    }

    private static void storeIds(ArrayList<String> ids) {
        IosgramConfig.prefs().edit().putString(RECENT_KEY, android.text.TextUtils.join(",", ids)).apply();
    }

    /** Content hash of the decoded picture: row-by-row streaming (8 KB buffer instead of 33 MB full-bitmap heap copy). */
    private static String hashOf(Bitmap b) {
        try {
            final int w = b.getWidth(), h = b.getHeight();
            final java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            final byte[] header = new byte[]{(byte) (w >>> 24), (byte) (w >>> 16), (byte) (w >>> 8), (byte) w,
                    (byte) (h >>> 24), (byte) (h >>> 16), (byte) (h >>> 8), (byte) h};
            md.update(header);
            final int[] row = new int[w];
            final byte[] rowBytes = new byte[w * 4];
            for (int y = 0; y < h; y++) {
                b.getPixels(row, 0, w, 0, y, w, 1);
                for (int x = 0, j = 0; x < w; x++) {
                    final int c = row[x];
                    rowBytes[j++] = (byte) (c >>> 24);
                    rowBytes[j++] = (byte) (c >>> 16);
                    rowBytes[j++] = (byte) (c >>> 8);
                    rowBytes[j++] = (byte) c;
                }
                md.update(rowBytes);
            }
            final byte[] d = md.digest();
            final StringBuilder sb = new StringBuilder(20);
            for (int i = 0; i < 10; i++) sb.append(String.format(java.util.Locale.US, "%02x", d[i]));
            return sb.toString();
        } catch (Throwable e) {
            return Long.toHexString(System.nanoTime());
        }
    }

    /** Background thread. Returns the id; an already remembered picture keeps its place (not added again). */
    private static String remember(Bitmap b) {
        final String id = hashOf(b);
        final ArrayList<String> ids = recentIds();
        if (ids.contains(id)) {
            return id;
        }
        try (java.io.FileOutputStream os = new java.io.FileOutputStream(new java.io.File(recentDir(), id + ".jpg"))) {
            b.compress(Bitmap.CompressFormat.JPEG, 90, os);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
        ids.add(0, id);
        while (ids.size() > RECENT_MAX) {
            final String old = ids.remove(ids.size() - 1);
            new java.io.File(recentDir(), old + ".jpg").delete();
        }
        storeIds(ids);
        return id;
    }

    private static void forget(String id) {
        final ArrayList<String> ids = recentIds();
        ids.remove(id);
        storeIds(ids);
        new java.io.File(recentDir(), id + ".jpg").delete();
    }

    private static Bitmap loadRecent(String id) {
        try {
            return BitmapFactory.decodeFile(new java.io.File(recentDir(), id + ".jpg").getAbsolutePath());
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Palettes are computed on a ≤160 px copy (as before), the picture itself is kept at ≤400 px for a crisp preview. */
    private static ArrayList<Variant> variantsFor(Bitmap b) {
        final float k = Math.min(1f, 160f / Math.max(b.getWidth(), b.getHeight()));
        if (k >= 1f) return variantsOf(b);
        final Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, (int) (b.getWidth() * k)), Math.max(1, (int) (b.getHeight() * k)), true);
        final ArrayList<Variant> v = variantsOf(s);
        if (s != b) s.recycle();
        return v;
    }

    /** «Тема из картинки» row: with recent pictures the sheet opens on the latest one (＋ picks a new one), else the picker. */
    public static void open(BaseFragment fragment) {
        final ArrayList<String> ids = recentIds();
        if (ids.isEmpty()) {
            pick(fragment);
            return;
        }
        final String id = ids.get(0);
        Utilities.globalQueue.postRunnable(() -> {
            final Bitmap b = loadRecent(id);
            final ArrayList<Variant> list = b == null ? null : variantsFor(b);
            AndroidUtilities.runOnUIThread(() -> {
                if (fragment.getParentActivity() == null) return;
                if (list == null || list.isEmpty()) {
                    forget(id);
                    pick(fragment);
                    return;
                }
                new IosgramThemeFromImage(fragment, b, list, id).show();
            });
        });
    }

    public static void pick(BaseFragment fragment) {
        try {
            final android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            fragment.startActivityForResult(intent, REQUEST_CODE);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Called from the fragment's onActivityResultFragment. */
    public static void onResult(BaseFragment fragment, Uri uri) {
        if (fragment == null || fragment.getParentActivity() == null || uri == null) return;
        final Context ctx = fragment.getParentActivity();
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = null;
            try {
                bmp = decode(ctx, uri, 400);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final ArrayList<Variant> list = bmp == null ? null : variantsFor(bmp);
            final String id = list == null || list.isEmpty() ? null : remember(bmp); // #95: saved right away, theme or not
            final Bitmap thumb = bmp;
            AndroidUtilities.runOnUIThread(() -> {
                if (fragment.getParentActivity() == null) return;
                if (list == null || list.isEmpty()) {
                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, t("Не удалось прочитать картинку.", "Couldn't read the picture.")).show();
                    return;
                }
                new IosgramThemeFromImage(fragment, thumb, list, id).show();
            });
        });
    }

    private static Bitmap decode(Context ctx, Uri uri, int maxSide) throws Exception {
        final BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, o);
        }
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2;
        final BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            final Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            if (b == null) return null;
            final float k = Math.min(1f, maxSide / (float) Math.max(b.getWidth(), b.getHeight()));
            if (k < 1f) {
                final Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, (int) (b.getWidth() * k)), Math.max(1, (int) (b.getHeight() * k)), true);
                if (s != b) b.recycle();
                return s;
            }
            return b;
        }
    }

    // ---- palette ----

    private static int hsv(float h, float s, float v) {
        return Color.HSVToColor(new float[]{(h % 360 + 360) % 360, Math.max(0, Math.min(1, s)), Math.max(0, Math.min(1, v))});
    }

    /** Dominant hues (weighted by saturation and brightness) → light and dark palettes for the top ones. */
    static ArrayList<Variant> variantsOf(Bitmap bmp) {
        final int w = bmp.getWidth(), h = bmp.getHeight();
        final int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        final int BINS = 24;
        final float[] weight = new float[BINS], sumS = new float[BINS], sumV = new float[BINS];
        final double[] sumX = new double[BINS], sumY = new double[BINS];
        final float[] tmp = new float[3];
        float greyWeight = 0, greyV = 0;
        for (int c : px) {
            Color.colorToHSV(c, tmp);
            final float s = tmp[1], v = tmp[2];
            if (s < 0.12f || v < 0.12f) {
                greyWeight += 1;
                greyV += v;
                continue;
            }
            final float wgt = s * (0.35f + v);
            final int bin = Math.min(BINS - 1, (int) (tmp[0] / (360f / BINS)));
            weight[bin] += wgt;
            sumS[bin] += s * wgt;
            sumV[bin] += v * wgt;
            final double a = Math.toRadians(tmp[0]);
            sumX[bin] += Math.cos(a) * wgt;
            sumY[bin] += Math.sin(a) * wgt;
        }
        // merge each bin with its neighbours, pick peaks at least 40° apart
        final float[] smooth = new float[BINS];
        for (int i = 0; i < BINS; i++) smooth[i] = weight[i] + 0.5f * (weight[(i + 1) % BINS] + weight[(i + BINS - 1) % BINS]);
        final ArrayList<float[]> picks = new ArrayList<>(); // {hue, s, v}
        final boolean[] used = new boolean[BINS];
        for (int k = 0; k < 3; k++) {
            int best = -1;
            for (int i = 0; i < BINS; i++) if (!used[i] && (best < 0 || smooth[i] > smooth[best])) best = i;
            if (best < 0 || smooth[best] <= 0 || k > 0 && smooth[best] < 0.04f * px.length * 0.3f) break;
            final float wb = Math.max(1e-3f, weight[best]);
            final float hue = (float) ((Math.toDegrees(Math.atan2(sumY[best], sumX[best])) + 360) % 360);
            picks.add(new float[]{weight[best] > 0 ? hue : best * (360f / BINS), sumS[best] / wb, sumV[best] / wb});
            for (int d = -1; d <= 1; d++) used[(best + d + BINS) % BINS] = true;
            if (BINS > 3) {
                used[(best + 2) % BINS] = true;
                used[(best + BINS - 2) % BINS] = true;
            }
        }
        if (picks.isEmpty()) {
            // a black-and-white picture: a neutral blue-grey palette
            picks.add(new float[]{215, 0.25f, greyWeight > 0 ? greyV / greyWeight : 0.5f});
        }
        final ArrayList<Variant> out = new ArrayList<>();
        for (int i = 0; i < picks.size(); i++) {
            final float[] p = picks.get(i);
            final float[] second = picks.get((i + 1) % picks.size());
            final float hue = p[0], hue2 = picks.size() > 1 ? second[0] : hue + 28;
            final float s = Math.max(0.35f, Math.min(0.9f, p[1]));
            Variant l = new Variant();
            l.dark = false;
            l.accent = hsv(hue, Math.max(0.55f, s), 0.78f);
            l.out1 = hsv(hue, Math.max(0.5f, s * 0.95f), 0.86f);
            l.out2 = hsv(hue + 18, Math.max(0.5f, s * 0.85f), 0.93f);
            l.in = 0xFFFFFFFF;
            l.bg1 = hsv(hue, 0.20f, 0.93f);
            l.bg2 = hsv(hue2, 0.26f, 0.86f);
            out.add(l);
            Variant d = new Variant();
            d.dark = true;
            d.accent = hsv(hue, Math.max(0.45f, s * 0.8f), 0.95f);
            d.out1 = hsv(hue, Math.max(0.55f, s), 0.58f);
            d.out2 = hsv(hue + 18, Math.max(0.55f, s), 0.46f);
            d.in = hsv(hue, 0.18f, 0.20f);
            d.bg1 = hsv(hue, 0.42f, 0.17f);
            d.bg2 = hsv(hue2, 0.48f, 0.10f);
            out.add(d);
        }
        return out;
    }

    // ---- UI ----

    private IosgramThemeFromImage(BaseFragment fragment, Bitmap thumb, ArrayList<Variant> variants, String id) {
        super(fragment.getParentActivity(), t("Тема из картинки", "Theme from Image"));
        this.fragment = fragment;
        this.variants = variants;
        this.currentId = id;
        this.edit = variants.get(0).copy();
        final Context context = getContext();

        final LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        final android.widget.ScrollView bodyScroll = new android.widget.ScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int maxH = Math.max(dp(200), (int) (org.telegram.messenger.AndroidUtilities.displaySize.y * 0.68f));
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        bodyScroll.setVerticalScrollBarEnabled(false);
        bodyScroll.addView(body, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        content.addView(bodyScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final LinearLayout parentContent = content;
        final LinearLayout content = body;

        // #95: recent pictures — ＋ (new picture) and the last ones, newest first
        content.addView(sectionTitle(context, t("Недавние картинки", "Recent Pictures")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final HorizontalScrollView rs = new HorizontalScrollView(context);
        rs.setHorizontalScrollBarEnabled(false);
        recentRow = new LinearLayout(context);
        recentRow.setOrientation(LinearLayout.HORIZONTAL);
        recentRow.setPadding(dp(12), 0, dp(12), 0);
        rs.addView(recentRow);
        content.addView(rs, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 64, 0, 0, 0, 14));
        rebuildRecent();

        final LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        {
            final ImageView iv = new ImageView(context) {
                private final android.graphics.Path clip = new android.graphics.Path();
                private final RectF cr = new RectF();

                @Override
                protected void onDraw(Canvas canvas) {
                    clip.rewind();
                    cr.set(0, 0, getWidth(), getHeight());
                    clip.addRoundRect(cr, dp(12), dp(12), android.graphics.Path.Direction.CW);
                    canvas.save();
                    canvas.clipPath(clip);
                    super.onDraw(canvas);
                    canvas.restore();
                }
            };
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (thumb != null) iv.setImageBitmap(thumb);
            thumbView = iv;
            top.addView(iv, LayoutHelper.createLinear(96, 150, 0, 0, 12, 0));
        }
        bigPreview = new PreviewView(context, true);
        top.addView(bigPreview, LayoutHelper.createLinear(0, 150, 1f));
        content.addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 14));

        content.addView(sectionTitle(context, t("Варианты", "Variants")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final HorizontalScrollView hs = new HorizontalScrollView(context);
        hs.setHorizontalScrollBarEnabled(false);
        variantRow = new LinearLayout(context);
        variantRow.setOrientation(LinearLayout.HORIZONTAL);
        variantRow.setPadding(dp(12), 0, dp(12), 0);
        fillVariants();
        hs.addView(variantRow);
        content.addView(hs, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 104, 0, 0, 0, 16));

        content.addView(sectionTitle(context, t("Цвета — нажмите, чтобы изменить", "Colours — tap to edit")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        swatches = new LinearLayout(context);
        swatches.setOrientation(LinearLayout.VERTICAL);
        swatches.setBackground(org.telegram.ui.ActionBar.Theme.createRoundRectDrawable(dp(12), cardColor()));
        swatches.setPadding(0, dp(6), 0, dp(6));
        content.addView(swatches, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 16));

        final int accentColor = org.telegram.ui.ios.IosColors.accent();
        final TextView save = new TextView(context);
        save.setText(t("Сохранить как тему", "Save as Theme"));
        save.setTypeface(IosFonts.semibold());
        save.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        save.setTextColor(org.telegram.ui.ios.IosColors.onAccent(accentColor));
        save.setGravity(Gravity.CENTER);
        save.setBackground(org.telegram.ui.ActionBar.Theme.createSimpleSelectorRoundRectDrawable(dp(25), accentColor, androidx.core.graphics.ColorUtils.blendARGB(accentColor, 0xFF000000, 0.14f)));
        save.setOnClickListener(v -> saveTheme(v));
        parentContent.addView(save, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50, 16, 6, 16, 18));

        select(0);
    }

    private void fillVariants() {
        variantRow.removeAllViews();
        for (int i = 0; i < variants.size(); i++) {
            final int idx = i;
            final PreviewView pv = new PreviewView(getContext(), false);
            pv.variant = variants.get(i);
            pv.setOnClickListener(v -> select(idx));
            variantRow.addView(pv, LayoutHelper.createLinear(78, 104, 4, 0, 4, 0));
        }
    }

    private void rebuildRecent() {
        final Context context = getContext();
        recentRow.removeAllViews();
        final View add = new View(context) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF r = new RectF();

            @Override
            protected void onDraw(Canvas canvas) {
                r.set(0, 0, getWidth(), getHeight());
                p.setStyle(Paint.Style.FILL);
                p.setColor(cardColor());
                canvas.drawRoundRect(r, dp(12), dp(12), p);
                p.setColor(org.telegram.ui.ios.IosColors.accent());
                p.setStrokeWidth(dp(2.33f));
                p.setStrokeCap(Paint.Cap.ROUND);
                final float cx = getWidth() / 2f, cy = getHeight() / 2f, a = dp(9);
                canvas.drawLine(cx - a, cy, cx + a, cy, p);
                canvas.drawLine(cx, cy - a, cx, cy + a, p);
            }
        };
        add.setContentDescription(t("Новая картинка", "New Picture"));
        add.setOnClickListener(v -> {
            dismiss();
            pick(fragment);
        });
        recentRow.addView(add, LayoutHelper.createLinear(64, 64, 4, 0, 4, 0));
        for (String id : recentIds()) {
            final ImageView iv = new ImageView(context) {
                private final android.graphics.Path clip = new android.graphics.Path();
                private final RectF cr = new RectF();
                private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);

                @Override
                protected void onDraw(Canvas canvas) {
                    clip.rewind();
                    cr.set(0, 0, getWidth(), getHeight());
                    clip.addRoundRect(cr, dp(12), dp(12), android.graphics.Path.Direction.CW);
                    canvas.save();
                    canvas.clipPath(clip);
                    super.onDraw(canvas);
                    canvas.restore();
                    if (id.equals(currentId)) {
                        sp.setStyle(Paint.Style.STROKE);
                        sp.setStrokeWidth(dp(2.5f));
                        sp.setColor(org.telegram.ui.ios.IosColors.accent());
                        cr.inset(dp(1.25f), dp(1.25f));
                        canvas.drawRoundRect(cr, dp(11), dp(11), sp);
                    }
                }
            };
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Utilities.globalQueue.postRunnable(() -> {
                final Bitmap b = loadRecent(id);
                if (b != null) AndroidUtilities.runOnUIThread(() -> iv.setImageBitmap(b));
            });
            iv.setOnClickListener(v -> openRecent(id));
            iv.setOnLongClickListener(v -> {
                final org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getContext());
                b.setTitle(t("Убрать из недавних?", "Remove from Recent?"));
                b.setMessage(t("Картинка исчезнет из списка недавних. Сохранённые темы останутся.", "The picture leaves the recent list. Saved themes stay."));
                b.setNegativeButton(t("Отмена", "Cancel"), null);
                b.setPositiveButton(t("Убрать", "Remove"), (d, w) -> {
                    forget(id);
                    rebuildRecent();
                });
                final org.telegram.ui.ActionBar.AlertDialog dlg = b.create();
                dlg.show();
                dlg.redPositive();
                return true;
            });
            recentRow.addView(iv, LayoutHelper.createLinear(64, 64, 4, 0, 4, 0));
        }
    }

    private void openRecent(String id) {
        if (id.equals(currentId)) return;
        Utilities.globalQueue.postRunnable(() -> {
            final Bitmap b = loadRecent(id);
            final ArrayList<Variant> list = b == null ? null : variantsFor(b);
            AndroidUtilities.runOnUIThread(() -> {
                if (list == null || list.isEmpty()) {
                    forget(id);
                    rebuildRecent();
                    return;
                }
                currentId = id;
                variants = list;
                thumbView.setImageBitmap(b);
                fillVariants();
                select(0);
                for (int i = 0; i < recentRow.getChildCount(); i++) recentRow.getChildAt(i).invalidate();
            });
        });
    }

    private void select(int idx) {
        edit = variants.get(idx).copy();
        for (int i = 0; i < variantRow.getChildCount(); i++) {
            final View c = variantRow.getChildAt(i);
            if (c instanceof PreviewView) {
                ((PreviewView) c).chosen = i == idx;
                c.invalidate();
            }
        }
        rebuildSwatches();
    }

    private void rebuildSwatches() {
        bigPreview.variant = edit;
        bigPreview.invalidate();
        swatches.removeAllViews();
        LinearLayout line = null;
        final String[] titles = {t("Акцент", "Accent"), t("Мои", "Mine"), t("Мои · градиент", "Mine · gradient"),
            t("Входящие", "Incoming"), t("Фон сверху", "Bg top"), t("Фон снизу", "Bg bottom")};
        final int[] colors = {edit.accent, edit.out1, edit.out2, edit.in, edit.bg1, edit.bg2};
        for (int i = 0; i < titles.length; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(getContext());
                line.setOrientation(LinearLayout.HORIZONTAL);
                swatches.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 70));
            }
            final int which = i;
            line.addView(swatch(titles[i], colors[i], c -> {
                switch (which) {
                    case 0: edit.accent = c; break;
                    case 1: edit.out1 = c; break;
                    case 2: edit.out2 = c; break;
                    case 3: edit.in = c; break;
                    case 4: edit.bg1 = c; break;
                    default: edit.bg2 = c; break;
                }
            }), LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f));
        }
    }

    private View swatch(String title, int color, Utilities.Callback<Integer> set) {
        final Context context = getContext();
        final LinearLayout cell = new LinearLayout(context);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        final View dot = new View(context) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas canvas) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color | 0xFF000000);
                canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, dp(15), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1, dp(0.66f)));
                p.setColor(0x33808080);
                canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, dp(15), p);
            }
        };
        cell.addView(dot, LayoutHelper.createLinear(34, 34, Gravity.CENTER_HORIZONTAL));
        final TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTypeface(IosFonts.regular());
        tv.setTextColor(secondaryText());
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cell.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 4, 4, 0));
        cell.setOnClickListener(v -> {
            Bitmap srcBmp = null;
            if (thumbView != null && thumbView.getDrawable() instanceof android.graphics.drawable.BitmapDrawable) {
                srcBmp = ((android.graphics.drawable.BitmapDrawable) thumbView.getDrawable()).getBitmap();
            }
            if ((srcBmp == null || srcBmp.isRecycled()) && currentId != null) {
                srcBmp = loadRecent(currentId);
            }
            final IosgramColorPicker picker = new IosgramColorPicker(getContext(), title, color, c -> {
                set.run(c | 0xFF000000);
                rebuildSwatches();
            });
            if (srcBmp != null && !srcBmp.isRecycled()) {
                picker.setEyedropperBitmap(srcBmp);
            }
            picker.show();
        });
        return cell;
    }

    private void saveTheme(View from) {
        try {
            final Theme.ThemeInfo base = Theme.getTheme(edit.dark ? "Night" : "Blue");
            if (base == null) throw new IllegalStateException("no base theme");
            final Theme.ThemeAccent accent = base.getAccent(true);
            if (accent == null) throw new IllegalStateException("no accent");
            accent.accentColor = edit.accent | 0xFF000000;
            accent.accentColor2 = 0;
            accent.myMessagesAccentColor = edit.out1 | 0xFF000000;
            accent.myMessagesGradientAccentColor1 = (edit.out2 != 0 ? edit.out2 : edit.out1) | 0xFF000000;
            accent.myMessagesGradientAccentColor2 = 0;
            accent.myMessagesGradientAccentColor3 = 0;
            accent.myMessagesAnimated = false;
            accent.backgroundOverrideColor = edit.bg1 | 0xFF000000;
            accent.backgroundGradientOverrideColor1 = edit.bg2 | 0xFF000000;
            accent.backgroundGradientOverrideColor2 = 0x100000000L;
            accent.backgroundGradientOverrideColor3 = 0x100000000L;
            accent.backgroundRotation = 45;
            accent.patternSlug = "";
            accent.patternIntensity = 0;
            accent.patternMotion = false;
            accent.overrideWallpaper = null;
            base.overrideWallpaper = null;
            accent.info = null;
            IosgramAccent.adoptGenerated(base, accent, edit.out1, edit.out2, edit.in);
            Theme.saveThemeAccents(base, true, false, false, false);
            final boolean night = Theme.isCurrentThemeNight() && Theme.isCurrentThemeDark() == edit.dark;
            Theme.switchThemeWithReveal(base, night, accent.id, from);
            org.telegram.ui.ActionBar.EmojiThemes.saveCustomTheme(base, accent.id);
            dismiss();
            AndroidUtilities.runOnUIThread(() -> {
                if (fragment.getParentActivity() != null) {
                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, t("Тема сохранена — она в списке тем.", "Theme saved — it's in the theme list.")).show();
                }
            }, 400);
        } catch (Throwable e) {
            FileLog.e(e);
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, t("Не удалось сохранить тему.", "Couldn't save the theme.")).show();
        }
    }

    /** A tiny chat: background gradient, an incoming and an outgoing bubble, the accent as a dot. */
    private static final class PreviewView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final boolean big;
        Variant variant;
        boolean chosen;

        PreviewView(Context context, boolean big) {
            super(context);
            this.big = big;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (variant == null) return;
            final float w = getWidth(), h = getHeight();
            final float pad = chosen ? dp(3) : 0;
            r.set(pad, pad, w - pad, h - pad);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, r.top, r.right * 0.3f, r.bottom, variant.bg1, variant.bg2, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, dp(12), dp(12), p);
            p.setShader(null);
            final float u = big ? dp(1.6f) : dp(1f);
            // incoming
            p.setColor(variant.in);
            final RectF b = new RectF(r.left + u * 6, r.top + h * 0.18f, r.left + (r.width()) * 0.62f, r.top + h * 0.18f + u * 16);
            canvas.drawRoundRect(b, u * 8, u * 8, p);
            // outgoing (gradient)
            final RectF o = new RectF(r.right - r.width() * 0.66f, r.top + h * 0.46f, r.right - u * 6, r.top + h * 0.46f + u * 16);
            p.setShader(new LinearGradient(0, o.top, 0, o.bottom, variant.out2 != 0 ? variant.out2 : variant.out1, variant.out1, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(o, u * 8, u * 8, p);
            p.setShader(null);
            final RectF o2 = new RectF(r.right - r.width() * 0.45f, o.bottom + u * 4, r.right - u * 6, o.bottom + u * 20);
            p.setColor(variant.out1);
            canvas.drawRoundRect(o2, u * 8, u * 8, p);
            // accent dot
            p.setColor(variant.accent);
            canvas.drawCircle(r.left + u * 10, r.bottom - u * 10, u * 5, p);
            if (chosen) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2));
                p.setColor(org.telegram.ui.ios.IosColors.accent());
                r.set(dp(1), dp(1), w - dp(1), h - dp(1));
                canvas.drawRoundRect(r, dp(14), dp(14), p);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                setScaleX(0.96f);
                setScaleY(0.96f);
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                setScaleX(1f);
                setScaleY(1f);
            }
            return super.onTouchEvent(event);
        }
    }
}
