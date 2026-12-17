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
    private static final int ID_WRAPPED_AUTO = 3;
    private static final int ID_WRAPPED_DELETE = 4;
    private static final int ID_WRAPPED_CLEAR_MEDIA = 5;
    private static final int ID_WRAPPED_DELETE_AI = 6;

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
            total[0] + ", " + AndroidUtilities.formatFileSize(total[1])));
        if (total[0] > 0) {
            items.add(UItem.asButton(ID_DELETE, R.drawable.ios_item_list_icons_delete, t("Удалить всю сохранённую историю", "Delete All Saved History")).red());
        }
        items.add(UItem.asShadow(t("Историю отдельного чата можно удалить на экране его статистики.", "The history of a single chat can be deleted on its statistics screen.")));

        final IosgramWrappedStore ws = IosgramWrappedStore.getInstance(currentAccount);
        final long wBytes = ws.getStorageSizeBytes();
        final int wDays = ws.getTotalTrackedDays();
        final int wMsgs = ws.getTotalTrackedMessages();
        items.add(UItem.asHeader(t("Статистика для итогов года", "Year in Review Statistics")));
        final UItem wAuto = UItem.asCheck(ID_WRAPPED_AUTO, t("Ежедневный фоновый сбор", "Automatic Daily Collection"))
            .setChecked(IosgramWrappedStore.isAutoDailySyncEnabled());
        wAuto.iconResId = R.drawable.ios_item_list_icons_clock;
        items.add(wAuto);
        final String wInfo = wDays > 0
            ? (wDays + t(" дн., ", " d, ") + wMsgs + t(" сообщ., ", " msgs, ") + AndroidUtilities.formatFileSize(wBytes))
            : AndroidUtilities.formatFileSize(wBytes);
        final long mediaBytes = IosgramWrappedImageResolver.cacheSizeBytes() + IosgramWrappedArtLoader.cacheSizeBytes();
        items.add(UItem.asButton(0, R.drawable.ios_item_list_icons_data, t("Защищённая база", "Protected Database"), wInfo));
        items.add(UItem.asButton(ID_WRAPPED_CLEAR_MEDIA, R.drawable.ios_item_list_icons_delete,
            t("Очистить кэш картинок итогов", "Clear Wrapped Image Cache"),
            AndroidUtilities.formatFileSize(mediaBytes)));
        items.add(UItem.asButton(ID_WRAPPED_DELETE_AI, R.drawable.ios_item_list_icons_delete,
            t("Удалить ИИ-итоги (оставить статистику)", "Delete AI Recap (Keep Stats)")));
        items.add(UItem.asButton(ID_WRAPPED_DELETE, R.drawable.ios_item_list_icons_delete,
            t("Стереть статистику для итогов года", "Erase Year in Review Data")).red());
        items.add(UItem.asShadow(t("Обычная очистка кэша Telegram не удаляет ежедневную базу для Итогов года. Стереть её можно только кнопкой выше или в разделе «Функции iOSgram».",
            "Regular Telegram cache clearing never removes the daily database used for Year in Review. You can erase it only using the button above or in iOSgram Features.")));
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
        } else if (item.id == ID_WRAPPED_AUTO) {
            final boolean next = !IosgramWrappedStore.isAutoDailySyncEnabled();
            IosgramWrappedStore.setAutoDailySyncEnabled(next);
            if (next) {
                IosgramWrappedStore.scheduleDeferredAutoSync(1500L);
            }
            listView.adapter.update(true);
        } else if (item.id == ID_WRAPPED_CLEAR_MEDIA) {
            IosgramWrappedImageResolver.clearAll();
            IosgramWrappedArtLoader.clearCache();
            IosgramWrappedV3Store.getInstance(currentAccount).clearImageQueryCache();
            listView.adapter.update(true);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, t("Кэш картинок очищен", "Image cache cleared")).show();
        } else if (item.id == ID_WRAPPED_DELETE_AI) {
            IosgramWrappedV3Store.getInstance(currentAccount).deleteAiOnly(0);
            IosgramWrappedLlm.clearTldrCache();
            listView.adapter.update(true);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, t("Сохранённые ИИ-итоги удалены", "Saved AI recaps deleted")).show();
        } else if (item.id == ID_WRAPPED_DELETE) {
            if (getParentActivity() != null) {
                IosgramWrappedSheet.showDeleteDialog(getParentActivity(), currentAccount, () -> {
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                });
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
