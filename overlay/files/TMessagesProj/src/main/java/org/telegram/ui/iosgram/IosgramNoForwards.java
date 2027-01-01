package org.telegram.ui.iosgram;

import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import org.telegram.tlgen.*;

/**
 * 32a User Req #5:
 * In chats and channels with copy/forwarding restriction (noforwards) where the current user is Owner or Admin:
 * - Allow screenshots (no FLAG_SECURE), copying text/code, saving media, and forwarding.
 * - Because Telegram's server rejects raw messages.forwardMessages from a noforwards peer even for admins,
 *   intercepts outgoing forwards from such chats, prepends "{Название чата/канала}:\n\n" with exact entity offset
 *   shifting, and sends text/media cleanly as a new message!
 */
public final class IosgramNoForwards {

    private IosgramNoForwards() {
    }

    public static boolean isAdminOrOwner(TLGen_Chat chat) {
        if (chat == null) {
            return false;
        }
        return chat.creator || ChatObject.hasAdminRights(chat);
    }

    public static boolean isRawChatNoForwards(MessagesController mc, TLGen_Chat chat) {
        if (chat == null) {
            return false;
        }
        if (chat.migrated_to != null && mc != null) {
            final TLGen_Chat migratedTo = mc.getChat(chat.migrated_to.channel_id);
            if (migratedTo != null) {
                return migratedTo.noforwards;
            }
        }
        return chat.noforwards;
    }

    /** True when {@code chat} has server noforwards enabled AND the current user is its owner or admin. */
    public static boolean isAdminUnlockedChat(MessagesController mc, TLGen_Chat chat) {
        if (chat == null) {
            return false;
        }
        if (chat.migrated_to != null && mc != null) {
            final TLGen_Chat migratedTo = mc.getChat(chat.migrated_to.channel_id);
            if (migratedTo != null) {
                return migratedTo.noforwards && isAdminOrOwner(migratedTo);
            }
        }
        return chat.noforwards && isAdminOrOwner(chat);
    }

    public static boolean isAdminUnlockedDialog(int account, long dialogId) {
        if (dialogId >= 0) {
            return false;
        }
        final MessagesController mc = MessagesController.getInstance(account);
        final TLGen_Chat chat = mc.getChat(-dialogId);
        return isAdminUnlockedChat(mc, chat);
    }

    /** True if {@code mo} is inside a chat/channel where the current user is owner/admin (unlocking messageOwner.noforwards). */
    public static boolean isAdminUnlockedMessage(MessageObject mo) {
        if (mo == null || mo.messageOwner == null) {
            return false;
        }
        final long did = mo.getDialogId();
        if (did >= 0) {
            return false;
        }
        final MessagesController mc = MessagesController.getInstance(mo.currentAccount);
        final TLGen_Chat chat = mc.getChat(-did);
        if (chat == null) {
            return false;
        }
        final boolean rawProtected = isRawChatNoForwards(mc, chat) || mo.messageOwner.noforwards;
        return rawProtected && isAdminOrOwner(chat);
    }

    /** Effective message-level noforwards flag after applying owner/admin unlock. */
    public static boolean isEffectiveMessageNoForwards(MessageObject mo) {
        if (mo == null || mo.messageOwner == null) {
            return false;
        }
        if (!mo.messageOwner.noforwards) {
            return false;
        }
        return !isAdminUnlockedMessage(mo);
    }

    private static String resolveChatPrefix(int account, MessageObject mo) {
        final long did = mo.getDialogId();
        if (did < 0) {
            final TLGen_Chat chat = MessagesController.getInstance(account).getChat(-did);
            if (chat != null && !TextUtils.isEmpty(chat.title)) {
                return chat.title + ":\n\n";
            }
        }
        return "";
    }

    private static ArrayList<TLRPC.MessageEntity> shiftEntities(ArrayList<TLRPC.MessageEntity> orig, int shift) {
        if (orig == null || orig.isEmpty()) {
            return null;
        }
        final ArrayList<TLRPC.MessageEntity> out = new ArrayList<>(orig.size());
        for (int i = 0; i < orig.size(); i++) {
            final TLRPC.MessageEntity e = orig.get(i);
            if (e == null) continue;
            final TLRPC.MessageEntity copy = TLObject.deepCopy(e, TLRPC.MessageEntity::TLdeserialize);
            if (copy != null) {
                copy.offset += shift;
                out.add(copy);
            } else {
                out.add(e);
            }
        }
        return out;
    }

