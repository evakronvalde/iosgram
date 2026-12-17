package org.telegram.ui.iosgram.assistant;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.IncomingPayload;

import java.util.Collections;
import java.util.List;

/**
 * Thin entry-point facade for opening the local {@code iOSgram} assistant chat or sending one or
 * more Telegram messages into it. Keeps hooks inside upstream fragments to a single line.
 */
public final class IosgramAssistantBridge {

    private static volatile IncomingPayload pendingPayload;

    private IosgramAssistantBridge() {
    }

    public static void open(BaseFragment from) {
        if (from == null) return;
        AndroidUtilities.runOnUIThread(() -> {
            if (from.getParentLayout() == null) return;
            from.presentFragment(new IosgramAssistantActivity());
        });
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
}
