package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;
import org.telegram.tlgen.*;

/**
 * 33f #10 (re-implemented in 33h): «Создать скриншот» — the selected messages as the user sees them: the chat's own
 * wallpaper, bubble colours of the current theme, the chat text size, avatars in groups, reply headers and real
 * photo / sticker / video previews. A tap on a message opens native text selection with «Размыть выделенное» /
 * «Размыть целиком» / «Сбросить»; blurred parts are covered with a pixel-matte spoiler right in the render. The sheet
 * itself follows the iOSgram sheet language: no ✕, a 36×5 grabber with swipe-down, ~76 % height, 38 dp corners and the
 * frosted backdrop of «Статистика».
 */
public class IosgramScreenshotSheet extends BottomSheet {

    private static final int BACKDROP_SCALE = 10;

    private static final int[][] GRADIENTS = {
        {0xFF5B86E5, 0xFF36D1DC}, // Liquid Sky
        {0xFF141E30, 0xFF243B55}, // Midnight Obsidian
        {0xFF7F00FF, 0xFFE100FF}, // Aurora Violet
        {0xFF11998E, 0xFF38EF7D}, // Emerald Mist
        {0xFFFF5F6D, 0xFFFFC371}, // Sunset Peach
    };

    private static final Pattern REDACT_PATTERN = Pattern.compile(
        "(?iu)(@[a-z0-9_]{3,}|https?://\\S+|t\\.me/\\S+|\\+?\\d[\\d\\s()\\-]{7,}\\d)");

    private final int account;
    private final String chatTitle;
    private final boolean group;
    private final ArrayList<MessageObject> messages = new ArrayList<>();

    private boolean hideNames = false;
    private boolean hideAvatars = false;
    private boolean hideTimestamps = false;
    private boolean redactSensitive = false;
    /** -1: the chat's wallpaper, otherwise a gradient */
    private int backgroundIndex = -1;

    /** message id → blurred [start, end) ranges of its text; full-blur ids */
    private final HashMap<Integer, ArrayList<int[]>> blurRanges = new HashMap<>();
    private final HashSet<Integer> blurWhole = new HashSet<>();

    private final FrameLayout previewHolder;
    private View currentPoster;
    private Bitmap backdrop;
    private final boolean dark;
    /** 33f #10: the chat's own wallpaper (ChatActivity contentView background); null → the global cached one */
    private Drawable chatWallpaper;

    public void setChatWallpaper(Drawable wp) {
        chatWallpaper = wp;
        if (wp != null && backgroundIndex < 0 && previewHolder != null) {
            try { rebuildPreview(); } catch (Throwable ignore) {}
        }
    }

    private Drawable wallpaperForPoster() {
        return chatWallpaper != null ? chatWallpaper : Theme.getCachedWallpaperNonBlocking();
    }