    /**
     * Filters admin-unlocked noforwards messages out of {@code messages} and sends them as prefixed copies
     * ("{Название чата/канала}:\n\n..."), returning true if at least one message was intercepted.
     */
    public static boolean interceptAndSendAdminProtectedForwards(
        int account,
        ArrayList<MessageObject> messages,
        long peer,
        boolean hideCaption,
        boolean notify,
        int scheduleDate,
        MessageObject replyToTopMsg,
        long monoForumPeerId
    ) {
        if (messages == null || messages.isEmpty()) {
            return false;
        }
        final ArrayList<MessageObject> intercepted = new ArrayList<>();
        for (int i = messages.size() - 1; i >= 0; i--) {
            final MessageObject mo = messages.get(i);
            if (isAdminUnlockedMessage(mo)) {
                intercepted.add(0, mo);
                messages.remove(i);
            }
        }
        if (intercepted.isEmpty()) {
            return false;
        }
        for (int i = 0; i < intercepted.size(); i++) {
            sendSingleCopiedMessage(account, intercepted.get(i), peer, hideCaption, notify, scheduleDate, replyToTopMsg, monoForumPeerId);
        }
        return true;
    }

    private static void sendSingleCopiedMessage(
        int account,
        MessageObject mo,
        long peer,
        boolean hideCaption,
        boolean notify,
        int scheduleDate,
        MessageObject replyToTopMsg,
        long monoForumPeerId
    ) {
        final String prefix = resolveChatPrefix(account, mo);
        final String rawBody = mo.messageOwner != null && mo.messageOwner.message != null ? mo.messageOwner.message : "";
        final ArrayList<TLRPC.MessageEntity> rawEntities = mo.messageOwner != null ? mo.messageOwner.entities : null;

        final boolean hasRealMedia = mo.messageOwner != null
            && mo.messageOwner.media != null
            && !(mo.messageOwner.media instanceof TLRPC.TL_messageMediaEmpty)
            && !(mo.messageOwner.media instanceof TLRPC.TL_messageMediaWebPage);

        if (!hasRealMedia) {
            final String fullText = TextUtils.isEmpty(rawBody)
                ? (prefix.endsWith("\n\n") ? prefix.substring(0, prefix.length() - 2) : prefix)
                : (prefix + rawBody);
            final ArrayList<TLRPC.MessageEntity> shifted = TextUtils.isEmpty(rawBody) ? null : shiftEntities(rawEntities, prefix.length());
            final TLGen_WebPage webPage = mo.messageOwner != null && mo.messageOwner.media != null ? mo.messageOwner.media.webpage : null;
            final SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                fullText, peer, null, replyToTopMsg, webPage, webPage != null, shifted, null, null, notify, scheduleDate, 0, null, false);
            params.monoForumPeer = monoForumPeerId;
            SendMessagesHelper.getInstance(account).sendMessage(params);
            return;
        }

