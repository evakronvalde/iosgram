package org.telegram.ui.ios;

import android.content.res.Resources;
import android.util.SparseArray;

import org.telegram.messenger.ApplicationLoader;

import java.util.HashMap;

/**
 * #55 (29g): icons of list rows (TextCell) in the iOS port.
 *
 * iOS PeerInfoScreen / ChannelInfo / group editing rows use PresentationResourcesSettings icons — a white
 * "Item List/Icons/*" glyph on a coloured 30 × 30 rounded square (renderSettingsIcon, r 8, gradient + backdrop).
 * {@link #colored(int)} maps the Android row icon to {iOS glyph, top colour, bottom colour}; every other row icon
 * goes through the outline iOS set ({@link org.telegram.ui.ios.chat.IosContextMenu#icon(int)}), so all the
 * row glyphs have one stroke weight and size.
 */
public final class IosListIcons {

    private IosListIcons() {
    }

    // PresentationResourcesSettings colours
    public static final int RED = 0xFFFF453A, GREEN = 0xFF34C759, BLUE = 0xFF0A84FF, LIGHT_BLUE = 0xFF32ADE6,
        TEAL = 0xFF00C7BE, ORANGE = 0xFFFF9F0A, PURPLE = 0xFFAF52DE, GRAY = 0xFF8E8E93, VIOLET = 0xFF5E5CE6,
        PINK = 0xFFFF2D55, YELLOW = 0xFFFFCC02;

    private static final HashMap<String, Object[]> MAP = new HashMap<>();

    private static void put(String android, String iosGlyph, int color) {
        MAP.put(android, new Object[]{iosGlyph, color});
    }

