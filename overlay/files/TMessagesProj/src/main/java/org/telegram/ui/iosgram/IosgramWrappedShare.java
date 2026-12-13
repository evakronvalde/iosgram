package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.SendMessageChatArguments;
import org.telegram.messenger.MessageSuggestionParams;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.Stories.recorder.StoryEntry;
import org.telegram.ui.Stories.recorder.StoryRecorder;
import org.telegram.ui.TopicsFragment;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Native Telegram chat / StoryRecorder / Gallery / FileProvider export for the unified Slide renderer. */
public final class IosgramWrappedShare {
    private IosgramWrappedShare() {}

    public interface PngCallback { void onPng(IosgramWrappedCanvas.PngResult result, String caption, Exception error); }

    public static void renderPngAsync(int account, IosgramWrappedDeck.Slide slide, int index, int total,
                                      boolean fourByFive, float fontScale, PngCallback callback) {
        renderPngAsync(account, slide, index, total, fourByFive, fontScale, IosgramWrappedCanvas.cachedProvider(account), callback);
    }

    public static void renderPngAsync(int account, IosgramWrappedDeck.Slide slide, int index, int total,
                                      boolean fourByFive, float fontScale, IosgramWrappedCanvas.AssetProvider provider, PngCallback callback) {
        final int storeGeneration = IosgramWrappedStore.accountGeneration(account);
        Utilities.globalQueue.postRunnable(() -> {
            IosgramWrappedCanvas.PngResult result = null;
            try {
                if (IosgramWrappedStore.accountGeneration(account) != storeGeneration) return;
                result = IosgramWrappedCanvas.renderPngBlocking(
                    account, slide, index, total, fourByFive, fontScale, provider);
                if (IosgramWrappedStore.accountGeneration(account) != storeGeneration) {
                    deletePngResult(result);
                    return;
                }
                IosgramWrappedVisuals.Asset asset = provider.asset(slide);
                String caption = caption(slide, asset, IosgramConfig.isRussian());
                final IosgramWrappedCanvas.PngResult completed = result;
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                    if (IosgramWrappedStore.accountGeneration(account) != storeGeneration) {
                        deletePngResult(completed);
                        return;
                    }
                    if (callback != null) callback.onPng(completed, caption, null);
                });
            } catch (Exception e) {
                if (result != null) deletePngResult(result);
                FileLog.e("Wrapped PNG failed: " + e.getClass().getSimpleName());
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                    if (callback != null && IosgramWrappedStore.accountGeneration(account) == storeGeneration) {
                        callback.onPng(null, "", e);
                    }
                });
            }
        });
    }

    private static void deletePngResult(IosgramWrappedCanvas.PngResult result) {
        if (result == null) return;
        if (result.image != null) result.image.delete();
        if (result.credits != null) result.credits.delete();
    }

    public static String caption(IosgramWrappedDeck.Slide slide, IosgramWrappedVisuals.Asset asset, boolean ru) {
        StringBuilder b = new StringBuilder("iOSgram • Crystalline Atlas");
        if (slide != null) {
            if (!TextUtils.isEmpty(slide.title)) b.append("\n").append(slide.title);
            if (!TextUtils.isEmpty(slide.hero) && slide.kind != IosgramWrappedDeck.Kind.COVER) {
                b.append("\n").append(slide.hero);
                if (!TextUtils.isEmpty(slide.heroLabel)) b.append(" — ").append(slide.heroLabel);
            }
        }
        if (asset != null && !"local".equals(asset.provider)) b.append("\n\n").append(asset.fullAttribution(ru));
        String value = b.toString();
        return value.length() <= 1000 ? value : value.substring(0, 997) + "…";
    }

    public static String reelCaption(int account, IosgramWrappedDeck.Deck deck, boolean ru) {
        if (deck == null) return "iOSgram • Musical Reel";
        return "iOSgram • " + (ru ? "Музыкальный атлас " : "Musical Atlas ") + deck.facts.year
            + "\n" + IosgramWrappedDeck.fmt(deck.facts.channel != null ? deck.facts.channel.posts : deck.facts.sentMessages)
            + (deck.facts.channel != null ? (ru ? " публикаций" : " posts") : (ru ? " сообщений" : " messages"));
    }

    public static List<IosgramWrappedCredits.Entry> reelCredits(int account, IosgramWrappedDeck.Deck deck) {
        return reelCredits(account, deck, IosgramWrappedCanvas.cachedProvider(account));
    }

    public static List<IosgramWrappedCredits.Entry> reelCredits(int account, IosgramWrappedDeck.Deck deck, IosgramWrappedCanvas.AssetProvider provider) {
        List<IosgramWrappedCredits.Entry> entries = new ArrayList<>();
        if (deck == null) return entries;
        for (IosgramWrappedDeck.Frame frame : IosgramWrappedDeck.buildReelTimeline(deck).frames) {
            IosgramWrappedVisuals.Asset asset = provider.asset(frame.slide);
            if (asset != null && !"local".equals(asset.provider) && !"procedural".equals(asset.provider)) entries.add(asset.creditEntry());
        }
        return IosgramWrappedCredits.deduplicate(entries);
    }

    public static File creditsFileFor(File media) {
        if (media == null) return null;
        String name = media.getName();
        int dot = name.lastIndexOf('.');
        return new File(media.getParentFile(), (dot > 0 ? name.substring(0, dot) : name) + ".credits.txt");
    }

    public static String readCredits(File media) {
        File credits = creditsFileFor(media);
        if (credits == null || !credits.isFile() || credits.length() > 32 * 1024) return "";
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream in = new java.io.FileInputStream(credits)) {
                byte[] buf = new byte[4096]; int n; while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return out.toString("UTF-8").trim();
        } catch (Throwable ignore) { return ""; }
    }

    public static void openChatPicker(BaseFragment parent, File file, boolean video, String caption) {
        if (parent == null || file == null || !file.isFile()) return;
        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putBoolean("canSelectTopics", true);
        args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD);
        DialogsActivity picker = new DialogsActivity(args);
        final int account = parent.getCurrentAccount();
        picker.setDelegate((fragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            for (MessagesStorage.TopicKey key : dids) {
                long dialogId = key.dialogId;
                if (DialogObject.isEncryptedDialog(dialogId)) continue;
                MessageObject reply = null;
                if (key.topicId != 0) {
                    TLRPC.TL_forumTopic topic = MessagesController.getInstance(account).getTopicsController().findTopic(-dialogId, key.topicId);
                    if (topic != null && topic.topicStartMessage != null) {
                        reply = new MessageObject(account, topic.topicStartMessage, false, false);
                        reply.isTopicMainMessage = true;
                    }
                }
                SendMessagesHelper.SendingMediaInfo info = mediaInfo(file, video, caption);
                ArrayList<SendMessagesHelper.SendingMediaInfo> media = new ArrayList<>(); media.add(info);
                SendMessagesHelper.prepareSendingMedia(AccountInstance.getInstance(account), media, dialogId,
                    reply, reply, null, null, false, false, null, notify, scheduleDate, scheduleRepeatPeriod,
                    0, false, null, (SendMessageChatArguments) null, 0L, false, 0L, 0L,
                    (MessageSuggestionParams) null);
                if (video) {
                    final String credits = readCredits(file);
                    if (!TextUtils.isEmpty(credits) && !credits.contains("процедурная") && !credits.contains("procedural artwork")) {
                        SendMessagesHelper.getInstance(account).sendMessage(SendMessagesHelper.SendMessageParams.of(
                            credits, dialogId, reply, reply, null, true, null, null, null, notify, scheduleDate, 0, null, false));
                    }
                }
                if (!TextUtils.isEmpty(message)) {
                    SendMessagesHelper.getInstance(account).sendMessage(SendMessagesHelper.SendMessageParams.of(
                        message.toString(), dialogId, reply, reply, null, true, null, null, null, notify, scheduleDate, 0, null, false));
                }
            }
            if (topicsFragment != null) { topicsFragment.finishFragment(); fragment.removeSelfFromStack(); }
            else fragment.finishFragment();
            return true;
        });
        parent.presentFragment(picker);
    }

    public static void openStory(BaseFragment parent, File file, boolean video, String caption) {
        if (parent == null || parent.getParentActivity() == null || file == null || !file.isFile()) return;
        final int account = parent.getCurrentAccount();
        final Activity activity = parent.getParentActivity();
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        MessagesController.getInstance(account).getStoriesController().canSendStoryFor(selfId, ok -> {
            if (!ok || parent.getParentActivity() == null) {
                if (parent.getContext() != null) Toast.makeText(parent.getContext(),
                    IosgramConfig.t("Сейчас нельзя опубликовать Story", "Stories are unavailable right now"), Toast.LENGTH_SHORT).show();
                return;
            }
            ArrayList<SendMessagesHelper.SendingMediaInfo> media = new ArrayList<>();
            media.add(mediaInfo(file, video, ""));
            StoryEntry entry = StoryEntry.fromMedia(media);
            if (entry == null) return;
            entry.isShare = true;
            entry.fileDeletable = false;
            entry.caption = caption != null ? caption : "";
            StoryRecorder.getInstance(activity, account).openEdit(null, entry, 0, true);
        }, true, parent.getResourceProvider());
    }

    public static void saveGallery(BaseFragment parent, File file, boolean video) {
        if (parent == null || parent.getContext() == null || file == null) return;
        Context context = parent.getContext();
        MediaController.saveFile(file.getAbsolutePath(), context, video ? 1 : 0, file.getName(),
            video ? "video/mp4" : "image/png", uri -> org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                Toast.makeText(context, IosgramConfig.t(video ? "Reel сохранён в галерею" : "Сцена сохранена в галерею",
                    video ? "Reel saved to Gallery" : "Scene saved to Gallery"), Toast.LENGTH_SHORT).show()));
    }

    public static void external(Context context, File file, boolean video, String caption) {
        if (context == null || file == null) return;
        try {
            Uri uri = FileProvider.getUriForFile(ApplicationLoader.applicationContext,
                ApplicationLoader.getApplicationId() + ".provider", file);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType(video ? "video/mp4" : "image/png");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            String credits = video ? readCredits(file) : "";
            share.putExtra(Intent.EXTRA_TEXT, TextUtils.isEmpty(credits) ? caption : caption + "\n\n" + credits);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(share, IosgramConfig.t("Поделиться атласом", "Share Atlas"));
            if (!(context instanceof Activity)) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
        } catch (Throwable e) {
            FileLog.e(e);
            Toast.makeText(context, IosgramConfig.t("Не удалось открыть системное меню", "Unable to open system share"), Toast.LENGTH_SHORT).show();
        }
    }

    private static SendMessagesHelper.SendingMediaInfo mediaInfo(File file, boolean video, String caption) {
        SendMessagesHelper.SendingMediaInfo info = new SendMessagesHelper.SendingMediaInfo();
        info.path = file.getAbsolutePath(); info.isVideo = video; info.caption = caption; info.canDeleteAfter = false;
        return info;
    }
}
