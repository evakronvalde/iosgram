package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.text.TextUtils;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * Stage 33b (#4):
 * Shared Media peer, media sub-type, and convenience filters for SharedMediaLayout
 * (Photo/Video, Files, Voice/Round, Links, Music).
 */
public final class IosgramSharedMediaFilters {

    public static final int SUB_ALL = 0;
    public static final int SUB_LARGE_10MB = 1;
    public static final int SUB_VOICE_ONLY = 2;
    public static final int SUB_ROUND_ONLY = 3;
    public static final int SUB_DOCS_ARCHIVE_APK = 4;
    public static final int SUB_DOCS_PDF_OFFICE = 5;
    // Phase 8 #7: extra tab-specific filters across Files, Voice, Links, Music, GIF, Photo/Video
    public static final int SUB_DOCS_CODE_TEXT = 6;
    public static final int SUB_DOCS_MEDIA = 7;
    public static final int SUB_VOICE_LONG_1M = 8;
    public static final int SUB_AUDIO_LONG_5M = 9;
    public static final int SUB_AUDIO_SHORT_3M = 10;
    public static final int SUB_LINKS_TELEGRAM = 11;
    public static final int SUB_LINKS_VIDEO = 12;
    public static final int SUB_LINKS_WITH_PREVIEW = 13;
    public static final int SUB_LARGE_2MB = 14;
    public static final int SUB_WITH_CAPTION = 15;

    public static final class State {
        public long peerId = 0L;           // 0 = all peers, Long.MIN_VALUE = only mine (outgoing), else specific from_id
        public int subType = SUB_ALL;
        public boolean onlyCached = false; // convenience: already downloaded on device
        public boolean onlyUnread = false; // convenience: unread voice/media/messages

        public boolean isActive() {
            return peerId != 0L || subType != SUB_ALL || onlyCached || onlyUnread;
        }

        public void reset() {
            peerId = 0L;
            subType = SUB_ALL;
            onlyCached = false;
            onlyUnread = false;
        }

        public boolean matches(MessageObject mo, int currentAccount) {
            if (mo == null || mo.messageOwner == null) return false;
            if (peerId == Long.MIN_VALUE) {
                if (!mo.isOutOwner()) return false;
            } else if (peerId != 0L) {
                final long from = mo.getFromChatId();
                if (from != peerId) return false;
            }

            switch (subType) {
                case SUB_LARGE_10MB:
                    if (mo.getSize() < 10L * 1024L * 1024L) return false;
                    break;
                case SUB_LARGE_2MB:
                    if (mo.getSize() < 2L * 1024L * 1024L) return false;
                    break;
                case SUB_WITH_CAPTION:
                    if (TextUtils.isEmpty(mo.caption) && TextUtils.isEmpty(mo.messageOwner.message)) return false;
                    break;
                case SUB_VOICE_ONLY:
                    if (!mo.isVoice()) return false;
                    break;
                case SUB_ROUND_ONLY:
                    if (!mo.isRoundVideo()) return false;
                    break;
                case SUB_VOICE_LONG_1M:
                    if (mo.getDuration() < 60.0) return false;
                    break;
                case SUB_AUDIO_LONG_5M:
                    if (mo.getDuration() < 300.0) return false;
                    break;
                case SUB_AUDIO_SHORT_3M:
                    if (mo.getDuration() <= 0 || mo.getDuration() >= 180.0) return false;
                    break;
                case SUB_DOCS_ARCHIVE_APK: {
                    final String fn = fileNameLower(mo);
                    if (!(fn.endsWith(".zip") || fn.endsWith(".rar") || fn.endsWith(".7z") || fn.endsWith(".apk") || fn.endsWith(".apks") || fn.endsWith(".xapk") || fn.endsWith(".ipa") || fn.endsWith(".tar") || fn.endsWith(".gz"))) {
                        return false;
                    }
                    break;
                }
                case SUB_DOCS_PDF_OFFICE: {
                    final String fn = fileNameLower(mo);
                    if (!(fn.endsWith(".pdf") || fn.endsWith(".doc") || fn.endsWith(".docx") || fn.endsWith(".xls") || fn.endsWith(".xlsx") || fn.endsWith(".ppt") || fn.endsWith(".pptx") || fn.endsWith(".rtf") || fn.endsWith(".odt") || fn.endsWith(".epub") || fn.endsWith(".fb2"))) {
                        return false;
                    }
                    break;
                }
                case SUB_DOCS_CODE_TEXT: {
                    final String fn = fileNameLower(mo);
                    if (!(fn.endsWith(".txt") || fn.endsWith(".md") || fn.endsWith(".json") || fn.endsWith(".xml") || fn.endsWith(".csv") || fn.endsWith(".log") || fn.endsWith(".py") || fn.endsWith(".java") || fn.endsWith(".kt") || fn.endsWith(".js") || fn.endsWith(".ts") || fn.endsWith(".html") || fn.endsWith(".css") || fn.endsWith(".c") || fn.endsWith(".cpp") || fn.endsWith(".sh") || fn.endsWith(".yml") || fn.endsWith(".yaml") || fn.endsWith(".patch") || fn.endsWith(".diff"))) {
                        return false;
                    }
                    break;
                }
                case SUB_DOCS_MEDIA: {
                    final String fn = fileNameLower(mo);
                    if (!(fn.endsWith(".mp3") || fn.endsWith(".flac") || fn.endsWith(".wav") || fn.endsWith(".ogg") || fn.endsWith(".m4a") || fn.endsWith(".mp4") || fn.endsWith(".mkv") || fn.endsWith(".mov") || fn.endsWith(".webm") || fn.endsWith(".png") || fn.endsWith(".jpg") || fn.endsWith(".jpeg") || fn.endsWith(".webp") || fn.endsWith(".heic") || fn.endsWith(".svg"))) {
                        return false;
                    }
                    break;
                }
                case SUB_LINKS_TELEGRAM: {
                    final String txt = linkHaystack(mo);
                    if (!(txt.contains("t.me/") || txt.contains("telegram.me/") || txt.contains("telegram.dog/") || txt.contains("tg://"))) {
                        return false;
                    }
                    break;
                }
                case SUB_LINKS_VIDEO: {
                    final String txt = linkHaystack(mo);
                    if (!(txt.contains("youtube.com") || txt.contains("youtu.be") || txt.contains("tiktok.com") || txt.contains("vimeo.com") || txt.contains("twitch.tv") || txt.contains("vk.com/video") || txt.contains("vkvideo.ru") || txt.contains("rutube.ru") || txt.contains("instagram.com/reel"))) {
                        return false;
                    }
                    break;
                }
                case SUB_LINKS_WITH_PREVIEW: {
                    if (mo.messageOwner.media == null || mo.messageOwner.media.webpage == null || mo.messageOwner.media.webpage instanceof TLGen_WebPage_webPageEmpty) {
                        return false;
                    }
                    break;
                }
                default:
                    break;
            }

            if (onlyCached) {
                boolean exists = false;
                if (!TextUtils.isEmpty(mo.messageOwner.attachPath)) {
                    final File f = new File(mo.messageOwner.attachPath);
                    exists = f.exists() && f.length() > 0;
                }
                if (!exists) {
                    final File f = FileLoader.getInstance(currentAccount).getPathToMessage(mo.messageOwner);
                    exists = f != null && f.exists() && f.length() > 0;
                }
                if (!exists) return false;
            }

            if (onlyUnread) {
                if (!mo.isContentUnread() && !mo.isUnread()) return false;
            }
            return true;
        }
    }

    private static String fileNameLower(MessageObject mo) {
        final String fn = FileLoader.getDocumentFileName(mo.getDocument());
        return fn != null ? fn.toLowerCase(Locale.ROOT) : "";
    }

    private static String linkHaystack(MessageObject mo) {
        final StringBuilder sb = new StringBuilder();
        if (mo.messageOwner.message != null) {
            sb.append(mo.messageOwner.message).append(' ');
        }
        if (mo.messageOwner.media != null && mo.messageOwner.media.webpage != null) {
            if (mo.messageOwner.media.webpage.url != null) sb.append(mo.messageOwner.media.webpage.url).append(' ');
            if (mo.messageOwner.media.webpage.display_url != null) sb.append(mo.messageOwner.media.webpage.display_url).append(' ');
            if (mo.messageOwner.media.webpage.site_name != null) sb.append(mo.messageOwner.media.webpage.site_name).append(' ');
        }
        if (mo.messageOwner.entities != null) {
            for (int i = 0; i < mo.messageOwner.entities.size(); i++) {
                final TLRPC.MessageEntity e = mo.messageOwner.entities.get(i);
                if (e != null && !TextUtils.isEmpty(e.url)) {
                    sb.append(e.url).append(' ');
                }
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    public static String peerLabel(State state, int currentAccount) {
        if (state.peerId == 0L) return t("Автор: Все", "Sender: All");
        if (state.peerId == Long.MIN_VALUE) return t("Автор: Только мои", "Sender: Only Mine");
        if (state.peerId > 0) {
            final TLGen_User u = MessagesController.getInstance(currentAccount).getUser(state.peerId);
            return t("Автор: ", "Sender: ") + (u != null ? UserObject.getFirstName(u) : ("ID " + state.peerId));
        }
        final TLGen_Chat c = MessagesController.getInstance(currentAccount).getChat(-state.peerId);
        return t("Автор: ", "Sender: ") + (c != null ? c.title : ("ID " + state.peerId));
    }

    public static void showPeerPicker(Context context, int currentAccount, long dialogId, ArrayList<MessageObject> sampleMessages, State state, Runnable onChanged) {
        final ArrayList<CharSequence> labels = new ArrayList<>();
        final ArrayList<Long> ids = new ArrayList<>();

        labels.add(t("Все участники", "All Senders") + (state.peerId == 0L ? "  ✓" : ""));
        ids.add(0L);

        labels.add(t("Только отправленные мной", "Sent by Me Only") + (state.peerId == Long.MIN_VALUE ? "  ✓" : ""));
        ids.add(Long.MIN_VALUE);

        final LinkedHashSet<Long> seen = new LinkedHashSet<>();
        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        seen.add(selfId);

        if (DialogObject.isUserDialog(dialogId) && dialogId != selfId) {
            seen.add(dialogId);
            final TLGen_User u = MessagesController.getInstance(currentAccount).getUser(dialogId);
            if (u != null) {
                labels.add(UserObject.getUserName(u) + (state.peerId == dialogId ? "  ✓" : ""));
                ids.add(dialogId);
            }
        }

        if (sampleMessages != null) {
            for (int i = 0; i < sampleMessages.size() && ids.size() < 25; i++) {
                final MessageObject mo = sampleMessages.get(i);
                if (mo == null) continue;
                final long from = mo.getFromChatId();
                if (from == 0 || !seen.add(from)) continue;
                String name = null;
                if (from > 0) {
                    final TLGen_User u = MessagesController.getInstance(currentAccount).getUser(from);
                    if (u != null) name = UserObject.getUserName(u);
                } else {
                    final TLGen_Chat c = MessagesController.getInstance(currentAccount).getChat(-from);
                    if (c != null) name = c.title;
                }
                if (!TextUtils.isEmpty(name)) {
                    labels.add(name + (state.peerId == from ? "  ✓" : ""));
                    ids.add(from);
                }
            }
        }

        new AlertDialog.Builder(context)
            .setTitle(t("Фильтр по отправителю", "Filter by Sender"))
            .setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
                if (which >= 0 && which < ids.size()) {
                    state.peerId = ids.get(which);
                    if (onChanged != null) onChanged.run();
                }
            })
            .setNegativeButton(t("Отмена", "Cancel"), null)
            .show();
    }
}
