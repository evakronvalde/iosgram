package org.telegram.ui.ios.chatlist;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Cells.DialogCell;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/**
 * Stage 4e: Telegram-iOS chat list swipe actions ("reveal options").
 *
 * Sources (read, reimplemented): ItemListUI/Sources/ItemListRevealOptionsNode.swift (metrics 81-210, updateNodesLayout,
 * option node layout), ItemListUI/Sources/Items/ItemListRevealOptionsItemView.swift (node placement), ChatListUI
 * ChatListItem.swift (option sets, icons 724-734, colours = list.itemDisclosureActions, titles in dateTextColor).
 *
 * Geometry, in pt, measured from the side the pills come out of ("edge coordinates"):
 *  - shape 50 x 50 (corner 25, widened to title + 8 when a title is wider), slot = shape + 10, spacing 10, edge inset 10;
 *  - reveal width = 2 * 10 + n * shape + (n - 1) * 10; the pills stay fixed in the row and are uncovered by the content;
 *  - per pill reveal progress = 1 - (1 - v)^2.7 with v = (shutter - pill far edge + 10) / 20, content scale 0.3 -> 1;
 *  - overswipe stretches the outermost (primary) pill toward the content and pushes the others; above 100 pt it is
 *    "expanded": the icon moves next to the content, the title fades, releasing performs the action;
 *  - Lottie icon 66 * scale, capped to 60 (40 * 1.5), y + (6 + offset) * size / 56, colours replaced by the pill fill.
 * Motion: spring stiffness 420, damping 40 (mass 1).
 */
public final class IosChatListSwipe {

    public static final int ACTION_READ = 1;
    public static final int ACTION_UNREAD = 2;
    public static final int ACTION_PIN = 3;
    public static final int ACTION_UNPIN = 4;
    public static final int ACTION_MUTE = 5;
    public static final int ACTION_UNMUTE = 6;
    public static final int ACTION_DELETE = 7;
    public static final int ACTION_ARCHIVE = 8;
    public static final int ACTION_UNARCHIVE = 9;
    /** Строка «Архив»: groupReferenceRevealOptions — «Скрыть» (hide) / «Закрепить» (unhide, когда архив скрыт). */
    public static final int ACTION_HIDE_ARCHIVE = 10;
    public static final int ACTION_PIN_ARCHIVE = 11;

    public static final int PASS = 0;
    public static final int CONSUME = 1;
    /** The gesture became a reveal drag on this event: the caller cancels the normal touch pipeline once. */
    public static final int START = 2;

    static final float SHAPE = 50f;
    static final float SLOT_EXTRA = 10f;
    static final float SPACING = 10f;
    static final float EDGE_INSET = 10f;
    static final float TITLE_SPACING = 4f;
    static final float TITLE_SIZE = 11f;
    static final float TITLE_PADDING = 8f;
    static final float CORNER = 25f;
    static final float EXPANDED_ICON_INSET = 20f;
    static final float EXPANDED_TRANSITION = 16f;
    static final float EXPANDED_ACTIVATION = 50f * (3f - 1f);
    static final float REVEAL_START_OVERLAP = 10f;
    static final float REVEAL_END_DISTANCE = 10f;
    static final float REVEAL_RESPONSE = 2.7f;
    static final float MIN_CONTENT_SCALE = 0.3f;
    static final float ICON_BASE = 66f;
    static final float ICON_MAX = 40f;
    static final float SPRING_STIFFNESS = 420f;
    static final float SPRING_DAMPING = 40f;
    static final long EXPAND_DURATION = 200;
    /** iOS InteractiveTransitionGestureRecognizer: folder pans start within width / 6 (22...80) of a screen edge. */
    public static final float TAB_EDGE_MIN = 22f;
    public static final float TAB_EDGE_MAX = 80f;

    public static float tabEdgeWidth(float widthPx) {
        return Math.max(AndroidUtilities.dp(TAB_EDGE_MIN), Math.min(AndroidUtilities.dp(TAB_EDGE_MAX), widthPx / 6f));
    }

    // ---------------------------------------------------------------------------------------------
    // Options
    // ---------------------------------------------------------------------------------------------

