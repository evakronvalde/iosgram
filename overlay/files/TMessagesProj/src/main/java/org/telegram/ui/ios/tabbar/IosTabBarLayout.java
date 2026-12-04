package org.telegram.ui.ios.tabbar;

/**
 * 1:1 port of Telegram-iOS 13.2 tab bar layout math, in points (multiply by density at the call site).
 *
 * Sources (Telegram-iOS @24638bc69b):
 *  - submodules/TelegramUI/Components/TabBarLayout/Sources/TabBarItemsLayout.swift
 *      tabBarItemsLayout / tabBarSystemItemsLayout / tabBarLensSelectionFrame / tabBarItemIndex
 *  - submodules/TelegramUI/Components/TabBarLayout/Sources/TabBarAlignedRow.swift
 *      tabBarSearchButtonOrigin
 *  - submodules/TabBarUI/Sources/TabBarContollerNode.swift  (placement: bottom/side insets)
 *
 * Pure Java on purpose (no Android types): it is unit-tested on the JVM against values computed from the Swift
 * sources (research/tabbar/layout_tests.txt).
 */
public final class IosTabBarLayout {

    private IosTabBarLayout() {}

    public static final float ITEM_LENGTH = 56f;            // tabBarItemLength
    public static final float INNER_INSET = 4f;             // tabBarInnerInset
    public static final float COMPACT_ITEM_THICKNESS = 40f; // tabBarCompactItemThickness
    public static final float COMPACT_FILL_THRESHOLD = 60f;
    public static final float SYSTEM_BAR_THICKNESS = 62f;   // tabBarSystemBarThickness
    public static final float SYSTEM_ITEM_THICKNESS = 54f;  // tabBarSystemItemThickness
    public static final float BAR_THICKNESS = ITEM_LENGTH + INNER_INSET * 2f; // 64, non-system layout
    public static final float SEARCH_GAP = 8f;              // barHeight + 8 in TabBarComponent
    public static final float MAX_WIDTH_NON_SYSTEM = 500f;

    /** iOS 27 system layout placement (TabBarContollerNode.updateImpl). */
    public static final float SYSTEM_SIDE_INSET = 21f;
    public static final float SYSTEM_MIN_BOTTOM_INSET = 21f;
    public static final float SYSTEM_HOME_ALLOWANCE = 13f;

    /** Lens: selected content scale while the selection gesture is active (TabBarComponent: 1.15). */
    public static final float LIFTED_CONTENT_SCALE = 1.15f;
    /** Legacy (pre-iOS 26) lens: the blob grows by 2pt on each side while lifted (LiquidLensView). */
    public static final float LEGACY_LIFT_GROWTH = 2f;
    /** Double tap window (TabBarComponent: Timer 0.18s). */
    public static final long DOUBLE_TAP_MS = 180;
    /** Context gesture is cancelled after the finger moves this far (TabBarComponent: dist > 10). */
    public static final float CONTEXT_CANCEL_DISTANCE = 10f;
    /** ComponentTransition.spring(duration: 0.4) used for every selection change. */
    public static final long SELECTION_SPRING_MS = 400;
    /** LiquidLensView.lensHangTime (iOS 26 UIKit lens). */
    public static final long LENS_HANG_TIME_MS = 220;

    public static final class Result {
        public float width, height;
        public float[] x, y, w, h;   // item frames

        Result(int n) {
            x = new float[n];
            y = new float[n];
            w = new float[n];
            h = new float[n];
        }

        public int count() {
            return x.length;
        }
    }

    /** floorToScreenPixels with an explicit screen scale. */
    private static float floorPx(float v, float scale) {
        return (float) Math.floor(v * scale) / scale;
    }

