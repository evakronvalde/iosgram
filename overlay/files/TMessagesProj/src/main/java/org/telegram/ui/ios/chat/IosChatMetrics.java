package org.telegram.ui.ios.chat;

import android.graphics.Path;
import android.graphics.RectF;

/**
 * Stage 5: Telegram-iOS chat screen metrics (TelegramUI/Components/Chat, TelegramPresentationData).
 *
 * Bubble (ChatMessageBubbleImages.swift messageBubbleImage, PresentationChatBubbleSettings.default):
 *  - corners: main radius 16, auxiliary (merged side) = main / 2 = 8 (BubbleSettingsController: aux = value / 2);
 *  - the tail hangs off the bottom corner of the sender side and is 6 pt wide; it is built, around the body corner
 *    (R, B), from a quadratic "drop" (R - 9, B - 8.5) -> (R + 4.5, B) -> (R + 18, B - 8.5) plus the square corner
 *    (R - 16.5 ... R, B - 17 ... B - 8), minus the ellipse (R ... R + 23, B - 19 ... B + 2);
 *  - only the last bubble of a group has a tail (neighbors .none / .bottom).
 * Text (ChatMessageItemLayoutConstants / font sizes at base 17): message 17, author / reply / forward 14,
 * date and status Regular 11 (ChatMessageDateAndStatusNode), service messages Regular 13 with Semibold names
 * (ServiceMessageStrings titleFont), date header Medium 13 in a 22 pt pill with 6 pt insets (ChatMessageDateHeader).
 */
public final class IosChatMetrics {

    private IosChatMetrics() {}

    public static final boolean ENABLED = true;

    public static final int BUBBLE_RADIUS = 16;
    public static final int MESSAGE_FONT_SIZE = 17;
    public static final float SERVICE_FONT_SIZE = 13f;
    public static final float DATE_FONT_SIZE = 13f;

    /** Merged-side corner of a bubble: iOS auxiliaryRadius = mainRadius / 2. */
    public static float auxiliaryRadius(float mainRadius) {
        return mainRadius / 2f;
    }

    /** Author name, reply and forward headers: floor(base * 14 / 17). */
    public static float nameSize(int fontSize) {
        return (float) Math.floor(fontSize * 14f / 17f);
    }

    /** Date and status inside the bubble: floor(base * 11 / 17). */
    public static float timeSize(int fontSize) {
        return (float) Math.floor(fontSize * 11f / 17f);
    }

    /** Service messages and date pills: 13 at the default base 17, scaled with the chat font size. */
    public static float serviceSize(int fontSize) {
        return Math.max(11f, (float) Math.floor(fontSize * 13f / 17f));
    }

    /**
     * One paint is shared by date pills (iOS Medium) and service messages (iOS Regular with Semibold names);
     * Medium keeps both readable and still lets the names stand out a little less than in upstream Bold.
     */
    public static android.graphics.Typeface serviceTypeface() {
        return org.telegram.ui.ios.IosFonts.medium();
    }

    // ---------------------------------------------------------------------------------------------
    // Tail
    // ---------------------------------------------------------------------------------------------

    private static final Path tmpDrop = new Path();
    private static final Path tmpCut = new Path();
    private static final RectF tmpRect = new RectF();

    /**
     * Adds the iOS tail to {@code bubble} (which already holds the body). {@code edgeX} is the body edge on the tail
     * side, {@code bottom} the body bottom, {@code u} the size of 1 pt in px; {@code right} = tail on the right
     * (outgoing). Uses Path.op, so call on the UI thread or on a single rendering thread.
     */
    public static synchronized void addTail(Path bubble, float edgeX, float bottom, float u, boolean right) {
        final float s = right ? u : -u;
        tmpDrop.rewind();
        tmpDrop.moveTo(edgeX - 9 * s, bottom - 8.5f * u);
        tmpDrop.quadTo(edgeX - 9 * s, bottom, edgeX + 4.5f * s, bottom);
        tmpDrop.quadTo(edgeX + 18 * s, bottom, edgeX + 18 * s, bottom - 8.5f * u);
        tmpDrop.close();
        tmpRect.set(Math.min(edgeX, edgeX - 16.5f * s), bottom - 17 * u, Math.max(edgeX, edgeX - 16.5f * s), bottom - 8 * u);
        tmpDrop.addRect(tmpRect, Path.Direction.CW);
        tmpCut.rewind();
        tmpRect.set(Math.min(edgeX, edgeX + 23 * s), bottom - 19 * u, Math.max(edgeX, edgeX + 23 * s), bottom + 2 * u);
        tmpCut.addOval(tmpRect, Path.Direction.CW);
        tmpDrop.op(tmpCut, Path.Op.DIFFERENCE);
        bubble.op(tmpDrop, Path.Op.UNION);
    }
}