    public static final class Option {
        public final int action;
        final String title;
        final int fill;
        final int titleColor;
        final RLottieDrawable icon;
        final float iconScale;
        final float iconOffset;
        boolean flip;
        boolean triggered;

        Option(int action, String title, int fill, int titleColor, RLottieDrawable icon, float iconScale, float iconOffset) {
            this.action = action;
            this.title = title;
            this.fill = fill;
            this.titleColor = titleColor;
            this.icon = icon;
            this.iconScale = iconScale;
            this.iconOffset = iconOffset;
        }
    }

    private static final SparseArray<RLottieDrawable> ICONS = new SparseArray<>();
    private static final SparseArray<Integer> ICON_FILLS = new SparseArray<>();

    private static RLottieDrawable icon(int rawRes, int replaceColor, int fill) {
        RLottieDrawable d = ICONS.get(rawRes);
        Integer f = ICON_FILLS.get(rawRes);
        if (d == null || f == null || f != fill) {
            final int size = AndroidUtilities.dp(60);
            try {
                d = new RLottieDrawable(rawRes, size, size, true, replaceColor == 0 ? null : new int[]{replaceColor, fill | 0xFF000000});
                d.setAutoRepeat(0);
            } catch (Throwable t) {
                d = null;
            }
            ICONS.put(rawRes, d);
            ICON_FILLS.put(rawRes, fill);
        }
        return d;
    }