    /** Non-system (compact / wide / iPad) horizontal layout. unboundItemWidths = title widths + 2*10. */
    public static Result itemsLayout(boolean isCompact, float[] unboundItemWidths, float availableLength, float scale) {
        final int count = unboundItemWidths.length;
        final float thickness = isCompact ? COMPACT_ITEM_THICKNESS : ITEM_LENGTH;
        final float[] lengths = new float[count];
        if (!isCompact && count != 0) {
            final float availableItemsLength = availableLength - INNER_INSET * 2f;
            final float equalLength = floorPx(availableItemsLength / count, scale);
            boolean allFit = true;
            float sum = 0;
            for (float v : unboundItemWidths) {
                if (v > equalLength) allFit = false;
                sum += v;
            }
            if (allFit) {
                for (int i = 0; i < count; i++) lengths[i] = equalLength;
            } else {
                final float weight = availableItemsLength / sum;
                for (int i = 0; i < count; i++) lengths[i] = floorPx(unboundItemWidths[i] * weight, scale);
            }
        } else if (isCompact && count != 0 && availableLength - (count * ITEM_LENGTH + INNER_INSET * 2f) < COMPACT_FILL_THRESHOLD) {
            final float equalLength = floorPx((availableLength - INNER_INSET * 2f) / count, scale);
            for (int i = 0; i < count; i++) lengths[i] = equalLength;
        } else {
            for (int i = 0; i < count; i++) lengths[i] = ITEM_LENGTH;
        }
        final Result r = new Result(count);
        float position = INNER_INSET;
        for (int i = 0; i < count; i++) {
            r.x[i] = position;
            r.y[i] = INNER_INSET;
            r.w[i] = lengths[i];
            r.h[i] = thickness;
            position += lengths[i];
        }
        r.width = position + INNER_INSET;
        r.height = thickness + INNER_INSET * 2f;
        return r;
    }

    /** iOS 27 portrait "system" layout. fittedItemWidths = title widths at the unselected font. */
    public static Result systemItemsLayout(float[] fittedItemWidths, float availableLength, boolean hasAccessory, float scale) {
        final int count = fittedItemWidths.length;
        if (count == 0) {
            final Result r = new Result(0);
            r.width = INNER_INSET * 2f;
            r.height = SYSTEM_BAR_THICKNESS;
            return r;
        }
        final boolean isFlexible = count > 3 || hasAccessory;
        final float sideInset = count > 4 ? 15f : 24f;
        final Float spacing = isFlexible ? null : 32f;
        final float padding = isFlexible ? 12f : 0f;
        final float gapCount = Math.max(count - 1, 0);
        float[] itemLengths = new float[count];
        float maxLen = 0;
        for (int i = 0; i < count; i++) {
            itemLengths[i] = Math.max(SYSTEM_ITEM_THICKNESS, fittedItemWidths[i] + padding);
            maxLen = Math.max(maxLen, itemLengths[i]);
        }
        final float barLength;
        if (spacing != null) {
            final float ideal = roundTo(sideInset * 2f + gapCount * spacing + count * maxLen, scale);
            barLength = Math.min(Math.max(ideal, 0f), availableLength);
        } else {
            barLength = availableLength;
        }
        final float initialItemsLength = barLength - sideInset * 2f;
        float totalLength = sum(itemLengths);
        final float clampedMaxLength = Math.min(Math.max(maxLen, 0f), initialItemsLength);
        final float equalLength = (initialItemsLength - gapCount * (spacing != null ? spacing : 2f)) / count;
        final float fittedLength = Math.min(clampedMaxLength, equalLength);
        float contentInset = sideInset;
        float itemsLength = initialItemsLength;
        if (spacing != null) {
            for (int i = 0; i < count; i++) itemLengths[i] = fittedLength;
            totalLength = fittedLength * count;
        } else {
            final boolean usesEqualLengths;
            Float cappedInset = null;
            if (gapCount > 0f && (initialItemsLength - totalLength) / gapCount < 14f) {
                usesEqualLengths = false;
                cappedInset = 14f;
            } else if (SYSTEM_ITEM_THICKNESS >= clampedMaxLength) {
                usesEqualLengths = true;
            } else {
                usesEqualLengths = clampedMaxLength <= equalLength;
                cappedInset = 18f;
            }
            if (cappedInset != null) {
                contentInset = Math.min(sideInset, cappedInset);
                itemsLength = barLength - contentInset * 2f;
            }
            if (usesEqualLengths) {
                final float length = count < 2 ? equalLength : Math.max(fittedLength, itemsLength / count - (contentInset - INNER_INSET));
                for (int i = 0; i < count; i++) itemLengths[i] = length;
                totalLength = length * count;
            } else if (totalLength < itemsLength) {
                final float factor = itemsLength / totalLength;
                for (int i = 0; i < count; i++) itemLengths[i] *= factor;
                totalLength = itemsLength;
            }
        }
        final float overflow = totalLength - itemsLength + (spacing != null ? gapCount * spacing : 0f);
        if (overflow > 0f) {
            final float reduction = overflow / count;
            for (int i = 0; i < count; i++) itemLengths[i] -= reduction;
            totalLength = itemsLength;
        }
        final float gap = gapCount > 0f ? (spacing != null ? spacing : (itemsLength - totalLength) / gapCount) : 0f;
        final float outset = contentInset - INNER_INSET;
        final Result r = new Result(count);
        float position = contentInset;
        for (int i = 0; i < count; i++) {
            r.x[i] = position - outset;
            r.y[i] = INNER_INSET;
            r.w[i] = itemLengths[i] + outset * 2f;
            r.h[i] = SYSTEM_ITEM_THICKNESS;
            position += itemLengths[i] + gap;
        }
        r.width = barLength;
        r.height = SYSTEM_BAR_THICKNESS;
        return r;
    }

