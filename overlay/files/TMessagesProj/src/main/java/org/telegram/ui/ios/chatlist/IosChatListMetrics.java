package org.telegram.ui.ios.chatlist;

import android.graphics.Paint;
import android.view.animation.Interpolator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ios.IosColors;

public final class IosChatListMetrics {
    public static final int AVATAR_LEFT = 16;
    public static final int AVATAR_SIZE = 60;
    public static final int AVATAR_TOP = 8;
    public static final float BADGE_HEIGHT = 20.0f;
    public static final float BADGE_ICON_SIZE = 20.0f;
    public static final long BADGE_POP_DURATION = 320;
    public static final Interpolator BADGE_POP_INTERPOLATOR = new Interpolator() { // from class: org.telegram.ui.ios.chatlist.IosChatListMetrics$$ExternalSyntheticLambda0
        @Override // android.animation.TimeInterpolator
        public final float getInterpolation(float f) {
            return IosChatListMetrics.lambda_static_0(f);
        }
    };
    public static final float BADGE_TEXT_SIZE = 12.0f;
    public static final float BADGE_TOP = 38.3f;
    public static final float CHECKS_DATE_GAP = 5.0f;
    public static final float CHECKS_PAIR_OFFSET = 4.0f;
    public static final float CHECKS_TOP = 13.3f;
    public static final int CONTENT_LEFT = 86;
    public static final float DATE_BASELINE = 23.1f;
    public static final float DATE_SIZE = 14.0f;
    public static final int EDIT_CHECK_SIZE = 26;
    public static final int EDIT_CHECK_X = 11;
    public static final int EDIT_DURATION = 300;
    public static final int EDIT_OFFSET = 38;
    public static final int EMOJI_STATUS_SIZE = 20;
    public static final boolean ENABLED = true;
    public static final int MESSAGE_PADDING_START = 80;
    public static final float MUTE_CENTER_Y = 18.6f;
    public static final float MUTE_X_FROM_TITLE_END = -2.0f;
    public static final int NAV_BUTTON_HEIGHT = 44;
    public static final int NAV_ICON_CELL = 44;
    public static final int NAV_SIDE_INSET = 16;
    public static final int NAV_TEXT_INSET = 12;
    public static final float NAV_TEXT_SIZE = 17.0f;
    public static final float NAV_TITLE_SIZE = 17.0f;
    public static final float ONLINE_INSET = 2.0f;
    public static final float ONLINE_RING = 2.0f;
    public static final float ONLINE_SIZE = 14.0f;
    public static final int RIGHT_INSET = 16;
    public static final int ROW_HEIGHT = 76;
    public static final int STORIES_AVATAR_SIZE = 52;
    public static final float STORIES_ITEM_PITCH = 74.0f;
    public static final float TABS_BADGE_GAP = 4.0f;
    public static final float TABS_BADGE_HEIGHT = 18.0f;
    public static final float TABS_BADGE_INSET = 4.0f;
    public static final float TABS_BADGE_TEXT_SIZE = 14.0f;
    public static final int TABS_CAPSULE_HEIGHT = 44;
    public static final int TABS_CAPSULE_INSET = 16;
    public static final float TABS_MIN_SPACING = 26.0f;
    public static final float TABS_SELECTION_HEIGHT = 36.0f;
    public static final float TABS_SELECTION_PAD = 10.0f;
    public static final float TABS_SIDE_INSET = 14.0f;
    public static final float TABS_TEXT_SIZE = 14.0f;
    public static final float TEXT_BASELINE = 43.9f;
    public static final float TEXT_LINE_STEP = 19.0f;
    public static final float TEXT_SIZE = 15.0f;
    public static final float TITLE_BASELINE = 23.6f;
    public static final float TITLE_SIZE = 16.0f;
    public static final float VERIFIED_TOP = 9.6f;

    static float lambda_static_0(float f) {
        if (f < 0.625f) {
            float f2 = 1.0f - (f / 0.625f);
            return (1.0f - (f2 * f2)) * 1.2f;
        }
        float f3 = 1.0f - ((f - 0.625f) / 0.375f);
        return 1.2f - ((1.0f - (f3 * f3)) * 0.2f);
    }

    private IosChatListMetrics() {
    }

    public static int listBackground() {
        return IosColors.get(250);
    }

    public static int topForBaseline(Paint paint, float f) {
        return Math.round(AndroidUtilities.dpf2(f) + paint.getFontMetricsInt().ascent);
    }

    public static float measureBadgeText(Paint paint, String str) {
        if (str == null || str.isEmpty()) {
            return 0.0f;
        }
        String str2 = "8";
        if (str.length() >= 2) {
            str2 = str.substring(0, str.length() - 1) + "8";
        }
        return paint.measureText(str2);
    }
}
