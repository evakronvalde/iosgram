package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.DialogInterface;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramSharedMediaFilters {
    public static final int SUB_ALL = 0;
    public static final int SUB_DOCS_ARCHIVE_APK = 4;
    public static final int SUB_DOCS_PDF_OFFICE = 5;
    public static final int SUB_LARGE_10MB = 1;
    public static final int SUB_ROUND_ONLY = 3;
    public static final int SUB_VOICE_ONLY = 2;

    /* JADX INFO: renamed from: -$$Nest$smfileNameLower, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m4034$$Nest$smfileNameLower(MessageObject r0) {
        return fileNameLower(r0);
    }

    public IosgramSharedMediaFilters() {
    }

    private static String fileNameLower(MessageObject r1) {
        String r2 = FileLoader.getDocumentFileName(r1.getDocument());
        if (r2 != null) goto L5;
        return "";
    L5:
        return r2.toLowerCase(Locale.ROOT);
    }

    public static String peerLabel(State r6, int r7) {
        if (r6.peerId != 0) goto L7;
        return IosgramConfig.t("Автор: Все", "Sender: All");
    L7:
        if (r6.peerId != Long.MIN_VALUE) goto L11;
        return IosgramConfig.t("Автор: Только мои", "Sender: Only Mine");
    L11:
        if (r6.peerId <= 0) goto L18;
        TLRPC.User r8 = MessagesController.getInstance(r7).getUser(Long.valueOf(r6.peerId));
        StringBuilder r0 = new StringBuilder();
        r0.append(IosgramConfig.t("Автор: ", "Sender: "));
        if (r8 == null) goto L15;
        String r9 = UserObject.getFirstName(r8);
    L16:
        r0.append(r9);
        return r0.toString();
    L15:
        r9 = "ID " + r6.peerId;
        goto L16
    L18:
        TLRPC.Chat r10 = MessagesController.getInstance(r7).getChat(Long.valueOf(-r6.peerId));
        StringBuilder r1 = new StringBuilder();
        r1.append(IosgramConfig.t("Автор: ", "Sender: "));
        if (r10 == null) goto L21;
        String r11 = r10.title;
    L22:
        r1.append(r11);
        return r1.toString();
    L21:
        r11 = "ID " + r6.peerId;
        goto L22
    }

    public static void showPeerPicker(Context r16, int r17, long r18, ArrayList<MessageObject> r20, final State r21, final Runnable r22) {
        ArrayList r2 = new ArrayList();
        final ArrayList r3 = new ArrayList();
        StringBuilder r4 = new StringBuilder();
        r4.append(IosgramConfig.t("Все участники", "All Senders"));
        long r7 = 0;
        String r6 = "  ✓";
        if (r21.peerId != 0) goto L5;
        String r5 = "  ✓";
    L6:
        r4.append(r5);
        r2.add(r4.toString());
        r3.add(0L);
        StringBuilder r8 = new StringBuilder();
        r8.append(IosgramConfig.t("Только отправленные мной", "Sent by Me Only"));
        if (r21.peerId != Long.MIN_VALUE) goto L9;
        String r9 = "  ✓";
    L10:
        r8.append(r9);
        r2.add(r8.toString());
        r3.add(Long.MIN_VALUE);
        LinkedHashSet r10 = new LinkedHashSet();
        long r11 = UserConfig.getInstance(r17).getClientUserId();
        r10.add(Long.valueOf(r11));
        if (DialogObject.isUserDialog(r18) == false) goto L22;
        if (r18 == r11) goto L22;
        r10.add(Long.valueOf(r18));
        TLRPC.User r12 = MessagesController.getInstance(r17).getUser(Long.valueOf(r18));
        if (r12 == null) goto L22;
        StringBuilder r13 = new StringBuilder();
        r13.append(UserObject.getUserName(r12));
        if (r21.peerId != r18) goto L19;
        String r14 = "  ✓";
    L20:
        r13.append(r14);
        r2.add(r13.toString());
        r3.add(Long.valueOf(r18));
        goto L22
    L19:
        r14 = "";
    L22:
        if (r20 == null) goto L51;
        int r15 = 0;
    L25:
        if (r15 >= r20.size()) goto L51;
        if (r3.size() >= 25) goto L51;
        MessageObject r19 = r20.get(r15);
        if (r19 == null) goto L49;
        long r110 = r19.getFromChatId();
        if (r110 == r7) goto L49;
        if (r10.add(Long.valueOf(r110)) == false) goto L49;
        if (r110 <= r7) goto L38;
        TLRPC.User r111 = MessagesController.getInstance(r17).getUser(Long.valueOf(r110));
        if (r111 == null) goto L41;
        String r112 = UserObject.getUserName(r111);
    L43:
        if (TextUtils.isEmpty(r112) == true) goto L49;
        StringBuilder r23 = new StringBuilder();
        r23.append(r112);
        String r24 = r6;
        if (r21.peerId != r110) goto L47;
        String r25 = r24;
    L48:
        r23.append(r25);
        r2.add(r23.toString());
        r3.add(Long.valueOf(r110));
    L50:
        r15 = r15 + 1;
        r6 = r24;
        r7 = 0;
        goto L25
    L47:
        r25 = "";
    L41:
        r112 = null;
        goto L43
    L38:
        TLRPC.Chat r26 = MessagesController.getInstance(r17).getChat(Long.valueOf(-r110));
        if (r26 == null) goto L41;
        r112 = r26.title;
    L49:
        r24 = r6;
    L51:
        new AlertDialog.Builder(r16).setTitle(IosgramConfig.t("Фильтр по отправителю", "Filter by Sender")).setItems((CharSequence[]) r2.toArray(new CharSequence[0]), new IosgramSharedMediaFilters$$ExternalSyntheticLambda0(r3, r21, r22)).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).show();
        return;
    L9:
        r9 = "";
        goto L10
    L5:
        r5 = "";
        goto L6
    }

    static /* synthetic */ void lambda$showPeerPicker$0(ArrayList r0, State r1, Runnable r2, DialogInterface r3, int r4) {
        if (r4 >= 0) goto L4;
        return;
    L4:
        if (r4 >= r0.size()) goto L10;
        r1.peerId = ((Long) r0.get(r4)).longValue();
        if (r2 == null) goto L11;
        r2.run();
        return;
    L11:
        return;
    }
}