    /**
     * tabBarLensSelectionFrame (horizontal axis). Returns {originX, length}; the lens spans the full bar height.
     * @param dragOrigin NaN when no drag is active.
     */
    public static float[] lensSelectionFrame(float barWidth, float itemX, float itemW, float itemH, boolean hasSelected, float dragOrigin, float dragItemLength) {
        float origin;
        float length;
        if (!Float.isNaN(dragOrigin)) {
            origin = dragOrigin;
            length = dragItemLength + INNER_INSET * 2f;
        } else if (hasSelected) {
            float x = itemX, w = itemW;
            if (w < itemH) {
                final float d = (float) Math.floor((itemH * 1.2f - w) * -0.5f);
                x += d;
                w -= d * 2f;
            }
            origin = x - INNER_INSET;
            length = w + INNER_INSET * 2f;
        } else {
            origin = 0f;
            length = ITEM_LENGTH;
        }
        origin = Math.max(0f, Math.min(origin, barWidth - length));
        return new float[]{origin, length};
    }

    /** tabBarItemIndex (horizontal): the containing item nearest to its centre, else the nearest item. */
    public static int itemIndexAt(float px, float py, Result layout) {
        int containing = -1, closest = -1;
        float containingD = Float.MAX_VALUE, closestD = Float.MAX_VALUE;
        for (int i = 0; i < layout.count(); i++) {
            final float d = Math.abs(px - (layout.x[i] + layout.w[i] * 0.5f));
            final boolean contains = px >= layout.x[i] && px < layout.x[i] + layout.w[i] && py >= layout.y[i] && py < layout.y[i] + layout.h[i];
            if (contains && d < containingD) {
                containing = i;
                containingD = d;
            }
            if (d < closestD) {
                closest = i;
                closestD = d;
            }
        }
        return containing >= 0 ? containing : closest;
    }

    public static float searchButtonOrigin(float tabsLength, float availableLength, float buttonLength, boolean isCompact) {
        return isCompact ? tabsLength + SEARCH_GAP : availableLength - buttonLength;
    }

    /**
     * Distance from the bottom of the screen to the bottom of the bar in the system layout, given the bottom safe
     * area. iOS: max(21, safeBottom - 13, keyboard + 8).
     *
     * Android adaptation (documented in MISMATCHES): a gesture-navigation inset plays the role of the home
     * indicator allowance; a three-button bar (inset > 32dp) cannot be overlapped, so the bar floats 8pt above it.
     */
    public static float systemBottomInset(float navBarInset) {
        if (navBarInset > 32f) {
            return navBarInset + 8f;
        }
        return Math.max(SYSTEM_MIN_BOTTOM_INSET, navBarInset - SYSTEM_HOME_ALLOWANCE);
    }

    /** compactNumericCountString (TelegramPresentationData/Sources/NumericFormat.swift). */
    public static String compactNumericCountString(int count, char decimalSeparator) {
        if (count >= 1000 * 1000) {
            final int remainder = (count % (1000 * 1000)) / (1000 * 100);
            return remainder != 0 ? (count / (1000 * 1000)) + "" + decimalSeparator + remainder + "M" : (count / (1000 * 1000)) + "M";
        } else if (count >= 1000) {
            final int remainder = (count % 1000) / 100;
            return remainder != 0 ? (count / 1000) + "" + decimalSeparator + remainder + "K" : (count / 1000) + "K";
        }
        return String.valueOf(count);
    }

    private static float roundTo(float v, float scale) {
        return (float) Math.floor(v * scale + 0.5f) / scale;
    }

    private static float sum(float[] a) {
        float s = 0;
        for (float v : a) s += v;
        return s;
    }
}
