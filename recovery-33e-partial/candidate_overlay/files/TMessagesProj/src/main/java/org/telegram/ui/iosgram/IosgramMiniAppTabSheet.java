package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/**
 * Configuration sheet for the customizable Mini-App tab in the iOSgram bottom navigation bar:
 * - Enter any Mini-App link (`t.me/wallet`, `t.me/bot/app`, `@bot`, or `https://...`) + quick presets
 * - Custom tab bar label
 * - 36 varied SF-Symbol vector icons in a clean 6-column caption-free grid
 * - True iOS 26 pill capsule Save button (radius = height / 2)
 */
public class IosgramMiniAppTabSheet extends BottomSheet {

    public static final int ICON_COUNT = IosgramTabGlyph.MINI_APP_ICON_COUNT;

    public static int resolveLottieRes(int iconIndex) {
        return R.raw.tab_models;
    }

    public static Drawable resolveTabDrawable(int iconIndex) {
        return IosgramTabGlyph.forMiniApp(iconIndex);
    }

    private static final String[][] PRESETS = {
        {"Кошелёк", "Wallet", "https://t.me/wallet", "1"},
        {"Fragment", "Fragment", "https://fragment.com", "0"},
        {"Durger King", "Durger King", "https://t.me/DurgerKingBot", "2"},
        {"Gamee", "Gamee", "https://t.me/gamee", "3"},
        {"Стикеры", "Stickers", "https://t.me/Stickers", "4"},
        {"TON Space", "TON Space", "https://t.me/wallet/start", "10"},
    };

    private int selectedIcon;
    private final FrameLayout[] iconCells = new FrameLayout[ICON_COUNT];
    private final ImageView[] iconImages = new ImageView[ICON_COUNT];

    public IosgramMiniAppTabSheet(Context context, Runnable onSaved) {
        super(context, true);
        setApplyBottomPadding(false);
        setApplyTopPadding(false);

        final boolean dark = Theme.isCurrentThemeDark();
        final int bgColor = dark ? 0xFF1C1C1E : 0xFFF2F2F7;
        final int cardColor = dark ? 0xFF2C2C2E : 0xFFFFFFFF;
        final int textPrimary = dark ? 0xFFFFFFFF : 0xFF000000;
        final int textSecondary = dark ? 0xFF8E8E93 : 0xFF6D6D72;
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton);

        fixNavigationBar(bgColor);

        final GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(bgColor);
        sheetBg.setCornerRadii(new float[]{dp(26), dp(26), dp(26), dp(26), 0, 0, 0, 0});
        shadowDrawable = sheetBg;

        selectedIcon = IosgramTabGlyph.normalizeMiniAppIndex(IosgramTabs.miniAppIconIndex());

