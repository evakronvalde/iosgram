package org.telegram.ui.iosgram.assistant;

import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.IncomingPayload;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.List;

/**
 * Thin entry-point facade for opening the local {@code iOSgram} assistant chat, sending messages
 * into it, or opening the quick AI draft helper inside another chat.
 */
public final class IosgramAssistantBridge {

    private static volatile IncomingPayload pendingPayload;
    private static volatile String pendingPrompt;
    private static volatile WeakReference<IosgramAssistantActivity> activeRef = new WeakReference<>(null);

    private IosgramAssistantBridge() {
    }

    static void registerActive(IosgramAssistantActivity act) {
        activeRef = new WeakReference<>(act);
    }

    static void unregisterActive(IosgramAssistantActivity act) {
        if (activeRef.get() == act) {
            activeRef = new WeakReference<>(null);
        }
    }

    public static void open(BaseFragment from) {
        if (from == null) return;
        AndroidUtilities.runOnUIThread(() -> {
            final IosgramAssistantActivity active = activeRef.get();
            if (active != null && active == from) {
                active.consumePendingFromBridge();
                return;
            }
            if (from.getParentLayout() == null) return;
            from.presentFragment(new IosgramAssistantActivity());
        });
    }

    public static void openWithPrompt(BaseFragment from, String prompt) {
        if (!TextUtils.isEmpty(prompt)) {
            pendingPrompt = prompt.trim();
        }
        open(from);
    }

    public static void forwardOne(BaseFragment from, MessageObject message, long dialogId, String sourceTitle) {
        if (from == null || message == null) return;
        forwardMany(from, Collections.singletonList(message), dialogId, sourceTitle);
    }

    public static void forwardMany(BaseFragment from, List<MessageObject> messages, long dialogId, String sourceTitle) {
        if (from == null || messages == null || messages.isEmpty()) return;
        pendingPayload = new IncomingPayload(messages, dialogId, sourceTitle);
        open(from);
    }

    static IncomingPayload consumePendingPayload() {
        final IncomingPayload p = pendingPayload;
        pendingPayload = null;
        return p;
    }

    static String consumePendingPrompt() {
        final String p = pendingPrompt;
        pendingPrompt = null;
        return p;
    }
}