    /** ChatListItem.swift option factory (titles from the Android swipe strings, colours from itemDisclosureActions). */
    public static Option option(int action) {
        final int title = IosColors.get(IosColorTokens.chatList_dateTextColor);
        int fill;
        switch (action) {
            case ACTION_READ:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_inactive_fillColor);
                return new Option(action, LocaleController.getString(R.string.SwipeMarkAsRead), fill, title, icon(R.raw.ios_reveal_read_reveal, 0, fill), 1f, 0f);
            case ACTION_UNREAD:
                fill = IosColors.accent();
                return new Option(action, LocaleController.getString(R.string.SwipeMarkAsUnread), fill, title, icon(R.raw.ios_reveal_unread, 0x2194fa, fill), 1f, 0f);
            case ACTION_PIN:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_constructive_fillColor);
                return new Option(action, LocaleController.getString(R.string.SwipePin), fill, title, icon(R.raw.ios_reveal_pin, 0, fill), 1f, 0f);
            case ACTION_UNPIN:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_constructive_fillColor);
                return new Option(action, LocaleController.getString(R.string.SwipeUnpin), fill, title, icon(R.raw.ios_reveal_unpin, 0x1993fa, fill), 1f, 0f);
            case ACTION_MUTE:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_neutral2_fillColor);
                return new Option(action, LocaleController.getString(R.string.SwipeMute), fill, title, icon(R.raw.ios_reveal_mute, 0xff9500, fill), 1f, 0f);
            case ACTION_UNMUTE:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_neutral2_fillColor);
                return new Option(action, LocaleController.getString(R.string.SwipeUnmute), fill, title, icon(R.raw.ios_reveal_unmute, 0, fill), 1f, 0f);
            case ACTION_DELETE:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_destructive_fillColor);
                return new Option(action, LocaleController.getString(R.string.SwipeDeleteChat), fill, title, icon(R.raw.ios_reveal_delete, 0, fill), 1f, 0f);
            case ACTION_ARCHIVE:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_inactive_fillColor);
                return new Option(action, LocaleController.getString(R.string.Archive), fill, title, icon(R.raw.ios_reveal_archive, 0xa9a9ad, fill), 1f, 2f);
            case ACTION_HIDE_ARCHIVE:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_inactive_fillColor);
                return new Option(action, org.telegram.ui.ios.IosStrings.ios("ChatList.HideAction", R.string.Hide), fill, title, icon(R.raw.ios_reveal_hide, 0xbdbdc2, fill), 1.1f, 2f);
            case ACTION_PIN_ARCHIVE: {
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_constructive_fillColor);
                final Option o = new Option(action, org.telegram.ui.ios.IosStrings.ios("ChatList.UnhideAction", R.string.SwipePin), fill, title, icon(R.raw.ios_reveal_hide, 0xbdbdc2, fill), 1f, -15f);
                o.flip = true;
                return o;
            }
            case ACTION_UNARCHIVE:
            default:
                fill = IosColors.get(IosColorTokens.list_itemDisclosureActions_inactive_fillColor);
                return new Option(ACTION_UNARCHIVE, LocaleController.getString(R.string.Unarchive), fill, title, icon(R.raw.ios_reveal_unarchive, 0xa9a9ad, fill), 0.52f, -6f);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Per-row state (kept on the DialogCell)
    // ---------------------------------------------------------------------------------------------

    public static final class Reveal {
        Option[] options;
        /** true: pills on the left (row moved right). */
        boolean left;
        long dialogId;
        float shapeWidth;
        boolean expanded;
        float expandedProgress;
        long expandedTime;

        float revealWidth() {
            final int n = options.length;
            return AndroidUtilities.dp(2 * EDGE_INSET + (n - 1) * SPACING) + n * shapeWidth;
        }
    }

    public static long dialogIdOf(Reveal r) {
        return r == null ? 0 : r.dialogId;
    }

    private static TextPaint titlePaint;
    private static Paint fillPaint;
    private static final RectF rect = new RectF();

    private static TextPaint titlePaint() {
        if (titlePaint == null) {
            titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            IosFonts.apply(titlePaint, TITLE_SIZE, IosFonts.Weight.REGULAR);
            titlePaint.setTextAlign(Paint.Align.CENTER);
            fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        }
        return titlePaint;
    }

    static Reveal makeReveal(long dialogId, boolean left, Option[] options) {
        final Reveal r = new Reveal();
        r.dialogId = dialogId;
        r.left = left;
        r.options = options;
        float maxTitle = 0;
        final TextPaint tp = titlePaint();
        for (Option o : options) {
            maxTitle = Math.max(maxTitle, tp.measureText(o.title));
        }
        float shape = AndroidUtilities.dp(SHAPE);
        if (maxTitle > shape - AndroidUtilities.dp(TITLE_PADDING)) {
            shape = (float) Math.ceil(maxTitle + AndroidUtilities.dp(TITLE_PADDING));
        }
        r.shapeWidth = shape;
        return r;
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    private static float revealCurve(float v) {
        return 1f - (float) Math.pow(1f - clamp01(v), REVEAL_RESPONSE);
    }

    /** Pill k (0 = primary, at the edge) slot in edge coordinates: returns {from, to} of the hit area. */
    private static void slotRange(Reveal r, int k, float d, float[] out) {
        final float S = r.shapeWidth;
        final float stride = S + AndroidUtilities.dp(SPACING);
        final float edge = AndroidUtilities.dp(EDGE_INSET);
        final float over = Math.max(0, d - r.revealWidth());
        final float half = AndroidUtilities.dp(SLOT_EXTRA) / 2f;
        if (k == 0) {
            out[0] = edge - half;
            out[1] = edge + S + over + half;
        } else {
            final float near = edge + k * stride + over;
            out[0] = near - half;
            out[1] = near + S + half;
        }
    }

    /**
     * Draws the uncovered pills of a row. {@code offset} is the content translation (positive: moved right).
     * Returns true while something is still animating.
     */
    public static boolean draw(Canvas canvas, View cell, Reveal r, float offset) {
        if (r == null || r.options == null || r.options.length == 0 || offset == 0) {
            return false;
        }
        boolean animating = false;
        final int w = cell.getMeasuredWidth();
        final int h = cell.getMeasuredHeight();
        final float d = Math.abs(offset);
        final int n = r.options.length;
        final float S = r.shapeWidth;
        final float shapeH = AndroidUtilities.dp(SHAPE);
        final float stride = S + AndroidUtilities.dp(SPACING);
        final float edge = AndroidUtilities.dp(EDGE_INSET);
        final float W = r.revealWidth();
        final float over = Math.max(0, d - W);
        final float overProgress = clamp01(over / AndroidUtilities.dp(EXPANDED_TRANSITION));
        final float overlap = AndroidUtilities.dp(REVEAL_START_OVERLAP);
        final float span = Math.max(1, AndroidUtilities.dp(REVEAL_START_OVERLAP + REVEAL_END_DISTANCE));

        final float targetExpanded = r.expanded ? 1f : 0f;
        if (r.expandedProgress != targetExpanded) {
            final long now = android.os.SystemClock.elapsedRealtime();
            final long dt = r.expandedTime == 0 ? 16 : Math.max(0, Math.min(32, now - r.expandedTime));
            r.expandedTime = now;
            final float step = dt / (float) EXPAND_DURATION;
            r.expandedProgress = targetExpanded > r.expandedProgress ? Math.min(1f, r.expandedProgress + step) : Math.max(0f, r.expandedProgress - step);
            animating = true;
        } else {
            r.expandedTime = 0;
        }
        final float expanded = org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT.getInterpolation(r.expandedProgress);

        final TextPaint tp = titlePaint();
        final Paint.FontMetrics fm = tp.getFontMetrics();
        final float titleH = (float) Math.ceil(fm.descent - fm.ascent);
        final float shapeY = (float) Math.floor((h - (shapeH + AndroidUtilities.dp(TITLE_SPACING) + titleH)) / 2f);

        canvas.save();
        if (r.left) {
            canvas.clipRect(0, 0, Math.min(d, w), h);
        } else {
            canvas.clipRect(w - Math.min(d, w), 0, w, h);
        }
        for (int k = n - 1; k >= 0; k--) {
            final Option o = r.options[r.left ? k : n - 1 - k];
            final boolean primary = k == 0;
            final boolean stretched = primary && over > 0.5f;
            final float rp = revealCurve((d - (edge + k * stride + S) + overlap) / span);

            // background range in edge coordinates
            final float bgNear;
            final float bgFar;
            if (stretched) {
                bgNear = edge;
                bgFar = edge + S + over;
            } else {
                bgNear = edge + k * stride + (primary ? 0 : over);
                bgFar = bgNear + S;
            }
            final float bgMid = (bgNear + bgFar) / 2f;
            float iconE = bgMid;
            if (primary && expanded > 0) {
                final float exp = bgFar - AndroidUtilities.dp(EXPANDED_ICON_INSET);
                iconE = bgMid + (exp - bgMid) * expanded;
            }
            final float contentAlpha = primary ? rp : rp * (1f - 0.3f * overProgress);
            final float scale = MIN_CONTENT_SCALE + (1f - MIN_CONTENT_SCALE) * rp;
            if (contentAlpha <= 0.001f) {
                resetTrigger(o);
                continue;
            }
            final float bgL = r.left ? bgNear : w - bgFar;
            final float bgR = r.left ? bgFar : w - bgNear;
            final float iconX = r.left ? iconE : w - iconE;
            final float slotCx = (bgL + bgR) / 2f;

            canvas.save();
            canvas.scale(scale, scale, slotCx, h / 2f);

            fillPaint.setColor(o.fill);
            fillPaint.setAlpha((int) (Color_alpha(o.fill) * contentAlpha));
            rect.set(bgL, shapeY, bgR, shapeY + shapeH);
            final float corner = AndroidUtilities.dp(CORNER);
            canvas.drawRoundRect(rect, corner, corner, fillPaint);

            if (o.icon != null) {
                float size = AndroidUtilities.dp(ICON_BASE * o.iconScale);
                if (size > AndroidUtilities.dp(ICON_MAX)) {
                    size = AndroidUtilities.dp(ICON_MAX) * 1.5f;
                }
                final float fraction = size / AndroidUtilities.dp(56);
                final float cy = shapeY + shapeH / 2f + AndroidUtilities.dp(6 + o.iconOffset) * fraction;
                o.icon.setBounds((int) (iconX - size / 2f), (int) (cy - size / 2f), (int) (iconX + size / 2f), (int) (cy + size / 2f));
                o.icon.setAlpha((int) (255 * contentAlpha));
                if (!o.triggered && Math.min(scale, contentAlpha) >= 0.1f) {
                    o.triggered = true;
                    o.icon.setCallback(cell);
                    o.icon.setProgress(0f, false);
                    o.icon.start();
                } else if (o.triggered && rp <= 0.01f) {
                    resetTrigger(o);
                }
                if (o.flip) {
                    canvas.save();
                    canvas.scale(1f, -1f, iconX, cy);
                    o.icon.draw(canvas);
                    canvas.restore();
                } else {
                    o.icon.draw(canvas);
                }
                if (o.icon.isRunning()) {
                    animating = true;
                }
            }

            final float titleAlpha = primary ? 1f - expanded : 1f;
            if (titleAlpha > 0) {
                tp.setColor(o.titleColor);
                tp.setAlpha((int) (Color_alpha(o.titleColor) * contentAlpha * titleAlpha));
                canvas.drawText(o.title, iconX, shapeY + shapeH + AndroidUtilities.dp(TITLE_SPACING) - fm.ascent, tp);
            }
            canvas.restore();
        }
        canvas.restore();
        return animating;
    }

    private static int Color_alpha(int c) {
        return (c >>> 24) & 0xFF;
    }

    private static void resetTrigger(Option o) {
        if (o.triggered) {
            o.triggered = false;
            if (o.icon != null) {
                o.icon.stop();
                o.icon.setProgress(0f, false);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Gesture controller (one per DialogsRecyclerView)
    // ---------------------------------------------------------------------------------------------

    public interface Host {
        /** Options for the row, outermost-last for the right side as in iOS; null / empty when it can't reveal. */
        Option[] getIosSwipeOptions(DialogCell cell, boolean left);

        void onIosSwipeAction(DialogCell cell, int action);

        /** A horizontal pan starting at x belongs to the folder tabs (iOS edge pan). */
        boolean isIosSwipeTabEdge(float x, float width);

        /** #83 X3: a fast horizontal swipe goes to the folder / tab pager; true = yield (the row stays closed). */
        default boolean yieldIosSwipeToPager() {
            return false;
        }
    }

    /** #83 X3: a horizontal move faster than this (dp/s) at the decision point is a page swipe, not a row swipe. */
    static final float PAGER_FLING_DP = 420f;

    private static final int STATE_IDLE = 0;
    private static final int STATE_MAYBE = 1;
    private static final int STATE_DRAGGING = 2;
    private static final int STATE_OPEN_TOUCH = 3;
    private static final int STATE_BLOCKED = 4;

    private final RecyclerView list;
    private final Host host;
    private final int touchSlop;
    private int state;
    private DialogCell touchCell;
    private DialogCell openCell;
    private float downX, downY, lastX;
    private float startOffset;
    private int tapAction;
    private VelocityTracker velocityTracker;
    private SpringAnimation spring;
    private final float[] tmp = new float[2];

    public IosChatListSwipe(@NonNull RecyclerView list, @NonNull Host host) {
        this.list = list;
        this.host = host;
        this.touchSlop = ViewConfiguration.get(list.getContext()).getScaledTouchSlop();
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && state != STATE_DRAGGING) {
                    close(true);
                }
            }
        });
    }

    public boolean isOpen() {
        return openCell != null;
    }

    private static float offsetOf(DialogCell cell) {
        return cell == null ? 0 : cell.iosRevealOffset;
    }

    private void setOffset(DialogCell cell, float value) {
        if (cell == null) {
            return;
        }
        final Reveal r = cell.iosReveal;
        if (r != null && r.options != null) {
            final float W = r.revealWidth();
            final boolean expanded = Math.abs(value) - W > AndroidUtilities.dp(EXPANDED_ACTIVATION);
            if (expanded != r.expanded) {
                r.expanded = expanded;
                if (state == STATE_DRAGGING) {
                    try {
                        cell.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                    } catch (Exception ignore) {}
                }
            }
        }
        cell.iosRevealOffset = value;
        cell.invalidate();
    }

    private void resetCell(DialogCell cell) {
        if (cell == null) {
            return;
        }
        if (cell.iosReveal != null && cell.iosReveal.options != null) {
            for (Option o : cell.iosReveal.options) {
                resetTrigger(o);
            }
        }
        cell.iosReveal = null;
        cell.iosRevealOffset = 0;
        cell.invalidate();
    }

    private void cancelSpring() {
        if (spring != null) {
            spring.cancel();
            spring = null;
        }
    }

    private void settle(DialogCell cell, float target, float velocity) {
        cancelSpring();
        if (cell == null) {
            return;
        }
        final float from = offsetOf(cell);
        if (from == target) {
            if (target == 0) {
                resetCell(cell);
                if (openCell == cell) {
                    openCell = null;
                }
            }
            return;
        }
        final FloatValueHolder holder = new FloatValueHolder(from);
        final SpringAnimation s = new SpringAnimation(holder);
        final SpringForce force = new SpringForce(target);
        force.setStiffness(SPRING_STIFFNESS);
        force.setDampingRatio((float) (SPRING_DAMPING / (2 * Math.sqrt(SPRING_STIFFNESS))));
        s.setSpring(force);
        s.setStartVelocity(velocity);
        s.setMinimumVisibleChange(0.5f);
        final long dialogId = cell.iosReveal != null ? cell.iosReveal.dialogId : 0;
        s.addUpdateListener((anim, value, v) -> {
            if (cell.iosReveal == null || cell.iosReveal.dialogId != dialogId || cell.getDialogId() != dialogId) {
                anim.cancel();
                resetCell(cell);
                return;
            }
            setOffset(cell, value);
        });
        s.addEndListener((anim, canceled, value, v) -> {
            if (spring == s) {
                spring = null;
            }
            if (!canceled && target == 0) {
                resetCell(cell);
                if (openCell == cell) {
                    openCell = null;
                }
            }
        });
        spring = s;
        s.start();
    }

    /** Closes the open row (on scroll, edit mode, list changes...). */
    public void close(boolean animated) {
        final DialogCell cell = openCell;
        if (cell == null) {
            return;
        }
        if (animated && cell.isAttachedToWindow()) {
            settle(cell, 0, 0);
        } else {
            cancelSpring();
            resetCell(cell);
            openCell = null;
        }
    }

    private DialogCell findCell(float x, float y) {
        final View child = list.findChildViewUnder(x, y);
        return child instanceof DialogCell ? (DialogCell) child : null;
    }

    private void track(MotionEvent e) {
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        }
        velocityTracker.addMovement(e);
    }

    private void releaseTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    private int hitOption(DialogCell cell, float x) {
        final Reveal r = cell.iosReveal;
        if (r == null || r.options == null) {
            return 0;
        }
        final float d = Math.abs(cell.iosRevealOffset);
        final float e = r.left ? x : cell.getMeasuredWidth() - x;
        if (e > d) {
            return 0;
        }
        final int n = r.options.length;
        for (int k = 0; k < n; k++) {
            slotRange(r, k, d, tmp);
            if (e >= tmp[0] && e <= tmp[1]) {
                return r.options[r.left ? k : n - 1 - k].action;
            }
        }
        return 0;
    }

    private void perform(DialogCell cell, int action) {
        try {
            host.onIosSwipeAction(cell, action);
        } catch (Exception e) {
            org.telegram.messenger.FileLog.e(e);
        }
    }

    public int onTouch(MotionEvent e) {
        final int action = e.getActionMasked();
        final float x = e.getX();
        final float y = e.getY();
        if (action == MotionEvent.ACTION_DOWN) {
            releaseTracker();
            track(e);
            downX = lastX = x;
            downY = y;
            tapAction = 0;
            if (openCell != null && (openCell.iosReveal == null || openCell.iosReveal.dialogId != openCell.getDialogId()
                    || !openCell.isAttachedToWindow() || openCell.iosRevealOffset == 0 && spring == null)) {
                cancelSpring();
                resetCell(openCell);
                openCell = null;
            }
            if (openCell != null) {
                final DialogCell cell = findCell(x, y);
                if (cell == openCell && cell.iosReveal != null) {
                    cancelSpring();
                    touchCell = cell;
                    startOffset = cell.iosRevealOffset;
                    tapAction = hitOption(cell, x - cell.getLeft());
                    state = STATE_OPEN_TOUCH;
                } else {
                    close(true);
                    touchCell = null;
                    state = STATE_BLOCKED;
                }
                return CONSUME;
            }
            touchCell = findCell(x, y);
            if (touchCell != null && touchCell.iosReveal != null) {
                resetCell(touchCell);
            }
            if (touchCell == null || host.isIosSwipeTabEdge(x, list.getMeasuredWidth())) {
                state = STATE_IDLE;
                touchCell = null;
                return PASS;
            }
            state = STATE_MAYBE;
            return PASS;
        }
        if (state == STATE_IDLE) {
            return PASS;
        }
        track(e);
        switch (action) {
            case MotionEvent.ACTION_MOVE: {
                final float dx = x - downX;
                final float dy = y - downY;
                if (state == STATE_MAYBE) {
                    if (list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE || Math.abs(dy) > touchSlop && Math.abs(dy) >= Math.abs(dx)) {
                        state = STATE_IDLE;
                        touchCell = null;
                        return PASS;
                    }
                    if (Math.abs(dx) > touchSlop * 2 && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        // #83 X3: harder row swipe — decide only after 2× slop; a fast pan belongs to the pager
                        if (velocityTracker != null) {
                            velocityTracker.computeCurrentVelocity(1000);
                            if (Math.abs(velocityTracker.getXVelocity()) > AndroidUtilities.dp(PAGER_FLING_DP) && host.yieldIosSwipeToPager()) {
                                state = STATE_IDLE;
                                touchCell = null;
                                return PASS;
                            }
                        }
                        final boolean left = dx > 0;
                        final Option[] options = touchCell == null || !touchCell.isAttachedToWindow() ? null : host.getIosSwipeOptions(touchCell, left);
                        if (options == null || options.length == 0) {
                            state = STATE_IDLE;
                            touchCell = null;
                            return PASS;
                        }
                        cancelSpring();
                        touchCell.iosReveal = makeReveal(touchCell.getDialogId(), left, options);
                        startOffset = 0;
                        downX = x;
                        openCell = touchCell;
                        state = STATE_DRAGGING;
                        if (list.getParent() != null) {
                            list.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        return START;
                    }
                    return PASS;
                }
                if (state == STATE_OPEN_TOUCH) {
                    if (Math.abs(dx) > touchSlop) {
                        state = STATE_DRAGGING;
                        downX = x;
                        if (list.getParent() != null) {
                            list.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    }
                    return CONSUME;
                }
                if (state == STATE_DRAGGING && touchCell != null && touchCell.iosReveal != null) {
                    float value = startOffset + (x - downX);
                    final float w = touchCell.getMeasuredWidth();
                    if (touchCell.iosReveal.left) {
                        value = Math.max(0, Math.min(w, value));
                    } else {
                        value = Math.min(0, Math.max(-w, value));
                    }
                    setOffset(touchCell, value);
                }
                lastX = x;
                return CONSUME;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                final int prev = state;
                state = STATE_IDLE;
                final DialogCell cell = touchCell;
                touchCell = null;
                if (prev == STATE_MAYBE) {
                    releaseTracker();
                    return PASS;
                }
                if (prev == STATE_BLOCKED) {
                    releaseTracker();
                    return CONSUME;
                }
                if (cell == null || cell.iosReveal == null) {
                    releaseTracker();
                    return CONSUME;
                }
                if (prev == STATE_OPEN_TOUCH) {
                    if (action == MotionEvent.ACTION_UP && tapAction != 0) {
                        perform(cell, tapAction);
                    }
                    settle(cell, 0, 0);
                    releaseTracker();
                    return CONSUME;
                }
                // dragging
                float velocity = 0;
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000);
                    velocity = velocityTracker.getXVelocity();
                }
                releaseTracker();
                final Reveal r = cell.iosReveal;
                final float sign = r.left ? 1f : -1f;
                final float d = Math.abs(cell.iosRevealOffset);
                final float W = r.revealWidth();
                final float v = velocity * sign;
                if (action == MotionEvent.ACTION_UP && r.expanded) {
                    final int primary = r.options[r.left ? 0 : r.options.length - 1].action;
                    perform(cell, primary);
                    settle(cell, 0, velocity);
                } else {
                    final float fling = AndroidUtilities.dp(500);
                    boolean open;
                    if (v > fling) {
                        open = true;
                    } else if (v < -fling) {
                        open = false;
                    } else {
                        open = d > W / 2f;
                    }
                    if (action == MotionEvent.ACTION_CANCEL && d < W / 2f) {
                        open = false;
                    }
                    if (open) {
                        r.expanded = false;
                        openCell = cell;
                        settle(cell, sign * W, velocity);
                    } else {
                        settle(cell, 0, velocity);
                    }
                }
                return CONSUME;
            }
            default:
                return state == STATE_MAYBE ? PASS : CONSUME;
        }
    }
}
