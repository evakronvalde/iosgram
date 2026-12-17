package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SvgHelper;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/**
 * #74 O2: shared pieces of the two catalogs in Settings (stickers/emoji and NFT gift collections) — the iOS look of
 * «Моя музыка»: grouped background, rounded plates, a glass search capsule, an iOS segmented control and capsule
 * buttons.
 */
public final class IosgramCatalogUi {

    private IosgramCatalogUi() {
    }

    public static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    public static int text() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
    }

    public static int gray() {
        return dark() ? 0xFF8E8E93 : 0xFF8A8A8E;
    }

    public static int plateColor() {
        return dark() ? 0xFF1C1C1E : 0xFFFFFFFF;
    }

    public static int pageColor() {
        return Theme.getColor(Theme.key_windowBackgroundGray);
    }

    public static GradientDrawable plate(float radiusDp) {
        final GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radiusDp));
        d.setColor(plateColor());
        return d;
    }

    /** A sticker / custom emoji / gift sticker in an image view; {@code firstFrame} keeps big lists light. */
    public static void setSticker(BackupImageView view, TLRPC.Document doc, Object parent, int sizeDp, boolean firstFrame) {
        if (view == null) return;
        if (doc == null) {
            view.clearImage();
            return;
        }
        final String filter = sizeDp + "_" + sizeDp + (firstFrame ? "_firstframe" : (sizeDp >= 48 ? "_nolimit_pcache" : ""));
        if (!firstFrame && sizeDp >= 48) {
            // Gift tiles and detail headers must beat speculative low-priority preloads to the full animated sticker.
            view.getImageReceiver().setFileLoadingPriority(FileLoader.PRIORITY_HIGH);
        }
        final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, Math.max(90, dp(sizeDp)));
        if (MessageObject.isAnimatedStickerDocument(doc, true) || MessageObject.isVideoSticker(doc)) {
            final SvgHelper.SvgDrawable svg = DocumentObject.getSvgThumb(doc, Theme.key_windowBackgroundGray, 0.35f);
            view.setImage(ImageLocation.getForDocument(doc), filter, ImageLocation.getForDocument(thumb, doc), sizeDp + "_" + sizeDp, svg, parent);
        } else {
            view.setImage(ImageLocation.getForDocument(doc), filter, ImageLocation.getForDocument(thumb, doc), sizeDp + "_" + sizeDp, null, parent);
        }
        if (MessageObject.isTextColorEmoji(doc)) {
            view.setColorFilter(new PorterDuffColorFilter(text(), PorterDuff.Mode.SRC_IN));
        } else {
            view.setColorFilter(null);
        }
    }

    /** A square image view (height = width), for preview strips and gift tiles. */
    public static class SquareImage extends BackupImageView {
        public SquareImage(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY));
        }
    }

    // ---- search capsule ------------------------------------------------------------------------------------------

    public interface OnQuery {
        void onQuery(String query);
    }

    public static class SearchField extends FrameLayout {
        public final EditTextBoldCursor edit;
        private final ImageView clear;

        public SearchField(Context context, CharSequence hint, OnQuery onQuery) {
            super(context);
            final FrameLayout box = new FrameLayout(context);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(22));
            final boolean isDark = dark();
            final int glassFill = isDark ? 0x6B2C2C30 : 0xB8FFFFFF;
            bg.setColor(glassFill);
            bg.setStroke(Math.max(1, dp(0.8f)), org.telegram.ui.ios.IosGlass.legacyRim(glassFill, isDark));
            box.setBackground(bg);
            box.setElevation(dp(2));
            box.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(22));
                }
            });
            final ImageView mag = new ImageView(context);
            mag.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.SEARCH, 18, 0xFF8E8E93).setStrokeUnits(2.4f));
            box.addView(mag, LayoutHelper.createFrame(18, 18, Gravity.LEFT | Gravity.CENTER_VERTICAL, 14, 0, 0, 0));
            edit = new EditTextBoldCursor(context);
            edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            edit.setTypeface(IosFonts.regular());
            edit.setTextColor(text());
            edit.setHintTextColor(0xFF8E8E93);
            edit.setHint(hint);
            edit.setSingleLine(true);
            edit.setBackground(null);
            edit.setPadding(0, 0, 0, 0);
            edit.setCursorColor(IosColors.accent());
            edit.setCursorSize(dp(19));
            edit.setCursorWidth(1.5f);
            edit.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            edit.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    AndroidUtilities.hideKeyboard(edit);
                    return true;
                }
                return false;
            });
            box.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.LEFT, 40, 0, 38, 0));
            clear = new ImageView(context);
            clear.setScaleType(ImageView.ScaleType.CENTER);
            final GradientDrawable cbg = new GradientDrawable();
            cbg.setShape(GradientDrawable.OVAL);
            cbg.setColor(0xFF8E8E93);
            clear.setBackground(cbg);
            clear.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.CLOSE_SMALL, 12, dark() ? 0xFF1C1C1E : 0xFFFFFFFF).setStrokeUnits(3.2f));
            clear.setVisibility(GONE);
            // #76 Q10: the 18 dp ✕ was nearly impossible to hit (taps fell to the list / the field) — a 44 dp touch
            // target around it, and the text is cleared explicitly
            final FrameLayout clearHit = new FrameLayout(context) {
                @Override
                public boolean onTouchEvent(android.view.MotionEvent ev) {
                    if (clear.getVisibility() != VISIBLE) return false;
                    if (ev.getAction() == android.view.MotionEvent.ACTION_UP) {
                        edit.getText().clear();
                        edit.setText("");
                    }
                    return true;
                }
            };
            clearHit.addView(clear, LayoutHelper.createFrame(22, 22, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 11, 0)); // #83 X12: 18 → 22 dp
            clearHit.setClickable(true);
            box.addView(clearHit, LayoutHelper.createFrame(44, LayoutHelper.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
            addView(box, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 44, Gravity.TOP, 16, 6, 16, 0));
            edit.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    clear.setVisibility(s != null && s.length() > 0 ? VISIBLE : GONE);
                    if (onQuery != null) onQuery.onQuery(s == null ? "" : s.toString().trim());
                }
            });
        }
    }

    // ---- iOS segmented control -----------------------------------------------------------------------------------

    public interface OnSegment {
        void onSegment(int index);
    }

    /** UISegmentedControl (iOS 26): a grey capsule track with a raised capsule thumb sliding under the selected title. */
    public static class Segmented extends View {
        private final String[] titles;
        private final OnSegment listener;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackRim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbRim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbSheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint selPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float[] segRadii = new float[4];
        private int selected;
        private float position;
        private float animFrom;
        private long animStart;
        private float pressScale = 1f;
        private float lastThumbH = -1f;
        private boolean lastDark;

        public Segmented(Context context, String[] titles, int selected, OnSegment listener) {
            super(context);
            this.titles = titles;
            this.listener = listener;
            this.selected = selected;
            this.position = selected;
            textPaint.setTextSize(dp(13));
            textPaint.setTypeface(IosFonts.medium());
            selPaint.setTextSize(dp(13));
            selPaint.setTypeface(IosFonts.semibold());
            trackRim.setStyle(Paint.Style.STROKE);
            trackRim.setStrokeWidth(Math.max(1f, AndroidUtilities.dpf2(0.66f)));
            thumbRim.setStyle(Paint.Style.STROKE);
            thumbRim.setStrokeWidth(Math.max(1f, AndroidUtilities.dpf2(0.85f)));
            // Keep hardware layer for crisp Liquid Glass rim & smooth 60/120fps thumb sliding
        }

        public int getSelected() {
            return selected;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            final int act = event.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                pressScale = 0.97f;
                invalidate();
                return true;
            }
            if (act == MotionEvent.ACTION_CANCEL) {
                pressScale = 1f;
                invalidate();
                return true;
            }
            if (act == MotionEvent.ACTION_UP && getWidth() > 0) {
                pressScale = 1f;
                final int idx = Math.max(0, Math.min(titles.length - 1, (int) ((event.getX() - dp(2)) / ((getWidth() - dp(4)) / (float) titles.length))));
                if (idx != selected) {
                    animFrom = position;
                    animStart = System.currentTimeMillis();
                    selected = idx;
                    invalidate();
                    try {
                        performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    } catch (Exception ignore) {
                    }
                    if (listener != null) listener.onSegment(idx);
                } else {
                    invalidate();
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (animStart != 0) {
                final float t = Math.min(1f, (System.currentTimeMillis() - animStart) / 260f);
                position = animFrom + (selected - animFrom) * CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
                if (t < 1f) invalidate();
                else animStart = 0;
            }
            final boolean dark = dark();
            // Authentic iOS 26 Liquid Glass segmented track & lens thumb using IosGlass + IosGlassForeground.drawRim
            final int panelFill = org.telegram.ui.ios.IosGlass.legacyFill(org.telegram.ui.ios.IosGlass.Kind.PANEL, dark, 0);
            final int trackFill = dark ? 0x52303036 : 0x8CFFFFFF;
            final int accent = IosColors.accent();
            final int thumbFill = android.graphics.Color.argb(dark ? 236 : 245,
                android.graphics.Color.red(accent),
                android.graphics.Color.green(accent),
                android.graphics.Color.blue(accent));
            final int selText = AndroidUtilities.computePerceivedBrightness(accent) > 0.72f ? 0xFF000000 : 0xFFFFFFFF;
            track.setColor(trackFill);
            thumb.setColor(thumbFill);
            textPaint.setColor(dark ? 0xB8FFFFFF : 0x99000000);
            selPaint.setColor(selText);
            final float h = getHeight();
            final float trackRad = h / 2f;
            r.set(0f, 0f, getWidth(), h);
            canvas.drawRoundRect(r, trackRad, trackRad, track);
            segRadii[0] = trackRad;
            segRadii[1] = trackRad;
            segRadii[2] = trackRad;
            segRadii[3] = trackRad;
            org.telegram.ui.ios.IosGlassForeground.drawRim(
                canvas, r.left, r.top, r.right, r.bottom,
                segRadii, true, 0.66f, panelFill, dark, 0.75f
            );
            final float segW = (getWidth() - dp(4)) / (float) titles.length;
            final float inset = dp(2.5f);
            r.set(inset + segW * position, inset, inset + segW * (position + 1) - dp(1), h - inset);
            final float rad = r.height() / 2f;
            canvas.save();
            if (pressScale != 1f) {
                canvas.scale(pressScale, pressScale, r.centerX(), r.centerY());
            }
            // Subtle drop shadow ring on light mode without software rasterization
            if (!dark) {
                trackRim.setColor(0x14000000);
                trackRim.setStrokeWidth(dp(1.2f));
                canvas.drawRoundRect(r.left, r.top + dp(0.6f), r.right, r.bottom + dp(0.8f), rad, rad, trackRim);
            }
            canvas.drawRoundRect(r, rad, rad, thumb);
            segRadii[0] = rad;
            segRadii[1] = rad;
            segRadii[2] = rad;
            segRadii[3] = rad;
            org.telegram.ui.ios.IosGlassForeground.drawRim(
                canvas, r.left, r.top, r.right, r.bottom,
                segRadii, true, 0.85f, thumbFill, dark, 1.0f
            );
            thumbSheen.setShader(null);
            thumbSheen.setColor(0);
            thumbRim.setColor(0);
            canvas.drawRoundRect(r, rad, rad, thumbSheen);
            canvas.drawRoundRect(r, rad, rad, thumbRim);
            canvas.restore();
            for (int i = 0; i < titles.length; i++) {
                final CharSequence s = TextUtils.ellipsize(titles[i], textPaint, segW - dp(12), TextUtils.TruncateAt.END);
                final float w = textPaint.measureText(s, 0, s.length());
                canvas.drawText(s, 0, s.length(), dp(2) + segW * i + (segW - w) / 2f, h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint);
            }
            canvas.save();
            canvas.clipRect(r);
            for (int i = 0; i < titles.length; i++) {
                final CharSequence s = TextUtils.ellipsize(titles[i], selPaint, segW - dp(12), TextUtils.TruncateAt.END);
                final float w = selPaint.measureText(s, 0, s.length());
                canvas.drawText(s, 0, s.length(), dp(2) + segW * i + (segW - w) / 2f, h / 2f - (selPaint.descent() + selPaint.ascent()) / 2f, selPaint);
            }
            canvas.restore();
        }
    }

    // ---- capsule button ------------------------------------------------------------------------------------------

    /** iOS «Добавить» capsule (accent fill, white semibold) / «Добавлено» (tinted grey, no fill). */
    public static class Pill extends TextView {
        private boolean filled = true;

        public Pill(Context context) {
            super(context);
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            setTypeface(IosFonts.semibold());
            setGravity(Gravity.CENTER);
            setPadding(dp(14), 0, dp(14), 0);
            setSingleLine(true);
            apply();
        }

        public void set(CharSequence text, boolean filled) {
            setText(text);
            if (this.filled != filled) {
                this.filled = filled;
            }
            apply();
        }

        private void apply() {
            setBackground(glassPillDrawable(15f, filled));
            setTextColor(filled ? 0xFFFFFFFF : IosColors.accent());
        }
    }

    /** Frosted iOS 26 glass pill drawable used for catalog chips, filter pills, and action buttons. */
    public static android.graphics.drawable.Drawable glassPillDrawable(float radiusDp, boolean active) {
        final boolean isDark = dark();
        final GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radiusDp));
        if (active) {
            final int accent = IosColors.accent();
            d.setColor(android.graphics.Color.argb(isDark ? 228 : 240,
                android.graphics.Color.red(accent),
                android.graphics.Color.green(accent),
                android.graphics.Color.blue(accent)));
            d.setStroke(Math.max(1, dp(0.75f)), 0x48FFFFFF);
        } else {
            final int fill = isDark ? 0x5C34343A : 0xA8FFFFFF;
            d.setColor(fill);
            d.setStroke(Math.max(1, dp(0.8f)), org.telegram.ui.ios.IosGlass.legacyRim(
                org.telegram.ui.ios.IosGlass.legacyFill(org.telegram.ui.ios.IosGlass.Kind.PANEL, isDark, 0), isDark));
        }
        return d;
    }

    public static TextView sectionHeader(Context context) {
        final TextView v = new TextView(context);
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        v.setTypeface(IosFonts.regular());
        v.setTextColor(gray());
        v.setAllCaps(true);
        v.setPadding(dp(32), dp(18), dp(32), dp(7));
        return v;
    }

    public static TextView emptyText(Context context) {
        final TextView v = new TextView(context);
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        v.setTypeface(IosFonts.regular());
        v.setTextColor(gray());
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(32), dp(40), dp(32), dp(40));
        return v;
    }

    /** A header block: the search capsule plus a segmented control under it. */
    public static LinearLayout header(Context context, SearchField search, Segmented segmented) {
        final LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(search, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));
        if (segmented != null) {
            l.addView(segmented, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 34, 16, 12, 16, 4));
        }
        return l;
    }

    public static String hintSearchStickers() {
        return t("Поиск наборов", "Search Sets");
    }
}