    static {
        // channel / group info and editing (PresentationResourcesSettings: subscribers, admins, groupType …)
        put("msg_groups", "group", BLUE);              // subscribers / members: Item List/Icons/Group, blue
        put("msg_admins", "admin", GREEN);               // admins
        put("msg_customize", "settings", ORANGE);        // channel settings
        put("msg_settings_14", "settings", ORANGE);
        put("msg_requests", "requests", VIOLET);         // groupRequests
        put("msg_user_remove", "block", RED);            // removed users (block)
        put("msg_link2", "link", ORANGE);                // links
        put("msg_discuss", "chat", GREEN);               // discussion / chat history
        put("msg_channel", "channel", BLUE);             // channelType
        put("msg_permissions", "key", GRAY);             // permissions
        put("msg_log", "view", ORANGE);                  // recentActions
        put("msg_reactions2", "reactions", PINK);        // reactions
        put("msg_stats", "stats", VIOLET);               // stats
        put("menu_welcome_messages", "hand", VIOLET);    // welcome
        put("msg_bot", "bot", BLUE);
        put("msg_topics", "topics", LIGHT_BLUE);
        put("msg_sticker", "sticker", ORANGE);
        put("msg_signed", "richtext", PURPLE);
        put("msg_translate", "translation", PURPLE);     // autoTranslate
        put("msg_media", "photo", ORANGE);
        put("menu_factcheck", "intro", BLUE);
        put("msg_markunread", "messages", VIOLET);       // channelMessages
        put("outline_gram_24", "gram", BLUE);
        put("settings_gram_24", "gram", BLUE);
        // legacy own-profile settings rows
        put("msg2_language", "language", PURPLE);
        put("msg2_notifications", "notifications", RED);
        put("msg2_secret", "privacy", GRAY);
        put("msg2_data", "data", GREEN);
        put("msg2_discussion", "appearance", LIGHT_BLUE);
        put("msg2_folder", "folder", LIGHT_BLUE);
        put("msg2_sticker", "sticker", ORANGE);
        put("msg2_battery", "powersaving", ORANGE);
        put("msg2_ask_question", "support", ORANGE);
        put("msg2_help", "faq", LIGHT_BLUE);
        put("msg2_devices", "devices", ORANGE);
        put("msg2_policy", "privacy", GRAY);
        put("menu_shop", "business", 0xFFA95CE3);
        put("menu_gift", "gift", PINK);
        put("iosgram_hidden_chats", "eyeslash", BLUE);
        // #76 Q7: «Стикеры и эмодзи» (PresentationResourcesSettings: trendingSticker / archivedSticker / emoji / reactions)
        put("msg2_trending", "trendingsticker", ORANGE);
        put("msg2_archived_stickers", "archivedsticker", GREEN);
        put("msg2_smile_status", "emoji", LIGHT_BLUE);
        put("msg2_reactions2", "reactions", PINK);
        // #76 Q9: iOSgram's own rows reference the iOS glyph directly (key = the glyph drawable itself)
        put("ios_item_list_icons_stories", "stories", PURPLE);
        put("ios_item_list_icons_cake", "cake", ORANGE);
        put("ios_item_list_icons_messages", "messages", VIOLET);
        put("ios_item_list_icons_multiple", "multiple", BLUE);
        put("ios_item_list_icons_phone", "phone", GREEN);
        put("ios_item_list_icons_update", "update", BLUE);
        put("ios_item_list_icons_speed", "speed", ORANGE);
        put("ios_item_list_icons_icons", "icons", PINK);
        put("ios_item_list_icons_link", "link", ORANGE);
        put("ios_item_list_icons_view", "view", LIGHT_BLUE);
        put("ios_item_list_icons_trendingsticker", "trendingsticker", ORANGE);
        put("ios_item_list_icons_archivedsticker", "archivedsticker", GREEN);
        put("ios_item_list_icons_reactions", "reactions", PINK);
        put("ios_item_list_icons_emoji", "emoji", LIGHT_BLUE);
        put("ios_item_list_icons_member", "member", BLUE);
        put("ios_item_list_icons_settings", "settings", GRAY);
        put("ios_item_list_icons_profile", "profile", RED);
        put("ios_item_list_icons_play", "play", RED);
        put("ios_item_list_icons_chat", "chat", GREEN);
        put("ios_item_list_icons_premium", "premium", PURPLE);
        // #75 P5: «Оформление» rows (ThemeActivity / DefaultThemesPreviewCell) as iOS settings rows
        put("msg2_animations", "powersaving", ORANGE);   // Анимации → Энергосбережение
        put("msg_background", "wallpaper", LIGHT_BLUE);  // Изменить обои
        put("msg_theme", "brush", PURPLE);               // Настройки темы
        // #80 U8: «Другие темы» / «Новая тема» drew the same appearance glyph as the day/night and auto-night rows
        put("msg_colors", "gradient", PINK);             // Новая тема / Другие темы
        put("ios_chat_context_menu_moon", "status", BLUE);
        put("msg_palette", "brush", PURPLE);            // #80 U8: «Цвета сообщений и тема» (folding group) // #80 U8: Переключить на ночную / дневную тему (crescent)
        put("ios_item_list_icons_appearance", "appearance", VIOLET); // Переключить на дневную / ночную тему   // iOSgram F2: Конфиденциальность → Скрытые чаты
        // iOSgram #68 H4: Конфиденциальность → Безопасность, as PrivacyAndSecurityController / PresentationResourcesSettings
        put("iosgram_pv_block", "block", RED);           // blockedPeers: Block, red
        put("iosgram_pv_passcode", "faceid", GREEN);     // passcode: FaceId, green
        put("iosgram_pv_password", "privacy", ORANGE);   // twoStepVerification: lockOrange
        // 33g: Speech, in-app browser and session rows drew Android outline glyphs next to iOS squares (screenshot 010316)
        if (!MAP.containsKey("msg2_speech")) put("msg2_speech", "microphone", PINK);
        if (!MAP.containsKey("menu_clear_cookies")) put("menu_clear_cookies", "data", ORANGE);
        if (!MAP.containsKey("menu_clear_cache")) put("menu_clear_cache", "delete", RED);
        if (!MAP.containsKey("menu_clear_recent")) put("menu_clear_recent", "clock", GRAY);
        if (!MAP.containsKey("menu_delete_old")) put("menu_delete_old", "delete", RED);
        put("iosgram_pv_passkeys", "key", VIOLET);       // passkeys: Key, violet
        put("iosgram_pv_timer", "timer", PURPLE);        // messageAutoremoveTimeout: Timer, purple
        put("iosgram_pv_email", "email", VIOLET);        // loginEmail: Email, violet
        put("iosgram_pv_sessions", "language", BLUE);    // activeSessions: Language glyph, blue
    }

    private static final SparseArray<int[]> cache = new SparseArray<>();
    private static final int[] NONE = new int[0];

    /** Phase 8 #17: brand-colored music provider icons stay in their official brand colors even with Accent Icons enabled. */
    public static boolean isBrandColored(int resId) {
        if (resId == 0) return false;
        try {
            final String entry = ApplicationLoader.applicationContext.getResources().getResourceEntryName(resId);
            return entry != null && entry.startsWith("ic_music_prov_");
        } catch (Exception ignore) {
            return false;
        }
    }

