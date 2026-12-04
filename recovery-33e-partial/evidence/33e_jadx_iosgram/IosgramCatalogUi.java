package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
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
import org.telegram.ui.ios.IosGlass;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramCatalogUi {

    public interface OnQuery {
        void onQuery(String r1);
    }

    public interface OnSegment {
        void onSegment(int r1);
    }

    public static class Pill extends TextView {
        private boolean filled;

        public Pill(Context r4) {
            super(r4);
            this.filled = true;
            IosFonts.textViewSetTextSize(this, 1, 14.0f);
            IosFonts.textViewSetTypeface(this, IosFonts.semibold());
            setGravity(17);
            setPadding(AndroidUtilities.dp(14.0f), 0, AndroidUtilities.dp(14.0f), 0);
            setSingleLine(true);
            apply();
        }

        public void set(CharSequence r1, boolean r2) {
            setText(r1);
            if (this.filled == r2) goto L5;
            this.filled = r2;
        L5:
            apply();
        }

        private void apply() {
            GradientDrawable r0 = new GradientDrawable();
            r0.setCornerRadius(AndroidUtilities.dp(15.0f));
            if (this.filled == false) goto L6;
            r0.setColor(IosColors.accent());
            setTextColor(-1);
        L10:
            setBackground(r0);
            return;
        L6:
            if (IosgramCatalogUi.dark() == false) goto L8;
            int r1 = 695629440;
        L9:
            r0.setColor(r1);
            setTextColor(IosColors.accent());
            goto L10
        L8:
            r1 = 343307904;
            goto L9
        }
    }

    public static class SearchField extends FrameLayout {
        private final ImageView clear;
        public final EditTextBoldCursor edit;

        /* JADX INFO: renamed from: $r8$lambda$65R-y7cw13U9t3jYm-ayp0FyFrk, reason: not valid java name */
        public static /* synthetic */ boolean m3717$r8$lambda$65Ry7cw13U9t3jYmayp0FyFrk(SearchField r0, TextView r1, int r2, KeyEvent r3) {
            return r0.lambda$new$0(r1, r2, r3);
        }

        /* JADX INFO: renamed from: -$$Nest$fgetclear, reason: not valid java name */
        static /* bridge */ /* synthetic */ ImageView m3718$$Nest$fgetclear(SearchField r0) {
            return r0.clear;
        }

        public SearchField(final Context r18, CharSequence r19, final OnQuery r20) {
            super(r18);
            FrameLayout r2 = new FrameLayout(r18);
            GradientDrawable r3 = new GradientDrawable();
            r3.setCornerRadius(AndroidUtilities.dp(22.0f));
            int r4 = IosGlass.legacyFill(IosGlass.Kind.PANEL, IosgramCatalogUi.dark(), 0);
            r3.setColor(IosgramCatalogUi.plateColor());
            r3.setStroke(Math.max(1, AndroidUtilities.dp(0.8f)), IosGlass.legacyRim(r4, IosgramCatalogUi.dark()));
            r2.setBackground(r3);
            r2.setElevation(AndroidUtilities.dp(2.0f));
            r2.setOutlineProvider(new AnonymousClass1(this));
            ImageView r5 = new ImageView(r18);
            r5.setImageDrawable(new IosgramMusicGlyph(13, 18, -7434605).setStrokeUnits(2.4f));
            r2.addView(r5, LayoutHelper.createFrame(18, 18.0f, 19, 14.0f, 0.0f, 0.0f, 0.0f));
            EditTextBoldCursor r6 = new EditTextBoldCursor(r18);
            this.edit = r6;
            IosFonts.textViewSetTextSize(r6, 1, 17.0f);
            IosFonts.textViewSetTypeface(r6, IosFonts.regular());
            r6.setTextColor(IosgramCatalogUi.text());
            r6.setHintTextColor(-7434605);
            r6.setHint(r19);
            r6.setSingleLine(true);
            r6.setBackground(null);
            r6.setPadding(0, 0, 0, 0);
            r6.setCursorColor(IosColors.accent());
            r6.setCursorSize(AndroidUtilities.dp(19.0f));
            r6.setCursorWidth(1.5f);
            r6.setImeOptions(3);
            r6.setInputType(524289);
            r6.setOnEditorActionListener(new IosgramCatalogUi$SearchField$$ExternalSyntheticLambda0(this));
            r2.addView(r6, LayoutHelper.createFrame(-1, -1.0f, 3, 40.0f, 0.0f, 38.0f, 0.0f));
            ImageView r7 = new ImageView(r18);
            this.clear = r7;
            r7.setScaleType(ImageView.ScaleType.CENTER);
            GradientDrawable r8 = new GradientDrawable();
            r8.setShape(1);
            r8.setColor(-7434605);
            r7.setBackground(r8);
            if (IosgramCatalogUi.dark() == false) goto L5;
            int r9 = -14935010;
        L6:
            r7.setImageDrawable(new IosgramMusicGlyph(18, 12, r9).setStrokeUnits(3.2f));
            r7.setVisibility(8);
            FrameLayout r10 = new AnonymousClass2(this, r18);
            r10.addView(r7, LayoutHelper.createFrame(22, 22.0f, 21, 0.0f, 0.0f, 11.0f, 0.0f));
            r10.setClickable(true);
            r2.addView(r10, LayoutHelper.createFrame(44, -1, 21));
            addView(r2, LayoutHelper.createFrame(-1, 44.0f, 48, 16.0f, 6.0f, 16.0f, 0.0f));
            r6.addTextChangedListener(new AnonymousClass3(this, r20));
            return;
        L5:
            r9 = -1;
            goto L6
        }

        private /* synthetic */ boolean lambda$new$0(TextView r1, int r2, KeyEvent r3) {
            if (r2 != 3) goto L6;
            AndroidUtilities.hideKeyboard(this.edit);
            return true;
        L6:
            return false;
        }
    }

    public static class Segmented extends View {
        private float animFrom;
        private long animStart;
        private final OnSegment listener;
        private float position;
        private final RectF r;
        private final TextPaint selPaint;
        private int selected;
        private final TextPaint textPaint;
        private final Paint thumb;
        private final String[] titles;
        private final Paint track;

        public Segmented(Context r5, String[] r6, int r7, OnSegment r8) {
            super(r5);
            Paint r9 = new Paint(1);
            IosFonts.onNewPaint(r9);
            this.track = r9;
            Paint r10 = new Paint(1);
            IosFonts.onNewPaint(r10);
            this.thumb = r10;
            TextPaint r1 = new TextPaint(1);
            IosFonts.onNewPaint(r1);
            this.textPaint = r1;
            TextPaint r2 = new TextPaint(1);
            IosFonts.onNewPaint(r2);
            this.selPaint = r2;
            this.r = new RectF();
            this.titles = r6;
            this.listener = r8;
            this.selected = r7;
            this.position = r7;
            IosFonts.paintSetTextSize(r1, AndroidUtilities.dp(13.0f));
            IosFonts.paintSetTypeface(r1, IosFonts.medium());
            IosFonts.paintSetTextSize(r2, AndroidUtilities.dp(13.0f));
            IosFonts.paintSetTypeface(r2, IosFonts.semibold());
            r10.setShadowLayer(AndroidUtilities.dp(3.0f), 0.0f, AndroidUtilities.dp(1.0f), 520093696);
            setLayerType(1, null);
        }

        public int getSelected() {
            return this.selected;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r5) {
            if (r5.getAction() != 0) goto L6;
            return true;
        L6:
            if (r5.getAction() != 1) goto L18;
            if (getWidth() <= 0) goto L18;
            int r6 = Math.max(0, Math.min(this.titles.length - 1, (int) ((r5.getX() - AndroidUtilities.dp(2.0f)) / ((getWidth() - AndroidUtilities.dp(4.0f)) / this.titles.length))));
            if (r6 == this.selected) goto L16;
            this.animFrom = this.position;
            this.animStart = System.currentTimeMillis();
            this.selected = r6;
            invalidate();
            performHapticFeedback(3);     // Catch: Exception -> L19
        L13:
            OnSegment r4 = this.listener;
            if (r4 == null) goto L16;
            r4.onSegment(r6);
        L16:
            return true;
        L18:
            return super.onTouchEvent(r5);
        }

        @Override // android.view.View
        protected void onDraw(Canvas r14) {
            if (this.animStart == 0) goto L8;
            float r1 = Math.min(1.0f, (System.currentTimeMillis() - this.animStart) / 260.0f);
            float r5 = this.animFrom;
            this.position = r5 + ((this.selected - r5) * CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(r1));
            if (r1 >= 1.0f) goto L7;
            invalidate();
            goto L8
        L7:
            this.animStart = 0;
        L8:
            boolean r2 = IosgramCatalogUi.dark();
            Paint r3 = this.track;
            if (r2 == false) goto L11;
            int r4 = 1031173760;
        L12:
            r3.setColor(r4);
            int r6 = Theme.getColor(Theme.key_featuredStickers_addButton);
            this.thumb.setColor(r6);
            this.textPaint.setColor(IosgramCatalogUi.text());
            this.selPaint.setColor(IosColors.onAccent(r6));
            float r7 = getHeight();
            this.r.set(0.0f, 0.0f, getWidth(), r7);
            float r8 = r7 / 2.0f;
            r14.drawRoundRect(this.r, r8, r8, this.track);
            float r9 = (getWidth() - AndroidUtilities.dp(4.0f)) / this.titles.length;
            this.r.set(AndroidUtilities.dp(2.0f) + (this.position * r9), AndroidUtilities.dp(2.0f), AndroidUtilities.dp(2.0f) + ((this.position + 1.0f) * r9), r7 - AndroidUtilities.dp(2.0f));
            RectF r10 = this.r;
            r14.drawRoundRect(r10, r10.height() / 2.0f, this.r.height() / 2.0f, this.thumb);
            int r11 = 0;
        L13:
            String[] r12 = this.titles;
            if (r11 >= r12.length) goto L16;
            CharSequence r13 = TextUtils.ellipsize(r12[r11], this.textPaint, r9 - AndroidUtilities.dp(12.0f), TextUtils.TruncateAt.END);
            r14.drawText(r13, 0, r13.length(), (AndroidUtilities.dp(2.0f) + (r11 * r9)) + ((r9 - this.textPaint.measureText(r13, 0, r13.length())) / 2.0f), r8 - ((this.textPaint.descent() + this.textPaint.ascent()) / 2.0f), this.textPaint);
            r11 = r11 + 1;
            goto L13
        L16:
            r14.save();
            r14.clipRect(this.r);
            int r15 = 0;
        L17:
            String[] r16 = this.titles;
            if (r15 >= r16.length) goto L20;
            CharSequence r17 = TextUtils.ellipsize(r16[r15], this.selPaint, r9 - AndroidUtilities.dp(12.0f), TextUtils.TruncateAt.END);
            r14.drawText(r17, 0, r17.length(), (AndroidUtilities.dp(2.0f) + (r15 * r9)) + ((r9 - this.selPaint.measureText(r17, 0, r17.length())) / 2.0f), r8 - ((this.selPaint.descent() + this.selPaint.ascent()) / 2.0f), this.selPaint);
            r15 = r15 + 1;
            goto L17
        L20:
            r14.restore();
            return;
        L11:
            r4 = 527857280;
            goto L12
        }
    }

    public static class SquareImage extends BackupImageView {
        public SquareImage(Context r1) {
            super(r1);
        }

        protected void onMeasure(int r2, int r3) {
            int r4 = View.MeasureSpec.getSize(r2);
            super.onMeasure(View.MeasureSpec.makeMeasureSpec(r4, 1073741824), View.MeasureSpec.makeMeasureSpec(r4, 1073741824));
        }
    }

    private IosgramCatalogUi() {
    }

    public static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    public static int text() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
    }

    public static int gray() {
        if (dark() == false) goto L6;
        return -7434605;
    L6:
        return -7697778;
    }

    public static int plateColor() {
        if (dark() == false) goto L6;
        return -14935010;
    L6:
        return -1;
    }

    public static int pageColor() {
        return Theme.getColor(Theme.key_windowBackgroundGray);
    }

    public static GradientDrawable plate(float r1) {
        GradientDrawable r0 = new GradientDrawable();
        r0.setCornerRadius(AndroidUtilities.dp(r1));
        r0.setColor(plateColor());
        return r0;
    }

    public static void setSticker(BackupImageView r8, TLRPC.Document r9, Object r10, int r11, boolean r12) {
        if (r8 != null) goto L4;
        return;
    L4:
        if (r9 != null) goto L7;
        r8.clearImage();
        return;
    L7:
        StringBuilder r0 = new StringBuilder();
        r0.append(r11);
        r0.append("_");
        r0.append(r11);
        if (r12 == false) goto L10;
        String r13 = "_firstframe";
    L11:
        r0.append(r13);
        String r3 = r0.toString();
        TLRPC.PhotoSize r14 = FileLoader.getClosestPhotoSizeWithSize(r9.thumbs, 90);
        if (MessageObject.isAnimatedStickerDocument(r9, true) == false) goto L14;
    L16:
        BackupImageView r1 = r8;
        SvgHelper.SvgDrawable r4 = DocumentObject.getSvgThumb(r9, Theme.key_windowBackgroundGray, 1.0f);
        if (r4 == null) goto L19;
        r1.setImage(ImageLocation.getForDocument(r9), r3, r4, 0, r10);
    L21:
        if (MessageObject.isTextColorEmoji(r9) == false) goto L24;
        r1.setColorFilter(new PorterDuffColorFilter(text(), PorterDuff.Mode.SRC_IN));
        return;
    L24:
        r1.setColorFilter(null);
        return;
    L19:
        r1.setImage(ImageLocation.getForDocument(r9), r3, ImageLocation.getForDocument(r14, r9), null, 0, r10);
        goto L21
    L14:
        if (MessageObject.isVideoSticker(r9) == true) goto L16;
        r1 = r8;
        r1.setImage(ImageLocation.getForDocument(r9), r3, ImageLocation.getForDocument(r14, r9), null, 0, r10);
        goto L21
    L10:
        r13 = "";
        goto L11
    }

    public static TextView sectionHeader(Context r4) {
        TextView r0 = new TextView(r4);
        IosFonts.textViewSetTextSize(r0, 1, 13.0f);
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        r0.setTextColor(gray());
        r0.setAllCaps(true);
        r0.setPadding(AndroidUtilities.dp(32.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(32.0f), AndroidUtilities.dp(7.0f));
        return r0;
    }

    public static TextView emptyText(Context r4) {
        TextView r0 = new TextView(r4);
        IosFonts.textViewSetTextSize(r0, 1, 15.0f);
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        r0.setTextColor(gray());
        r0.setGravity(17);
        r0.setPadding(AndroidUtilities.dp(32.0f), AndroidUtilities.dp(40.0f), AndroidUtilities.dp(32.0f), AndroidUtilities.dp(40.0f));
        return r0;
    }

    public static LinearLayout header(Context r7, SearchField r8, Segmented r9) {
        LinearLayout r0 = new LinearLayout(r7);
        r0.setOrientation(1);
        r0.addView(r8, LayoutHelper.createLinear(-1, 50));
        if (r9 == null) goto L5;
        r0.addView(r9, LayoutHelper.createLinear(-1, 34, 16.0f, 12.0f, 16.0f, 4.0f));
    L5:
        return r0;
    }

    public static String hintSearchStickers() {
        return IosgramConfig.t("Поиск наборов", "Search Sets");
    }
}
