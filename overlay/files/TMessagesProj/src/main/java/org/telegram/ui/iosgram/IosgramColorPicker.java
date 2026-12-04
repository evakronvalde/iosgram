package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/**
 * #72 M11: iOS UIColorPickerViewController — «Сетка», «Спектр», «Ползунки», the eyedropper (picks a colour from the
 * screen under the sheet with a loupe), a big preview swatch and «Применить».
 */
public class IosgramColorPicker extends IosgramSheet {

    private int color;
    private final Utilities.Callback<Integer> onPicked;
    private final FrameLayout pages;
    private final GridView grid;
    private final SpectrumView spectrum;
    private final LinearLayout sliders;
    private final Slider[] rgb = new Slider[3];
    private final EditTextBoldCursor hex;
    private final Swatch swatch;
    private boolean updatingHex;
    private Bitmap screen;

    public IosgramColorPicker(Context context, CharSequence title, int initial, Utilities.Callback<Integer> onPicked) {
        super(context, title);
        this.color = initial | 0xFF000000;
        this.onPicked = onPicked;

        // eyedropper on the left of the header, like iOS
        final Eyedropper dropper = new Eyedropper(context);
        dropper.setOnClickListener(v -> startEyedropper());
        header.addView(dropper, LayoutHelper.createFrame(34, 34, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));

        final IosgramSegmented seg = new IosgramSegmented(context, new String[]{t("Сетка", "Grid"), t("Спектр", "Spectrum"), t("Ползунки", "Sliders")}, 0, this::showPage);
        content.addView(seg, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 32, 16, 0, 16, 14));