        if (mo.messageOwner.media instanceof TLRPC.TL_messageMediaPoll) {
            final TLRPC.TL_messageMediaPoll origPoll = (TLRPC.TL_messageMediaPoll) mo.messageOwner.media;
            if (origPoll.poll != null) {
                final TLRPC.TL_messageMediaPoll copyPoll = new TLRPC.TL_messageMediaPoll();
                copyPoll.poll = TLObject.deepCopy(origPoll.poll, TLGen_Poll::TLdeserialize);
                copyPoll.results = new TLGen_PollResults_pollResults();
                if (copyPoll.poll != null && copyPoll.poll.question != null && !TextUtils.isEmpty(prefix)) {
                    copyPoll.poll.question.entities = shiftEntities(copyPoll.poll.question.entities, prefix.length());
                    copyPoll.poll.question.text = prefix + (copyPoll.poll.question.text != null ? copyPoll.poll.question.text : "");
                }
                final SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                    copyPoll, peer, null, replyToTopMsg, null, null, notify, scheduleDate, 0);
                params.monoForumPeer = monoForumPeerId;
                SendMessagesHelper.getInstance(account).sendMessage(params);
                return;
            }
        }

        final String captionBody = hideCaption ? "" : rawBody;
        final String fullCaption;
        final ArrayList<TLRPC.MessageEntity> captionEntities;
        if (TextUtils.isEmpty(captionBody)) {
            fullCaption = prefix.endsWith("\n\n") ? prefix.substring(0, prefix.length() - 2) : prefix;
            captionEntities = null;
        } else {
            fullCaption = prefix + captionBody;
            captionEntities = shiftEntities(rawEntities, prefix.length());
        }

        final File localFile = findExistingFile(account, mo);
        if (localFile != null && localFile.exists() && localFile.length() > 0) {
            dispatchLocalMediaSend(account, mo, localFile, peer, fullCaption, captionEntities, notify, scheduleDate, replyToTopMsg);
            return;
        }

        // Download the media first via FileLoader, then send automatically once cached
        downloadAndSendMedia(account, mo, peer, fullCaption, captionEntities, notify, scheduleDate, replyToTopMsg);
    }

    private static File findExistingFile(int account, MessageObject mo) {
        if (mo == null || mo.messageOwner == null) return null;
        if (!TextUtils.isEmpty(mo.messageOwner.attachPath)) {
            final File f = new File(mo.messageOwner.attachPath);
            if (f.exists() && f.length() > 0) return f;
        }
        final File f2 = FileLoader.getInstance(account).getPathToMessage(mo.messageOwner);
        if (f2 != null && f2.exists() && f2.length() > 0) return f2;
        return null;
    }

    private static void downloadAndSendMedia(
        int account,
        MessageObject mo,
        long peer,
        String caption,
        ArrayList<TLRPC.MessageEntity> entities,
        boolean notify,
        int scheduleDate,
        MessageObject replyToTopMsg
    ) {
        final String attachName;
        if (mo.getDocument() != null) {
            attachName = FileLoader.getAttachFileName(mo.getDocument());
            FileLoader.getInstance(account).loadFile(mo.getDocument(), mo, FileLoader.PRIORITY_HIGH, 0);
        } else if (mo.messageOwner != null && mo.messageOwner.media instanceof TLRPC.TL_messageMediaPhoto && mo.messageOwner.media.photo != null) {
            final TLRPC.PhotoSize best = FileLoader.getClosestPhotoSizeWithSize(mo.messageOwner.media.photo.sizes, AndroidUtilities.getPhotoSize());
            if (best == null) {
                return;
            }
            attachName = FileLoader.getAttachFileName(best);
            FileLoader.getInstance(account).loadFile(org.telegram.messenger.ImageLocation.getForPhoto(best, mo.messageOwner.media.photo), mo, "jpg", FileLoader.PRIORITY_HIGH, 0);
        } else {
            return;
        }
        if (TextUtils.isEmpty(attachName)) {
            return;
        }
        final NotificationCenter nc = NotificationCenter.getInstance(account);
        final NotificationCenter.NotificationCenterDelegate[] holder = new NotificationCenter.NotificationCenterDelegate[1];
        holder[0] = (id, acc, args) -> {
            if (args == null || args.length == 0) return;
            final String name = String.valueOf(args[0]);
            if (!attachName.equals(name)) return;
            nc.removeObserver(holder[0], NotificationCenter.fileLoaded);
            nc.removeObserver(holder[0], NotificationCenter.fileLoadFailed);
            if (id == NotificationCenter.fileLoaded) {
                final File downloaded = findExistingFile(account, mo);
                if (downloaded != null && downloaded.exists()) {
                    dispatchLocalMediaSend(account, mo, downloaded, peer, caption, entities, notify, scheduleDate, replyToTopMsg);
                }
            }
        };
        nc.addObserver(holder[0], NotificationCenter.fileLoaded);
        nc.addObserver(holder[0], NotificationCenter.fileLoadFailed);
    }

    private static void dispatchLocalMediaSend(
        int account,
        MessageObject mo,
        File file,
        long peer,
        String caption,
        ArrayList<TLRPC.MessageEntity> entities,
        boolean notify,
        int scheduleDate,
        MessageObject replyToTopMsg
    ) {
        try {
            final String path = file.getAbsolutePath();
            final org.telegram.messenger.AccountInstance accInst = org.telegram.messenger.AccountInstance.getInstance(account);
            if (mo.isPhoto() && !mo.isGif() && !mo.isSticker()) {
                SendMessagesHelper.prepareSendingPhoto(
                    accInst, path, null, peer, null, replyToTopMsg, null, caption, entities, null, null, 0, null, notify, scheduleDate, 0, null);
            } else {
                final String mime = mo.getMimeType();
                final ArrayList<String> paths = new ArrayList<>();
                paths.add(path);
                SendMessagesHelper.prepareSendingDocuments(
                    accInst, paths, paths, null, caption, entities, !TextUtils.isEmpty(mime) ? mime : "application/octet-stream",
                    peer, null, replyToTopMsg, null, null, null, notify, scheduleDate, 0, null, null, 0, false, 0, 0, null);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
