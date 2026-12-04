package org.telegram.ui.ios.chat;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.SparseIntArray;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;

import java.util.HashMap;

/**
 * Контекстное меню в стиле iOS (TelegramUI/Components/ContextControllerImpl/
 * ContextControllerActionsStackNode.swift, Telegram iOS 13.2).
 *
 * iOS, glass:
 *  - контейнер со скруглением min(30, h/2), сверху и снизу списка по 10;
 *  - ширина от 220 до 240;
 *  - пункт: отступы 18, по вертикали 11, заголовок Regular 17 → высота 44;
 *    иконка 24 × 24 в колонке 32 от x = 20 (то есть x = 24), текст с x = 60;
 *  - подсветка нажатия — капсула с отступом 10 по бокам, r = min(20, h/2);
 *  - разделитель групп — пункт 20 с линией 1 px, отступ 18.
 */
public final class IosContextMenu {

    public static final boolean ENABLED = IosChatInput.ENABLED;

    public static final int ITEM_HEIGHT = 44;
    public static final int TEXT_SIZE = 17;
    /** Сдвиг иконки от стандартного поля 18 Android до x = 24 iOS. */
    public static final int ICON_SHIFT = 6;
    /** Отступ текста от левого поля 18 при наличии иконки: 60 − 18. */
    public static final int TEXT_WITH_ICON = 42;
    public static final int CORNER_RADIUS = 30;
    public static final int VERTICAL_INSET = 10;
    public static final int MIN_WIDTH = 220;
    public static final int HIGHLIGHT_INSET = 10;
    public static final int HIGHLIGHT_RADIUS = 20;
    public static final int SEPARATOR_HEIGHT = 20;
    public static final int SEPARATOR_INSET = 18;

    private IosContextMenu() {
    }

    // ---------------------------------------------------------------- иконки

    /** Иконка Android (имя ресурса) → иконка iOS «Chat/Context Menu/…» (ios_chat_context_menu_…). */
    private static final HashMap<String, String> ICONS = new HashMap<>();