    /** {iOS glyph res, top colour, bottom colour} for a coloured-square row icon, or null. */
    public static int[] colored(int resId) {
        if (!org.telegram.ui.ios.chat.IosChatMetrics.ENABLED || resId == 0) {
            return null;
        }
        int[] cached = cache.get(resId);
        if (cached != null) {
            return cached == NONE ? null : cached;
        }
        int[] result = NONE;
        try {
            final Resources res = ApplicationLoader.applicationContext.getResources();
            final String entry = res.getResourceEntryName(resId);
            // Phase 8 #17: official brand-colored squares for native music providers
            if ("ic_music_prov_ytm".equals(entry)) {
                result = new int[]{resId, 0xFFFF1A3C, 0xFFE5002B};
            } else if ("ic_music_prov_yt".equals(entry)) {
                result = new int[]{resId, 0xFFFF1F1F, 0xFFCC0000};
            } else if ("ic_music_prov_sc".equals(entry)) {
                result = new int[]{resId, 0xFFFF7A00, 0xFFFF3B00};
            } else if ("ic_music_prov_ym".equals(entry)) {
                result = new int[]{resId, 0xFFFFC400, 0xFFFF9500};
            } else if ("ic_music_prov_vk".equals(entry)) {
                result = new int[]{resId, 0xFF0A84FF, 0xFF0066E6};
            } else if ("ic_music_prov_audius".equals(entry)) {
                result = new int[]{resId, 0xFFD926F0, 0xFF8C14CC};
            } else if ("ic_music_prov_bc".equals(entry)) {
                result = new int[]{resId, 0xFF22B8CF, 0xFF15849E};
            } else {
                Object[] m = MAP.get(entry);
                if (m == null && entry.startsWith("ios_item_list_icons_")) {
                    // #97: every iOS glyph gets its coloured square — rows whose glyph was missing from MAP drew a bare
                    // outline (or nothing) next to coloured squares in the same list
                    final String glyphName = entry.substring("ios_item_list_icons_".length());
                    m = new Object[]{glyphName, glyphColor(glyphName)};
                }
                if (m != null) {
                    final int glyph = res.getIdentifier("ios_item_list_icons_" + m[0], "drawable", ApplicationLoader.applicationContext.getPackageName());
                    if (glyph != 0) {
                        result = new int[]{glyph, (Integer) m[1], (Integer) m[1]};
                    }
                }
            }
        } catch (Exception ignore) {
        }
        cache.put(resId, result);
        return result == NONE ? null : result;
    }

    /** #97: PresentationResourcesSettings-style colour for an iOS glyph that has no explicit mapping. */
    public static int glyphColor(String glyph) {
        switch (glyph) {
            case "delete": case "block": case "noads": case "warning": case "noforward": case "notifications": case "play": case "profile": case "flag":
                return RED;
            case "phone": case "data": case "chat": case "cellular": case "wifi": case "archivedsticker": case "faceid": case "upload": case "earnings": case "balance":
                return GREEN;
            case "eyeslash": case "lastseen": case "multiple": case "members": case "member": case "group": case "channel": case "update": case "status": case "proxy": case "download": case "share": case "bot":
                return BLUE;
            case "clock": case "timer": case "photo": case "speed": case "powersaving": case "sticker": case "trendingsticker": case "cake": case "link": case "file": case "devices": case "tips": case "case": case "location":
                return ORANGE;
            case "stories": case "premium": case "brush": case "richtext": case "translation": case "gift": case "gradient": case "effect": case "messageeffect":
                return PURPLE;
            case "messages": case "hand": case "requests": case "email": case "key": case "stats": case "pie": case "antispam": case "aitools":
                return VIOLET;
            case "video": case "gif": case "microphone": case "reactions": case "icons": case "shuffle": case "x2":
                return PINK;
            case "view": case "wallpaper": case "emoji": case "folder": case "savedmessages": case "faq": case "topics": case "language": case "support": case "intro": case "tag":
                return LIGHT_BLUE;
            case "settings": case "privacy": case "checkbox":
                return GRAY;
            case "stars": case "earn":
                return ORANGE;
        }
        return BLUE;
    }

    /** #76 Q9: a coloured iOS settings square for an explicit glyph ({@code ios_item_list_icons_*}) and colour. */
    public static android.graphics.drawable.Drawable square(int glyphRes, int color) {
        final android.content.Context c = ApplicationLoader.applicationContext;
        final org.telegram.ui.SettingsActivity.SettingCell.Background bg = new org.telegram.ui.SettingsActivity.SettingCell.Background();
        bg.setColor(color, color);
        bg.setDrawBorder(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark());
        final android.graphics.drawable.Drawable g = c.getResources().getDrawable(glyphRes).mutate();
        g.setColorFilter(new android.graphics.PorterDuffColorFilter(0xFFFFFFFF, android.graphics.PorterDuff.Mode.SRC_IN));
        final int s = org.telegram.messenger.AndroidUtilities.dp(30);
        final android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{bg, g});
        ld.setLayerSize(0, s, s);
        ld.setLayerSize(1, s, s);
        return ld;
    }

    /** The outline iOS glyph for any other row icon (same set as the context menus). */
    public static int outline(int resId) {
        return org.telegram.ui.ios.chat.IosContextMenu.icon(resId);
    }
}
