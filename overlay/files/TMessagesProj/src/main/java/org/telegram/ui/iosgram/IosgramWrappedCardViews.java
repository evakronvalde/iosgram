package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.Emoji;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * Lightweight, zero-allocation-in-{@code onDraw} custom Canvas visualizations for Wrapped v3
 * in native iOS 26 aesthetic.
 */
public final class IosgramWrappedCardViews {

    private IosgramWrappedCardViews() {
    }

    // ---- 1. 24-Hour Glass Radial Chronograph --------------------------------------------------

    public static final class RadialChronographView extends View {
        private final int[] hours = new int[24];
        private int peakHour;
        private int accent = 0xFF82C6FF;
        private int gold = 0xFFF3CA7E;
        private boolean dark = true;
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bigPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public RadialChronographView(Context ctx) {
            super(ctx);
            ringPaint.setStyle(Paint.Style.STROKE);
            barPaint.setStyle(Paint.Style.STROKE);
            barPaint.setStrokeCap(Paint.Cap.ROUND);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(IosFonts.semibold());
            textPaint.setTextSize(dp(11));
            bigPaint.setTextAlign(Paint.Align.CENTER);
            bigPaint.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
            bigPaint.setTextSize(dp(24));
        }

        public void bind(int[] byHour, int peak, int accentColor, boolean darkTheme) {
            if (byHour != null && byHour.length >= 24) System.arraycopy(byHour, 0, hours, 0, 24);
            this.peakHour = Math.max(0, Math.min(23, peak));
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(196));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float cx = getWidth() * 0.5f;
            final float cy = getHeight() * 0.5f;
            final float innerR = dp(48);
            final float maxLen = dp(32);

            ringPaint.setColor(dark ? 0x26FFFFFF : 0x1F0F1E2C);
            ringPaint.setStrokeWidth(dp(1.2f));
            c.drawCircle(cx, cy, innerR, ringPaint);
            c.drawCircle(cx, cy, innerR + maxLen * 0.5f, ringPaint);

            int maxV = 1;
            for (int v : hours) if (v > maxV) maxV = v;

            barPaint.setStrokeWidth(dp(5.5f));
            for (int h = 0; h < 24; h++) {
                final double ang = Math.toRadians(h * 15.0 - 90.0);
                final float cos = (float) Math.cos(ang);
                final float sin = (float) Math.sin(ang);
                final float frac = (float) hours[h] / maxV;
                final float len = dp(4) + frac * maxLen;
                if (h == peakHour) {
                    barPaint.setColor(gold);
                } else {
                    final int alpha = Math.round(70 + frac * 175);
                    barPaint.setColor(withAlpha(accent, alpha));
                }
                c.drawLine(cx + cos * (innerR + dp(3)), cy + sin * (innerR + dp(3)),
                    cx + cos * (innerR + dp(3) + len), cy + sin * (innerR + dp(3) + len), barPaint);
            }

            textPaint.setColor(dark ? 0xFF98ADC0 : 0xFF667C91);
            final String[] marks = {"00", "06", "12", "18"};
            final float lr = innerR + maxLen + dp(13);
            for (int i = 0; i < 4; i++) {
                final double ang = Math.toRadians(i * 90.0 - 90.0);
                c.drawText(marks[i], cx + (float) Math.cos(ang) * lr, cy + (float) Math.sin(ang) * lr + dp(4), textPaint);
            }