    public IosgramScreenshotSheet(Context context, int account, String chatTitle, List<MessageObject> selected) {
        super(context, false);
        this.account = account;
        this.chatTitle = chatTitle != null ? chatTitle : "";
        if (selected != null) {
            for (MessageObject mo : selected) {
                if (mo != null && mo.messageOwner != null) messages.add(mo);
            }
        }
        Collections.sort(messages, Comparator.comparingInt(MessageObject::getId));
        while (messages.size() > 25) {
            messages.remove(0);
        }
        boolean g = false;
        for (MessageObject mo : messages) {
            if (mo.getDialogId() < 0 && !mo.isOutOwner()) {
                final TLGen_Chat chat = MessagesController.getInstance(account).getChat(-mo.getDialogId());
                g = chat != null && (!org.telegram.messenger.ChatObject.isChannel(chat) || chat.megagroup);
                break;
            }
        }
        group = g;
        dark = Theme.isCurrentThemeDark();
        backdrop = null; // Telegram-iOS 13.5 modal sheet: opaque Solid surface (no backdrop blur)
        fixNavigationBar(IosgramExportSheet.sheetOpaque());

        final SheetRoot sheet = new SheetRoot(context);
        final ScrollView scroll = new ScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int max = (int) (AndroidUtilities.displaySize.y * 0.76f);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        nestedScrollChild = scroll;
        scroll.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN || ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                if (v.getParent() != null && (scroll.canScrollVertically(-1) || scroll.canScrollVertically(1))) {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                }
            }
            return false;
        });

        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(22), dp(16), dp(22));
        scroll.addView(root, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TextView title = new TextView(context);
        title.setTypeface(IosFonts.semibold());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        title.setTextColor(dark ? Color.WHITE : Color.BLACK);
        title.setGravity(Gravity.CENTER);
        title.setText(t("Скриншот", "Screenshot"));
        root.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));
        final TextView hint = new TextView(context);
        hint.setTypeface(IosFonts.regular());
        hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        hint.setTextColor(dark ? 0x99EBEBF5 : 0x993C3C43);
        hint.setGravity(Gravity.CENTER);
        hint.setText(t("Нажмите на слово или выделите текст на картинке для размытия", "Tap a word or select text on the preview to blur"));
        root.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        previewHolder = new FrameLayout(context);
        root.addView(previewHolder, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // background picker: the chat's wallpaper + gradients
        final LinearLayout swatches = new LinearLayout(context);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        swatches.setGravity(Gravity.CENTER);
        for (int i = -1; i < GRADIENTS.length; i++) {
            final int idx = i;
            final View dot = new View(context) {
                final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                final Path clip = new Path();

                @Override
                protected void onDraw(Canvas c) {
                    final float r = Math.min(getWidth(), getHeight()) / 2f - dp(3);
                    final float cx = getWidth() / 2f, cy = getHeight() / 2f;
                    if (idx < 0) {
                        clip.rewind();
                        clip.addCircle(cx, cy, r, Path.Direction.CW);
                        c.save();
                        c.clipPath(clip);
                        final Drawable wp = wallpaperForPoster();
                        if (wp != null) {
                            drawCenterCrop(c, wp, (int) (cx - r), (int) (cy - r), (int) (cx + r), (int) (cy + r));
                        } else {
                            c.drawColor(dark ? 0xFF2C2C2E : 0xFFD1D1D6);
                        }
                        c.restore();
                    } else {
                        p.setStyle(Paint.Style.FILL);
                        p.setShader(new LinearGradient(0, 0, getWidth(), getHeight(), GRADIENTS[idx][0], GRADIENTS[idx][1], Shader.TileMode.CLAMP));
                        c.drawCircle(cx, cy, r, p);
                        p.setShader(null);
                    }
                    if (backgroundIndex == idx) {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(2.2f));
                        p.setColor(IosColors.accent());
                        c.drawCircle(cx, cy, r + dp(2), p);
                    }
                }
            };
            dot.setOnClickListener(v -> {
                backgroundIndex = idx;
                for (int k = 0; k < swatches.getChildCount(); k++) swatches.getChildAt(k).invalidate();
                rebuildPreview();
            });
            swatches.addView(dot, LayoutHelper.createLinear(38, 38, 4, 0, 4, 0));
        }
        root.addView(swatches, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        final LinearLayout island = new LinearLayout(context);
        island.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable islBg = new GradientDrawable();
        islBg.setCornerRadius(dp(16));
        islBg.setColor(dark ? 0xCC2C2C2E : 0xE6FFFFFF);
        island.setBackground(islBg);
        island.addView(makeToggleRow(context, t("Скрыть имена", "Hide Names"), hideNames, v -> {
            hideNames = v;
            rebuildPreview();
        }, true));
        if (group) {
            island.addView(makeToggleRow(context, t("Скрыть аватарки", "Hide Avatars"), hideAvatars, v -> {
                hideAvatars = v;
                rebuildPreview();
            }, true));
        }
        island.addView(makeToggleRow(context, t("Скрыть время", "Hide Time"), hideTimestamps, v -> {
            hideTimestamps = v;
            rebuildPreview();
        }, true));
        island.addView(makeToggleRow(context, t("Скрыть @юзернеймы, ссылки и телефоны", "Redact @Handles, Links & Phones"), redactSensitive, v -> {
            redactSensitive = v;
            rebuildPreview();
        }, false));
        root.addView(island, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

        final LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        final TextView saveBtn = createBtn(context, t("Сохранить", "Save"), false);
        saveBtn.setOnClickListener(v -> exportCard(false));
        actions.addView(saveBtn, LayoutHelper.createLinear(0, 50, 1f, 0, 0, 6, 0));
        final TextView shareBtn = createBtn(context, t("Поделиться", "Share"), true);
        shareBtn.setOnClickListener(v -> exportCard(true));
        actions.addView(shareBtn, LayoutHelper.createLinear(0, 50, 1f, 6, 0, 0, 0));
        root.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        sheet.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        rebuildPreview();
        setDimBehindAlpha(92);
        containerView = sheet;
    }

    @Override
    public void dismissInternal() {
        super.dismissInternal();
        if (backdrop != null) {
            backdrop.recycle();
            backdrop = null;
        }
    }

    /* ------------------------------------------------------------------------------------------- sheet chrome */

    private static Bitmap captureBackdrop(Activity activity) {
        try {
            final View decor = activity.getWindow().getDecorView();
            final int w = decor.getWidth() / BACKDROP_SCALE, h = decor.getHeight() / BACKDROP_SCALE;
            if (w <= 0 || h <= 0) return null;
            final Bitmap raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(raw);
            c.scale(1f / BACKDROP_SCALE, 1f / BACKDROP_SCALE);
            decor.draw(c);
            final Bitmap blurred = IosgramMaterial.blurBitmapGpuOrCpu(raw, Math.max(7, (int) (Math.max(w, h) / 120f)));
            final Bitmap out = Bitmap.createBitmap(blurred.getWidth(), blurred.getHeight(), Bitmap.Config.ARGB_8888);
            final ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(1.85f);
            final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            p.setColorFilter(new ColorMatrixColorFilter(cm));
            new Canvas(out).drawBitmap(blurred, 0, 0, p);
            return out;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private class SheetRoot extends FrameLayout {
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] loc = new int[2];

        SheetRoot(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float r = dp(38);
            rect.set(0, 0, getWidth(), getHeight() + r);
            clip.rewind();
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            if (backdrop != null && !backdrop.isRecycled()) {
                getLocationOnScreen(loc);
                canvas.save();
                canvas.translate(-loc[0], -loc[1]);
                canvas.scale(BACKDROP_SCALE, BACKDROP_SCALE);
                canvas.drawBitmap(backdrop, 0, 0, bitmapPaint);
                canvas.restore();
                tint.setColor(IosgramExportSheet.sheetTint());
            } else {
                tint.setColor(IosgramExportSheet.sheetOpaque());
            }
            canvas.drawRect(0, 0, getWidth(), getHeight(), tint);
            // grabber 36×5 at 6 dp
            tint.setColor(dark ? 0x5CFFFFFF : 0x4D3C3C43);
            final float gw = dp(36), gh = dp(5), gx = (getWidth() - gw) / 2f, gy = dp(6);
            rect.set(gx, gy, gx + gw, gy + gh);
            canvas.drawRoundRect(rect, gh / 2f, gh / 2f, tint);
            canvas.restore();
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            canvas.save();
            canvas.clipPath(clip);
            super.dispatchDraw(canvas);
            canvas.restore();
        }
    }

    private View makeToggleRow(Context context, String label, boolean initial, org.telegram.messenger.Utilities.Callback<Boolean> onToggle, boolean divider) {
        final boolean[] state = {initial};
        final FrameLayout wrap = new FrameLayout(context);
        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(11), dp(12), dp(11));
        final TextView tv = new TextView(context);
        tv.setTypeface(IosFonts.regular());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f);
        tv.setTextColor(dark ? Color.WHITE : Color.BLACK);
        tv.setText(label);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        final org.telegram.ui.Components.Switch sw = new org.telegram.ui.Components.Switch(context);
        sw.setColors(Theme.key_switchTrack, Theme.key_switchTrackChecked, Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhite);
        sw.setChecked(initial, false);
        row.addView(sw, LayoutHelper.createLinear(37, 20));
        row.setBackground(Theme.getSelectorDrawable(false));
        row.setOnClickListener(v -> {
            try {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            } catch (Throwable ignore) {
            }
            state[0] = !state[0];
            sw.setChecked(state[0], true);
            onToggle.run(state[0]);
        });
        wrap.addView(row, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        if (divider) {
            final View div = new View(context);
            div.setBackgroundColor(dark ? 0x22FFFFFF : 0x16000000);
            wrap.addView(div, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 0.6f, Gravity.BOTTOM, 16, 0, 0, 0));
        }
        return wrap;
    }

    private TextView createBtn(Context context, String text, boolean primary) {
        final TextView btn = new TextView(context);
        btn.setGravity(Gravity.CENTER);
        btn.setTypeface(IosFonts.semibold());
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(25));
        if (primary) {
            bg.setColor(IosColors.accent());
            btn.setTextColor(Color.WHITE);
        } else {
            bg.setColor(dark ? 0xCC2C2C2E : 0xE6FFFFFF);
            btn.setTextColor(IosColors.accent());
        }
        btn.setBackground(bg);
        btn.setText(text);
        return btn;
    }

    /* ------------------------------------------------------------------------------------------- preview */

    private void rebuildPreview() {
        previewHolder.removeAllViews();
        currentPoster = buildPoster(getContext());
        previewHolder.addView(currentPoster, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private static void drawCenterCrop(Canvas c, Drawable d, int l, int t, int r, int b) {
        // 33h4: the wallpaper drawable is shared with the live chat background — keep its bounds intact
        final android.graphics.Rect saved = new android.graphics.Rect(d.getBounds());
        try {
            drawCenterCropInternal(c, d, l, t, r, b);
        } finally {
            d.setBounds(saved);
        }
    }

    private static void drawCenterCropInternal(Canvas c, Drawable d, int l, int t, int r, int b) {
        final int w = r - l, h = b - t;
        int iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) {
            d.setBounds(l, t, r, b);
            d.draw(c);
            return;
        }
        final float s = Math.max(w / (float) iw, h / (float) ih);
        final int dw = (int) (iw * s), dh = (int) (ih * s);
        final int x = l + (w - dw) / 2, y = t + (h - dh) / 2;
        c.save();
        c.clipRect(l, t, r, b);
        d.setBounds(x, y, x + dw, y + dh);
        d.draw(c);
        c.restore();
    }

    private View buildPoster(Context context) {
        final Drawable wallpaper = backgroundIndex < 0 ? wallpaperForPoster() : null;
        final int[] colors = backgroundIndex >= 0 ? GRADIENTS[backgroundIndex] : null;
        final LinearLayout frame = new LinearLayout(context) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF r = new RectF();
            final Path clip = new Path();

            @Override
            protected void dispatchDraw(Canvas canvas) {
                r.set(0, 0, getWidth(), getHeight());
                clip.rewind();
                clip.addRoundRect(r, dp(22), dp(22), Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clip);
                if (wallpaper != null) {
                    if (wallpaper instanceof BitmapDrawable || wallpaper.getIntrinsicWidth() > 0) {
                        drawCenterCrop(canvas, wallpaper, 0, 0, getWidth(), getHeight());
                    } else {
                        drawCenterCrop(canvas, wallpaper, 0, 0, getWidth(), getHeight());
                    }
                } else if (colors != null) {
                    p.setShader(new LinearGradient(0, 0, getWidth(), getHeight(), colors[0], colors[1], Shader.TileMode.CLAMP));
                    canvas.drawRect(r, p);
                    p.setShader(null);
                } else {
                    canvas.drawColor(Theme.getColor(Theme.key_chat_wallpaper));
                }
                super.dispatchDraw(canvas);
                canvas.restore();
            }
        };
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setPadding(dp(8), dp(12), dp(8), dp(10));

        if (!hideNames && !TextUtils.isEmpty(chatTitle)) {
            final TextView hdr = new TextView(context);
            hdr.setTypeface(IosFonts.semibold());
            hdr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
            hdr.setTextColor(Color.WHITE);
            hdr.setGravity(Gravity.CENTER);
            hdr.setPadding(dp(10), dp(3), dp(10), dp(4));
            final GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(dp(12));
            pill.setColor(0x55000000);
            hdr.setBackground(pill);
            hdr.setText(chatTitle);
            hdr.setSingleLine(true);
            hdr.setEllipsize(TextUtils.TruncateAt.END);
            frame.addView(hdr, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 10));
        }

        final int textSize = Math.max(12, Math.min(SharedConfig.fontSize, 24));
        final int inBubble = Theme.getColor(Theme.key_chat_inBubble);
        final int outBubble = Theme.getColor(Theme.key_chat_outBubble);
        final int inText = Theme.getColor(Theme.key_chat_messageTextIn);
        final int outText = Theme.getColor(Theme.key_chat_messageTextOut);
        final int inTime = Theme.getColor(Theme.key_chat_inTimeText);
        final int outTime = Theme.getColor(Theme.key_chat_outTimeText);
        final int inReply = Theme.getColor(Theme.key_chat_inReplyLine);
        final int outReply = Theme.getColor(Theme.key_chat_outReplyLine);

        int anonIdx = 1;
        final HashMap<Long, String> anonMap = new HashMap<>();
        for (int i = 0; i < messages.size(); i++) {
            final MessageObject mo = messages.get(i);
            final boolean out = mo.isOutOwner();
            final long fromId = mo.getFromChatId();
            final boolean nextSameSender = i + 1 < messages.size() && messages.get(i + 1).getFromChatId() == fromId && messages.get(i + 1).isOutOwner() == out;
            final boolean prevSameSender = i > 0 && messages.get(i - 1).getFromChatId() == fromId && messages.get(i - 1).isOutOwner() == out;

            final LinearLayout line = new LinearLayout(context);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.BOTTOM | (out ? Gravity.END : Gravity.START));

            if (group && !out && !hideAvatars) {
                if (!nextSameSender) {
                    final BackupImageView av = new BackupImageView(context);
                    av.setRoundRadius(dp(15));
                    final AvatarDrawable ad = new AvatarDrawable();
                    final TLObject peer = fromId > 0 ? MessagesController.getInstance(account).getUser(fromId) : MessagesController.getInstance(account).getChat(-fromId);
                    if (hideNames) {
                        ad.setInfo(fromId, anonName(anonMap, fromId, anonIdx), null);
                        av.setImageDrawable(ad);
                    } else {
                        if (peer instanceof TLGen_User) ad.setInfo(account, (TLGen_User) peer);
                        else if (peer instanceof TLGen_Chat) ad.setInfo(account, (TLGen_Chat) peer);
                        av.setForUserOrChat(peer, ad);
                    }
                    line.addView(av, LayoutHelper.createLinear(30, 30, Gravity.BOTTOM, 0, 0, 6, 0));
                } else {
                    line.addView(new View(context), LayoutHelper.createLinear(30, 30, Gravity.BOTTOM, 0, 0, 6, 0));
                }
            }

            final boolean stickerLike = mo.isSticker() || mo.isAnimatedSticker() || mo.isRoundVideo();
            final LinearLayout bubble = new LinearLayout(context);
            bubble.setOrientation(LinearLayout.VERTICAL);
            if (!stickerLike) {
                bubble.setPadding(dp(10), dp(6), dp(10), dp(6));
                final GradientDrawable bBg = new GradientDrawable();
                final float big = dp(17), small = dp(6);
                final float tl = out ? big : (prevSameSender ? small : big);
                final float bl = out ? big : (nextSameSender ? small : big);
                final float tr = out ? (prevSameSender ? small : big) : big;
                final float br = out ? (nextSameSender ? small : big) : big;
                bBg.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
                bBg.setColor(out ? outBubble : inBubble);
                bubble.setBackground(bBg);
            }

            if (!out && group && !prevSameSender && !stickerLike) {
                final String senderName = hideNames ? anonName(anonMap, fromId, anonIdx) : resolveSenderName(fromId);
                if (hideNames && !anonMap.containsKey(fromId)) anonIdx++;
                if (!TextUtils.isEmpty(senderName)) {
                    final TextView sn = new TextView(context);
                    sn.setTypeface(IosFonts.semibold());
                    sn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSize - 2);
                    sn.setTextColor(Theme.getColor(Theme.keys_avatar_nameInMessage[(int) (Math.abs(fromId) % 7)]));
                    sn.setText(senderName);
                    bubble.addView(sn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 2));
                }
            } else if (hideNames && !anonMap.containsKey(fromId) && !out) {
                anonName(anonMap, fromId, anonIdx++);
            }

            // reply header
            if (mo.replyMessageObject != null && !stickerLike) {
                final MessageObject r = mo.replyMessageObject;
                final LinearLayout rep = new LinearLayout(context) {
                    final Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);

                    @Override
                    protected void dispatchDraw(Canvas canvas) {
                        lp.setColor(out ? outReply : inReply);
                        canvas.drawRoundRect(0, 0, dp(3), getHeight(), dp(1.5f), dp(1.5f), lp);
                        super.dispatchDraw(canvas);
                    }
                };
                rep.setOrientation(LinearLayout.VERTICAL);
                rep.setPadding(dp(8), dp(2), dp(6), dp(2));
                final GradientDrawable rbg = new GradientDrawable();
                rbg.setCornerRadius(dp(5));
                rbg.setColor(((out ? outReply : inReply) & 0x00FFFFFF) | 0x1A000000);
                rep.setBackground(rbg);
                final TextView rn = new TextView(context);
                rn.setTypeface(IosFonts.semibold());
                rn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSize - 3);
                rn.setTextColor(out ? outReply : inReply);
                rn.setSingleLine(true);
                rn.setEllipsize(TextUtils.TruncateAt.END);
                rn.setText(hideNames ? t("Ответ", "Reply") : resolveSenderName(r.getFromChatId()));
                rep.addView(rn);
                final TextView rt = new TextView(context);
                rt.setTypeface(IosFonts.regular());
                rt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSize - 3);
                rt.setTextColor(out ? outText : inText);
                rt.setSingleLine(true);
                rt.setEllipsize(TextUtils.TruncateAt.END);
                String rtxt = extractReadableText(r);
                if (redactSensitive) rtxt = REDACT_PATTERN.matcher(rtxt).replaceAll("••••••");
                rt.setText(Emoji.replaceEmoji(rtxt, rt.getPaint().getFontMetricsInt(), false));
                rep.addView(rt);
                bubble.addView(rep, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));
            }

            // media
            final View media = buildMedia(context, mo);
            if (media != null) {
                bubble.addView(media, media.getLayoutParams() != null ? (LinearLayout.LayoutParams) media.getLayoutParams()
                    : LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            }

            final int msgId = mo.getId();
            final CharSequence text = buildText(mo, media != null);
            if (text != null) {
                final TextView msgTv = new TextView(context);
                msgTv.setTypeface(IosFonts.regular());
                msgTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSize);
                msgTv.setLineSpacing(dp(1.5f), 1.0f);
                msgTv.setTextColor(out ? outText : inText);
                msgTv.setText(Emoji.replaceEmoji(text, msgTv.getPaint().getFontMetricsInt(), false));
                // Direct in-image text selection to blur / unblur exact fragments (no popup menu!)
                msgTv.setTextIsSelectable(true);
                msgTv.setCustomSelectionActionModeCallback(new android.view.ActionMode.Callback() {
                    private static final int ID_BLUR = 9101;
                    private static final int ID_UNBLUR = 9102;
                    @Override
                    public boolean onCreateActionMode(android.view.ActionMode mode, android.view.Menu menu) {
                        menu.clear();
                        menu.add(0, ID_BLUR, 0, t("Размыть", "Blur"));
                        if (blurWhole.contains(msgId) || blurRanges.containsKey(msgId)) {
                            menu.add(0, ID_UNBLUR, 1, t("Снять размытие", "Unblur"));
                        }
                        return true;
                    }
                    @Override
                    public boolean onPrepareActionMode(android.view.ActionMode mode, android.view.Menu menu) {
                        final boolean hasBlur = blurWhole.contains(msgId) || blurRanges.containsKey(msgId);
                        final android.view.MenuItem unblurItem = menu.findItem(ID_UNBLUR);
                        if (hasBlur && unblurItem == null) {
                            menu.add(0, ID_UNBLUR, 1, t("Снять размытие", "Unblur"));
                            return true;
                        } else if (!hasBlur && unblurItem != null) {
                            menu.removeItem(ID_UNBLUR);
                            return true;
                        }
                        return false;
                    }
                    @Override
                    public boolean onActionItemClicked(android.view.ActionMode mode, android.view.MenuItem item) {
                        final int s = Math.min(msgTv.getSelectionStart(), msgTv.getSelectionEnd());
                        final int e = Math.max(msgTv.getSelectionStart(), msgTv.getSelectionEnd());
                        if (item.getItemId() == ID_BLUR && s >= 0 && e > s) {
                            addBlurRange(msgId, s, e);
                            mode.finish();
                            AndroidUtilities.runOnUIThread(IosgramScreenshotSheet.this::rebuildPreview);
                            return true;
                        } else if (item.getItemId() == ID_UNBLUR) {
                            blurRanges.remove(msgId);
                            blurWhole.remove(msgId);
                            mode.finish();
                            AndroidUtilities.runOnUIThread(IosgramScreenshotSheet.this::rebuildPreview);
                            return true;
                        }
                        return false;
                    }
                    @Override public void onDestroyActionMode(android.view.ActionMode mode) {}
                });
                // Quick single-tap on any word directly on the preview image toggles blur on that word
                final float[] tapXY = new float[2];
                msgTv.setOnTouchListener((tvView, ev) -> {
                    if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        tapXY[0] = ev.getX();
                        tapXY[1] = ev.getY();
                    } else if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                        final int s = msgTv.getSelectionStart(), e = msgTv.getSelectionEnd();
                        final boolean hasSel = s >= 0 && e >= 0 && s != e;
                        if (!hasSel && Math.hypot(ev.getX() - tapXY[0], ev.getY() - tapXY[1]) < dp(10)
                                && (ev.getEventTime() - ev.getDownTime()) < 260L) {
                            final android.text.Layout lay = msgTv.getLayout();
                            if (lay != null) {
                                final int lineIdx = lay.getLineForVertical(Math.max(0, (int) ev.getY() - msgTv.getTotalPaddingTop()));
                                final int off = lay.getOffsetForHorizontal(lineIdx, Math.max(0f, ev.getX() - msgTv.getTotalPaddingLeft()));
                                if (toggleWordBlurAt(msgId, msgTv.getText(), off)) {
                                    msgTv.post(IosgramScreenshotSheet.this::rebuildPreview);
                                    return true;
                                }
                            }
                        }
                    }
                    return false;
                });
                bubble.addView(msgTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, media != null ? 4 : 0, 0, 0));
            }

            if (!hideTimestamps && mo.messageOwner != null && mo.messageOwner.date > 0) {
                final TextView timeTv = new TextView(context);
                timeTv.setTypeface(IosFonts.regular());
                timeTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f);
                timeTv.setTextColor(stickerLike ? Color.WHITE : (out ? outTime : inTime));
                timeTv.setText(LocaleController.getInstance().getFormatterDay().format((long) mo.messageOwner.date * 1000L));
                if (stickerLike) {
                    final GradientDrawable tb = new GradientDrawable();
                    tb.setCornerRadius(dp(9));
                    tb.setColor(0x66000000);
                    timeTv.setBackground(tb);
                    timeTv.setPadding(dp(6), dp(1), dp(6), dp(1));
                }
                bubble.addView(timeTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END, 10, 2, 0, 0));
            }

            if (text == null) {
                // Media-only bubble: tap directly on the bubble toggles whole blur
                bubble.setOnClickListener(v -> {
                    if (blurWhole.contains(msgId)) blurWhole.remove(msgId);
                    else blurWhole.add(msgId);
                    rebuildPreview();
                });
            }
            line.addView(bubble, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            bubble.setMinimumWidth(dp(64));
            // Match authentic Telegram iOS chat bubble max width (~76% of chat viewport)
            final int maxW = (int) ((AndroidUtilities.displaySize.x - dp(40)) * 0.76f);
            bubble.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            if (bubble.getMeasuredWidth() >= maxW) {
                bubble.getLayoutParams().width = maxW;
            }
            frame.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, i == 0 ? 0 : (!prevSameSender ? 8 : 2), 0, 0));
        }
        return frame;
    }

    private String anonName(HashMap<Long, String> map, long fromId, int idx) {
        String s = map.get(fromId);
        if (s == null) {
            s = t("Участник ", "Member ") + idx;
            map.put(fromId, s);
        }
        return s;
    }

    /** photo / video / sticker / round video preview with the real aspect ratio; null for text-only messages */
    private View buildMedia(Context context, MessageObject mo) {
        try {
            final int maxW = (int) ((AndroidUtilities.displaySize.x - dp(48)) * 0.72f / AndroidUtilities.density);
            if (mo.isSticker() || mo.isAnimatedSticker()) {
                final TLRPC.Document doc = mo.getDocument();
                if (doc == null) return null;
                final BackupImageView iv = new BackupImageView(context);
                final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 320);
                iv.setImage(ImageLocation.getForDocument(doc), "150_150", ImageLocation.getForDocument(thumb, doc), "150_150", null, mo);
                iv.setLayoutParams(LayoutHelper.createLinear(150, 150));
                return iv;
            }
            if (mo.isRoundVideo()) {
                final TLRPC.Document doc = mo.getDocument();
                if (doc == null) return null;
                final BackupImageView iv = new BackupImageView(context);
                iv.setRoundRadius(dp(80));
                final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 320);
                iv.setImage(ImageLocation.getForDocument(thumb, doc), "160_160", (Drawable) null, mo);
                iv.setLayoutParams(LayoutHelper.createLinear(160, 160));
                return iv;
            }
            if (mo.isPhoto() || mo.isVideo() || mo.isGif()) {
                TLRPC.PhotoSize big = null;
                TLObject parent = mo.messageOwner;
                int w = 0, h = 0;
                ImageLocation loc = null;
                if (mo.isPhoto() && mo.messageOwner.media != null && mo.messageOwner.media.photo != null) {
                    big = FileLoader.getClosestPhotoSizeWithSize(mo.photoThumbs, AndroidUtilities.getPhotoSize());
                    if (big != null) {
                        loc = ImageLocation.getForObject(big, mo.photoThumbsObject);
                        w = big.w;
                        h = big.h;
                    }
                } else if (mo.getDocument() != null) {
                    final TLRPC.Document doc = mo.getDocument();
                    big = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 640);
                    if (big != null) {
                        loc = ImageLocation.getForDocument(big, doc);
                        w = big.w;
                        h = big.h;
                    }
                    for (TLRPC.DocumentAttribute a : doc.attributes) {
                        if (a instanceof TLRPC.TL_documentAttributeVideo) {
                            w = a.w;
                            h = a.h;
                        }
                    }
                }
                if (loc == null) return null;
                if (w <= 0 || h <= 0) {
                    w = 4;
                    h = 3;
                }
                final int dw = maxW;
                final int dh = Math.max(80, Math.min(maxW * 4 / 3, Math.round(dw * h / (float) w)));
                final FrameLayout box = new FrameLayout(context);
                final BackupImageView iv = new BackupImageView(context);
                iv.setRoundRadius(dp(12));
                iv.setImage(loc, dw + "_" + dh, (Drawable) null, mo);
                box.addView(iv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
                if (mo.isVideo()) {
                    final TextView dur = new TextView(context);
                    dur.setTextColor(Color.WHITE);
                    dur.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
                    dur.setTypeface(IosFonts.medium());
                    dur.setPadding(dp(6), dp(1), dp(6), dp(1));
                    final GradientDrawable db = new GradientDrawable();
                    db.setCornerRadius(dp(9));
                    db.setColor(0x66000000);
                    dur.setBackground(db);
                    dur.setText("▶ " + AndroidUtilities.formatShortDuration((int) mo.getDuration()));
                    box.addView(dur, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.START, 6, 6, 0, 0));
                }
                box.setLayoutParams(LayoutHelper.createLinear(dw, dh, 0, 0, 0, 0));
                return box;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return null;
    }

    /** the message text with redaction and the user's blur spans applied; null when there is nothing to show */
    private CharSequence buildText(MessageObject mo, boolean hasMedia) {
        String txt;
        if (!TextUtils.isEmpty(mo.messageOwner.message)) {
            txt = mo.messageOwner.message;
        } else if (hasMedia) {
            return null;
        } else {
            txt = extractReadableText(mo);
        }
        if (redactSensitive) {
            txt = REDACT_PATTERN.matcher(txt).replaceAll("••••••");
        }
        final SpannableStringBuilder sb = new SpannableStringBuilder(txt);
        final int id = mo.getId();
        if (blurWhole.contains(id)) {
            sb.setSpan(new BlurSpan(), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else {
            final ArrayList<int[]> ranges = blurRanges.get(id);
            if (ranges != null) {
                for (int[] r : ranges) {
                    final int s = Math.max(0, Math.min(r[0], sb.length())), e = Math.max(0, Math.min(r[1], sb.length()));
                    if (e > s) sb.setSpan(new BlurSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
        return sb;
    }

    /** a pixel-matte spoiler drawn over the covered text (also in the exported PNG) */
    private static class BlurSpan extends ReplacementSpan {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            if (fm != null) paint.getFontMetricsInt(fm);
            return (int) Math.ceil(paint.measureText(text, start, end));
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
            final float w = paint.measureText(text, start, end);
            final int color = paint.getColor();
            p.setColor((color & 0x00FFFFFF) | 0x38000000);
            final float t = top + dp(2), b = bottom - dp(2);
            canvas.drawRoundRect(x, t, x + w, b, dp(4), dp(4), p);
            // matte pixels: a deterministic dot field, denser in the middle of the line
            p.setColor((color & 0x00FFFFFF) | 0x8C000000);
            final float step = dp(2.2f);
            int k = (start * 31 + end * 17);
            for (float yy = t + step / 2; yy < b; yy += step) {
                for (float xx = x + step / 2; xx < x + w; xx += step) {
                    k = k * 1103515245 + 12345;
                    if (((k >>> 16) & 3) != 0) {
                        canvas.drawRect(xx, yy, xx + dp(1.2f), yy + dp(1.2f), p);
                    }
                }
            }
        }
    }

    private void openBlurEditor(MessageObject mo, int msgId) {
        final Context ctx = getContext();
        String raw = !TextUtils.isEmpty(mo.messageOwner.message) ? mo.messageOwner.message : null;
        if (raw == null) {
            blurWhole.add(msgId); // media-only: blur means the whole bubble text (caption/label)
            rebuildPreview();
            return;
        }
        if (redactSensitive) raw = REDACT_PATTERN.matcher(raw).replaceAll("••••••");
        final TextView sel = new TextView(ctx);
        sel.setText(raw);
        sel.setTextIsSelectable(true);
        sel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        sel.setTypeface(IosFonts.regular());
        sel.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        sel.setPadding(dp(22), dp(6), dp(22), dp(6));
        final ScrollView sc = new ScrollView(ctx);
        sc.addView(sel);
        final AlertDialog.Builder b = new AlertDialog.Builder(ctx);
        b.setTitle(t("Выделите текст для размытия", "Select text to blur"));
        b.setView(sc);
        b.setPositiveButton(t("Размыть выделенное", "Blur Selection"), (d, w) -> {
            final int s = Math.min(sel.getSelectionStart(), sel.getSelectionEnd());
            final int e = Math.max(sel.getSelectionStart(), sel.getSelectionEnd());
            if (s >= 0 && e > s) {
                ArrayList<int[]> list = blurRanges.get(msgId);
                if (list == null) blurRanges.put(msgId, list = new ArrayList<>());
                list.add(new int[]{s, e});
                rebuildPreview();
            }
        });
        b.setNeutralButton(t("Сбросить", "Reset"), (d, w) -> {
            blurRanges.remove(msgId);
            blurWhole.remove(msgId);
            rebuildPreview();
        });
        b.setNegativeButton(t("Размыть целиком", "Blur All"), (d, w) -> {
            blurWhole.add(msgId);
            rebuildPreview();
        });
        b.show();
    }

    private void addBlurRange(int msgId, int s, int e) {
        if (e <= s) return;
        ArrayList<int[]> list = blurRanges.get(msgId);
        if (list == null) blurRanges.put(msgId, list = new ArrayList<>());
        list.add(new int[]{s, e});
    }

    private boolean toggleWordBlurAt(int msgId, CharSequence text, int offset) {
        if (TextUtils.isEmpty(text)) return false;
        final int n = text.length();
        int p = Math.max(0, Math.min(offset, n - 1));
        if (Character.isWhitespace(text.charAt(p))) {
            if (p > 0 && !Character.isWhitespace(text.charAt(p - 1))) p--;
            else return false;
        }
        int s = p, e = p + 1;
        while (s > 0 && !Character.isWhitespace(text.charAt(s - 1))) s--;
        while (e < n && !Character.isWhitespace(text.charAt(e))) e++;
        if (e <= s) return false;
        if (blurWhole.remove(msgId)) {
            if (s > 0) addBlurRange(msgId, 0, s);
            if (e < n) addBlurRange(msgId, e, n);
            return true;
        }
        ArrayList<int[]> list = blurRanges.get(msgId);
        if (list != null) {
            for (int i = list.size() - 1; i >= 0; i--) {
                final int[] r = list.get(i);
                if (r[0] <= p && p < r[1]) {
                    list.remove(i);
                    if (list.isEmpty()) blurRanges.remove(msgId);
                    return true;
                }
            }
        }
        addBlurRange(msgId, s, e);
        return true;
    }

    private String resolveSenderName(long fromId) {
        if (fromId > 0) {
            final TLGen_User u = MessagesController.getInstance(account).getUser(fromId);
            return u != null ? UserObject.getUserName(u) : "";
        } else if (fromId < 0) {
            final TLGen_Chat c = MessagesController.getInstance(account).getChat(-fromId);
            return c != null ? c.title : "";
        }
        return "";
    }

    private String extractReadableText(MessageObject mo) {
        if (!TextUtils.isEmpty(mo.messageOwner.message)) {
            return mo.messageOwner.message;
        }
        if (!TextUtils.isEmpty(mo.caption)) {
            return mo.caption.toString();
        }
        if (mo.isVoice()) return t("🎤 Голосовое сообщение", "🎤 Voice message");
        if (mo.isRoundVideo()) return t("🎥 Видеосообщение", "🎥 Video message");
        if (mo.isSticker() || mo.isAnimatedSticker()) return t("Стикер", "Sticker");
        if (mo.isPhoto()) return t("🖼 Фотография", "🖼 Photo");
        if (mo.isVideo()) return t("🎬 Видео", "🎬 Video");
        if (mo.isMusic()) return "🎵 " + mo.getMusicTitle();
        return t("📄 Вложение", "📄 Attachment");
    }

    /* ------------------------------------------------------------------------------------------- export */

    private void exportCard(boolean share) {
        Bitmap bmp = null;
        try {
            final View poster = currentPoster;
            if (poster == null || poster.getWidth() <= 0 || poster.getHeight() <= 0) return;
            final float scale = 1080f / poster.getWidth();
            bmp = Bitmap.createBitmap(1080, Math.max(1, Math.round(poster.getHeight() * scale)), Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            c.scale(scale, scale);
            poster.draw(c);
            final File out = new File(AndroidUtilities.getCacheDir(), "iosgram_shot_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
            }
            if (share) {
                final Uri uri = FileProvider.getUriForFile(getContext(), ApplicationLoader.getApplicationId() + ".provider", out);
                final Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("image/png");
                intent.putExtra(Intent.EXTRA_STREAM, uri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (getContext() instanceof Activity) {
                    getContext().startActivity(Intent.createChooser(intent, t("Поделиться скриншотом", "Share Screenshot")));
                }
            } else {
                MediaController.saveFile(out.getAbsolutePath(), getContext(), 0, out.getName(), "image/png", null);
            }
            dismiss();
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (bmp != null) bmp.recycle();
        }
    }
}
