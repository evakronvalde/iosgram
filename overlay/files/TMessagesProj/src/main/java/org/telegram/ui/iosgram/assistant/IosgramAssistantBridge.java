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

    private static final long PENDING_TTL_MS = 120_000L;

    private static volatile IncomingPayload pendingPayload;
    private static volatile int pendingPayloadAccount = -1;
    private static volatile long pendingPayloadAtMs;
    private static volatile String pendingPrompt;
    private static volatile int pendingPromptAccount = -1;
    private static volatile long pendingPromptAtMs;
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
            IosgramAssistantDialog.open(from);
        });
    }

    public static void openWithPrompt(BaseFragment from, String prompt) {
        if (from == null) return;
        if (!TextUtils.isEmpty(prompt)) {
            pendingPrompt = prompt.trim();
            pendingPromptAccount = from.getCurrentAccount();
            pendingPromptAtMs = System.currentTimeMillis();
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
        pendingPayloadAccount = from.getCurrentAccount();
        pendingPayloadAtMs = System.currentTimeMillis();
        open(from);
    }

    static IncomingPayload consumePendingPayload() {
        return consumePendingPayload(-1);
    }

    static IncomingPayload consumePendingPayload(int account) {
        final IncomingPayload p = pendingPayload;
        final int acc = pendingPayloadAccount;
        final long at = pendingPayloadAtMs;
        pendingPayload = null;
        pendingPayloadAccount = -1;
        pendingPayloadAtMs = 0L;
        if (p == null) return null;
        if (at > 0L && System.currentTimeMillis() - at > PENDING_TTL_MS) return null;
        if (account >= 0 && acc >= 0 && acc != account) return null;
        return p;
    }

    static String consumePendingPrompt() {
        return consumePendingPrompt(-1);
    }

    static String consumePendingPrompt(int account) {
        final String p = pendingPrompt;
        final int acc = pendingPromptAccount;
        final long at = pendingPromptAtMs;
        pendingPrompt = null;
        pendingPromptAccount = -1;
        pendingPromptAtMs = 0L;
        if (p == null) return null;
        if (at > 0L && System.currentTimeMillis() - at > PENDING_TTL_MS) return null;
        if (account >= 0 && acc >= 0 && acc != account) return null;
        return p;
    }
}