            bigPaint.setColor(dark ? 0xFFF8FAFC : 0xFF0F1E2C);
            c.drawText(String.format(Locale.US, "%02d:00", peakHour), cx, cy + dp(5), bigPaint);
            textPaint.setColor(dark ? 0xFFD4E0EC : 0xFF3A5065);
            c.drawText(IosgramConfig.isRussian() ? "пик" : "peak", cx, cy + dp(20), textPaint);
        }
    }

    // ---- 2. 7-Day Capsule Bar Chart -----------------------------------------------------------

    public static final class WeekdayBarsView extends View {
        private final int[] vals = new int[7];
        private int accent = 0xFF82C6FF;
        private int gold = 0xFFF3CA7E;
        private boolean dark = true;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lblPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        public WeekdayBarsView(Context ctx) {
            super(ctx);
            lblPaint.setTextAlign(Paint.Align.CENTER);
            lblPaint.setTypeface(IosFonts.semibold());
            lblPaint.setTextSize(dp(11));
        }

        public void bind(int[] byWeekday, int accentColor, boolean darkTheme) {
            if (byWeekday != null && byWeekday.length >= 7) System.arraycopy(byWeekday, 0, vals, 0, 7);
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(88));
        }

        @Override
        protected void onDraw(Canvas c) {
            final int w = getWidth();
            final float barTop = dp(8);
            final float barBot = getHeight() - dp(24);
            final float maxH = Math.max(dp(12), barBot - barTop);
            final float colW = w / 7f;
            final float bw = Math.min(dp(20), colW * 0.48f);
            final float r = bw * 0.5f;
            int maxV = 1;
            int peak = 0;
            for (int i = 0; i < 7; i++) {
                if (vals[i] > maxV) { maxV = vals[i]; peak = i; }
            }
            trackPaint.setColor(dark ? 0x22FFFFFF : 0x180F1E2C);
            lblPaint.setColor(dark ? 0xFF98ADC0 : 0xFF667C91);
            final boolean ru = IosgramConfig.isRussian();
            for (int i = 0; i < 7; i++) {
                final float cx = colW * i + colW * 0.5f;
                rf.set(cx - bw * 0.5f, barTop, cx + bw * 0.5f, barBot);
                c.drawRoundRect(rf, r, r, trackPaint);
                final float fh = Math.max(dp(6), maxH * vals[i] / maxV);
                fillPaint.setColor(i == peak ? gold : accent);
                rf.set(cx - bw * 0.5f, barBot - fh, cx + bw * 0.5f, barBot);
                c.drawRoundRect(rf, r, r, fillPaint);
                c.drawText(IosgramWrappedCore.SummaryBuilder.dowName(i, ru), cx, getHeight() - dp(6), lblPaint);
            }
        }
    }

    // ---- 3. 4-Axis Digital Persona Diamond Radar ----------------------------------------------

    public static final class PersonaRadarView extends View {
        private final int[] axes = new int[]{60, 60, 60, 60};
        private int accent = 0xFF9D7CE8;
        private boolean dark = true;
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lblPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path poly = new Path();

        public PersonaRadarView(Context ctx) {
            super(ctx);
            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setStrokeWidth(dp(1));
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(dp(2.2f));
            lblPaint.setTextAlign(Paint.Align.CENTER);
            lblPaint.setTypeface(IosFonts.semibold());
            lblPaint.setTextSize(dp(12));
        }

        public void bind(int[] fourAxes, int accentColor, boolean darkTheme) {
            if (fourAxes != null && fourAxes.length >= 4) System.arraycopy(fourAxes, 0, axes, 0, 4);
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(196));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float cx = getWidth() * 0.5f;
            final float cy = getHeight() * 0.5f;
            final float r = dp(64);
            gridPaint.setColor(dark ? 0x26FFFFFF : 0x1E0F1E2C);
            for (int k = 1; k <= 3; k++) {
                final float rr = r * k / 3f;
                poly.reset();
                poly.moveTo(cx, cy - rr);
                poly.lineTo(cx + rr, cy);
                poly.lineTo(cx, cy + rr);
                poly.lineTo(cx - rr, cy);
                poly.close();
                c.drawPath(poly, gridPaint);
            }
            c.drawLine(cx, cy - r, cx, cy + r, gridPaint);
            c.drawLine(cx - r, cy, cx + r, cy, gridPaint);

            final float[] vx = {0, 1, 0, -1};
            final float[] vy = {-1, 0, 1, 0};
            poly.reset();
            for (int i = 0; i < 4; i++) {
                final float f = Math.max(0.15f, Math.min(1f, axes[i] / 100f));
                final float px = cx + vx[i] * r * f;
                final float py = cy + vy[i] * r * f;
                if (i == 0) poly.moveTo(px, py); else poly.lineTo(px, py);
            }
            poly.close();
            fillPaint.setColor(withAlpha(accent, dark ? 72 : 58));
            strokePaint.setColor(accent);
            c.drawPath(poly, fillPaint);
            c.drawPath(poly, strokePaint);

            dotPaint.setColor(dark ? 0xFFF8FAFC : accent);
            for (int i = 0; i < 4; i++) {
                final float f = Math.max(0.15f, Math.min(1f, axes[i] / 100f));
                c.drawCircle(cx + vx[i] * r * f, cy + vy[i] * r * f, dp(4), dotPaint);
            }

            lblPaint.setColor(dark ? 0xFFD4E0EC : 0xFF3A5065);
            final boolean ru = IosgramConfig.isRussian();
            c.drawText((ru ? "Аналитика " : "Analytical ") + axes[0], cx, cy - r - dp(10), lblPaint);
            c.drawText((ru ? "Рефлексия " : "Reflective ") + axes[3], cx, cy + r + dp(18), lblPaint);
            lblPaint.setTextAlign(Paint.Align.LEFT);
            c.drawText(ru ? "Визуал" : "Visual", cx + r + dp(10), cy + dp(4), lblPaint);
            lblPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(ru ? "Общение" : "Social", cx - r - dp(10), cy + dp(4), lblPaint);
            lblPaint.setTextAlign(Paint.Align.CENTER);
        }
    }

    // ---- 4. 12-Month Activity Wave Sparkline --------------------------------------------------

    public static final class MonthWaveView extends View {
        private final int[] months = new int[12];
        private int accent = 0xFF6EC1E4;
        private int gold = 0xFFF3CA7E;
        private boolean dark = true;
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lblPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path linePath = new Path();
        private final Path areaPath = new Path();

        public MonthWaveView(Context ctx) {
            super(ctx);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(dp(2.5f));
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            lblPaint.setTextAlign(Paint.Align.CENTER);
            lblPaint.setTypeface(IosFonts.medium());
            lblPaint.setTextSize(dp(10));
        }

        public void bind(int[] byMonth, int accentColor, boolean darkTheme) {
            if (byMonth != null && byMonth.length >= 12) System.arraycopy(byMonth, 0, months, 0, 12);
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(112));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float padX = dp(12);
            final float top = dp(14);
            final float bot = getHeight() - dp(24);
            final float spanW = Math.max(1f, getWidth() - padX * 2f);
            final float spanH = Math.max(1f, bot - top);
            int maxV = 1;
            int peak = 0;
            for (int i = 0; i < 12; i++) {
                if (months[i] > maxV) { maxV = months[i]; peak = i; }
            }
            linePath.reset();
            areaPath.reset();
            for (int i = 0; i < 12; i++) {
                final float x = padX + spanW * i / 11f;
                final float y = bot - spanH * months[i] / maxV;
                if (i == 0) {
                    linePath.moveTo(x, y);
                    areaPath.moveTo(x, bot);
                    areaPath.lineTo(x, y);
                } else {
                    final float px = padX + spanW * (i - 1) / 11f;
                    final float py = bot - spanH * months[i - 1] / maxV;
                    final float mx = (px + x) * 0.5f;
                    linePath.cubicTo(mx, py, mx, y, x, y);
                    areaPath.cubicTo(mx, py, mx, y, x, y);
                }
            }
            areaPath.lineTo(padX + spanW, bot);
            areaPath.close();
            fillPaint.setColor(withAlpha(accent, dark ? 44 : 38));
            linePaint.setColor(accent);
            c.drawPath(areaPath, fillPaint);
            c.drawPath(linePath, linePaint);

            final boolean ru = IosgramConfig.isRussian();
            lblPaint.setColor(dark ? 0xFF98ADC0 : 0xFF667C91);
            for (int i = 0; i < 12; i++) {
                final float x = padX + spanW * i / 11f;
                final float y = bot - spanH * months[i] / maxV;
                if (i == peak) {
                    dotPaint.setColor(gold);
                    c.drawCircle(x, y, dp(4.5f), dotPaint);
                } else if (months[i] > 0) {
                    dotPaint.setColor(accent);
                    c.drawCircle(x, y, dp(2.2f), dotPaint);
                }
                if (i == 0 || i == 2 || i == 5 || i == 8 || i == 11) {
                    c.drawText(IosgramWrappedCore.SummaryBuilder.monthName(i, ru), x, getHeight() - dp(6), lblPaint);
                }
            }
        }
    }

    // ---- 5. Glossy Glass Vinyl Disc (with optional spin & center art) -------------------------

    public static final class VinylDiscView extends View {
        private int accent = 0xFFE88D72;
        private boolean dark = true;
        private int sizeDp = 152;
        private Bitmap centerArt;
        private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint groovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint imgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path clipPath = new Path();
        private final RectF artRect = new RectF();
        private final Rect srcRect = new Rect();
        private ObjectAnimator spinAnim;

        public VinylDiscView(Context ctx) {
            super(ctx);
            groovePaint.setStyle(Paint.Style.STROKE);
            groovePaint.setStrokeWidth(dp(0.95f));
            sheenPaint.setStyle(Paint.Style.STROKE);
            sheenPaint.setStrokeWidth(dp(1.4f));
        }

        public void bind(int accentColor, boolean darkTheme) {
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        public void setDiscSizeDp(int dpSize) {
            if (this.sizeDp != dpSize) {
                this.sizeDp = dpSize;
                requestLayout();
            }
        }

        public void setCenterArt(Bitmap bmp) {
            this.centerArt = bmp;
            invalidate();
        }

        public void setSpinning(boolean spinning) {
            if (spinning) {
                if (spinAnim == null) {
                    spinAnim = ObjectAnimator.ofFloat(this, View.ROTATION, getRotation(), getRotation() + 360f);
                    spinAnim.setDuration(9000L);
                    spinAnim.setRepeatCount(ObjectAnimator.INFINITE);
                    spinAnim.setInterpolator(new LinearInterpolator());
                    spinAnim.start();
                } else if (spinAnim.isPaused()) {
                    spinAnim.resume();
                } else if (!spinAnim.isRunning()) {
                    spinAnim.start();
                }
            } else if (spinAnim != null) {
                spinAnim.pause();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (spinAnim != null) {
                spinAnim.cancel();
                spinAnim = null;
            }
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            final int px = dp(sizeDp);
            setMeasuredDimension(px, px);
        }

        @Override
        protected void onDraw(Canvas c) {
            final float cx = getWidth() * 0.5f;
            final float cy = getHeight() * 0.5f;
            final float r = Math.min(cx, cy) - dp(2);
            discPaint.setColor(dark ? 0xFF12161E : 0xFF1A222C);
            c.drawCircle(cx, cy, r, discPaint);
            groovePaint.setColor(0x22FFFFFF);
            for (int i = 1; i <= 7; i++) {
                c.drawCircle(cx, cy, r * (0.42f + i * 0.075f), groovePaint);
            }
            // Subtle specular arc highlight
            sheenPaint.setColor(0x22FFFFFF);
            artRect.set(cx - r * 0.86f, cy - r * 0.86f, cx + r * 0.86f, cy + r * 0.86f);
            c.drawArc(artRect, -55f, 48f, false, sheenPaint);
            c.drawArc(artRect, 125f, 48f, false, sheenPaint);

            final float lr = r * 0.38f;
            labelPaint.setColor(accent);
            c.drawCircle(cx, cy, lr, labelPaint);
            if (centerArt != null && !centerArt.isRecycled()) {
                c.save();
                clipPath.reset();
                clipPath.addCircle(cx, cy, lr - dp(1.5f), Path.Direction.CW);
                c.clipPath(clipPath);
                final int bw = centerArt.getWidth();
                final int bh = centerArt.getHeight();
                final int sq = Math.min(bw, bh);
                srcRect.set((bw - sq) / 2, (bh - sq) / 2, (bw + sq) / 2, (bh + sq) / 2);
                artRect.set(cx - lr, cy - lr, cx + lr, cy + lr);
                c.drawBitmap(centerArt, srcRect, artRect, imgPaint);
                c.restore();
            }
            discPaint.setColor(dark ? 0xFF0A111A : 0xFFE8F1FB);
            c.drawCircle(cx, cy, r * 0.085f, discPaint);
            sheenPaint.setColor(0x48FFFFFF);
            c.drawCircle(cx, cy, r, sheenPaint);
        }
    }

    // ---- 6. Social Orbits Constellation (with Telegram avatars & collision-free labels) -------

    public static final class OrbitNode {
        public final String title;
        public final long dialogId; // negative for groups/channels, positive for users, 0 for fallback

        public OrbitNode(String title, long dialogId) {
            this.title = title != null ? title.trim() : "";
            this.dialogId = dialogId;
        }
    }

    public static final class SocialOrbitsView extends FrameLayout {
        private final List<OrbitNode> inner = new ArrayList<>();
        private final List<OrbitNode> outer = new ArrayList<>();
        private final List<View> innerAvatars = new ArrayList<>();
        private final List<TextView> innerLabels = new ArrayList<>();
        private final List<View> outerAvatars = new ArrayList<>();
        private final List<TextView> outerLabels = new ArrayList<>();
        private View centerAvatar;
        private TextView centerLabel;
        private int accent = 0xFF74B9FF;
        private boolean dark = true;
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringDashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval1 = new RectF();
        private final RectF oval2 = new RectF();

        public SocialOrbitsView(Context ctx) {
            super(ctx);
            setWillNotDraw(false);
            setClipChildren(false);
            setClipToPadding(false);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(1.1f));
            ringDashPaint.setStyle(Paint.Style.STROKE);
            ringDashPaint.setStrokeWidth(dp(1.0f));
        }

        public void bind(List<String> groups, List<String> channels, int accentColor, boolean darkTheme) {
            final List<OrbitNode> gi = new ArrayList<>();
            final List<OrbitNode> ci = new ArrayList<>();
            if (groups != null) {
                for (String s : groups) gi.add(new OrbitNode(s, 0L));
            }
            if (channels != null) {
                for (String s : channels) ci.add(new OrbitNode(s, 0L));
            }
            bindWithAvatars(-1, gi, ci, accentColor, darkTheme);
        }

        public void bindWithAvatars(int account, List<OrbitNode> groups, List<OrbitNode> channels,
                                    int accentColor, boolean darkTheme) {
            removeAllViews();
            inner.clear();
            outer.clear();
            innerAvatars.clear();
            innerLabels.clear();
            outerAvatars.clear();
            outerLabels.clear();
            this.accent = accentColor;
            this.dark = darkTheme;

            if (groups != null) inner.addAll(groups.subList(0, Math.min(4, groups.size())));
            if (channels != null) outer.addAll(channels.subList(0, Math.min(5, channels.size())));

            final Context ctx = getContext();
            // Center avatar (current user)
            final long selfId = account >= 0 ? UserConfig.getInstance(account).getClientUserId() : 0L;
            centerAvatar = makeAvatarRing(ctx, account, selfId, IosgramConfig.isRussian() ? "Ты" : "You", dp(56), accent, dp(2.2f));
            addView(centerAvatar);
            centerLabel = makePillLabel(ctx, IosgramConfig.isRussian() ? "Ты" : "You", true);
            addView(centerLabel);

            final int innerColor = 0xFF5AD4AC;
            final int outerColor = 0xFFF3CA7E;
            for (OrbitNode n : inner) {
                final View av = makeAvatarRing(ctx, account, n.dialogId, n.title, dp(42), innerColor, dp(1.8f));
                final TextView lb = makePillLabel(ctx, n.title, false);
                addView(av);
                addView(lb);
                innerAvatars.add(av);
                innerLabels.add(lb);
            }
            for (OrbitNode n : outer) {
                final View av = makeAvatarRing(ctx, account, n.dialogId, n.title, dp(36), outerColor, dp(1.6f));
                final TextView lb = makePillLabel(ctx, n.title, false);
                addView(av);
                addView(lb);
                outerAvatars.add(av);
                outerLabels.add(lb);
            }
            requestLayout();
            invalidate();
        }

        private View makeAvatarRing(Context ctx, int account, long dialogId, String title, int sizePx, int ringColor, int strokePx) {
            final FrameLayout ring = new FrameLayout(ctx);
            final GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(dark ? 0xFF14202E : 0xFFFFFFFF);
            bg.setStroke(strokePx, ringColor);
            ring.setBackground(bg);
            ring.setPadding(strokePx + dp(1), strokePx + dp(1), strokePx + dp(1), strokePx + dp(1));

            final BackupImageView biv = new BackupImageView(ctx);
            biv.setRoundRadius(sizePx / 2);
            final AvatarDrawable ad = new AvatarDrawable();
            ad.setInfo(dialogId != 0L ? dialogId : Math.abs(title.hashCode()) + 1L,
                TextUtils.isEmpty(title) ? "?" : title, null);
            boolean bound = false;
            if (account >= 0 && dialogId != 0L) {
                try {
                    final MessagesController mc = MessagesController.getInstance(account);
                    if (dialogId > 0L) {
                        final TLGen_User u = mc.getUser(dialogId);
                        if (u != null) {
                            ad.setInfo(account, u);
                            biv.setForUserOrChat(u, ad);
                            bound = true;
                        }
                    } else {
                        final TLGen_Chat ch = mc.getChat(-dialogId);
                        if (ch != null) {
                            ad.setInfo(account, ch);
                            biv.setForUserOrChat(ch, ad);
                            bound = true;
                        }
                    }
                } catch (Throwable ignore) {}
            }
            if (!bound) {
                biv.setImageDrawable(ad);
            }
            ring.addView(biv, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            ring.setLayoutParams(new FrameLayout.LayoutParams(sizePx, sizePx));
            return ring;
        }

        private TextView makePillLabel(Context ctx, String text, boolean bold) {
            final TextView tv = new TextView(ctx);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, bold ? 11.5f : 10.5f);
            tv.setTypeface(bold ? IosFonts.semibold() : IosFonts.medium());
            tv.setTextColor(dark ? 0xFFF2F6FA : 0xFF102030);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setMaxWidth(bold ? dp(68) : dp(96));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(6), dp(2), dp(6), dp(2));
            final GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(dp(9));
            pill.setColor(dark ? 0xB80E1926 : 0xE6FFFFFF);
            pill.setStroke(dp(0.6f), dark ? 0x33FFFFFF : 0x220F1E2C);
            tv.setBackground(pill);
            final String safe = TextUtils.isEmpty(text) ? "—" : text;
            tv.setText(Emoji.replaceEmoji(safe, tv.getPaint().getFontMetricsInt(), false));
            tv.setLayoutParams(new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
            return tv;
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            final int w = MeasureSpec.getSize(ws);
            final int h = dp(328);
            final int childCount = getChildCount();
            for (int i = 0; i < childCount; i++) {
                final View ch = getChildAt(i);
                final LayoutParams lp = (LayoutParams) ch.getLayoutParams();
                final int cw = lp.width > 0
                    ? MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(Math.max(dp(40), w - dp(16)), MeasureSpec.AT_MOST);
                final int chSpec = lp.height > 0
                    ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST);
                ch.measure(cw, chSpec);
            }
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            final int w = r - l;
            final int h = b - t;
            if (w <= 0 || h <= 0) return;
            final float cx = w * 0.5f;
            final float cy = h * 0.49f;
            final float rx1 = Math.min(w * 0.25f, dp(88));
            final float ry1 = dp(70);
            final float rx2 = Math.min(w * 0.41f, dp(148));
            final float ry2 = dp(122);

            final List<Rect> placedAvatars = new ArrayList<>();
            final List<Rect> placedLabels = new ArrayList<>();
            final List<TextView> labelViews = new ArrayList<>();

            if (centerAvatar != null) {
                placeCentered(centerAvatar, cx, cy, placedAvatars);
            }
            if (centerLabel != null && centerAvatar != null) {
                final Rect lr = computeLabelRect(centerLabel, cx, cy + centerAvatar.getMeasuredHeight() * 0.5f + dp(3) + centerLabel.getMeasuredHeight() * 0.5f, w, h);
                placedLabels.add(lr);
                labelViews.add(centerLabel);
            }

            // Carefully staggered angles avoiding directly under center (90 deg)
            final double[] innerDeg = innerAvatars.size() == 1 ? new double[]{-90}
                : innerAvatars.size() == 2 ? new double[]{-150, -30}
                : innerAvatars.size() == 3 ? new double[]{-155, -25, 90}
                : new double[]{-148, -32, 34, 146};
            for (int i = 0; i < innerAvatars.size(); i++) {
                final double ang = Math.toRadians(innerDeg[i]);
                final float nx = cx + (float) Math.cos(ang) * rx1;
                final float ny = cy + (float) Math.sin(ang) * ry1;
                final View av = innerAvatars.get(i);
                placeCentered(av, nx, ny, placedAvatars);
                final TextView lb = innerLabels.get(i);
                final boolean above = Math.sin(ang) < -0.25;
                final float ly = above
                    ? (ny - av.getMeasuredHeight() * 0.5f - dp(3) - lb.getMeasuredHeight() * 0.5f)
                    : (ny + av.getMeasuredHeight() * 0.5f + dp(3) + lb.getMeasuredHeight() * 0.5f);
                placedLabels.add(computeLabelRect(lb, nx, ly, w, h));
                labelViews.add(lb);
            }

            final double[] outerDeg = outerAvatars.size() == 1 ? new double[]{-90}
                : outerAvatars.size() == 2 ? new double[]{175, 5}
                : outerAvatars.size() == 3 ? new double[]{-90, 148, 32}
                : outerAvatars.size() == 4 ? new double[]{-90, -8, 188, 90}
                : new double[]{-90, -18, 54, 126, 198};
            for (int i = 0; i < outerAvatars.size(); i++) {
                final double ang = Math.toRadians(outerDeg[i]);
                final float nx = cx + (float) Math.cos(ang) * rx2;
                final float ny = cy + (float) Math.sin(ang) * ry2;
                final View av = outerAvatars.get(i);
                placeCentered(av, nx, ny, placedAvatars);
                final TextView lb = outerLabels.get(i);
                final boolean above = Math.sin(ang) < -0.55;
                final float ly = above
                    ? (ny - av.getMeasuredHeight() * 0.5f - dp(2.5f) - lb.getMeasuredHeight() * 0.5f)
                    : (ny + av.getMeasuredHeight() * 0.5f + dp(2.5f) + lb.getMeasuredHeight() * 0.5f);
                placedLabels.add(computeLabelRect(lb, nx, ly, w, h));
                labelViews.add(lb);
            }

            // Iterative vertical separation so pill labels never overlap each other
            final int pad = dp(3);
            for (int iter = 0; iter < 6; iter++) {
                boolean moved = false;
                for (int i = 0; i < placedLabels.size(); i++) {
                    final Rect a = placedLabels.get(i);
                    for (int j = i + 1; j < placedLabels.size(); j++) {
                        final Rect bRect = placedLabels.get(j);
                        if (Rect.intersects(a, bRect)) {
                            final int overlapY = Math.min(a.bottom, bRect.bottom) - Math.max(a.top, bRect.top) + pad;
                            final int shift = Math.max(dp(2), overlapY / 2);
                            if (a.centerY() <= bRect.centerY()) {
                                a.offset(0, -shift);
                                bRect.offset(0, shift);
                            } else {
                                a.offset(0, shift);
                                bRect.offset(0, -shift);
                            }
                            clampRect(a, w, h, pad);
                            clampRect(bRect, w, h, pad);
                            moved = true;
                        }
                    }
                }
                if (!moved) break;
            }

            for (int i = 0; i < labelViews.size(); i++) {
                final Rect lr = placedLabels.get(i);
                labelViews.get(i).layout(lr.left, lr.top, lr.right, lr.bottom);
            }
        }

        private void placeCentered(View v, float cx, float cy, List<Rect> out) {
            final int vw = v.getMeasuredWidth();
            final int vh = v.getMeasuredHeight();
            final int left = Math.round(cx - vw * 0.5f);
            final int top = Math.round(cy - vh * 0.5f);
            v.layout(left, top, left + vw, top + vh);
            out.add(new Rect(left, top, left + vw, top + vh));
        }

        private Rect computeLabelRect(TextView tv, float cx, float cy, int w, int h) {
            final int vw = tv.getMeasuredWidth();
            final int vh = tv.getMeasuredHeight();
            final Rect r = new Rect(Math.round(cx - vw * 0.5f), Math.round(cy - vh * 0.5f),
                Math.round(cx + vw * 0.5f), Math.round(cy + vh * 0.5f));
            clampRect(r, w, h, dp(3));
            return r;
        }

        private static void clampRect(Rect r, int w, int h, int pad) {
            if (r.left < pad) r.offset(pad - r.left, 0);
            if (r.right > w - pad) r.offset((w - pad) - r.right, 0);
            if (r.top < pad) r.offset(0, pad - r.top);
            if (r.bottom > h - pad) r.offset(0, (h - pad) - r.bottom);
        }

        @Override
        protected void onDraw(Canvas c) {
            final float cx = getWidth() * 0.5f;
            final float cy = getHeight() * 0.49f;
            final float rx1 = Math.min(getWidth() * 0.25f, dp(88));
            final float ry1 = dp(70);
            final float rx2 = Math.min(getWidth() * 0.41f, dp(148));
            final float ry2 = dp(122);

            glowPaint.setColor(withAlpha(accent, dark ? 28 : 22));
            c.drawCircle(cx, cy, dp(40), glowPaint);

            ringPaint.setColor(dark ? 0x385AD4AC : 0x441A8F6B);
            oval1.set(cx - rx1, cy - ry1, cx + rx1, cy + ry1);
            c.drawOval(oval1, ringPaint);

            ringDashPaint.setColor(dark ? 0x38F3CA7E : 0x44C4831D);
            oval2.set(cx - rx2, cy - ry2, cx + rx2, cy + ry2);
            c.drawOval(oval2, ringDashPaint);
        }
    }

    /**
     * Three-vinyl display stand for the music slide: #1 artist vinyl centered in front (~128dp),
     * flanked by #2 (~96dp) and #3 (~92dp) slightly tucked behind, sitting on a minimalist shelf.
     * Artist cover art sits circularly inside the grooved vinyl contour (~66% radius).
     */
    public static final class VinylStandView extends View {
        private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint groovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint artBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint artBmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint holeRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shelfPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shelfHiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgeTxtPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint initPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final Rect srcRect = new Rect();
        private final RectF dstRect = new RectF();
        private final RectF shelfRect = new RectF();
        private final RectF arcRect = new RectF();

        private final String[] names = new String[]{"", "", ""};
        private final String[] initials = new String[]{"", "", ""};
        private final Bitmap[] covers = new Bitmap[3];
        private final int[] fallbackColors = new int[]{0xFF2D4363, 0xFF3E2D59, 0xFF24494E};
        private int accent = 0xFF82C6FF;
        private boolean dark = true;
        private float angleDeg = 0f;
        private ValueAnimator spinAnim;
        private int count = 0;

        public VinylStandView(Context ctx) {
            super(ctx);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(dp(1.2f));
            groovePaint.setStyle(Paint.Style.STROKE);
            groovePaint.setStrokeWidth(dp(0.8f));
            sheenPaint.setStyle(Paint.Style.STROKE);
            sheenPaint.setStrokeCap(Paint.Cap.ROUND);
            holeRingPaint.setStyle(Paint.Style.STROKE);
            holeRingPaint.setStrokeWidth(dp(1.1f));
            badgeTxtPaint.setTextAlign(Paint.Align.CENTER);
            badgeTxtPaint.setTextSize(dp(9.5f));
            badgeTxtPaint.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
            initPaint.setTextAlign(Paint.Align.CENTER);
            initPaint.setColor(0xF0FFFFFF);
            initPaint.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
            labelPaint.setTextAlign(Paint.Align.CENTER);
            labelPaint.setTextSize(dp(10.5f));
            labelPaint.setTypeface(IosFonts.medium());
        }

        public void configure(List<String> topArtists, int accentColor, boolean darkTheme) {
            this.accent = accentColor;
            this.dark = darkTheme;
            this.count = 0;
            for (int i = 0; i < 3; i++) {
                covers[i] = null;
                if (topArtists != null && i < topArtists.size() && !TextUtils.isEmpty(topArtists.get(i))) {
                    final String nm = topArtists.get(i).trim();
                    names[i] = nm.length() > 14 ? (nm.substring(0, 13) + "…") : nm;
                    initials[i] = makeInitials(nm);
                    count = i + 1;
                } else {
                    names[i] = "";
                    initials[i] = "";
                }
            }
            if (count == 0) {
                names[0] = "♪";
                initials[0] = "♪";
                count = 1;
            }
            fallbackColors[0] = mixWithDark(accentColor, 0.42f);
            fallbackColors[1] = dark ? 0xFF3A2F58 : 0xFF4F5D78;
            fallbackColors[2] = dark ? 0xFF23474D : 0xFF3E6B6B;
            invalidate();
        }

        public void setCover(int index, Bitmap bmp) {
            if (index < 0 || index >= 3) return;
            covers[index] = bmp;
            invalidate();
        }

        public void setSpinning(boolean spinning) {
            if (spinning) {
                if (spinAnim == null) {
                    spinAnim = ValueAnimator.ofFloat(0f, 360f);
                    spinAnim.setDuration(14000L);
                    spinAnim.setRepeatCount(ValueAnimator.INFINITE);
                    spinAnim.setInterpolator(new LinearInterpolator());
                    spinAnim.addUpdateListener(a -> {
                        angleDeg = (float) a.getAnimatedValue();
                        invalidate();
                    });
                }
                if (!spinAnim.isRunning()) spinAnim.start();
            } else if (spinAnim != null) {
                spinAnim.cancel();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (spinAnim != null) spinAnim.cancel();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(w, dp(178));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float w = getWidth();
            final float h = getHeight();
            if (w <= 0 || h <= 0) return;

            final float shelfY = h - dp(34);
            final float r1 = Math.min(dp(64), w * 0.21f);
            final float r2 = r1 * 0.77f;
            final float r3 = r1 * 0.73f;
            final float cx1 = w * 0.5f;
            final float spread = Math.min(dp(106), w * 0.305f);
            final float cx2 = cx1 - spread;
            final float cx3 = cx1 + spread;

            // Back-to-front: #2 left, #3 right, #1 center hero
            if (count >= 2) drawVinyl(c, 1, cx2, shelfY - r2 + dp(3), r2, "#2", angleDeg * 0.45f);
            if (count >= 3) drawVinyl(c, 2, cx3, shelfY - r3 + dp(3), r3, "#3", -angleDeg * 0.38f);
            drawVinyl(c, 0, cx1, shelfY - r1 + dp(2), r1, "#1", angleDeg);

            // Minimalist frosted glass / satin stand shelf
            final float shelfW = Math.min(w - dp(16), spread * 2f + r2 * 1.9f);
            final float sl = (w - shelfW) * 0.5f;
            shelfRect.set(sl, shelfY, sl + shelfW, shelfY + dp(8));
            shadowPaint.setColor(dark ? 0x66000000 : 0x260A1526);
            c.drawRoundRect(sl + dp(6), shelfY + dp(5), sl + shelfW - dp(6), shelfY + dp(12), dp(5), dp(5), shadowPaint);
            shelfPaint.setColor(dark ? 0x38FFFFFF : 0xD8E2E9F2);
            c.drawRoundRect(shelfRect, dp(4), dp(4), shelfPaint);
            shelfHiPaint.setColor(dark ? 0x62FFFFFF : 0xFFFFFFFF);
            c.drawRoundRect(sl + dp(3), shelfY + dp(1), sl + shelfW - dp(3), shelfY + dp(2.4f), dp(1.2f), dp(1.2f), shelfHiPaint);

            // Artist labels below shelf
            labelPaint.setColor(dark ? 0xE6F2F6FB : 0xE6142030);
            if (count >= 2 && !names[1].isEmpty()) {
                labelPaint.setAlpha(dark ? 195 : 190);
                c.drawText(names[1], cx2, h - dp(12), labelPaint);
            }
            if (count >= 3 && !names[2].isEmpty()) {
                labelPaint.setAlpha(dark ? 195 : 190);
                c.drawText(names[2], cx3, h - dp(12), labelPaint);
            }
            if (!names[0].isEmpty()) {
                labelPaint.setAlpha(245);
                c.drawText(names[0], cx1, h - dp(10), labelPaint);
            }
        }

        private void drawVinyl(Canvas c, int idx, float cx, float cy, float r, String badge, float rotDeg) {
            // Soft ambient drop shadow
            shadowPaint.setColor(dark ? 0x6E000000 : 0x300D1B2A);
            c.drawCircle(cx, cy + dp(4), r * 1.02f, shadowPaint);

            c.save();
            if (rotDeg != 0f) c.rotate(rotDeg, cx, cy);

            // Vinyl outer black disc
            discPaint.setColor(dark ? 0xFF0E1015 : 0xFF171B22);
            c.drawCircle(cx, cy, r, discPaint);
            rimPaint.setColor(idx == 0 ? withAlpha(accent, 175) : (dark ? 0x4CFFFFFF : 0x44000000));
            c.drawCircle(cx, cy, r - dp(0.6f), rimPaint);

            // Concentric vinyl grooves
            groovePaint.setColor(0x28FFFFFF);
            c.drawCircle(cx, cy, r * 0.91f, groovePaint);
            groovePaint.setColor(0x1EFFFFFF);
            c.drawCircle(cx, cy, r * 0.84f, groovePaint);
            c.drawCircle(cx, cy, r * 0.77f, groovePaint);

            // Specular vinyl light sheen arcs
            sheenPaint.setColor(0x22FFFFFF);
            sheenPaint.setStrokeWidth(r * 0.085f);
            arcRect.set(cx - r * 0.84f, cy - r * 0.84f, cx + r * 0.84f, cy + r * 0.84f);
            c.drawArc(arcRect, -58f, 38f, false, sheenPaint);
            c.drawArc(arcRect, 122f, 36f, false, sheenPaint);

            // Center label / artist cover (~66% radius)
            final float artR = r * 0.66f;
            artBgPaint.setColor(fallbackColors[idx]);
            c.drawCircle(cx, cy, artR, artBgPaint);

            final Bitmap bmp = covers[idx];
            if (bmp != null && !bmp.isRecycled()) {
                c.save();
                clipPath.reset();
                clipPath.addCircle(cx, cy, artR, Path.Direction.CW);
                c.clipPath(clipPath);
                final int bw = bmp.getWidth();
                final int bh = bmp.getHeight();
                final int side = Math.min(bw, bh);
                srcRect.set((bw - side) / 2, (bh - side) / 2, (bw + side) / 2, (bh + side) / 2);
                dstRect.set(cx - artR, cy - artR, cx + artR, cy + artR);
                c.drawBitmap(bmp, srcRect, dstRect, artBmpPaint);
                c.restore();
            } else {
                initPaint.setTextSize(artR * 0.58f);
                c.drawText(initials[idx], cx, cy + artR * 0.20f, initPaint);
            }

            // Inner border + spindle hole
            groovePaint.setColor(0x48FFFFFF);
            c.drawCircle(cx, cy, artR, groovePaint);
            holePaint.setColor(dark ? 0xFF0A0D12 : 0xFF1A202B);
            c.drawCircle(cx, cy, r * 0.095f, holePaint);
            holeRingPaint.setColor(0x88FFFFFF);
            c.drawCircle(cx, cy, r * 0.095f, holeRingPaint);
            c.restore();

            // Rank pill anchored at top-right rim
            final float bx = cx + r * 0.64f;
            final float by = cy - r * 0.64f;
            badgeBgPaint.setColor(idx == 0 ? accent : (dark ? 0xEE1F2B3E : 0xEE2B3A52));
            c.drawCircle(bx, by, dp(idx == 0 ? 11f : 9.5f), badgeBgPaint);
            badgeTxtPaint.setColor(idx == 0 ? 0xFF0A111C : 0xFFFFFFFF);
            c.drawText(badge, bx, by + dp(3.3f), badgeTxtPaint);
        }

        private static String makeInitials(String name) {
            final String[] parts = name.trim().split("\\s+");
            if (parts.length == 0 || parts[0].isEmpty()) return "♪";
            if (parts.length == 1) {
                return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
            }
            return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        }

        private static int mixWithDark(int color, float factor) {
            final int r = Math.round(Color.red(color) * factor + 22 * (1f - factor));
            final int g = Math.round(Color.green(color) * factor + 30 * (1f - factor));
            final int b = Math.round(Color.blue(color) * factor + 46 * (1f - factor));
            return Color.rgb(r, g, b);
        }
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color));
    }
}