        pages = new FrameLayout(context);
        grid = new GridView(context);
        spectrum = new SpectrumView(context);
        sliders = new LinearLayout(context);
        sliders.setOrientation(LinearLayout.VERTICAL);
        final String[] names = {t("Красный", "Red"), t("Зелёный", "Green"), t("Синий", "Blue")};
        for (int i = 0; i < 3; i++) {
            rgb[i] = new Slider(context, i, names[i]);
            sliders.addView(rgb[i], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 62));
        }
        final LinearLayout hexRow = new LinearLayout(context);
        hexRow.setOrientation(LinearLayout.HORIZONTAL);
        hexRow.setGravity(Gravity.CENTER_VERTICAL);
        final TextView hexLabel = new TextView(context);
        hexLabel.setTypeface(IosFonts.regular());
        hexLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        hexLabel.setTextColor(textColor());
        hexLabel.setText(t("Шестнадцатеричный цвет #", "Display P3 Hex Colour #"));
        hexRow.addView(hexLabel, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        hex = new EditTextBoldCursor(context);
        hex.setTypeface(IosFonts.regular());
        hex.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        hex.setTextColor(textColor());
        hex.setGravity(Gravity.CENTER);
        hex.setSingleLine(true);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        hex.setCursorColor(IosColors.accent());
        final GradientDrawable hbg = new GradientDrawable();
        hbg.setCornerRadius(dp(8));
        hbg.setColor(dark() ? 0xFF3A3A3C : 0xFFE9E9EB);
        hex.setBackground(hbg);
        hex.setPadding(dp(6), dp(6), dp(6), dp(6));
        hex.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (updatingHex || s.length() != 6) return;
                try {
                    setColor(0xFF000000 | Integer.parseInt(s.toString(), 16), false);
                } catch (NumberFormatException ignore) {
                }
            }
        });
        hexRow.addView(hex, LayoutHelper.createLinear(92, LayoutHelper.WRAP_CONTENT));
        sliders.addView(hexRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        pages.setClipChildren(false);
        pages.setClipToPadding(false);
        pages.addView(grid, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        pages.addView(spectrum, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        pages.addView(sliders, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final android.widget.ScrollView pagesScroll = new android.widget.ScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int maxH = Math.max(dp(160), (int) (AndroidUtilities.displaySize.y * 0.56f));
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        pagesScroll.setClipChildren(false);
        pagesScroll.setClipToPadding(false);
        pagesScroll.setVerticalScrollBarEnabled(false);
        pagesScroll.addView(pages, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 16, 4, 16, 4));
        content.addView(pagesScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        showPage(0);

        final View divider = new View(context);
        divider.setBackgroundColor(dark() ? 0x33FFFFFF : 0x1F000000);
        content.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 18, 16, 14));

        final LinearLayout bottom = new LinearLayout(context);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        swatch = new Swatch(context);
        bottom.addView(swatch, LayoutHelper.createLinear(64, 50));
        final ButtonWithCounterView apply = new ButtonWithCounterView(context, null);
        apply.setText(t("Применить", "Apply"), false);
        apply.setRoundRadius(25); // #95: iOS capsule, not an Android rounded rectangle
        apply.setOnClickListener(v -> {
            AndroidUtilities.hideKeyboard(hex);
            dismiss();
            if (this.onPicked != null) this.onPicked.run(color);
        });
        bottom.addView(apply, LayoutHelper.createLinear(0, 50, 1f, 12, 0, 0, 0));
        content.addView(bottom, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 16));

        setColor(color, true);
    }

    private void showPage(int i) {
        grid.setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        spectrum.setVisibility(i == 1 ? View.VISIBLE : View.GONE);
        sliders.setVisibility(i == 2 ? View.VISIBLE : View.GONE);
        if (i != 2) AndroidUtilities.hideKeyboard(hex);
    }

    private void setColor(int c, boolean updateHex) {
        color = c | 0xFF000000;
        grid.invalidate();
        spectrum.invalidate();
        for (Slider s : rgb) if (s != null) s.invalidate();
        if (swatch != null) swatch.invalidate();
        if (updateHex && hex != null) {
            updatingHex = true;
            hex.setText(String.format("%06X", color & 0xFFFFFF));
            updatingHex = false;
        }
    }

    // ---- grid: 12 × 10 like iOS (grey ramp, then shades → pure → tints) --------------------------------------------

    private static final float[] GRID_HUES = {196, 210, 228, 262, 292, 330, 2, 18, 32, 44, 56, 88};

    static int gridColor(int col, int row) {
        if (row == 0) {
            final int v = Math.round(255 * (1f - col / 11f));
            return Color.rgb(v, v, v);
        }
        final float h = GRID_HUES[col];
        final float s, v;
        if (row <= 5) {
            s = 1f;
            v = 0.24f + 0.76f * (row - 1) / 4f;
        } else {
            s = 1f - 0.72f * (row - 5) / 4f;
            v = 1f;
        }
        return Color.HSVToColor(new float[]{h, s, v});
    }

    private class GridView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF r = new RectF();

        GridView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(w, Math.min(Math.round(w / 12f * 10f), dp(270)));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float cw = getWidth() / 12f, ch = getHeight() / 10f;
            r.set(0, 0, getWidth(), getHeight());
            clip.rewind();
            clip.addRoundRect(r, dp(10), dp(10), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            int selCol = -1, selRow = -1;
            for (int row = 0; row < 10; row++) {
                for (int col = 0; col < 12; col++) {
                    final int c = gridColor(col, row);
                    p.setColor(c);
                    canvas.drawRect(col * cw, row * ch, (col + 1) * cw + 0.5f, (row + 1) * ch + 0.5f, p);
                    if ((c | 0xFF000000) == color) {
                        selCol = col;
                        selRow = row;
                    }
                }
            }
            canvas.restore();
            if (selCol >= 0) {
                final float half = dp(1.5f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(3));
                p.setColor(androidx.core.graphics.ColorUtils.calculateLuminance(color) > 0.85 ? 0xFF1C1C1E : 0xFFFFFFFF);
                r.set(selCol * cw + half, selRow * ch + half, (selCol + 1) * cw - half, (selRow + 1) * ch - half);
                canvas.drawRoundRect(r, dp(4), dp(4), p);
                p.setStyle(Paint.Style.FILL);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE || e.getAction() == MotionEvent.ACTION_UP) {
                final int col = Math.max(0, Math.min(11, (int) (e.getX() / (getWidth() / 12f))));
                final int row = Math.max(0, Math.min(9, (int) (e.getY() / (getHeight() / 10f))));
                final int c = gridColor(col, row) | 0xFF000000;
                if (c != color) {
                    setColor(c, true);
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
            }
            return true;
        }
    }

    // ---- spectrum: hue across, tints on top → pure in the middle → shades below ------------------------------------

    private class SpectrumView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF r = new RectF();
        private Bitmap bitmap;
        private float knobX = -1, knobY = -1;

        SpectrumView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(w, Math.min(Math.round(w / 12f * 10f), dp(270)));
        }

        private int colorAt(float fx, float fy) {
            final float h = Math.max(0, Math.min(1, fx)) * 360f;
            fy = Math.max(0, Math.min(1, fy));
            final float s, v;
            if (fy < 0.5f) {
                s = fy * 2f;
                v = 1f;
            } else {
                s = 1f;
                v = 1f - (fy - 0.5f) * 2f * 0.92f;
            }
            return Color.HSVToColor(new float[]{h, s, v});
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (bitmap == null || bitmap.getWidth() != w / 2 || bitmap.getHeight() != h / 2) {
                final int bw = Math.max(1, w / 2), bh = Math.max(1, h / 2);
                bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                final int[] px = new int[bw * bh];
                for (int y = 0; y < bh; y++) {
                    for (int x = 0; x < bw; x++) {
                        px[y * bw + x] = colorAt(x / (float) (bw - 1), y / (float) (bh - 1));
                    }
                }
                bitmap.setPixels(px, 0, bw, 0, 0, bw, bh);
            }
            r.set(0, 0, w, h);
            clip.rewind();
            clip.addRoundRect(r, dp(10), dp(10), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            p.setFilterBitmap(true);
            canvas.drawBitmap(bitmap, null, r, p);
            canvas.restore();
            if (knobX >= 0) {
                final float rad = dp(13), pad = rad + dp(2);
                final float kx = Math.max(pad, Math.min(w - pad, knobX));
                final float ky = Math.max(pad, Math.min(h - pad, knobY));
                knob.setStyle(Paint.Style.FILL);
                knob.setColor(color);
                canvas.drawCircle(kx, ky, rad, knob);
                knob.setStyle(Paint.Style.STROKE);
                knob.setStrokeWidth(dp(3));
                knob.setColor(0xFFFFFFFF);
                knob.setShadowLayer(dp(3), 0, dp(1), 0x40000000);
                canvas.drawCircle(kx, ky, rad, knob);
                knob.clearShadowLayer();
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE || e.getAction() == MotionEvent.ACTION_UP) {
                knobX = Math.max(0, Math.min(getWidth(), e.getX()));
                knobY = Math.max(0, Math.min(getHeight(), e.getY()));
                setColor(colorAt(knobX / getWidth(), knobY / getHeight()) | 0xFF000000, true);
            }
            return true;
        }
    }

    // ---- sliders ----------------------------------------------------------------------------------------------------

    private class Slider extends View {
        private final int channel;
        private final String name;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private LinearGradient cachedGrad;
        private int cachedGradW, cachedC0, cachedC1;

        Slider(Context context, int channel, String name) {
            super(context);
            this.channel = channel;
            this.name = name;
            text.setTextSize(dp(13));
        }

        private int value() {
            return (color >> (16 - channel * 8)) & 0xFF;
        }

        private int with(int v) {
            final int shift = 16 - channel * 8;
            return (color & ~(0xFF << shift)) | (v << shift) | 0xFF000000;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            text.setTypeface(IosFonts.semibold());
            text.setColor(secondaryText());
            canvas.drawText(name.toUpperCase(), 0, dp(14), text);
            final String v = String.valueOf(value());
            text.setTypeface(IosFonts.regular());
            text.setColor(textColor());
            canvas.drawText(v, getWidth() - text.measureText(v), dp(14), text);
            final float top = dp(24), h = dp(30);
            r.set(0, top, getWidth(), top + h);
            final int c0 = with(0), c1 = with(255), gw = getWidth();
            if (cachedGrad == null || cachedGradW != gw || cachedC0 != c0 || cachedC1 != c1) {
                cachedGradW = gw; cachedC0 = c0; cachedC1 = c1;
                cachedGrad = new LinearGradient(0, 0, Math.max(1, gw), 0, c0, c1, Shader.TileMode.CLAMP);
            }
            p.setShader(cachedGrad);
            canvas.drawRoundRect(r, h / 2f, h / 2f, p);
            p.setShader(null);
            final float x = h / 2f + (getWidth() - h) * value() / 255f;
            p.setColor(0xFFFFFFFF);
            p.setShadowLayer(dp(3), 0, dp(1), 0x40000000);
            canvas.drawCircle(x, top + h / 2f, h / 2f - dp(1), p);
            p.clearShadowLayer();
            p.setColor(color);
            canvas.drawCircle(x, top + h / 2f, h / 2f - dp(5), p);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE || e.getAction() == MotionEvent.ACTION_UP) {
                final float h = dp(30);
                final int v = Math.round(Math.max(0, Math.min(1, (e.getX() - h / 2f) / (getWidth() - h))) * 255);
                setColor(with(v), true);
            }
            return true;
        }
    }

    /** The big rounded preview swatch at the bottom left (iOS shows the chosen colour there). */
    private class Swatch extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Swatch(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            r.set(0, 0, getWidth(), getHeight());
            p.setColor(color);
            canvas.drawRoundRect(r, dp(12), dp(12), p);
        }
    }

    // ---- eyedropper ---------------------------------------------------------------------------------------------------

    private class Eyedropper extends View {
        private final RectF bulbRect = new RectF(); // PERF-31 (33h3)
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Eyedropper(Context context) {
            super(context);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setColor(IosColors.accent());
            canvas.save();
            canvas.translate(w / 2f, h / 2f);
            canvas.rotate(45);
            // bulb
            final float u = dp(1);
            path.rewind();
            bulbRect.set(-3.5f * u, -11 * u, 3.5f * u, -5 * u);
            path.addRoundRect(bulbRect, 3.5f * u, 3.5f * u, Path.Direction.CW);
            canvas.drawPath(path, p);
            // collar
            canvas.drawLine(-5.5f * u, -4 * u, 5.5f * u, -4 * u, p);
            // tube
            path.rewind();
            path.moveTo(-2.4f * u, -3 * u);
            path.lineTo(-2.4f * u, 7 * u);
            path.lineTo(0, 11 * u);
            path.lineTo(2.4f * u, 7 * u);
            path.lineTo(2.4f * u, -3 * u);
            canvas.drawPath(path, p);
            canvas.restore();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) setAlpha(0.5f);
            else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) setAlpha(1f);
            return super.onTouchEvent(event);
        }
    }

    private boolean dropperStarting;

    private void startEyedropper() {
        final Activity activity = AndroidUtilities.findActivity(getContext());
        if (activity == null || dropperStarting || screen != null) return;
        final View decor = activity.getWindow().getDecorView();
        final int w = decor.getWidth(), h = decor.getHeight();
        if (w <= 0 || h <= 0) return;
        AndroidUtilities.hideKeyboard(hex);
        // #77 R14: the eyedropper crashed — drawing the whole decor into a software canvas hits the liquid-glass
        // render nodes / hardware bitmaps. PixelCopy reads the real pixels of the window (API 26+)
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            dropperStarting = true;
            try {
                final Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                android.view.PixelCopy.request(activity.getWindow(), bm, result -> {
                    dropperStarting = false;
                    if (result == android.view.PixelCopy.SUCCESS) {
                        showDropper(bm, w, h);
                    } else {
                        bm.recycle();
                        startEyedropperLegacy(activity, decor, w, h);
                    }
                }, new android.os.Handler(android.os.Looper.getMainLooper()));
                return;
            } catch (Throwable e) {
                dropperStarting = false;
                org.telegram.messenger.FileLog.e(e);
            }
        }
        startEyedropperLegacy(activity, decor, w, h);
    }

    private void startEyedropperLegacy(Activity activity, View decor, int w, int h) {
        Bitmap bm;
        try {
            bm = AndroidUtilities.snapshotView(decor);
        } catch (Throwable e) {
            bm = null;
        }
        if (bm == null) {
            // last resort: the wallpaper alone
            bm = wallpaperBitmap(w, h);
            if (bm == null) return;
            bm = bm.copy(Bitmap.Config.ARGB_8888, false);
        }
        showDropper(bm, w, h);
    }

    private void showDropper(Bitmap bm, int w, int h) {
        if (!isShowing() || containerView == null) {
            bm.recycle();
            return;
        }
        screen = bm;
        final ViewGroup host = getContainer();
        final DropperOverlay overlay = new DropperOverlay(getContext(), screen, w, h);
        host.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        containerView.animate().translationY(containerView.getHeight() + dp(40)).setDuration(220).start();
    }

    private void endEyedropper(View overlay, int picked) {
        // 33g: «всегда вылетает при использовании пипетки» — the overlay was removed synchronously from its own
        // onTouchEvent: ViewGroup.dispatchTouchEvent still walks its children array → IndexOutOfBoundsException.
        // Mark it closed now (no more drawing / touches) and detach it on the next frame.
        if (overlay == null) return;
        if (overlay instanceof DropperOverlay) {
            if (((DropperOverlay) overlay).closed) return; // ACTION_CANCEL after ACTION_UP — already closed
            ((DropperOverlay) overlay).closed = true;
        } else if (overlay.getParent() == null) {
            return;
        }
        overlay.setVisibility(View.GONE);
        overlay.setOnTouchListener(null);
        final Bitmap oldScreen = screen, oldWallpaper = wallpaper;
        screen = null;
        wallpaper = null;
        overlay.post(() -> {
            final android.view.ViewParent parent = overlay.getParent();
            if (parent instanceof ViewGroup) {
                try {
                    ((ViewGroup) parent).removeView(overlay);
                } catch (Throwable e) {
                    org.telegram.messenger.FileLog.e(e);
                }
            }
            if (oldScreen != null && !oldScreen.isRecycled()) oldScreen.recycle();
            if (oldWallpaper != null && oldWallpaper != oldScreen && !oldWallpaper.isRecycled()) oldWallpaper.recycle();
        });
        if (containerView != null) containerView.animate().translationY(0).setDuration(260).start();
        if (picked != 0) setColor(picked, true);
    }

    private Bitmap wallpaper;

    /** #73 N4: the chat wallpaper, centre-cropped to the screen — the eyedropper can sample it instead of the screen. */
    private Bitmap wallpaperBitmap(int w, int h) {
        if (wallpaper != null) return wallpaper;
        try {
            final android.graphics.drawable.Drawable d = org.telegram.ui.ActionBar.Theme.getCachedWallpaper();
            if (d == null || w <= 0 || h <= 0) return null;
            final Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(b);
            c.drawColor(0xFF000000);
            if (d instanceof android.graphics.drawable.BitmapDrawable && ((android.graphics.drawable.BitmapDrawable) d).getBitmap() != null) {
                final Bitmap src = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
                final float scale = Math.max(w / (float) src.getWidth(), h / (float) src.getHeight());
                final float dw = src.getWidth() * scale, dh = src.getHeight() * scale;
                c.drawBitmap(src, null, new RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f), new Paint(Paint.FILTER_BITMAP_FLAG));
            } else {
                d.setBounds(0, 0, w, h);
                d.draw(c);
            }
            wallpaper = b;
        } catch (Throwable e) {
            wallpaper = null;
        }
        return wallpaper;
    }

    /** Full-screen snapshot of the screen under the sheet; a loupe with a 9×9 pixel grid follows the finger. */
    private class DropperOverlay extends View {
        private final RectF hintPill = new RectF(); // PERF-31 (33h3)
        private Bitmap bitmap;
        private final Bitmap screenBitmap;
        private final int screenW, screenH;
        /** #73 N4: «Экран» / «Обои» — a segmented pill at the top switches what the loupe samples */
        private boolean fromWallpaper;
        private final RectF segScreen = new RectF(), segWall = new RectF();
        private boolean segTouch;
        private final Paint p = new Paint();
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private float x = -1, y = -1;
        private int current;
        boolean closed;

        DropperOverlay(Context context, Bitmap bitmap, int screenW, int screenH) {
            super(context);
            this.bitmap = bitmap;
            this.screenBitmap = bitmap;
            this.screenW = screenW;
            this.screenH = screenH;
            p.setFilterBitmap(false);
            ring.setStyle(Paint.Style.STROKE);
            hint.setTextSize(dp(15));
            hint.setTypeface(IosFonts.semibold());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (closed || bitmap == null || bitmap.isRecycled()) return;
            final int[] loc = new int[2];
            getLocationOnScreen(loc);
            canvas.save();
            canvas.translate(-loc[0], -loc[1]);
            canvas.drawBitmap(bitmap, 0, 0, null);
            canvas.restore();
            drawSegments(canvas);
            if (x < 0) {
                final String s = fromWallpaper ? t("Коснитесь цвета на обоях", "Touch a colour on the wallpaper") : t("Коснитесь цвета на экране", "Touch a colour on the screen");
                final float tw = hint.measureText(s);
                final RectF pill = hintPill;
                pill.set((getWidth() - tw) / 2f - dp(16), getHeight() / 2f - dp(20), (getWidth() + tw) / 2f + dp(16), getHeight() / 2f + dp(20));
                ring.setStyle(Paint.Style.FILL);
                ring.setColor(0xCC1C1C1E);
                canvas.drawRoundRect(pill, dp(20), dp(20), ring);
                hint.setColor(0xFFFFFFFF);
                canvas.drawText(s, (getWidth() - tw) / 2f, getHeight() / 2f + dp(5), hint);
                ring.setStyle(Paint.Style.STROKE);
                return;
            }
            final float radius = dp(56);
            final float cx = x, cy = y - dp(90);
            clip.rewind();
            clip.addCircle(cx, cy, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            final float cell = radius * 2 / 9f;
            final int bx = (int) (x + loc[0]), by = (int) (y + loc[1]);
            for (int dy = -4; dy <= 4; dy++) {
                for (int dx = -4; dx <= 4; dx++) {
                    final int px = Math.max(0, Math.min(bitmap.getWidth() - 1, bx + dx));
                    final int py = Math.max(0, Math.min(bitmap.getHeight() - 1, by + dy));
                    p.setColor(bitmap.getPixel(px, py));
                    canvas.drawRect(cx + (dx - 0.5f) * cell, cy + (dy - 0.5f) * cell, cx + (dx + 0.5f) * cell, cy + (dy + 0.5f) * cell, p);
                }
            }
            canvas.restore();
            ring.setStrokeWidth(dp(2));
            ring.setColor(0xFFFFFFFF);
            canvas.drawRect(cx - cell / 2f, cy - cell / 2f, cx + cell / 2f, cy + cell / 2f, ring);
            ring.setStrokeWidth(dp(8));
            ring.setColor(current);
            canvas.drawCircle(cx, cy, radius + dp(4), ring);
            ring.setStrokeWidth(dp(1.5f));
            ring.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx, cy, radius + dp(8), ring);
        }

        private void drawSegments(Canvas canvas) {
            final float segW = dp(110), segH = dp(34);
            final float top = AndroidUtilities.statusBarHeight + dp(12);
            final float left = getWidth() / 2f - segW;
            ring.setStyle(Paint.Style.FILL);
            ring.setColor(0xCC1C1C1E);
            canvas.drawRoundRect(left - dp(3), top - dp(3), left + segW * 2 + dp(3), top + segH + dp(3), segH / 2f + dp(3), segH / 2f + dp(3), ring);
            segScreen.set(left, top, left + segW, top + segH);
            segWall.set(left + segW, top, left + segW * 2, top + segH);
            ring.setColor(0xFF636366);
            final RectF sel = fromWallpaper ? segWall : segScreen;
            canvas.drawRoundRect(sel, segH / 2f, segH / 2f, ring);
            hint.setColor(0xFFFFFFFF);
            final String a = t("Экран", "Screen"), b = t("Обои", "Wallpaper");
            canvas.drawText(a, segScreen.centerX() - hint.measureText(a) / 2f, segScreen.centerY() + dp(5), hint);
            canvas.drawText(b, segWall.centerX() - hint.measureText(b) / 2f, segWall.centerY() + dp(5), hint);
            ring.setStyle(Paint.Style.STROKE);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (closed || bitmap == null || bitmap.isRecycled()) return false;
            final int[] loc = new int[2];
            getLocationOnScreen(loc);
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                segTouch = segScreen.contains(e.getX(), e.getY()) || segWall.contains(e.getX(), e.getY());
            }
            if (segTouch) {
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    segTouch = false;
                    final boolean wall = segWall.contains(e.getX(), e.getY());
                    if (wall != fromWallpaper) {
                        final Bitmap wb = wall ? wallpaperBitmap(screenW, screenH) : null;
                        if (!wall || wb != null) {
                            fromWallpaper = wall;
                            bitmap = wall ? wb : screenBitmap;
                            x = y = -1;
                            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                            invalidate();
                        }
                    }
                } else if (e.getAction() == MotionEvent.ACTION_CANCEL) {
                    segTouch = false;
                }
                return true;
            }
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_MOVE:
                    x = e.getX();
                    y = e.getY();
                    current = bitmap.getPixel(Math.max(0, Math.min(bitmap.getWidth() - 1, (int) (x + loc[0]))), Math.max(0, Math.min(bitmap.getHeight() - 1, (int) (y + loc[1])))) | 0xFF000000;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    endEyedropper(this, x < 0 ? 0 : current);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    endEyedropper(this, 0);
                    return true;
            }
            return true;
        }
    }
}
