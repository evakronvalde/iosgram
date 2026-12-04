package org.telegram.ui.ios.chat;

/**
 * Панель вложений в стиле iOS (AttachmentUI/AttachmentPanel.swift и
 * MediaPickerUI/MediaPickerScreen.swift, MediaPickerGridItem.swift; Telegram iOS 13.2).
 *
 * iOS, стиль .glass:
 *  - нижняя стеклянная капсула высотой 62, отступ по бокам 22 (glassPanelInset),
 *    над нижним краем 8 + safe area; 3 вкладки — ширина 240, 4 — 300, 2 — 160;
 *  - «линза» выбранной вкладки — капсула с отступом 3 внутри панели (56 в высоту, r = 28);
 *  - кнопка вкладки 72 × 62, иконка — Lottie 30 × 30 (TabPhoto, TabFile, …),
 *    подпись Medium 10; при больше чем 5 вкладках кнопки идут с шагом 62 и скроллятся;
 *  - сетка галереи: 3 столбца, промежуток 1 pt, без внешних полей; ячейка камеры — 1 × 2;
 *  - галочка 29 × 29 в 3 pt от правого верхнего угла;
 *  - длительность видео Semibold 11, белым с тенью, в 6 pt от правого нижнего угла.
 */
public final class IosAttach {

    public static final boolean ENABLED = IosChatInput.ENABLED;

    /** Высота стеклянной капсулы вкладок. */
    public static final int PANEL_HEIGHT = 62;
    /** Боковой отступ капсулы от краёв экрана. */
    public static final int PANEL_SIDE = 22;
    /** Отступ капсулы над нижним краем (над навигационной панелью). */
    public static final int PANEL_BOTTOM = 8;
    /** Внутренний отступ «линзы» выделения. */
    public static final int LENS_INSET = 3;

    /** Ширина кнопки вкладки и её минимальная ширина. */
    public static final int TAB_WIDTH = 72;
    public static final int TAB_MIN_WIDTH = 62;
    /** Иконка вкладки. */
    public static final int TAB_ICON = 30;
    /** Верх иконки внутри «линзы» 56: 4 + 5 + 1 px − 3 (кнопка смещена на −3). */
    public static final float TAB_ICON_TOP = 6.33f;
    /** Верх подписи: середина иконки + 15 + 2 px. */
    public static final float TAB_TITLE_TOP = TAB_ICON_TOP + TAB_ICON / 2f + 15.67f;
    /** Размер подписи. */
    public static final int TAB_TITLE_SIZE = 10;

    /** Сетка галереи: внешнее поле и промежуток между ячейками. */
    public static final int GRID_PADDING = 0;
    public static final int GRID_GAP = 1;

    /** Галочка выбора. */
    public static final int CHECK_SIZE = 29;
    public static final int CHECK_INSET = 3;

    /** Длительность видео. */
    public static final int DURATION_INSET = 6;
    public static final int DURATION_SIZE = 11;

    /** Ширина капсулы по числу вкладок (glassTabBarFrame). 0 — во всю ширину минус отступы. */
    public static int panelWidthDp(int buttons) {
        switch (buttons) {
            case 2: return 160;
            case 3: return 240;
            case 4: return 300;
            default: return 0;
        }
    }

    private IosAttach() {
    }
}
