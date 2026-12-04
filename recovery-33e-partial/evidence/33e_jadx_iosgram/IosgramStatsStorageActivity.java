package org.telegram.ui.iosgram;

import android.content.Context;
import android.view.View;
import java.util.ArrayList;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramStatsStorageActivity extends UniversalFragment {
    private static final int ID_DELETE = 2;
    private static final int ID_KEEP = 1;

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem r1, View r2, int r3, float r4, float r5) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramStatsStorageActivity() {
    }

    public static String title() {
        return IosgramConfig.t("Статистика сообщений", "Message Statistics");
    }

    public View createView(Context r2) {
        setHasOwnBackground(true);
        this.fragmentView = super.createView(r2);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        return this.fragmentView;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    protected CharSequence getTitle() {
        return title();
    }

    protected void fillItems(ArrayList<UItem> r7, UniversalAdapter r8) {
        long[] r6 = IosgramDialogStats.archivesTotal();
        r7.add(UItem.asHeader(IosgramConfig.t("История для статистики", "History for Statistics")));
        UItem r9 = UItem.asCheck(1, IosgramConfig.t("Сохранять загруженную историю", "Keep Downloaded History")).setChecked(IosgramDialogStats.keepHistory());
        r9.iconResId = R$drawable.ios_item_list_icons_stats;
        r7.add(r9);
        r7.add(UItem.asShadow(IosgramConfig.t("Telegram хранит на устройстве только последние сообщения чата, поэтому статистика каждый раз начиналась с «51». Когда сохранение включено, загруженная с сервера переписка остаётся на устройстве: в следующий раз статистика откроется сразу, а догружаться будут только новые сообщения. Данные никуда не отправляются.", "Telegram keeps only the latest messages of a chat on the device, so the statistics always started from «51». With this on, the history downloaded from the server stays on the device: next time the statistics open at once and only new messages are loaded. Nothing leaves the device.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Занято", "Used")));
        r7.add(UItem.asButton(0, R$drawable.ios_item_list_icons_data, IosgramConfig.t("Сохранённые чаты", "Saved Chats"), r6[0] + " (" + AndroidUtilities.formatFileSize(r6[1]) + ")"));
        if (r6[0] <= 0) goto L5;
        r7.add(UItem.asButton(2, R$drawable.ios_item_list_icons_delete, IosgramConfig.t("Удалить всю сохранённую историю", "Delete All Saved History")).red());
    L5:
        r7.add(UItem.asShadow(IosgramConfig.t("Историю отдельного чата можно удалить на экране его статистики.", "The history of a single chat can be deleted on its statistics screen.")));
    }

    protected void onClick(UItem r1, View r2, int r3, float r4, float r5) {
        if (r1.id != 1) goto L7;
        IosgramDialogStats.setKeepHistory(!IosgramDialogStats.keepHistory());
        this.listView.adapter.update(true);
        return;
    L7:
        if (r1.id != 2) goto L10;
        IosgramDialogStats.deleteAllArchives();
        this.listView.adapter.update(true);
        BulletinFactory.of(this).createSimpleBulletin(R$raw.ic_delete, IosgramConfig.t("Сохранённая история удалена", "Saved history deleted")).show();
        return;
    }
}
