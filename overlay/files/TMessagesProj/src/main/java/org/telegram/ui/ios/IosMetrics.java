package org.telegram.ui.ios;

/**
 * Layout metrics of Telegram-iOS 13.x, in iOS points (1 pt == 1 dp; use AndroidUtilities.dp / dpf2).
 * Every value cites its source in the iOS tree (submodules/...). Screen-specific metrics are added by the stage
 * that rebuilds the screen; nothing here is guessed — unverified values are not listed.
 */
public final class IosMetrics {

    private IosMetrics() {}

    // ---- navigation bar  (Display/Source/ViewController.swift navigationLayout)
    /** Default navigation bar content height below the status bar (glass era; was 44 before 12.x). */
    public static final float NAV_BAR_HEIGHT = 60f;
    /** Navigation bar height of a glass-style controller presented in a modal sheet. */
    public static final float NAV_BAR_HEIGHT_MODAL_GLASS = 68f;

    // ---- tab bar  (TelegramUI/Components/TabBarComponent, TabBarLayout)
    /** Capsule height: 56 + innerInset*2. */
    public static final float TAB_BAR_HEIGHT = 64f;
    public static final float TAB_BAR_INNER_INSET = 4f;
    /** System-layout (UITabBar-like) bar thickness. */
    public static final float TAB_BAR_SYSTEM_THICKNESS = 62f;
    /** Search / single-button lens size next to the capsule. */
    public static final float TAB_BAR_LENS_SIZE = 48f;
    public static final float TAB_BAR_MAX_WIDTH = 500f;

    // ---- grouped lists  (ItemListUI/Sources/ItemListItem.swift, PresentationResourcesItemList.cornersImage)
    public static final float LIST_CORNER_RADIUS_GLASS = 26f;
    public static final float LIST_CORNER_RADIUS_LEGACY = 11f;
    /** Section top inset when the list has rounded blocks (width >= 320) and no neighbour above. */
    public static final float LIST_SECTION_TOP_INSET_FIRST = 24f;
    public static final float LIST_SECTION_INSET_FULL = 35f;
    public static final float LIST_SECTION_INSET_REDUCED = 16f;
    public static final float LIST_SECTION_BOTTOM_INSET = 35f;
    public static final float LIST_ITEM_LEFT_INSET = 16f;
    /** Extra left inset of the title when the row has an icon (49 with noInsets). */
    public static final float LIST_ITEM_ICON_INSET = 43f;
    public static final float LIST_ITEM_PEER_ICON_INSET = 46f;
    /** ItemListDisclosureItem vertical inset, glass style: 15 (13 with a detail label). Legacy style uses 11. */
    public static final float LIST_ITEM_VERTICAL_INSET_GLASS = 15f;
    public static final float LIST_ITEM_VERTICAL_INSET_GLASS_DETAIL = 13f;
    public static final float LIST_ITEM_VERTICAL_INSET_LEGACY = 11f;
    /** Separator right inset in glass style (legacy separators run to the edge). */
    public static final float LIST_SEPARATOR_RIGHT_INSET_GLASS = 16f;
    public static final float LIST_COLOR_LABEL_DIAMETER = 17f;

    // ---- type scale  (PresentationFontSize: baseDisplaySize / itemListBase*FontSize, "regular" = default)
    public static final float FONT_BASE = 17f;            // itemListBaseFontSize / baseDisplaySize (regular)
    public static final float FONT_LIST_HEADER = 13f;     // floor(base * 13/17)
    public static final float FONT_LIST_LABEL = 14f;      // itemListBaseLabelFontSize (regular)
    public static final float[] FONT_BASE_STEPS = {14f, 15f, 16f, 17f, 19f, 23f, 26f};   // extraSmall … extraLargeX2
    public static final float[] FONT_LABEL_STEPS = {11f, 12f, 13f, 14f, 16f, 20f, 23f};

    // ---- chat list  (ChatListUI/Sources/Node/ChatListItem.swift)
    /** min(60, floor(baseDisplaySize * 60 / 17)); 40 in compact mode. */
    public static final float CHAT_LIST_AVATAR = 60f;
    public static final float CHAT_LIST_AVATAR_COMPACT = 40f;

    // ---- chat bubbles  (TelegramUIPreferences PresentationChatBubbleSettings.default)
    public static final float BUBBLE_MAIN_RADIUS = 16f;
    public static final float BUBBLE_AUX_RADIUS = 8f;
    public static final boolean BUBBLE_MERGE_CORNERS = true;

    // ---- context menu  (TelegramUI/Components/ContextControllerImpl/ContextControllerActionsStackNode.swift)
    /** Glass container: cornerRadius = min(30, height / 2). */
    public static final float CONTEXT_MENU_MAX_RADIUS = 30f;
    /** Highlighted item background: min(20, height / 2). */
    public static final float CONTEXT_MENU_ITEM_HIGHLIGHT_MAX_RADIUS = 20f;

    // ---- alerts  (Display/Source/AlertControllerNode.swift)
    public static final float ALERT_CORNER_RADIUS = 14f;
}