        final ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);

        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(24) + AndroidUtilities.navigationBarHeight);
        scrollView.addView(root, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Grabber pill
        final View grabber = new View(context);
        final GradientDrawable grabBg = new GradientDrawable();
        grabBg.setColor(dark ? 0x44FFFFFF : 0x33000000);
        grabBg.setCornerRadius(dp(2.5f));
        grabber.setBackground(grabBg);
        root.addView(grabber, LayoutHelper.createLinear(36, 5, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 10));

        // Header
        final FrameLayout header = new FrameLayout(context);
        final TextView titleView = new TextView(context);
        titleView.setText(IosgramConfig.t("Вкладка мини-приложения", "Mini-App Tab"));
        titleView.setTypeface(IosFonts.semibold());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleView.setTextColor(textPrimary);
        titleView.setGravity(Gravity.CENTER);
        header.addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 40, 0, 40, 0));

        final ImageView closeBtn = new ImageView(context);
        closeBtn.setScaleType(ImageView.ScaleType.CENTER);
        closeBtn.setImageResource(R.drawable.ic_close_white);
        closeBtn.setColorFilter(new PorterDuffColorFilter(textSecondary, PorterDuff.Mode.SRC_IN));
        final GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.OVAL);
        closeBg.setColor(dark ? 0xFF2C2C2E : 0xFFE5E5EA);
        closeBtn.setBackground(closeBg);
        closeBtn.setOnClickListener(v -> dismiss());
        closeBtn.setVisibility(View.GONE); // 33f #10: no ✕ — grabber + swipe-down like every iOSgram sheet
        header.addView(closeBtn, LayoutHelper.createFrame(30, 30, Gravity.END | Gravity.CENTER_VERTICAL));
        root.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 0, 0, 0, 14));

        // URL section
        root.addView(makeSectionLabel(context, IosgramConfig.t("ССЫЛКА НА МИНИ-ПРИЛОЖЕНИЕ ИЛИ БОТА", "MINI-APP OR BOT LINK"), textSecondary),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 0, 4, 6));

        final EditText urlInput = makeField(context, cardColor, textPrimary, textSecondary,
            "t.me/wallet, t.me/bot/app, @bot", IosgramTabs.miniAppUrl());
        root.addView(urlInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 0, 0, 10));

        //Title section (created before preset clicks reference it)
        final EditText labelInput = makeField(context, cardColor, textPrimary, textSecondary,
            IosgramConfig.t("Подпись вкладки (напр. Кошелёк)", "Tab title (e.g. Wallet)"),
            IosgramTabs.miniAppCustomTitle());

        // Presets horizontal pills
        final HorizontalScrollView presetsScroll = new HorizontalScrollView(context);
        presetsScroll.setHorizontalScrollBarEnabled(false);
        final LinearLayout presetsRow = new LinearLayout(context);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < PRESETS.length; i++) {
            final String[] p = PRESETS[i];
            final TextView chip = new TextView(context);
            chip.setText(IosgramConfig.t(p[0], p[1]));
            chip.setTypeface(IosFonts.medium());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            chip.setTextColor(accent);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(14), 0, dp(14), 0);
            final GradientDrawable chipBg = new GradientDrawable();
            chipBg.setColor(cardColor);
            chipBg.setCornerRadius(dp(17)); // exact height/2 (34dp)
            chip.setBackground(chipBg);
            chip.setOnClickListener(v -> {
                urlInput.setText(p[2]);
                urlInput.setSelection(urlInput.getText().length());
                if (TextUtils.isEmpty(labelInput.getText())) {
                    labelInput.setText(IosgramConfig.t(p[0], p[1]));
                }
                try {
                    selectedIcon = Integer.parseInt(p[3]);
                    refreshIconSelection(cardColor, accent, textPrimary);
                } catch (Throwable ignore) {
                }
            });
            presetsRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, i < PRESETS.length - 1 ? 8 : 0, 0));
        }
        presetsScroll.addView(presetsRow);
        root.addView(presetsScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

        root.addView(makeSectionLabel(context, IosgramConfig.t("НАЗВАНИЕ НА ПАНЕЛИ ВКЛАДОК", "TAB BAR LABEL"), textSecondary),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 0, 4, 6));
        root.addView(labelInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 0, 0, 16));

        // Caption-free 6x6 icon grid (36 varied icons!)
        root.addView(makeSectionLabel(context, IosgramConfig.t("ЗНАЧОК ВКЛАДКИ", "TAB ICON"), textSecondary),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 0, 4, 8));

        // 33f #5: GridLayout.spec(.., 1f) inside a ScrollView measured the cells at 0 width → rows of weighted cells.
        // Icons with an SF-symbol lottie render the real RLottieDrawable and play it when picked.
        final LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout gridRow = null;
        for (int i = 0; i < ICON_COUNT; i++) {
            final int idx = i;
            if (i % 6 == 0) {
                gridRow = new LinearLayout(context);
                gridRow.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(gridRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52));
            }
            final FrameLayout cell = new FrameLayout(context);

            final ImageView iv = new ImageView(context);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            final int lottie = IosgramTabGlyph.miniAppLottie(idx);
            if (lottie != 0) {
                final org.telegram.ui.Components.RLottieDrawable d = new org.telegram.ui.Components.RLottieDrawable(lottie, dp(44), dp(44));
                d.setAutoRepeat(0);
                d.setAllowDecodeSingleFrame(true);
                d.setCurrentFrame(Math.max(0, d.getFramesCount() - 1), false);
                iv.setImageDrawable(d);
                cell.addView(iv, LayoutHelper.createFrame(44, 44, Gravity.CENTER));
            } else {
                iv.setImageDrawable(IosgramTabGlyph.forMiniAppPreview(idx, 26));
                cell.addView(iv, LayoutHelper.createFrame(26, 26, Gravity.CENTER));
            }

            cell.setOnClickListener(v -> {
                selectedIcon = idx;
                refreshIconSelection(cardColor, accent, textPrimary);
                if (iv.getDrawable() instanceof org.telegram.ui.Components.RLottieDrawable) {
                    final org.telegram.ui.Components.RLottieDrawable d = (org.telegram.ui.Components.RLottieDrawable) iv.getDrawable();
                    d.setCurrentFrame(0, false);
                    d.start();
                }
            });

            gridRow.addView(cell, LayoutHelper.createLinear(0, 46, 1f, 3, 3, 3, 3));
            iconCells[i] = cell;
            iconImages[i] = iv;
        }
        refreshIconSelection(cardColor, accent, textPrimary);
        root.addView(grid, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 20));

        // Save button — true iOS 26 pill capsule (height = 50dp, cornerRadius = 25dp)
        final TextView saveBtn = new TextView(context);
        saveBtn.setText(IosgramConfig.t("Сохранить вкладку", "Save Tab"));
        saveBtn.setTypeface(IosFonts.semibold());
        saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        saveBtn.setTextColor(0xFFFFFFFF);
        saveBtn.setGravity(Gravity.CENTER);
        final GradientDrawable saveBg = new GradientDrawable();
        saveBg.setColor(accent);
        saveBg.setCornerRadius(dp(25));
        saveBtn.setBackground(saveBg);
        saveBtn.setOnClickListener(v -> {
            String url = urlInput.getText() == null ? "" : urlInput.getText().toString().trim();
            if (!TextUtils.isEmpty(url)) {
                if (url.startsWith("@")) {
                    url = "https://t.me/" + url.substring(1);
                } else if (!url.startsWith("http://") && !url.startsWith("https://") && !url.startsWith("tg://")) {
                    if (url.startsWith("t.me/")) {
                        url = "https://" + url;
                    } else if (!url.contains(".")) {
                        url = "https://t.me/" + url;
                    } else {
                        url = "https://" + url;
                    }
                }
            }
            final String title = labelInput.getText() == null ? "" : labelInput.getText().toString().trim();
            IosgramTabs.saveMiniAppConfig(url, title, selectedIcon);
            AndroidUtilities.hideKeyboard(urlInput);
            dismiss();
            if (onSaved != null) {
                onSaved.run();
            }
        });
        root.addView(saveBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));

        setCustomView(scrollView);
    }

    private void refreshIconSelection(int cardColor, int accent, int textPrimary) {
        for (int i = 0; i < ICON_COUNT; i++) {
            final FrameLayout cell = iconCells[i];
            if (cell == null) continue;
            final boolean sel = (i == selectedIcon);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            if (sel) {
                bg.setColor((accent & 0x00FFFFFF) | 0x26000000);
                bg.setStroke(dp(1.8f), accent);
            } else {
                bg.setColor(cardColor);
            }
            cell.setBackground(bg);
            if (iconImages[i] != null) {
                iconImages[i].setColorFilter(new PorterDuffColorFilter(sel ? accent : textPrimary, PorterDuff.Mode.SRC_IN));
            }
        }
    }

    private static TextView makeSectionLabel(Context context, String text, int color) {
        final TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTypeface(IosFonts.regular());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTextColor(color);
        return tv;
    }

    private static EditText makeField(Context context, int bgColor, int textColor, int hintColor, String hint, String value) {
        final EditText et = new EditText(context);
        et.setTypeface(IosFonts.regular());
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        et.setTextColor(textColor);
        et.setHintTextColor(hintColor);
        et.setHint(hint);
        et.setText(value);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setImeOptions(EditorInfo.IME_ACTION_DONE);
        et.setPadding(dp(16), 0, dp(16), 0);
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(24)); // true pill input field (48dp / 2)
        et.setBackground(bg);
        return et;
    }
}
