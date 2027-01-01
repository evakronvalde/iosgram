package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Objects;
import java.util.ArrayList;
import java.util.HashMap;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC.TL_error;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.SimpleActionBarMenuItem;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.utils.glass.source.GlassSourceRenderNode;
import org.telegram.tlgen.*;

public class IosgramSavedTabFragment extends BaseFragment implements MainTabsActivity.TabFragmentDelegate, NotificationCenter.NotificationCenterDelegate {
    private static final int FILTER_ALL = 0;
    private static final int FILTER_FILES = 2;
    private static final int FILTER_LINKS = 3;
    private static final int FILTER_MEDIA = 1;
    private static final int FILTER_MUSIC = 4;
    private static final int FILTER_VOICE = 5;
    private static final int ID_MORE = 2;
    private static final int ID_OPEN_CHAT = 1;
    private RecyclerListView listView;
    private boolean loading;
    private SimpleActionBarMenuItem moreItem;
    private int reqId;
    private final ArrayList<MessageObject> allMessages = new ArrayList<>();
    private final ArrayList<MessageObject> filteredMessages = new ArrayList<>();
    private int activeFilter = 0;
    private String searchQuery = "";

    public boolean canParentTabsSlide(MotionEvent motionEvent, boolean z) {
        return true;
    }

    public boolean hasTabBarSearch() {
        return true;
    }



    public boolean onTabBarSearchActivated() {
        return true;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    public GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }

    public void onParentScrollToTop() {
        RecyclerListView recyclerListView = this.listView;
        if (recyclerListView != null) {
            recyclerListView.smoothScrollToPosition(0);
        }
    }

    public void onTabBarSearchQuery(String str) {
        this.searchQuery = str == null ? "" : str.trim();
        applyFilters();
    }

    public void onTabBarSearchDeactivated() {
        if (TextUtils.isEmpty(this.searchQuery)) {
            return;
        }
        this.searchQuery = "";
        applyFilters();
    }

