package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * #83 X14: «Статистика сообщений» in «Данные и память» — whether the history downloaded for the chat statistics is kept
 * on the device (so the next opening only loads new messages), how much it takes and a button to delete it.
 */
public class IosgramStatsStorageActivity extends UniversalFragment {

    private static final int ID_KEEP = 1;
    private static final int ID_DELETE = 2;

    public static String title() {
        return t("Статистика сообщений", "Message Statistics");
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        return fragmentView;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return title();
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final long[] total = IosgramDialogStats.archivesTotal();
        items.add(UItem.asHeader(t("История для статистики", "History for Statistics")));
        final UItem keep = UItem.asCheck(ID_KEEP, t("Сохранять загруженную историю", "Keep Downloaded History")).setChecked(IosgramDialogStats.keepHistory());
        keep.iconResId = R.drawable.ios_item_list_icons_stats;
        items.add(keep);
        items.add(UItem.asShadow(t("Telegram хранит на устройстве только последние сообщения чата, поэтому статистика каждый раз начиналась с «51». Когда сохранение включено, загруженная с сервера переписка остаётся на устройстве: в следующий раз статистика откроется сразу, а догружаться будут только новые сообщения. Данные никуда не отправляются.",
            "Telegram keeps only the latest messages of a chat on the device, so the statistics always started from «51». With this on, the history downloaded from the server stays on the device: next time the statistics open at once and only new messages are loaded. Nothing leaves the device.")));

        items.add(UItem.asHeader(t("Занято", "Used")));
        items.add(UItem.asButton(0, R.drawable.ios_item_list_icons_data, t("Сохранённые чаты", "Saved Chats"),
            total[0] + " · " + AndroidUtilities.formatFileSize(total[1])));
        if (total[0] > 0) {
            items.add(UItem.asButton(ID_DELETE, R.drawable.ios_item_list_icons_delete, t("Удалить всю сохранённую историю", "Delete All Saved History")).red());
        }
        items.add(UItem.asShadow(t("Историю отдельного чата можно удалить на экране его статистики.", "The history of a single chat can be deleted on its statistics screen.")));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_KEEP) {
            final boolean v = !IosgramDialogStats.keepHistory();
            IosgramDialogStats.setKeepHistory(v);
            listView.adapter.update(true);
        } else if (item.id == ID_DELETE) {
            IosgramDialogStats.deleteAllArchives();
            listView.adapter.update(true);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, t("Сохранённая история удалена", "Saved history deleted")).show();
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
