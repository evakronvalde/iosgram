package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import java.util.ArrayList;
import java.util.Iterator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LiteMode;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_stars$TL_starGiftUnique;
import org.telegram.ui.ActionBar.Theme$;
import org.telegram.ui.ChatActivity$;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.PhotoViewer$$ExternalSyntheticApiModelOutline0;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramProfileV2Effects {
    private static final float CANONICAL_AVATAR_END_Y = 23.0f;
    private static final float CANONICAL_AVATAR_RADIUS = 50.0f;
    private static final float CANONICAL_AVATAR_START_Y = 123.0f;
    private static final float CANONICAL_ISLAND_BOTTOM = 37.0f;
    private static final float NECK_JOIN_START = 0.299f;
    private static final float[][] SIDE_GIFT_SLOTS = null;
    private static final float[][] SUCTION_NECK_TABLE = null;

    public static final class GiftOrbitsController {
        private OnOrbitGiftClickListener clickListener;
        private float downX;
        private float downY;
        private boolean draggingOrbit;
        private final View hostView;
        private long lastStepMs;
        private int lastTickStep;
        private long openStartMs;
        private final ArrayList<OrbitGiftSlot> slots;
        private float spinAngleRad;
        private float spinVelocityRad;

        public GiftOrbitsController(View r3) {
            this.slots = new ArrayList(6);
            this.hostView = r3;
        }

        public void setOnGiftClickListener(OnOrbitGiftClickListener r1) {
            this.clickListener = r1;
        }

        public boolean hasGifts() {
            return !this.slots.isEmpty();
        }

        public void onAttached() {
            int r0 = 0;
        L4:
            if (r0 >= this.slots.size()) goto L6;
            this.slots.get(r0).imageReceiver.onAttachedToWindow();
            r0 = r0 + 1;
            goto L4
        }

        public void onDetached() {
            int r0 = 0;
        L4:
            if (r0 >= this.slots.size()) goto L6;
            this.slots.get(r0).imageReceiver.onDetachedFromWindow();
            r0 = r0 + 1;
            goto L4
        }

        public void bindGifts(StarsController.GiftsList r15) {
            ArrayList r0 = new ArrayList(6);
            int r2 = 0;
            if (r15 == null) goto L40;
            if (r15.gifts == null) goto L40;
            int r3 = 0;
        L8:
            if (r3 >= 2) goto L40;
            if (r0.size() >= 6) goto L40;
            int r4 = 0;
        L13:
            if (r4 >= r15.gifts.size()) goto L38;
            if (r0.size() >= 6) goto L38;
            TL_stars.SavedStarGift r5 = r15.gifts.get(r4);
            if (r5 == null) goto L37;
            if (r5.unsaved == true) goto L37;
            if (r5.gift == null) goto L37;
            if (r5.gift.getDocument() == null) goto L37;
            if (r5.pinned_to_top == false) goto L27;
        L29:
            boolean r6 = true;
        L30:
            if (r3 != 0) goto L32;
            if (r6 == false) goto L32;
        L36:
            r0.add(r5);
        L32:
            if (r3 != 1) goto L37;
            if (r6 == true) goto L37;
            if (r0.contains(r5) == true) goto L37;
        L27:
            if ((r5.gift instanceof TL_stars$TL_starGiftUnique) == true) goto L29;
            r6 = false;
        L37:
            r4 = r4 + 1;
        L38:
            r3 = r3 + 1;
        L40:
            if (r0.size() != this.slots.size()) goto L50;
            int r16 = 0;
        L43:
            if (r16 >= r0.size()) goto L49;
            if (((TL_stars.SavedStarGift) r0.get(r16)).saved_id != this.slots.get(r16).savedGift.saved_id) goto L50;
            if (((TL_stars.SavedStarGift) r0.get(r16)).msg_id != this.slots.get(r16).savedGift.msg_id) goto L50;
            r16 = r16 + 1;
            goto L43
        L49:
            return;
        L50:
            onDetached();
            this.slots.clear();
        L52:
            if (r2 >= r0.size()) goto L58;
            TL_stars.SavedStarGift r12 = (TL_stars.SavedStarGift) r0.get(r2);
            OrbitGiftSlot r17 = new OrbitGiftSlot(this.hostView, r12, r2, r0.size());
            TLRPC.Document r1 = r12.gift.getDocument();
            r17.imageReceiver.setImage(ImageLocation.getForDocument(r1), "44_44", ImageLocation.getForDocument(FileLoader.getClosestPhotoSizeWithSize(r1.thumbs, 90), r1), "44_44", null, 0, null, r12, 0);
            if (this.hostView.isAttachedToWindow() == false) goto L56;
            r17.imageReceiver.onAttachedToWindow();
        L56:
            this.slots.add(r17);
            r2 = r2 + 1;
            goto L52
        L58:
            if (this.openStartMs != 0) goto L60;
            this.openStartMs = SystemClock.uptimeMillis();
        L60:
            this.hostView.invalidate();
        }

        public void stepAndProject(float r25, float r26, float r27, float r28, float r29, float r30) {
            if (this.slots.isEmpty() == true) goto L56;
            long r1 = SystemClock.uptimeMillis();
            if (this.openStartMs != 0) goto L7;
            this.openStartMs = r1;
        L7:
            long r3 = this.lastStepMs;
            if (r3 != 0) goto L10;
            this.lastStepMs = r1;
            r3 = r1;
        L10:
            float r4 = Math.min(0.05f, Math.max(0.0f, (r1 - r3) / 1000.0f));
            this.lastStepMs = r1;
            float r9 = 1.0f;
            if (this.draggingOrbit == false) goto L13;
        L19:
            float r2 = IosgramProfileV2Effects.UtilitiesClamp01((r1 - this.openStartMs) / 480.0f);
            float r5 = 1.0f - ((float) Math.pow(1.0d - ((double) r2), 3.0d));
            float r6 = IosgramProfileV2Effects.UtilitiesClamp01(r29 / 0.7f);
            float r7 = 1.0f - (r6 * r6);
            float r10 = (0.8f * r30) + 1.0f;
            float r11 = ((1.0f - r6) * r5) * (1.0f - IosgramProfileV2Effects.UtilitiesClamp01(1.4f * r30));
            int r12 = IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS().length;
            float r15 = 0.0f;
            float r8 = (float) ((((double) this.spinAngleRad) / 6.283185307179586d) * ((double) r12));
            int r13 = this.hostView.getWidth();
            float r14 = AndroidUtilities.dpf2(26.0f);
            int r16 = 0;
        L21:
            if (r16 >= this.slots.size()) goto L45;
            OrbitGiftSlot r17 = this.slots.get(r16);
            float r19 = r9;
            float r18 = r12;
            float r20 = (r16 + r8) % r18;
            if (r20 >= r15) goto L25;
            r20 = r20 + r18;
        L25:
            double r110 = r20;
            float r21 = r10;
            int r22 = ((int) Math.floor(r110)) % r12;
            int r111 = (r22 + 1) % r12;
            float r23 = r20 - ((float) Math.floor(r110));
            float r112 = (r23 * r23) * (3.0f - (r23 * 2.0f));
            float r24 = IosgramProfileV2Effects.lerp(IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS()[r22][0], IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS()[r111][0], r112);
            float r210 = r2;
            float r31 = IosgramProfileV2Effects.lerp(IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS()[r22][1], IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS()[r111][1], r112);
            float r32 = IosgramProfileV2Effects.lerp(IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS()[r22][2], IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS()[r111][2], r112);
            float r33 = r25 + ((((r24 * r27) * r5) * r7) * r21);
            float r34 = r26 + ((((r31 * r27) * r5) * r7) * r21);
            if (r13 <= 0) goto L28;
            r33 = Math.max(r14, Math.min(r13 - r14, r33));
        L28:
            float r35 = Math.max(r28, r34);
            r17.drawX = r33;
            r17.drawY = r35;
            if (Math.abs(r33 - r25) >= (1.18f * r27)) goto L31;
        L33:
            boolean r36 = true;
        L34:
            if (r36 == false) goto L36;
            float r37 = -1.0f;
        L37:
            r17.depthZ = r37;
            float r113 = 0.55f;
            float r38 = r32 * ((0.45f * r7) + 0.55f);
            if (r36 == false) goto L40;
            float r39 = 0.82f;
        L41:
            r17.drawScale = r38 * r39;
            if (r36 == true) goto L44;
            r113 = 0.96f;
        L44:
            r17.drawAlpha = r113 * r11;
            r16 = r16 + 1;
            r9 = r19;
            r10 = r21;
            r2 = r210;
            r15 = 0.0f;
            goto L21
        L40:
            r39 = r19;
            goto L41
        L36:
            r37 = r19;
            goto L37
        L31:
            if (r6 > 0.08f) goto L33;
            r36 = false;
            goto L34
        L45:
            float r211 = r2;
            float r114 = r9;
            float r40 = (float) (6.283185307179586d / ((double) IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS().length));
            if (this.draggingOrbit == false) goto L48;
        L50:
            boolean r115 = false;
        L52:
            if (r211 >= r114) goto L54;
        L57:
            this.hostView.postInvalidateOnAnimation();
            return;
        L54:
            if (Math.abs(this.spinVelocityRad) > 0.015f) goto L57;
            if (r115 == true) goto L57;
            return;
        L48:
            if (Math.abs((Math.round(this.spinAngleRad / r40) * r40) - this.spinAngleRad) <= 0.004f) goto L50;
            r115 = true;
            goto L52
        L13:
            if (Math.abs(this.spinVelocityRad) <= 0.015f) goto L15;
            float r41 = this.spinAngleRad;
            float r116 = this.spinVelocityRad;
            this.spinAngleRad = r41 + (r116 * r4);
            this.spinVelocityRad = r116 * ((float) Math.pow(0.05d, r4));
            goto L19
        L15:
            this.spinVelocityRad = 0.0f;
            float r42 = (float) (6.283185307179586d / ((double) IosgramProfileV2Effects.m4002$$Nest$sfgetSIDE_GIFT_SLOTS().length));
            float r117 = Math.round(this.spinAngleRad / r42) * r42;
            float r43 = r117 - this.spinAngleRad;
            if (Math.abs(r43) <= 0.003f) goto L18;
            this.spinAngleRad += r43 * Math.min(1.0f, r4 * 10.0f);
            goto L19
        L18:
            this.spinAngleRad = r117;
            goto L19
        }

        public void drawHemisphere(Canvas r10, boolean r11) {
            if (this.slots.isEmpty() == true) goto L16;
            float r0 = AndroidUtilities.dpf2(36.0f);
            int r2 = 0;
        L6:
            if (r2 >= this.slots.size()) goto L21;
            OrbitGiftSlot r3 = this.slots.get(r2);
            if (r3.depthZ < 0.0f) goto L10;
            boolean r4 = true;
        L11:
            if (r4 != r11) goto L15;
            if (r3.drawAlpha <= 0.02f) goto L15;
            float r5 = r3.drawScale * r0;
            r3.imageReceiver.setAlpha(r3.drawAlpha);
            float r7 = 0.5f * r5;
            r3.imageReceiver.setImageCoords(r3.drawX - r7, r3.drawY - r7, r5, r5);
            r3.imageReceiver.draw(r10);
        L15:
            r2 = r2 + 1;
            goto L6
        L10:
            r4 = false;
            goto L11
        L21:
            return;
        }

        public boolean onTouchEvent(MotionEvent r8, float r9, float r10, float r11, float r12, float r13) {
            if (this.slots.isEmpty() == false) goto L5;
        L57:
            this.draggingOrbit = false;
            return false;
        L5:
            if (r12 > 0.65f) goto L57;
            if (r13 > 0.4f) goto L57;
            float r14 = r8.getX();
            float r15 = r8.getY();
            int r16 = r8.getActionMasked();
            if (r16 == 0) goto L44;
            if (r16 == 1) goto L34;
            if (r16 != 2) goto L14;
            float r17 = r14 - this.downX;
            float r18 = r15 - this.downY;
            if (this.draggingOrbit == true) goto L26;
            if (Math.abs(r17) <= AndroidUtilities.touchSlop) goto L26;
            if (Math.abs(r17) <= (Math.abs(r18) * 1.25f)) goto L26;
            this.draggingOrbit = true;
            if (this.hostView.getParent() == null) goto L26;
            this.hostView.getParent().requestDisallowInterceptTouchEvent(true);
        L26:
            if (this.draggingOrbit == false) goto L43;
            float r19 = (r14 - this.downX) / Math.max(AndroidUtilities.dpf2(80.0f), r11 * 1.3f);
            float r20 = this.spinAngleRad + r19;
            this.spinAngleRad = r20;
            this.spinVelocityRad = r19 * 35.0f;
            this.downX = r14;
            this.downY = r15;
            int r21 = (int) Math.floor(r20 / 0.55f);
            if (r21 == this.lastTickStep) goto L31;
            this.lastTickStep = r21;
            this.hostView.performHapticFeedback(4);     // Catch: Throwable -> L59
        L31:
            this.hostView.invalidate();
            return true;
        L43:
            return this.draggingOrbit;
        L14:
            if (r16 != 3) goto L43;
            this.draggingOrbit = false;
            goto L43
        L34:
            if (this.draggingOrbit == true) goto L41;
            OrbitGiftSlot r22 = findHitSlot(r14, r15);
            if (r22 == null) goto L41;
            OnOrbitGiftClickListener r23 = this.clickListener;
            if (r23 == null) goto L41;
            r23.onGiftClick(r22.savedGift);
            return true;
        L41:
            this.draggingOrbit = false;
            goto L43
        L44:
            OrbitGiftSlot r24 = findHitSlot(r14, r15);
            float r110 = r15 - r10;
            float r25 = (float) Math.hypot(r14 - r9, r110);
            if (r24 == null) goto L47;
        L53:
            this.downX = r14;
            this.downY = r15;
            this.draggingOrbit = false;
            this.lastTickStep = (int) Math.floor(this.spinAngleRad / 0.55f);
            if (r24 == null) goto L56;
            return true;
        L56:
            return false;
        L47:
            if (r25 > (0.95f * r11)) goto L49;
        L52:
            return false;
        L49:
            if (r25 >= (1.95f * r11)) goto L52;
            if (Math.abs(r110) < (r11 * 1.1f)) goto L53;
            goto L52
        }

        public OrbitGiftSlot findHitSlot(float r8, float r9) {
            float r0 = AndroidUtilities.dpf2(24.0f);
            OrbitGiftSlot r1 = null;
            float r2 = -99.0f;
            int r3 = 0;
        L4:
            if (r3 >= this.slots.size()) goto L13;
            OrbitGiftSlot r4 = this.slots.get(r3);
            if (r4.drawAlpha <= 0.15f) goto L12;
            float r5 = r8 - r4.drawX;
            float r6 = r9 - r4.drawY;
            if (((r5 * r5) + (r6 * r6)) > (r0 * r0)) goto L12;
            if (r4.depthZ < r2) goto L12;
            r2 = r4.depthZ;
            r1 = r4;
        L12:
            r3 = r3 + 1;
            goto L4
        L13:
            return r1;
        }
    }

    public static class HeaderBackdropView extends View {
        private static final float[][] HALO_POINTS = null;
        private float avatarCenterX;
        private float avatarCenterY;
        private float cachedAvatarCx;
        private float cachedAvatarCy;
        private int cachedCenter;
        private int cachedEdge;
        private LinearGradient cachedFadeMask;
        private float cachedFirstCardTop;
        private int cachedH;
        private int cachedPageBg;
        private RadialGradient cachedRadial;
        private int cachedW;
        private int centerColor;
        private float clubBeatPulse;
        private final Paint clubPaint;
        private float collapseProgress;
        private final int currentAccount;
        private int edgeColor;
        private float expandProgress;
        private float firstCardTopY;
        private final Paint gradientPaint;
        private boolean hasActiveColor;
        private long lastClubFrameMs;
        private float musicClubFactor;
        private boolean musicClubTarget;
        private int pageBgColor;
        private AnimatedEmojiDrawable patternDrawable;
        private long patternEmojiId;

        static {
            HALO_POINTS = new float[][]{new float[]{-92.0f, -44.0f, 22.0f, 0.28f}, new float[]{92.0f, -44.0f, 22.0f, 0.28f}, new float[]{-124.0f, 4.0f, 20.0f, 0.22f}, new float[]{124.0f, 4.0f, 20.0f, 0.22f}, new float[]{-84.0f, 48.0f, 21.0f, 0.25f}, new float[]{84.0f, 48.0f, 21.0f, 0.25f}, new float[]{-44.0f, -72.0f, 18.0f, 0.2f}, new float[]{44.0f, -72.0f, 18.0f, 0.2f}, new float[]{-148.0f, -38.0f, 16.0f, 0.15f}, new float[]{148.0f, -38.0f, 16.0f, 0.15f}, new float[]{-140.0f, 52.0f, 16.0f, 0.14f}, new float[]{140.0f, 52.0f, 16.0f, 0.14f}};
        }

        public HeaderBackdropView(Context r2, int r3) {
            super(r2);
            this.pageBgColor = -855305;
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.gradientPaint = r4;
            Paint r5 = new Paint(1);
            IosFonts.onNewPaint(r5);
            this.clubPaint = r5;
            this.cachedFirstCardTop = -1.0f;
            this.cachedAvatarCx = -1.0f;
            this.cachedAvatarCy = -1.0f;
            this.currentAccount = r3;
        }

        public boolean hasHeaderColor() {
            if (this.hasActiveColor == true) goto L5;
            return false;
        L5:
            if (IosgramProfileV2Effects.headerColorCollapsePresence(this.collapseProgress) <= 0.02f) goto L10;
            return true;
        L10:
            return false;
        }

        public float currentColorPresence() {
            if (this.hasActiveColor == true) goto L5;
            return 0.0f;
        L5:
            return IosgramProfileV2Effects.headerColorCollapsePresence(this.collapseProgress);
        }

        public int getCenterColor() {
            return this.centerColor;
        }

        public int getEdgeColor() {
            return this.edgeColor;
        }

        public void setBackdropColors(boolean r2, int r3, int r4, int r5) {
            if (this.hasActiveColor == r2) goto L5;
        L11:
            this.hasActiveColor = r2;
            this.centerColor = r3 | (-16777216);
            this.edgeColor = r4 | (-16777216);
            this.pageBgColor = r5 | (-16777216);
            this.cachedRadial = null;
            this.cachedFadeMask = null;
            invalidate();
            return;
        L5:
            if (this.centerColor != r3) goto L11;
            if (this.edgeColor != r4) goto L11;
            if (this.pageBgColor != r5) goto L11;
        }

        public void setPatternEmojiId(long r3) {
            if (this.patternEmojiId != r3) goto L5;
            return;
        L5:
            AnimatedEmojiDrawable r0 = this.patternDrawable;
            if (r0 == null) goto L8;
            r0.removeView(this);
            this.patternDrawable = null;
        L8:
            this.patternEmojiId = r3;
            if (r3 == 0) goto L11;
            AnimatedEmojiDrawable r4 = AnimatedEmojiDrawable.make(this.currentAccount, 3, r3);
            this.patternDrawable = r4;
            r4.addView(this);
        L11:
            invalidate();
        }

        public void updateGeometry(float r3, float r4, float r5, float r6, float r7) {
            if (Math.abs(this.firstCardTopY - r5) <= 0.5f) goto L5;
        L9:
            boolean r0 = true;
        L10:
            this.avatarCenterX = r3;
            this.avatarCenterY = r4;
            this.firstCardTopY = r5;
            this.collapseProgress = r6;
            this.expandProgress = r7;
            if (r0 == false) goto L13;
            this.cachedRadial = null;
            this.cachedFadeMask = null;
        L13:
            invalidate();
            return;
        L5:
            if (Math.abs(this.avatarCenterX - r3) > 0.5f) goto L9;
            if (Math.abs(this.avatarCenterY - r4) > 0.5f) goto L9;
            r0 = false;
            goto L10
        }

        public void setMusicClubActive(boolean r3) {
            if (this.musicClubTarget == r3) goto L6;
            this.musicClubTarget = r3;
            this.lastClubFrameMs = SystemClock.uptimeMillis();
            invalidate();
            return;
        }

        public float getAvatarBeatScale() {
            if (this.musicClubFactor > 0.005f) goto L5;
        L8:
            return 1.0f;
        L5:
            if (LiteMode.isEnabled(4112) == false) goto L8;
            return ((this.musicClubFactor * 0.045f) * this.clubBeatPulse) + 1.0f;
        }

        @Override // android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            AnimatedEmojiDrawable r0 = this.patternDrawable;
            if (r0 == null) goto L6;
            r0.addView(this);
            return;
        }

        @Override // android.view.View
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            AnimatedEmojiDrawable r0 = this.patternDrawable;
            if (r0 == null) goto L6;
            r0.removeView(this);
            return;
        }

        /* JADX WARN: Failed to calculate best type for var: r13v10 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v10 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r13v15 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v15 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r13v16 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v16 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r36v0 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r36v0 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r36v2 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r36v2 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r36v4 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r36v4 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r3v6 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r3v6 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r3v7 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r3v7 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r3v8 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r3v8 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /* JADX WARN: Failed to calculate best type for var: r9v19 ??
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r9v19 ??, new type: double
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
        	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
        	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 7 more
         */
        /*  JADX ERROR: Types fix failed
            jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v2 ??, new type: long
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryPossibleTypes(FixTypesVisitor.java:186)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.deduceType(FixTypesVisitor.java:245)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryDeduceTypes(FixTypesVisitor.java:224)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
            Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
            	... 5 more
            */
        @Override // android.view.View
        protected void onDraw(android.graphics.Canvas r45) {
            /*  JADX ERROR: Simple mode code generation failed
                jadx.core.utils.exceptions.CodegenException: Error generate insn: 0x0139: MOVE (r36v4 ?? I:??[long, double]) = (4652007308841189376(0x408f400000000000, double:1000.0) ??[long, double]) A[DECLARE_VAR] in method: org.telegram.ui.iosgram.IosgramProfileV2Effects.HeaderBackdropView.onDraw(android.graphics.Canvas):void, file: /home/user/workspace/r8_recovery_33e_dex/classes8.dex
                	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:310)
                	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:273)
                	at jadx.core.codegen.MethodGen.generateSimpleCode(MethodGen.java:348)
                	at jadx.core.codegen.MethodGen.addSimpleMethodCode(MethodGen.java:316)
                	at jadx.core.codegen.MethodGen.addInstructions(MethodGen.java:279)
                	at jadx.core.codegen.ClassGen.addMethodCode(ClassGen.java:420)
                	at jadx.core.codegen.ClassGen.addMethod(ClassGen.java:345)
                	at jadx.core.codegen.ClassGen.lambda$addInnerClsAndMethods$3(ClassGen.java:299)
                	at java.base/java.util.stream.ForEachOps$ForEachOp$OfRef.accept(ForEachOps.java:183)
                	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
                	at java.base/java.util.stream.SortedOps$RefSortingSink.end(SortedOps.java:395)
                	at java.base/java.util.stream.Sink$ChainedReference.end(Sink.java:258)
                Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.ArgType.getPrimitiveType()" because "type" is null
                	at jadx.core.codegen.ClassGen.useType(ClassGen.java:564)
                	at jadx.core.codegen.InsnGen.useType(InsnGen.java:269)
                	at jadx.core.codegen.InsnGen.declareVar(InsnGen.java:166)
                	at jadx.core.codegen.InsnGen.declareVar(InsnGen.java:159)
                	at jadx.core.codegen.InsnGen.assignVar(InsnGen.java:152)
                	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:299)
                	... 11 more
                */
            /*
                Method dump skipped, instruction units count: 1052
                To view this dump add '--comments-level debug' option
            */
            throw new UnsupportedOperationException("Method not decompiled: org.telegram.ui.iosgram.IosgramProfileV2Effects.HeaderBackdropView.onDraw(android.graphics.Canvas):void");
        }

        private static int boostNeon(int r2, float r3) {
            float[] r0 = new float[3];
            Color.colorToHSV(r2, r0);
            r0[0] = ((r0[0] + r3) + 360.0f) % 360.0f;
            r0[1] = Math.min(1.0f, Math.max(0.65f, r0[1] * 1.25f));
            r0[2] = 1.0f;
            return Color.HSVToColor(r0);
        }
    }

    public interface OnOrbitGiftClickListener {
        void onGiftClick(TL_stars.SavedStarGift r1);
    }

    public static final class OrbitGiftSlot {
        public float depthZ;
        public float drawAlpha;
        public float drawScale;
        public float drawX;
        public float drawY;
        public final ImageReceiver imageReceiver;
        public final TL_stars.SavedStarGift savedGift;
        public final int slotIndex;
        public final int totalSlots;

        OrbitGiftSlot(View r1, TL_stars.SavedStarGift r2, int r3, int r4) {
            this.savedGift = r2;
            this.slotIndex = r3;
            this.totalSlots = Math.max(1, r4);
            ImageReceiver r5 = new ImageReceiver(r1);
            this.imageReceiver = r5;
            r5.setAllowStartLottieAnimation(false);
            r5.setAutoRepeat(0);
        }
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetSIDE_GIFT_SLOTS, reason: not valid java name */
    static /* bridge */ /* synthetic */ float[][] m4002$$Nest$sfgetSIDE_GIFT_SLOTS() {
        return SIDE_GIFT_SLOTS;
    }

    public static float UtilitiesClamp01(float r2) {
        if (r2 >= 0.0f) goto L6;
        return 0.0f;
    L6:
        if (r2 <= 1.0f) goto L8;
        return 1.0f;
    L8:
        return r2;
    }

    public static float headerColorCollapsePresence(float r3) {
        if (r3 > 0.4f) goto L6;
        return 1.0f;
    L6:
        if (r3 < 0.9f) goto L9;
        return 0.0f;
    L9:
        float r4 = (r3 - 0.4f) / 0.5f;
        return 1.0f - ((r4 * r4) * (3.0f - (r4 * 2.0f)));
    }

    public static float lerp(float r0, float r1, float r2) {
        return r0 + ((r1 - r0) * r2);
    }

    private IosgramProfileV2Effects() {
    }

    static {
        SUCTION_NECK_TABLE = new float[][]{new float[]{0.299f, 37.0f, 5.6f, 37.0f, 8.5f, 44.3f, 0.0f, 46.6f}, new float[]{0.3125f, 37.0f, 11.4f, 37.0f, 17.6f, 41.3f, 15.1f, 48.6f}, new float[]{0.325f, 37.0f, 17.4f, 37.0f, 22.8f, 39.2f, 20.9f, 49.5f}, new float[]{0.35f, 37.0f, 23.0f, 37.0f, 28.4f, 39.4f, 27.6f, 50.4f}, new float[]{0.375f, 37.0f, 28.4f, 37.0f, 31.6f, 40.9f, 31.8f, 50.8f}, new float[]{0.4f, 37.0f, 33.1f, 37.0f, 33.5f, 41.2f, 34.4f, 50.9f}, new float[]{0.425f, 37.0f, 37.0f, 37.0f, 34.5f, 41.6f, 36.1f, 50.6f}, new float[]{0.45f, 37.0f, 41.0f, 37.0f, 34.8f, 42.1f, 37.0f, 50.1f}, new float[]{0.475f, 37.0f, 43.0f, 37.0f, 35.4f, 42.6f, 37.2f, 49.1f}, new float[]{0.5f, 37.0f, 44.7f, 37.0f, 34.9f, 42.2f, 37.0f, 48.1f}, new float[]{0.55f, 37.0f, 46.2f, 37.0f, 33.6f, 41.4f, 35.2f, 45.4f}, new float[]{0.6f, 37.0f, 45.7f, 37.0f, 33.4f, 42.1f, 32.1f, 42.3f}, new float[]{0.65f, 37.0f, 46.2f, 37.0f, 30.8f, 41.6f, 28.5f, 39.0f}, new float[]{0.7f, 37.0f, 44.7f, 37.0f, 28.0f, 41.2f, 24.5f, 35.4f}, new float[]{0.75f, 37.0f, 42.1f, 37.0f, 26.8f, 40.2f, 20.6f, 31.6f}, new float[]{0.8f, 37.0f, 40.9f, 37.0f, 25.0f, 38.5f, 16.5f, 27.7f}, new float[]{0.9f, 37.0f, 38.4f, 37.0f, 20.4f, 37.6f, 8.5f, 19.8f}, new float[]{1.0f, 37.0f, 37.2f, 37.0f, 16.0f, 37.0f, 0.0f, 11.9f}};
        SIDE_GIFT_SLOTS = new float[][]{new float[]{-1.68f, -0.32f, 0.96f}, new float[]{1.68f, -0.32f, 0.96f}, new float[]{-2.12f, 0.18f, 0.9f}, new float[]{2.12f, 0.18f, 0.9f}, new float[]{-1.58f, 0.68f, 0.94f}, new float[]{1.58f, 0.68f, 0.94f}};
    }

    public static void resolveIslandRect(View r6, int r7, RectF r8) {
        if (Build.VERSION.SDK_INT < 28) goto L26;
        WindowInsets r9 = r6.getRootWindowInsets();
        if (r9 == null) goto L26;
        DisplayCutout r10 = Theme$.ExternalSyntheticApiModelOutline0.m(r9);
        if (r10 == null) goto L26;
        if (ChatActivity$.ExternalSyntheticApiModelOutline0.m(r10).isEmpty() == true) goto L26;
        float r0 = r7;
        float r1 = r0 * 0.5f;
        Iterator r11 = ChatActivity$.ExternalSyntheticApiModelOutline0.m(r10).iterator();
    L12:
        if (r11.hasNext() == false) goto L18;
        Rect r3 = (Rect) r11.next();
        if (r3.top > AndroidUtilities.dp(24.0f)) goto L12;
        if (Math.abs(r3.exactCenterX() - r1) >= (0.2f * r0)) goto L12;
    L19:
        if (r3 == null) goto L26;
        if (r3.width() <= 0) goto L26;
        if (r3.height() <= 0) goto L26;
        float r12 = Math.max(r3.width(), AndroidUtilities.dp(92.0f));
        float r13 = r3.exactCenterX();
        float r14 = r12 * 0.5f;
        r8.set(r13 - r14, Math.max(0.0f, r3.top), r13 + r14, r3.bottom);
        return;
    L18:
        r3 = null;
    L26:
        float r15 = r7 * 0.5f;
        float r16 = AndroidUtilities.dp(122.0f) * 0.5f;
        r8.set(r15 - r16, -AndroidUtilities.dp(26.0f), r15 + r16, AndroidUtilities.dp(4.0f));
    }

    public static float suctionAvatarScale(float r4) {
        float r5 = UtilitiesClamp01(r4);
        if (r5 > 0.0f) goto L6;
        return 1.0f;
    L6:
        if (r5 < 1.0f) goto L9;
        return 0.0f;
    L9:
        return (float) Math.pow(1.0d - ((double) r5), 0.85d);
    }

    public static float suctionDarkenAlpha(float r2) {
        float r3 = UtilitiesClamp01((r2 - 0.26f) / 0.62f);
        return (r3 * r3) * (3.0f - (r3 * 2.0f));
    }

    public static void drawSuctionNeck(Canvas r17, Path r18, Paint r19, RectF r20, float r21, float r22, float r23, float r24) {
        float r8 = UtilitiesClamp01(r24);
        if (r8 >= 0.299f) goto L5;
        return;
    L5:
        if (r20.bottom <= 0.0f) goto L22;
        int r4 = 1;
        int r2 = SUCTION_NECK_TABLE.length - 1;
    L7:
        float[][] r5 = SUCTION_NECK_TABLE;
        if (r4 >= r5.length) goto L13;
        if (r5[r4][0] >= r8) goto L11;
        r4 = r4 + 1;
        goto L7
    L11:
        r2 = r4;
    L13:
        float[] r6 = r5[Math.max(0, r2 - 1)];
        float[] r3 = r5[r2];
        float r7 = r3[0];
        float r9 = r6[0];
        float r10 = r7 - r9;
        if (r10 <= 1.0E-5f) goto L16;
        float r11 = UtilitiesClamp01((r8 - r9) / r10);
    L17:
        float r12 = lerp(r6[2], r3[2], r11);
        float r13 = lerp(r6[3], r3[3], r11);
        float r14 = lerp(r6[4], r3[4], r11);
        float r15 = lerp(r6[5], r3[5], r11);
        float r16 = lerp(r6[6], r3[6], r11);
        float r25 = lerp(r6[7], r3[7], r11);
        float r26 = r23 / 50.0f;
        float r27 = Math.max(AndroidUtilities.dpf2(4.0f), r22 - r20.bottom) / Math.max(8.0f, lerp(123.0f, 23.0f, r8) - 37.0f);
        float r110 = r20.bottom;
        float r28 = r12 * r26;
        float r1 = Math.min(Math.max(0.0f, (r20.width() * 0.5f) - (r20.height() * 0.5f)), 0.45f * r28);
        float r111 = ((r13 - 37.0f) * r27) + r110;
        float r112 = r14 * r26;
        float r113 = ((r15 - 37.0f) * r27) + r110;
        float r114 = r16 * r26;
        float r29 = ((r25 - 37.0f) * r27) + r110;
        r18.reset();
        float r115 = r21 - r1;
        r18.moveTo(r115, r110 - AndroidUtilities.dpf2(1.0f));
        r18.lineTo(r21 + r1, r110 - AndroidUtilities.dpf2(1.0f));
        r18.cubicTo(r21 + r28, r111, r21 + r112, r113, r21 + r114, r29);
        r18.lineTo(r21 - r114, r29);
        r18.cubicTo(r21 - r112, r113, r21 - r28, r111, r115, r110 - AndroidUtilities.dpf2(1.0f));
        r18.close();
        r19.setStyle(Paint.Style.FILL);
        r19.setColor(-16777216);
        r19.setAlpha((int) (UtilitiesClamp01((r8 - 0.299f) / 0.08f) * 255.0f));
        r17.drawPath(r18, r19);
        return;
    L16:
        r11 = 0.0f;
        goto L17
    }

    public static float erfcApprox(float r4) {
        float r0 = Math.abs(r4);
        float r2 = 1.0f / ((0.3275911f * r0) + 1.0f);
        float r1 = (((((((((1.0614054f * r2) - 1.4531521f) * r2) + 1.4214138f) * r2) - 0.28449672f) * r2) + 0.2548296f) * r2) * ((float) Math.exp((-r0) * r0));
        if (r4 < 0.0f) goto L6;
        return r1;
    L6:
        return 2.0f - r1;
    }

    public static boolean sampleAvatarBackdrop(Bitmap r22, int[] r23) {
        boolean r1 = false;
        r1 = false;
        if (r22 == null) goto L91;
        if (r22.isRecycled() == true) goto L91;
        if (r22.getWidth() < 4) goto L91;
        if (r22.getHeight() < 4) goto L91;
        Bitmap r2 = null;
    L77:
        boolean r19 = false;
        Bitmap r5 = null;
    L78:
        if (r2 == null) goto L84;
        if (r2 == r22) goto L84;
        if (r2 == r5) goto L84;
        if (r2.isRecycled() == true) goto L84;
        r2.recycle();
    L84:
        if (r5 == null) goto L89;
        if (r5 == r22) goto L89;
        if (r5.isRecycled() == true) goto L89;
        r5.recycle();
    L89:
        return r19;
    L12:
        if (Build.VERSION.SDK_INT >= 26) goto L14;
    L24:
        Bitmap r4 = r22;
        r5 = null;
    L93:
        int r6 = Math.min(24, Math.max(4, r4.getWidth()));     // Catch: Throwable -> L76
        int r3 = Math.min(24, Math.max(4, r4.getHeight()));     // Catch: Throwable -> L76
        if (r4.getWidth() == r6) goto L28;
    L31:
        r2 = Bitmap.createScaledBitmap(r4, r6, r3, true);     // Catch: Throwable -> L76
        if (r2 == null) goto L35;
        if (r2 == r4) goto L35;
        Bitmap r9 = r2;
    L36:
        int r12 = r9.getWidth();     // Catch: Throwable -> L76
        int r16 = r9.getHeight();     // Catch: Throwable -> L76
        int r7 = r12 * r16;     // Catch: Throwable -> L76
        int[] r10 = new int[r7];     // Catch: Throwable -> L76
        r9.getPixels(r10, 0, r12, 0, 0, r12, r16);     // Catch: Throwable -> L76
        int r8 = 0;
        long r11 = 0;
        long r13 = 0;
        long r15 = 0;
        long r17 = 0;
    L37:
        if (r8 >= r7) goto L45;
        int r14 = r10[r8];     // Catch: Throwable -> L76
        r19 = r1 ? 1 : 0;
        if (Color.alpha(r14) < 128) goto L44;
        r13 = r13 + ((long) Color.red(r14));     // Catch: Throwable -> L92
        r15 = r15 + ((long) Color.green(r14));     // Catch: Throwable -> L92
        r17 = r17 + ((long) Color.blue(r14));
        r11 = r11 + 1;
    L44:
        r8 = r8 + 1;
        r1 = r19 ? 1 : 0;
        goto L37
    L45:
        r19 = r1 ? 1 : 0;
        if (r11 != 0) goto L59;
        if (r2 == null) goto L53;
        if (r2 == r22) goto L53;
        if (r2 == r5) goto L53;
        if (r2.isRecycled() == true) goto L53;
        r2.recycle();
    L53:
        if (r5 == null) goto L58;
        if (r5 == r22) goto L58;
        if (r5.isRecycled() == true) goto L58;
        r5.recycle();
    L58:
        return r19;
    L59:
        float[] r18 = new float[3];     // Catch: Throwable -> L92
        Color.colorToHSV(Color.rgb((int) (r13 / r11), (int) (r15 / r11), (int) (r17 / r11)), r18);     // Catch: Throwable -> L92
        float r20 = r18[1];     // Catch: Throwable -> L92
        if (r20 >= 0.08f) goto L62;
        r18[r19 ? 1 : 0] = 215.0f;     // Catch: Throwable -> L92
        r18[1] = 0.24f;     // Catch: Throwable -> L92
    L63:
        float r21 = r18[r19 ? 1 : 0];     // Catch: Throwable -> L92
        float r24 = Math.max(0.28f, r18[1] * 0.85f);     // Catch: Throwable -> L92
        float r25 = Math.min(0.78f, Math.max(0.46f, r18[2] * 1.08f));     // Catch: Throwable -> L92
        float[] r110 = new float[3];     // Catch: Throwable -> L92
        r110[r19 ? 1 : 0] = r21;     // Catch: Throwable -> L92
        r110[1] = r24;     // Catch: Throwable -> L92
        r110[2] = r25;     // Catch: Throwable -> L92
        float r26 = (r18[r19 ? 1 : 0] + 12.0f) % 360.0f;     // Catch: Throwable -> L92
        float r27 = Math.min(0.82f, r18[1] * 1.05f);     // Catch: Throwable -> L92
        float r28 = Math.min(0.58f, Math.max(0.3f, r18[2] * 0.82f));     // Catch: Throwable -> L92
        float[] r29 = new float[3];     // Catch: Throwable -> L92
        r29[r19 ? 1 : 0] = r26;     // Catch: Throwable -> L92
        r29[1] = r27;     // Catch: Throwable -> L92
        r29[2] = r28;     // Catch: Throwable -> L92
        r23[r19 ? 1 : 0] = Color.HSVToColor(r110);     // Catch: Throwable -> L92
        r23[1] = Color.HSVToColor(r29);     // Catch: Throwable -> L92
        if (r2 == null) goto L70;
        if (r2 == r22) goto L70;
        if (r2 == r5) goto L70;
        if (r2.isRecycled() == true) goto L70;
        r2.recycle();
    L70:
        if (r5 == null) goto L75;
        if (r5 == r22) goto L75;
        if (r5.isRecycled() == true) goto L75;
        r5.recycle();
    L75:
        return true;
    L62:
        r18[1] = Math.min(0.72f, Math.max(0.38f, r20 * 1.15f));     // Catch: Throwable -> L92
    L35:
        r9 = r4;
        goto L36
    L28:
        if (r4.getHeight() != r3) goto L31;
        if (r4.getConfig() == Bitmap.Config.ARGB_8888) goto L35;
    L76:
        r19 = r1;
        goto L78
    L14:
        if (r22.getConfig() != PhotoViewer$$ExternalSyntheticApiModelOutline0.m848m()) goto L24;
        r4 = r22.copy(Bitmap.Config.ARGB_8888, false);     // Catch: Throwable -> L77
        if (r4 != null) goto L23;
        if (r4 == null) goto L22;
        if (r4 == r22) goto L22;
        if (r4.isRecycled() == true) goto L22;
        r4.recycle();
    L22:
        return false;
    L23:
        r5 = r4;
    L91:
        return false;
    }
}
