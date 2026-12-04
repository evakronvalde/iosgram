package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramSearchTags {
    public static final TagDef[] ALL_TAGS = null;

    public static final class CommandPopupController {
        private final EditText editText;
        private LinearLayout listContainer;
        private PopupWindow popupWindow;

        public static /* synthetic */ void $r8$lambda$0SdAKy4SZYGgdgnit74nn7j69y8(CommandPopupController r0, TagDef r1, View r2) {
            r0.lambda$showOrUpdate$0(r1, r2);
        }

        public CommandPopupController(EditText r1) {
            this.editText = r1;
        }

        public void onTextChanged(CharSequence r2) {
            EditText r0 = this.editText;
            if (r0 != null) goto L5;
        L19:
            dismiss();
            return;
        L5:
            if (r0.isAttachedToWindow() == false) goto L19;
            if (this.editText.isShown() == false) goto L19;
            if (this.editText.hasFocus() == false) goto L19;
            if (r2 == null) goto L12;
            String r3 = r2.toString();
        L13:
            ArrayList<TagDef> r4 = IosgramSearchTags.suggestCommands(r3);
            if (r4.isEmpty() == false) goto L17;
            dismiss();
            return;
        L17:
            showOrUpdate(r4);
            return;
        L12:
            r3 = "";
            goto L13
        }

        private void showOrUpdate(ArrayList<TagDef> r26) {
            Context r1 = this.editText.getContext();
            boolean r2 = Theme.isCurrentThemeDark();
            float r4 = 4.0f;
            float r6 = 8.0f;
            float r8 = 10.0f;
            if (this.popupWindow != null) goto L13;
            FrameLayout r3 = new FrameLayout(r1);
            r3.setPadding(AndroidUtilities.dp(10.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(8.0f));
            ScrollView r11 = new ScrollView(r1);
            r11.setVerticalScrollBarEnabled(false);
            GradientDrawable r12 = new GradientDrawable();
            r12.setCornerRadius(AndroidUtilities.dp(18.0f));
            if (r2 == false) goto L7;
            int r13 = -232446680;
        L8:
            r12.setColor(r13);
            int r14 = AndroidUtilities.dp(0.8f);
            if (r2 == false) goto L11;
            int r15 = 872415231;
        L12:
            r12.setStroke(r14, r15);
            r11.setBackground(r12);
            r11.setElevation(AndroidUtilities.dp(8.0f));
            LinearLayout r16 = new LinearLayout(r1);
            this.listContainer = r16;
            r16.setOrientation(1);
            this.listContainer.setPadding(0, AndroidUtilities.dp(4.0f), 0, AndroidUtilities.dp(4.0f));
            r11.addView(this.listContainer, LayoutHelper.createFrame(-1, -2.0f));
            r3.addView(r11, LayoutHelper.createFrame(-1, -2.0f));
            PopupWindow r17 = new PopupWindow(r3, -1, -2, false);
            this.popupWindow = r17;
            r17.setBackgroundDrawable(new ColorDrawable(0));
            this.popupWindow.setOutsideTouchable(true);
            this.popupWindow.setInputMethodMode(1);
            goto L13
        L11:
            r15 = 503316480;
            goto L12
        L7:
            r13 = -134217729;
        L13:
            this.listContainer.removeAllViews();
            int r5 = Math.min(8, r26.size());
            int r18 = 0;
        L15:
            if (r18 >= r26.size()) goto L28;
            final TagDef r19 = r26.get(r18);
            LinearLayout r110 = new LinearLayout(r1);
            r110.setOrientation(0);
            r110.setGravity(16);
            float r111 = r4;
            float r112 = r6;
            float r113 = r8;
            r110.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(r8), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(r113));
            r110.setBackground(Theme.getSelectorDrawable(false));
            TextView r7 = new TextView(r1);
            IosFonts.textViewSetTypeface(r7, IosFonts.semibold());
            IosFonts.textViewSetTextSize(r7, 1, 15.0f);
            r7.setTextColor(IosColors.accent());
            r7.setText(r19.canonical);
            r7.setMinWidth(AndroidUtilities.dp(96.0f));
            r110.addView(r7, LayoutHelper.createLinear(-2, -2, 0.0f, 0.0f, 10.0f, 0.0f));
            TextView r9 = new TextView(r1);
            IosFonts.textViewSetTypeface(r9, IosFonts.regular());
            IosFonts.textViewSetTextSize(r9, 1, 14.0f);
            if (r2 == false) goto L19;
            int r10 = -856953867;
        L20:
            r9.setTextColor(r10);
            r9.setSingleLine(true);
            r9.setEllipsize(TextUtils.TruncateAt.END);
            r9.setText(r19.desc());
            r110.addView(r9, LayoutHelper.createLinear(0, -2, 1.0f));
            r110.setOnClickListener(new IosgramSearchTags$CommandPopupController$$ExternalSyntheticLambda0(this, r19));
            this.listContainer.addView(r110, LayoutHelper.createLinear(-1, -2));
            if (r18 >= (r26.size() - 1)) goto L27;
            View r20 = new View(r1);
            if (r2 == false) goto L25;
            int r21 = 536870911;
        L26:
            r20.setBackgroundColor(r21);
            this.listContainer.addView(r20, LayoutHelper.createLinear(-1, 1, 16.0f, 0.0f, 0.0f, 0.0f));
            goto L27
        L25:
            r21 = 335544320;
        L27:
            r18 = r18 + 1;
            r4 = r111;
            r6 = r112;
            r8 = r113;
            goto L15
        L19:
            r10 = -868467645;
            goto L20
        L28:
            float r114 = r4;
            float r115 = r6;
            int r22 = AndroidUtilities.dp((r5 * 42) + 22);
            this.popupWindow.setHeight(Math.min(r22, AndroidUtilities.dp(290.0f)));
            if (this.popupWindow.isShowing() == false) goto L40;
            this.popupWindow.update();
            return;
        L40:
            int[] r23 = new int[2];     // Catch: Throwable -> L39
            this.editText.getLocationInWindow(r23);     // Catch: Throwable -> L39
            if (r23[1] <= (AndroidUtilities.displaySize.y / 2)) goto L35;
            this.popupWindow.showAtLocation(this.editText, 51, 0, Math.max(AndroidUtilities.dp(48.0f), (r23[1] - Math.min(r22, AndroidUtilities.dp(260.0f))) - AndroidUtilities.dp(r115)));     // Catch: Throwable -> L39
            return;
        L35:
            this.popupWindow.showAsDropDown(this.editText, 0, AndroidUtilities.dp(r114));     // Catch: Throwable -> L39
            return;
        }

        private /* synthetic */ void lambda$showOrUpdate$0(TagDef r2, View r3) {
            r3.performHapticFeedback(3);     // Catch: Throwable -> L9
        L4:
            this.editText.setText(r2.canonical + " ");
            Editable r4 = this.editText.getText();
            if (r4 == null) goto L7;
            this.editText.setSelection(r4.length());
        L7:
            dismiss();
        }

        public void dismiss() {
            PopupWindow r0 = this.popupWindow;
            if (r0 != null) goto L5;
            return;
        L5:
            if (r0.isShowing() == false) goto L12;
            this.popupWindow.dismiss();     // Catch: Throwable -> L8
            return;
        L13:
            return;
        }
    }

    public static final class ParsedQuery {
        public final String remainder;
        public final TagDef tag;

        ParsedQuery(TagDef r1, String r2) {
            this.tag = r1;
            this.remainder = r2;
        }
    }

    public static final class TagDef {
        public final String[] aliases;
        public final String canonical;
        public final String enDesc;
        public final String ruDesc;

        TagDef(String r1, String r2, String r3, String... r4) {
            this.canonical = r1;
            this.ruDesc = r2;
            this.enDesc = r3;
            this.aliases = r4;
        }

        public String desc() {
            if (IosgramConfig.isRussian() == false) goto L7;
            return this.ruDesc;
        L7:
            return this.enDesc;
        }
    }

    private IosgramSearchTags() {
    }

    static {
        ALL_TAGS = new TagDef[]{new TagDef("/admin", "Чаты и каналы, где вы админ", "Groups & channels where you are admin", new String[]{"/admin", "/админ"}), new TagDef("/owner", "Чаты и каналы, где вы владелец", "Groups & channels you own/created", new String[]{"/owner", "/creator", "/владелец"}), new TagDef("/unread", "Непрочитанные чаты", "Chats with unread messages", new String[]{"/unread", "/непрочитанные"}), new TagDef("/mentions", "Непрочитанные @упоминания и реакции", "Unread @mentions & reactions", new String[]{"/mentions", "/упоминания"}), new TagDef("/muted", "Чаты без уведомлений (в муте)", "Muted chats", new String[]{"/muted", "/мут", "/тихие"}), new TagDef("/unmuted", "Чаты со звуком уведомлений", "Unmuted chats", new String[]{"/unmuted", "/звук"}), new TagDef("/pinned", "Закреплённые чаты", "Pinned chats", new String[]{"/pinned", "/закреп"}), new TagDef("/archived", "Чаты в Архиве", "Archived chats", new String[]{"/archived", "/архив"}), new TagDef("/drafts", "Чаты с черновиками", "Chats with unsent drafts", new String[]{"/drafts", "/черновики"}), new TagDef("/forum", "Группы с темами (форумы)", "Supergroups with forum topics", new String[]{"/forum", "/форум", "/темы"}), new TagDef("/bots", "Боты и мини-приложения", "Bots & mini apps", new String[]{"/bots", "/боты"}), new TagDef("/premium", "Собеседники с Telegram Premium", "Contacts with Telegram Premium", new String[]{"/premium", "/премиум"}), new TagDef("/verified", "Верифицированные (с галочкой)", "Verified chats, channels & bots", new String[]{"/verified", "/галочка"}), new TagDef("/secret", "Секретные чаты (E2EE)", "Secret encrypted chats", new String[]{"/secret", "/секретные"}), new TagDef("/noforwards", "Чаты с запретом копирования/пересылки", "Chats with saving/forwarding restricted", new String[]{"/noforwards", "/защита"})};
    }

    public static ParsedQuery parse(String r11) {
        if (TextUtils.isEmpty(r11) == false) goto L5;
        return null;
    L5:
        String r12 = r11.trim();
        if (r12.startsWith("/") == true) goto L8;
        return null;
    L8:
        int r0 = r12.indexOf(32);
        if (r0 < 0) goto L11;
        String r3 = r12.substring(0, r0);
    L12:
        String r4 = r3.toLowerCase(Locale.ROOT);
        if (r0 < 0) goto L15;
        String r13 = r12.substring(r0 + 1).trim();
    L16:
        TagDef[] r1 = ALL_TAGS;
        int r5 = r1.length;
        int r6 = 0;
    L17:
        if (r6 >= r5) goto L26;
        TagDef r7 = r1[r6];
        String[] r8 = r7.aliases;
        int r9 = r8.length;
        int r10 = 0;
    L19:
        if (r10 >= r9) goto L25;
        if (r8[r10].equals(r4) == true) goto L23;
        r10 = r10 + 1;
        goto L19
    L23:
        return new ParsedQuery(r7, r13);
    L25:
        r6 = r6 + 1;
        goto L17
    L26:
        return null;
    L15:
        r13 = "";
        goto L16
    L11:
        r3 = r12;
        goto L12
    }

    public static ArrayList<TagDef> suggestCommands(String r12) {
        ArrayList<TagDef> r0 = new ArrayList();
        if (r12 == null) goto L25;
        String r13 = r12.replaceFirst("^\\s+", "");
        if (r13.startsWith("/") == false) goto L25;
        if (r13.indexOf(32) >= 0) goto L25;
        String r14 = r13.toLowerCase(Locale.ROOT);
        TagDef[] r2 = ALL_TAGS;
        int r3 = r2.length;
        int r5 = 0;
    L9:
        if (r5 >= r3) goto L25;
        TagDef r6 = r2[r5];
        String[] r7 = r6.aliases;
        int r8 = r7.length;
        int r9 = 0;
    L11:
        boolean r10 = true;
        if (r9 >= r8) goto L17;
        if (r7[r9].startsWith(r14) == true) goto L15;
        r9 = r9 + 1;
        goto L11
    L15:
        boolean r11 = true;
    L18:
        if (r11 == false) goto L20;
    L21:
        r10 = r11;
    L22:
        if (r10 == false) goto L24;
        r0.add(r6);
    L24:
        r5 = r5 + 1;
        goto L9
    L20:
        if ("/".equals(r14) == true) goto L22;
    L17:
        r11 = false;
    L25:
        return r0;
    }

    public static ArrayList<Object> searchMatchingDialogs(int r8, ParsedQuery r9) {
        ArrayList<Object> r0 = new ArrayList();
        if (r9 != null) goto L5;
    L29:
        return r0;
    L5:
        if (r9.tag == null) goto L29;
        MessagesController r1 = MessagesController.getInstance(r8);
        ArrayList r2 = r1.getAllDialogs();
        if (r2 == null) goto L29;
        if (r9.remainder == null) goto L11;
        String r3 = r9.remainder.toLowerCase(Locale.ROOT);
    L12:
        int r4 = 0;
    L14:
        if (r4 >= r2.size()) goto L29;
        TLRPC.Dialog r5 = (TLRPC.Dialog) r2.get(r4);
        if (r5 == null) goto L28;
        if (IosgramHiddenChats.isHidden(r8, r5.id) == true) goto L28;
        if (matchesDialog(r8, r1, r5, r9.tag) == false) goto L28;
        Object r6 = resolvePeerObject(r1, r5.id);
        if (r6 == null) goto L28;
        if (r3.isEmpty() == false) goto L26;
    L27:
        r0.add(r6);
        goto L28
    L26:
        if (matchesPeerTitle(r6, r3) == true) goto L27;
    L28:
        r4 = r4 + 1;
        goto L14
    L11:
        r3 = "";
        goto L12
    }

    private static Object resolvePeerObject(MessagesController r1, long r2) {
        if (DialogObject.isEncryptedDialog(r2) == false) goto L7;
        return r1.getEncryptedChat(Integer.valueOf(DialogObject.getEncryptedChatId(r2)));
    L7:
        if (DialogObject.isUserDialog(r2) == false) goto L11;
        return r1.getUser(Long.valueOf(r2));
    L11:
        return r1.getChat(Long.valueOf(-r2));
    }

    private static boolean matchesPeerTitle(Object r5, String r6) {
        if ((r5 instanceof TLRPC.User) == false) goto L14;
        TLRPC.User r7 = (TLRPC.User) r5;
        String r0 = UserObject.getUserName(r7);
        String r8 = UserObject.getPublicUsername(r7);
        if (r0 != null) goto L7;
    L8:
        if (r8 != null) goto L10;
    L12:
        return false;
    L10:
        if (r8.toLowerCase(Locale.ROOT).contains(r6) == false) goto L12;
    L11:
        return true;
    L7:
        if (r0.toLowerCase(Locale.ROOT).contains(r6) == true) goto L11;
    L14:
        if ((r5 instanceof TLRPC.Chat) == false) goto L25;
        TLRPC.Chat r9 = (TLRPC.Chat) r5;
        String r1 = ChatObject.getPublicUsername(r9);
        if (r9.title != null) goto L18;
    L19:
        if (r1 != null) goto L21;
    L23:
        return false;
    L21:
        if (r1.toLowerCase(Locale.ROOT).contains(r6) == false) goto L23;
    L22:
        return true;
    L18:
        if (r9.title.toLowerCase(Locale.ROOT).contains(r6) == true) goto L22;
    L25:
        if ((r5 instanceof TLRPC.EncryptedChat) == false) goto L31;
        TLRPC.User r10 = MessagesController.getInstance(UserConfig.selectedAccount).getUser(Long.valueOf(((TLRPC.EncryptedChat) r5).user_id));
        if (r10 == null) goto L31;
        if (UserObject.getUserName(r10).toLowerCase(Locale.ROOT).contains(r6) == false) goto L31;
        return true;
    L31:
        return false;
    }

    private static boolean matchesDialog(int r10, MessagesController r11, TLRPC.Dialog r12, TagDef r13) {
        long r0 = r12.id;
        TLRPC.User r3 = null;
        if (DialogObject.isChatDialog(r0) == false) goto L5;
        TLRPC.Chat r2 = r11.getChat(Long.valueOf(-r0));
    L7:
        if (DialogObject.isUserDialog(r0) == false) goto L9;
        r3 = r11.getUser(Long.valueOf(r0));
    L9:
        String r14 = r13.canonical;
        r14.hashCode();
        byte r7 = -1;
        switch(r14.hashCode()) {
            case -2143277153: goto L55;
            case -2077272930: goto L52;
            case -1274653570: goto L49;
            case -1045397513: goto L46;
            case -767321839: goto L43;
            case -10745016: goto L40;
            case 24926051: goto L37;
            case 46435387: goto L34;
            case 344916216: goto L31;
            case 1438238848: goto L28;
            case 1443189330: goto L25;
            case 1449834140: goto L22;
            case 1451735012: goto L19;
            case 1734188001: goto L16;
            case 2069820615: goto L13;
            default: goto L58;
        };
    L13:
        if (r14.equals("/pinned") == false) goto L58;
        r7 = 14;
        goto L58
    L16:
        if (r14.equals("/drafts") == false) goto L58;
        r7 = 13;
        goto L58
    L19:
        if (r14.equals("/owner") == false) goto L58;
        r7 = 12;
        goto L58
    L22:
        if (r14.equals("/muted") == false) goto L58;
        r7 = 11;
        goto L58
    L25:
        if (r14.equals("/forum") == false) goto L58;
        r7 = 10;
        goto L58
    L28:
        if (r14.equals("/admin") == false) goto L58;
        r7 = 9;
        goto L58
    L31:
        if (r14.equals("/mentions") == false) goto L58;
        r7 = 8;
        goto L58
    L34:
        if (r14.equals("/bots") == false) goto L58;
        r7 = 7;
        goto L58
    L37:
        if (r14.equals("/unmuted") == false) goto L58;
        r7 = 6;
        goto L58
    L40:
        if (r14.equals("/premium") == false) goto L58;
        r7 = 5;
        goto L58
    L43:
        if (r14.equals("/archived") == false) goto L58;
        r7 = 4;
        goto L58
    L46:
        if (r14.equals("/verified") == false) goto L58;
        r7 = 3;
        goto L58
    L49:
        if (r14.equals("/noforwards") == false) goto L58;
        r7 = 2;
        goto L58
    L52:
        if (r14.equals("/unread") == false) goto L58;
        r7 = 1;
        goto L58
    L55:
        if (r14.equals("/secret") == false) goto L58;
        r7 = 0;
    L58:
        switch(r7) {
            case 0: goto L127;
            case 1: goto L121;
            case 2: goto L115;
            case 3: goto L107;
            case 4: goto L104;
            case 5: goto L98;
            case 6: goto L97;
            case 7: goto L91;
            case 8: goto L86;
            case 9: goto L78;
            case 10: goto L73;
            case 11: goto L72;
            case 12: goto L66;
            case 13: goto L63;
            case 14: goto L61;
            default: goto L59;
        };
    L59:
        return false;
    L66:
        if (r2 != null) goto L68;
    L70:
        return false;
    L68:
        if (r2.creator == false) goto L70;
        return true;
    L73:
        if (r2 != null) goto L75;
    L77:
        return false;
    L75:
        if (ChatObject.isForum(r2) == false) goto L77;
        return true;
    L78:
        if (r2 != null) goto L80;
    L84:
        return false;
    L80:
        if (ChatObject.hasAdminRights(r2) == false) goto L82;
    L83:
        return true;
    L82:
        if (r2.creator == false) goto L84;
    L91:
        if (r3 != null) goto L93;
    L95:
        return false;
    L93:
        if (r3.bot == false) goto L95;
        return true;
    L98:
        if (r3 != null) goto L100;
    L102:
        return false;
    L100:
        if (r3.premium == false) goto L102;
        return true;
    L107:
        if (r2 != null) goto L109;
    L110:
        if (r3 != null) goto L112;
    L114:
        return false;
    L112:
        if (r3.verified == false) goto L114;
    L113:
        return true;
    L109:
        if (r2.verified == true) goto L113;
    L115:
        if (r2 != null) goto L117;
    L119:
        return false;
    L117:
        if (r2.noforwards == false) goto L119;
        return true;
    L61:
        return r12.pinned;
    L63:
        if (MediaDataController.getInstance(r10).getDraft(r0, 0) == null) goto L65;
        return true;
    L65:
        return false;
    L72:
        return r11.isDialogMuted(r0, 0);
    L86:
        if (r12.unread_mentions_count <= 0) goto L88;
    L90:
        return true;
    L88:
        if (r12.unread_reactions_count > 0) goto L90;
        return false;
    L97:
        return !r11.isDialogMuted(r0, 0);
    L104:
        if (r12.folder_id != 1) goto L106;
        return true;
    L106:
        return false;
    L121:
        if (r12.unread_count <= 0) goto L123;
    L125:
        return true;
    L123:
        if (r12.unread_mark == true) goto L125;
        return false;
    L127:
        return DialogObject.isEncryptedDialog(r0);
    L5:
        r2 = null;
        goto L7
    }
}