    public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) {
            return false;
        }
        getNotificationCenter().addObserver(this, NotificationCenter.didReceiveNewMessages);
        getNotificationCenter().addObserver(this, NotificationCenter.messagesDeleted);
        return true;
    }

    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.didReceiveNewMessages);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagesDeleted);
        if (this.reqId != 0) {
            ConnectionsManager.getInstance(this.currentAccount).cancelRequest(this.reqId, true);
            this.reqId = 0;
        }
        super.onFragmentDestroy();
    }

    public void didReceivedNotification(int i, int i2, Object... objArr) {
        if (i == NotificationCenter.didReceiveNewMessages) {
            if (((Long) objArr[0]).longValue() == getUserConfig().getClientUserId()) {
                loadSavedHistory();
            }
        } else if (i == NotificationCenter.messagesDeleted) {
            loadSavedHistory();
        }
    }

    public View createView(Context context) {
        setHasOwnBackground(true);
        this.simpleActionBar.setTitle(LocaleController.getString(R.string.SavedMessages));
        this.simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment.1
            public void onItemClick(int i) {
                if (i == 1) {
                    IosgramSavedTabFragment.this.openFullSavedChat(0);
                } else if (i == 2) {
                    IosgramSavedTabFragment.this.showMoreMenu();
                }
            }
        });
        SimpleActionBarMenu simpleActionBarMenuCreateMenu = this.simpleActionBar.createMenu();
        simpleActionBarMenuCreateMenu.addItem(1, R.drawable.msg_discussion);
        this.moreItem = simpleActionBarMenuCreateMenu.addItem(2, R.drawable.ic_ab_other);
        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider()));
        this.fragmentView = frameLayout;
        RecyclerListView recyclerListView = new RecyclerListView(context);
        this.listView = recyclerListView;
        recyclerListView.setLayoutManager(new LinearLayoutManager(context));
        this.listView.setClipToPadding(false);
        this.listView.setPadding(0, AndroidUtilities.dp(90.0f), 0, IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight) + AndroidUtilities.dp(20.0f));
        this.listView.setAdapter(new Adapter(context));
        this.listView.setOnItemClickListener(new RecyclerListView.OnItemClickListener() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$$ExternalSyntheticLambda1
            public final void onItemClick(View view, int i) {
                IosgramSavedTabFragment.this.lambda_createView_0(view, i);
            }
        });
        frameLayout.addView((View) this.listView, (ViewGroup.LayoutParams) LayoutHelper.createFrame(-1, -1.0f));
        loadSavedHistory();
        return this.fragmentView;
    }

        public void lambda_createView_0(View view, int i) {
        int i2;
        if (i < 2 || (i2 = i - 2) >= this.filteredMessages.size()) {
            return;
        }
        openFullSavedChat(this.filteredMessages.get(i2).getId());
    }

        public void openFullSavedChat(int i) {
        Bundle bundle = new Bundle();
        bundle.putLong("user_id", getUserConfig().getClientUserId());
        if (i > 0) {
            bundle.putInt("message_id", i);
        }
        presentFragment(new ChatActivity(bundle));
    }

        public void showMoreMenu() {
        SimpleActionBarMenuItem simpleActionBarMenuItem = this.moreItem;
        if (simpleActionBarMenuItem == null) {
            return;
        }
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, simpleActionBarMenuItem);
        itemOptionsMakeOptions.add(R.drawable.msg_discussion, IosgramConfig.t("Открыть чат «Избранное»", "Open Saved Messages Chat"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                IosgramSavedTabFragment.this.lambda_showMoreMenu_1();
            }
        });
        MainTabsActivity mainTabsActivityIosgramCurrent = MainTabsActivity.iosgramCurrent();
        if (mainTabsActivityIosgramCurrent != null) {
            int i = R.drawable.msg_reorder;
            CharSequence charSequenceIosgramEditTabsText = mainTabsActivityIosgramCurrent.iosgramEditTabsText();
            itemOptionsMakeOptions.add(i, charSequenceIosgramEditTabsText, mainTabsActivityIosgramCurrent::iosgramStartTabsEditing);
        }
        IosgramTabMenu.append(itemOptionsMakeOptions, this, "saved");
        itemOptionsMakeOptions.show();
    }

        public void lambda_showMoreMenu_1() {
        openFullSavedChat(0);
    }

        public void loadSavedHistory() {
        if (this.loading) {
            return;
        }
        this.loading = true;
        TLMethod_messages_getHistory tL_messages_getHistory = new TLMethod_messages_getHistory();
        tL_messages_getHistory.peer = new TLGen_InputPeer_inputPeerSelf();
        tL_messages_getHistory.limit = 80;
        this.reqId = ConnectionsManager.getInstance(this.currentAccount).sendRequest(tL_messages_getHistory, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$$ExternalSyntheticLambda3
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramSavedTabFragment.this.lambda_loadSavedHistory_3(tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_loadSavedHistory_3(final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                IosgramSavedTabFragment.this.lambda_loadSavedHistory_2(tLObject);
            }
        });
    }

        public void lambda_loadSavedHistory_2(TLObject tLObject) {
        this.loading = false;
        this.reqId = 0;
        if (tLObject instanceof TLGen_messages_Messages) {
            TLGen_messages_Messages messages_messages = (TLGen_messages_Messages) tLObject;
            MessagesController.getInstance(this.currentAccount).putUsers(messages_messages.users, false);
            MessagesController.getInstance(this.currentAccount).putChats(messages_messages.chats, false);
            this.allMessages.clear();
            for (TLRPC.Message message : messages_messages.messages) {
                if (message != null && !(message instanceof TLRPC.TL_messageEmpty) && !(message instanceof TLRPC.TL_messageService)) {
                    this.allMessages.add(new MessageObject(this.currentAccount, message, false, true));
                }
            }
            applyFilters();
        }
    }

        public void applyFilters() {
        this.filteredMessages.clear();
        String lowerCase = this.searchQuery.toLowerCase();
        for (MessageObject messageObject : this.allMessages) {
            if (this.activeFilter != 1 || messageObject.isPhoto() || messageObject.isVideo()) {
                if (this.activeFilter != 2 || messageObject.isDocument()) {
                    if (this.activeFilter != 4 || messageObject.isMusic()) {
                        if (this.activeFilter != 5 || messageObject.isVoice() || messageObject.isRoundVideo()) {
                            if (this.activeFilter == 3) {
                                CharSequence charSequence = messageObject.messageText != null ? messageObject.messageText : "";
                                if (!(charSequence.toString().contains("http://") || charSequence.toString().contains("https://") || charSequence.toString().contains("t.me/"))) {
                                    continue;
                                }
                            }
                            if (!lowerCase.isEmpty()) {
                                StringBuilder sb = new StringBuilder();
                                sb.append(messageObject.messageText != null ? messageObject.messageText.toString() : "");
                                sb.append(" ");
                                sb.append(messageObject.caption != null ? messageObject.caption.toString() : "");
                                sb.append(" ");
                                sb.append(messageObject.getDocumentName());
                                if (!sb.toString().toLowerCase().contains(lowerCase)) {
                                    continue;
                                }
                            }
                            this.filteredMessages.add(messageObject);
                        }
                    }
                }
            }
        }
        RecyclerListView recyclerListView = this.listView;
        if (recyclerListView == null || recyclerListView.getAdapter() == null) {
            return;
        }
        this.listView.getAdapter().notifyDataSetChanged();
    }

        final class Adapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        Adapter(Context context) {
            this.context = context;
        }

        public boolean isEnabled(RecyclerView.ViewHolder viewHolder) {
            return viewHolder.getItemViewType() == 2;
        }

        public int getItemCount() {
            return Math.max(1, IosgramSavedTabFragment.this.filteredMessages.size()) + 2;
        }

        public int getItemViewType(int i) {
            if (i == 0) {
                return 0;
            }
            if (i == 1) {
                return 1;
            }
            return IosgramSavedTabFragment.this.filteredMessages.isEmpty() ? 3 : 2;
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup viewGroup, int i) {
            if (i == 0) {
                return new RecyclerListView.Holder(buildComposerCell());
            }
            if (i == 1) {
                return new RecyclerListView.Holder(buildFilterChipsCell());
            }
            if (i == 3) {
                TextView textView = new TextView(this.context);
                IosFonts.textViewSetTypeface(textView, IosFonts.regular());
                IosFonts.textViewSetTextSize(textView, 1, 15.0f);
                textView.setGravity(17);
                textView.setPadding(AndroidUtilities.dp(24.0f), AndroidUtilities.dp(48.0f), AndroidUtilities.dp(24.0f), AndroidUtilities.dp(48.0f));
                textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, IosgramSavedTabFragment.this.getResourceProvider()));
                textView.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                return new RecyclerListView.Holder(textView);
            }
            LinearLayout linearLayout = new LinearLayout(this.context);
            linearLayout.setOrientation(1);
            linearLayout.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f));
            RecyclerView.LayoutParams layoutParams = new RecyclerView.LayoutParams(-1, -2);
            layoutParams.setMargins(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f));
            linearLayout.setLayoutParams(layoutParams);
            GradientDrawable gradientDrawable = new GradientDrawable();
            gradientDrawable.setCornerRadius(AndroidUtilities.dp(14.0f));
            gradientDrawable.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, IosgramSavedTabFragment.this.getResourceProvider()));
            linearLayout.setBackground(gradientDrawable);
            TextView textView2 = new TextView(this.context);
            IosFonts.textViewSetTypeface(textView2, IosFonts.semibold());
            IosFonts.textViewSetTextSize(textView2, 1, 12.5f);
            textView2.setTextColor(IosColors.accent());
            linearLayout.addView(textView2, LayoutHelper.createLinear(-1, -2, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 4.0f));
            TextView textView3 = new TextView(this.context);
            IosFonts.textViewSetTypeface(textView3, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView3, 1, 15.5f);
            textView3.setMaxLines(4);
            textView3.setEllipsize(TextUtils.TruncateAt.END);
            textView3.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, IosgramSavedTabFragment.this.getResourceProvider()));
            linearLayout.addView(textView3, LayoutHelper.createLinear(-1, -2));
            return new RecyclerListView.Holder(linearLayout);
        }

        public void onBindViewHolder(RecyclerView.ViewHolder viewHolder, int i) {
            String strT;
            String strT2;
            int itemViewType = viewHolder.getItemViewType();
            if (itemViewType == 3) {
                TextView textView = (TextView) viewHolder.itemView;
                if (IosgramSavedTabFragment.this.loading) {
                    strT2 = IosgramConfig.t("Загрузка избранного…", "Loading Saved Messages…");
                } else {
                    strT2 = IosgramConfig.t("Нет записей по выбранному фильтру", "No items match this filter");
                }
                textView.setText(strT2);
                return;
            }
            if (itemViewType != 2) {
                return;
            }
            MessageObject messageObject = (MessageObject) IosgramSavedTabFragment.this.filteredMessages.get(i - 2);
            LinearLayout linearLayout = (LinearLayout) viewHolder.itemView;
            TextView textView2 = (TextView) linearLayout.getChildAt(0);
            TextView textView3 = (TextView) linearLayout.getChildAt(1);
            if (messageObject.isMusic()) {
                strT = "🎵 " + messageObject.getMusicTitle() + " — " + messageObject.getMusicAuthor();
            } else if (messageObject.isVoice()) {
                strT = IosgramConfig.t("🎤 Голосовое сообщение", "🎤 Voice Message");
            } else if (messageObject.isRoundVideo()) {
                strT = IosgramConfig.t("⭕ Видеосообщение", "⭕ Video Message");
            } else if (messageObject.isVideo()) {
                strT = IosgramConfig.t("🎬 Видео", "🎬 Video");
            } else if (messageObject.isPhoto()) {
                strT = IosgramConfig.t("🖼 Фото", "🖼 Photo");
            } else if (messageObject.isDocument()) {
                strT = "📎 " + messageObject.getDocumentName();
            } else {
                strT = "";
            }
            String dateAudio = LocaleController.formatDateAudio(messageObject.messageOwner.date, false);
            if (!TextUtils.isEmpty(strT)) {
                dateAudio = strT + ", " + dateAudio;
            }
            textView2.setText(dateAudio);
            CharSequence charSequence = !TextUtils.isEmpty(messageObject.caption) ? messageObject.caption : messageObject.messageText;
            if (TextUtils.isEmpty(charSequence)) {
                if (TextUtils.isEmpty(strT)) {
                    strT = IosgramConfig.t("Сообщение", "Message");
                }
                charSequence = strT;
            }
            textView3.setText(charSequence);
        }

        private View buildComposerCell() {
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            LinearLayout linearLayout = new LinearLayout(this.context);
            linearLayout.setOrientation(0);
            linearLayout.setGravity(16);
            linearLayout.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(8.0f));
            RecyclerView.LayoutParams layoutParams = new RecyclerView.LayoutParams(-1, -2);
            layoutParams.setMargins(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f));
            linearLayout.setLayoutParams(layoutParams);
            GradientDrawable gradientDrawable = new GradientDrawable();
            gradientDrawable.setCornerRadius(AndroidUtilities.dp(16.0f));
            gradientDrawable.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, IosgramSavedTabFragment.this.getResourceProvider()));
            linearLayout.setBackground(gradientDrawable);
            final EditTextBoldCursor editTextBoldCursor = new EditTextBoldCursor(this.context);
            editTextBoldCursor.setHint(IosgramConfig.t("Быстрая заметка в Избранное…", "Quick note to Saved Messages…"));
            editTextBoldCursor.setHintTextColor(zIsCurrentThemeDark ? 1726737397 : 1715223619);
            editTextBoldCursor.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, IosgramSavedTabFragment.this.getResourceProvider()));
            IosFonts.textViewSetTypeface(editTextBoldCursor, IosFonts.regular());
            IosFonts.textViewSetTextSize(editTextBoldCursor, 1, 15.5f);
            editTextBoldCursor.setSingleLine(true);
            editTextBoldCursor.setImeOptions(4);
            editTextBoldCursor.setBackground((Drawable) null);
            editTextBoldCursor.setCursorColor(IosColors.accent());
            editTextBoldCursor.setCursorSize(AndroidUtilities.dp(19.0f));
            editTextBoldCursor.setCursorWidth(1.5f);
            linearLayout.addView((View) editTextBoldCursor, LayoutHelper.createLinear(0, -2, 1.0f, 0, 0, 8, 0));
            TextView textView = new TextView(this.context);
            textView.setText("↑");
            IosFonts.textViewSetTypeface(textView, IosFonts.bold());
            IosFonts.textViewSetTextSize(textView, 1, 17.0f);
            textView.setTextColor(-1);
            textView.setGravity(17);
            GradientDrawable gradientDrawable2 = new GradientDrawable();
            gradientDrawable2.setCornerRadius(AndroidUtilities.dp(22.0f));
            gradientDrawable2.setColor(IosColors.accent());
            textView.setBackground(gradientDrawable2);
            final Runnable runnable = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    Adapter.this.lambda_buildComposerCell_0(editTextBoldCursor);
                }
            };
            textView.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda3
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    runnable.run();
                }
            });
            editTextBoldCursor.setOnEditorActionListener(new TextView.OnEditorActionListener() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda4
                @Override // android.widget.TextView.OnEditorActionListener
                public final boolean onEditorAction(TextView textView2, int i, KeyEvent keyEvent) {
                    return IosgramSavedTabFragment.Adapter.lambda_buildComposerCell_2(runnable, textView2, i, keyEvent);
                }
            });
            linearLayout.addView(textView, LayoutHelper.createLinear(32, 32));
            return linearLayout;
        }

                public void lambda_buildComposerCell_0(EditTextBoldCursor editTextBoldCursor) {
            String strTrim = editTextBoldCursor.getText() != null ? editTextBoldCursor.getText().toString().trim() : "";
            if (strTrim.isEmpty()) {
                return;
            }
            SendMessagesHelper.getInstance(IosgramSavedTabFragment.this.currentAccount).sendMessage(SendMessagesHelper.SendMessageParams.of(strTrim, IosgramSavedTabFragment.this.getUserConfig().getClientUserId(), (MessageObject) null, (MessageObject) null, (TLGen_WebPage) null, true, (ArrayList) null, (TLRPC.ReplyMarkup) null, (HashMap) null, true, 0, 0, (MessageObject.SendAnimationData) null, false));
            editTextBoldCursor.setText("");
            AndroidUtilities.hideKeyboard(editTextBoldCursor);
            BulletinFactory.of(IosgramSavedTabFragment.this).createSimpleBulletin(R.raw.saved_messages, IosgramConfig.t("Сохранено в Избранное", "Saved")).show();
            final IosgramSavedTabFragment iosgramSavedTabFragment = IosgramSavedTabFragment.this;
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    iosgramSavedTabFragment.loadSavedHistory();
                }
            }, 350L);
        }

        static boolean lambda_buildComposerCell_2(Runnable runnable, TextView textView, int i, KeyEvent keyEvent) {
            if (i != 4) {
                return false;
            }
            runnable.run();
            return true;
        }

        private View buildFilterChipsCell() {
            int i;
            int iAccent;
            HorizontalScrollView horizontalScrollView = new HorizontalScrollView(this.context);
            horizontalScrollView.setHorizontalScrollBarEnabled(false);
            horizontalScrollView.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(8.0f));
            horizontalScrollView.setClipToPadding(false);
            horizontalScrollView.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            LinearLayout linearLayout = new LinearLayout(this.context);
            linearLayout.setOrientation(0);
            String[] strArr = {IosgramConfig.t("Все", "All"), IosgramConfig.t("Медиа", "Media"), IosgramConfig.t("Файлы", "Files"), IosgramConfig.t("Ссылки", "Links"), IosgramConfig.t("Музыка", "Music"), IosgramConfig.t("Голосовые", "Voice")};
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            int i2 = 0;
            while (i2 < 6) {
                boolean z = IosgramSavedTabFragment.this.activeFilter == i2;
                TextView textView = new TextView(this.context);
                textView.setText(strArr[i2]);
                IosFonts.textViewSetTypeface(textView, z ? IosFonts.semibold() : IosFonts.medium());
                IosFonts.textViewSetTextSize(textView, 1, 13.5f);
                textView.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(7.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(7.0f));
                if (z) {
                    i = -1;
                } else {
                    i = zIsCurrentThemeDark ? -1315851 : -12829629;
                }
                textView.setTextColor(i);
                GradientDrawable gradientDrawable = new GradientDrawable();
                gradientDrawable.setCornerRadius(AndroidUtilities.dp(18.0f));
                if (z) {
                    iAccent = IosColors.accent();
                } else {
                    iAccent = zIsCurrentThemeDark ? -13882322 : -1710614;
                }
                gradientDrawable.setColor(iAccent);
                textView.setBackground(gradientDrawable);
                final int i2Final = i2;
                textView.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda1
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        Adapter.this.lambda_buildFilterChipsCell_3(i2Final, view);
                    }
                });
                linearLayout.addView(textView, LayoutHelper.createLinear(-2, -2, 4.0f, GlassRim.LIGHT_TOP, 4.0f, GlassRim.LIGHT_TOP));
                i2++;
            }
            horizontalScrollView.addView(linearLayout);
            return horizontalScrollView;
        }

                public void lambda_buildFilterChipsCell_3(int i, View view) {
            IosgramSavedTabFragment.this.activeFilter = i;
            IosgramSavedTabFragment.this.applyFilters();
        }
    }
}