    static {
        String[] pairs = {
            "msg_reply", "reply", "menu_reply", "reply", "msg_copy", "copy", "msg_edit", "edit",
            "msg_pin", "pin", "msg_unpin", "unpin", "msg_forward", "forward", "msg_delete", "delete",
            "msg_select", "select", "msg_translate", "translate", "msg_language", "translate",
            "msg_download", "download", "msg_gallery", "download", "msg_shareout", "share", "msg_share", "share",
            "msg_viewreplies", "replies", "msg_viewintopic", "gotomessage", "msg_sticker", "sticker",
            "msg_report", "report", "msg_fave", "fave", "msg_unfave", "unfave", "msg_block2", "ban", "msg_block", "ban",
            "msg_theme", "applytheme", "msg_retry", "resend", "msg_calendar2", "calendar", "msg_calendar", "calendar",
            "msg_addcontact", "adduser", "msg_unvote", "unvote", "msg_stats", "statistics", "msg_speed", "speed",
            "msg_pollstop", "stoppoll", "msg_link", "link", "msg_link2", "link", "msg_addbot", "bots", "menu_gift", "gift",
            "menu_factcheck", "factcheck", "msg_schedule", "schedule", "msg_mute", "muted", "msg_unmute", "unmute",
            "msg_archive", "archive", "msg_unarchive", "unarchive", "msg_markread", "markasread", "msg_markunread", "markasunread",
            "msg_info", "info", "msg_search", "search", "msg_settings", "settings", "msg_settings_old", "settings",
            "msg_folders", "folder", "msg_discussion", "message", "msg_openprofile", "user", "msg_clear", "clear",
            "msg_clearcache", "clear", "msg_leave", "logout", "msg_tone_on", "soundon", "msg_tone_off", "soundoff",
            "msg_timer", "timer", "msg_mention", "mention", "msg_reactions2", "reactions", "msg_reactions", "reactions",
            "msg_remove", "remove", "msg_callback", "phonecall", "msg_call", "call", "msg_videocall", "videocall",
            "msg_camera", "camera", "msg_message", "message", "msg_groups", "groups", "msg_channel", "channels",
            "msg_admins", "promote", "msg_customize", "customize", "msg_pin_filled", "pin", "msg_cancel", "clear",
            "msg_user_search", "search", "msg_gif", "image", "msg_photos", "image", "msg_saved", "fave",
            "msg_qrcode", "more", "msg_more", "more", "msg_copy_photo", "copy", "msg_savemusic", "addmusic",
            "msg_addfolder", "addtofolder", "msg_new_filter", "addfolder", "msg_stories_saved", "save",
            "msg_tag", "tag", "msg_play", "play", "msg_pause", "pause", "msg_nightmode", "nightmode",
            "msg_payment_card", "card", "msg_premium_badge", "stars", "msg_star", "stars", "menu_feature_paid", "stars",
            "menu_edit_price", "pricetag", "msg_unlink", "unlink", "msg_topics", "list", "msg_list", "list",
            "msg_contacts", "user", "msg_secret", "lock", "msg_lock", "lock", "msg_help", "help",
            "msg_restrict", "restrict", "msg_ban", "ban", "msg_reset", "reload", "msg_zoomin", "zoomin", "msg_zoomout", "zoomout",
            // #54: the 13.x outline_* / menu_* icons kept their own (heavier / thinner) stroke next to the iOS ones
            // #54 rescan: the remaining Android menu glyphs (heavier 1.66 stroke) → iOS 1.33 ones
            "msg_home", "chats", "msg_send", "forward", "msg_groups_create", "groups", "menu_sort_value", "list", "menu_sort_date", "calendar", "menu_sort_number", "list", "msg_online", "user", "msg_colors", "palette", "msg2_sticker", "sticker", "menu_video_pip", "expand", "msg_map", "globe", "msg_map_type", "globe", "msg_location", "globe", "filled_location", "globe", "msg_addbio", "edit", "msg_screencast", "share", "msg_topic_close", "lock", "msg_forward_replace", "replace", "menu_add_tab_24", "addfolder", "msg2_smile_status", "smile", "msg2_ask_question", "help", "msg_contacts_time", "timer", "msg_channel_create", "channels", "msg_user_remove", "remove", "msg2_folder", "folder", "msg2_link2", "link", "msg_clear_recent", "clear", "msg_chats_remove", "removefromfolder", "menu_instant_view", "browser", "menu_birthday", "gift", "filled_birthday", "gift", "menu_clear_cache", "clear", "msg2_gif", "image", "msg2_videocall", "videocall", "msg2_call_earpiece", "phonecall", "msg_voice_speaker", "soundon", "msg2_notifications", "unmute", "msg2_secret", "lock", "msg_log", "file", "menu_shop", "pricetag", "menu_add_stories", "addcircle", "msg2_reactions2", "reactions", "msg2_chats_add", "addtofolder", "msg2_trending", "stars", "msg2_archived_stickers", "archive", "menu_privacy_policy", "privacy", "msg2_policy", "privacy", "msg2_help", "help", "msg2_data", "cloud", "msg2_devices", "settings", "msg2_discussion", "message", "menu_camera_retake", "camera", "menu_intro", "info", "filled_info", "info", "premium_status", "smile", "menu_feature_status", "smile", "menu_feature_links2", "link", "msg_premium_icons", "palette", "premium_tags", "tag", "menu_reaction_delete_24", "delete", "menu_storage_path", "folder", "msg2_animations", "play", "profile_video", "videocall", "menu_video_loop", "reload", "msg_mask", "smile", "menu_stream_comments_24", "message", "iv_media", "image", "msg_screencast_off", "share", "msg_satellite", "globe", "msg_hybrid", "globe", "filled_directions", "arrow", "msg_noise_on", "soundon", "msg_voice_headphones", "soundon", "msg_voice_bluetooth", "soundon", "filled_earn_stars", "stars", "input_suggest_paid_24", "pricetag", "msg2_battery", "settings",
            "menu_day_mode_24", "nightmode", "menu_night_mode_24", "moon", "outline_groups_24", "groups", "outline_saved_24", "fave",
            "ic_gram", "ton", "outline_gram_24", "ton", "msg_openin", "browser", "input_notify_off", "muted", "msg_permissions", "privacy",
            "msg_view_file", "file", "msg_msgbubble3", "message", "msg_calls", "phonecall", "msg_calls_regular", "phonecall",
            "menu_download_round", "download", "msg_speed_slow", "speed", "msg_speed_normal", "speed", "msg_speed_fast", "speed",
            "msg_speed_superfast", "speed", "msg_speed_medium", "speed", "msg_speed_veryfast", "speed", "msg_speed_0_2", "speed",
            "msg_autodelete", "timer", "msg_autodelete_1d", "timer", "msg_autodelete_1w", "timer", "msg_autodelete_1m", "timer", "msg_autodelete_2d", "timer",
            "msg_contact_add", "adduser", "msg_replace", "replace", "msg_removefolder", "removefromfolder", "msg_voice_unmuted", "unmute",
            "msg_voice_muted", "muted", "menu_comments", "replies", "msg_archive_hide", "hidearchive", "msg_header_draw", "draw",
            "photo_paint", "draw", "msg_header_share", "share", "media_share", "share", "menu_delete_old", "delete", "msg_media", "image",
            "msg_background", "image", "menu_cover_stories", "image", "msg_sendfile", "file", "group_edit_profile", "edit", "group_edit", "edit",
            "outline_profile_edit_24", "edit", "msg_addphoto", "camera", "msg_gift_premium", "gift", "menu_gift_add", "gift",
            "msg_voicechat", "voicechat", "msg_voicechat2", "voicechat", "msg_stories_add", "addcircle", "menu_sticker_add", "addsticker",
            "msg_smile_status", "smile", "menu_quality_hd", "qualityhd", "menu_album_add", "add", "msg_add", "add", "msg_gif_add", "add",
            "msg_topic_create", "add", "menu_topic_add_30", "add", "msg_mute_1h", "muted", "msg_mute_period", "muted",
            "msg_stories_stealth2", "eyelocked", "media_link_24", "link", "menu_feature_links", "link", "msg_palette", "palette",
            "menu_profile_colors", "palette", "menu_call_create", "phonecall", "call", "call", "msg_payment_provider", "card",
            "menu_share_off_24", "forwarddisable", "menu_share_on_24", "forwardenable", "outline_header_lock_24", "lock",
            "msg_stories_archive", "archive", "msg_seen", "read", "msg_played", "read", "msg_reorder", "reorderitems", "tabs_reorder", "reorderitems",
            "msg_topic_restart", "reload", "outline_revert_24", "reload", "ic_ab_done", "check", "menu_link_revoke", "unlink",
            "menu_paid_off", "removeprice", "menu_website", "globe", "msg_notifications", "soundon", "menu_contact_existing", "user",
            "menu_invit_telegram", "telegram", "outline_caption_24", "caption", "menu_transfer", "forward", "menu_tag_rename", "tageditname",
            "msg_ungroup", "ungroup", "chats_unpin", "unpin", "chats_pin", "pin", "menu_folder_add", "addtofolder", "msg_bot", "bots",
            "msg_download_settings", "settings", "menu_username_change", "edit", "msg_tone_add", "downloadtone",
        };
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            ICONS.put(pairs[i], pairs[i + 1]);
        }
    }

    private static final SparseIntArray cache = new SparseIntArray();

    /** Возвращает iOS-иконку для ресурса Android или исходный ресурс, если пары нет. */
    public static int icon(int resId) {
        if (!ENABLED || resId == 0) {
            return resId;
        }
        int cached = cache.get(resId, -1);
        if (cached != -1) {
            return cached;
        }
        int result = resId;
        try {
            final Resources res = ApplicationLoader.applicationContext.getResources();
            final String name = res.getResourceEntryName(resId);
            final String ios = ICONS.get(name);
            if (ios != null) {
                final int id = res.getIdentifier("ios_chat_context_menu_" + ios, "drawable", ApplicationLoader.applicationContext.getPackageName());
                if (id != 0) {
                    result = id;
                }
            }
        } catch (Exception ignore) {
        }
        cache.put(resId, result);
        return result;
    }

    // ---------------------------------------------------------------- фон

    /**
     * Фон всплывающего меню: скруглённый прямоугольник r = min(30, h/2) с мягкой тенью.
     * Поля (padding) берутся у исходного 9-patch, чтобы расчёты размеров не менялись.
     * Цвет задаётся через setColorFilter(MULTIPLY), как у 9-patch, — заливка белая.
     */
    public static final class PopupBackground extends Drawable {
        private final Rect padding = new Rect();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int alpha = 255;

        public PopupBackground(Drawable original) {
            if (original == null || !original.getPadding(padding)) {
                final int p = AndroidUtilities.dp(12);
                padding.set(p, p, p, AndroidUtilities.dp(14));
            } else {
                final int side = AndroidUtilities.dp(12);
                final int bottom = AndroidUtilities.dp(14);
                padding.set(Math.max(padding.left, side), Math.max(padding.top, side), Math.max(padding.right, side), Math.max(padding.bottom, bottom));
            }
            fill.setColor(0xffffffff);
            fill.setShadowLayer(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(2f), 0x24000000);
        }

        @Override
        public boolean getPadding(Rect out) {
            out.set(padding);
            return true;
        }

        @Override
        public void draw(Canvas canvas) {
            final Rect b = getBounds();
            rect.set(b.left + padding.left, b.top + padding.top, b.right - padding.right, b.bottom - padding.bottom);
            if (rect.width() <= 0 || rect.height() <= 0) {
                return;
            }
            final float r = Math.min(AndroidUtilities.dp(CORNER_RADIUS), Math.min(rect.height(), rect.width()) / 2f);
            fill.setAlpha(alpha);
            canvas.drawRoundRect(rect, r, r, fill);
        }

        @Override
        public void setAlpha(int alpha) {
            if (this.alpha != alpha) {
                this.alpha = alpha;
                invalidateSelf();
            }
        }

        @Override
        public int getAlpha() {
            return alpha;
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fill.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
