package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.Cells.EditTextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;

/**
 * Pure iOS 26 Inset Grouped screen for configuring Music Search Sources (@bots & channels),
 * catalog album lookup, and music cover/lyrics proxy privacy.
 */
public class IosgramMusicSourcesActivity extends UniversalFragment {

    private static final int ID_INPUT = 1;
    private static final int ID_ADD = 2;
    private static final int ID_ALBUM_CATALOG = 3;
    private static final int ID_STRICT_PROXY_HTTP = 4;
    private static final int ID_SOURCE_BASE = 1_000;

    private final Runnable onChanged;
    private EditTextCell inputCell;

    public IosgramMusicSourcesActivity() {
        this(null);
    }

    public IosgramMusicSourcesActivity(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    public static String title() {
        return t("Источники музыки", "Music Sources");
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return title();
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
    public View createView(Context context) {
        setHasOwnBackground(true);
        inputCell = new EditTextCell(context, t("@username или ссылка t.me/…", "@username or t.me/… link"), false, false, -1, getResourceProvider());
        inputCell.editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        inputCell.editText.setImeOptions(EditorInfo.IME_ACTION_DONE);
        inputCell.editText.setTypeface(IosFonts.regular());
        inputCell.setDivider(true);
        inputCell.editText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitInput();
                return true;
            }
            return false;
        });

        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        return fragmentView;
    }

    private static UItem icon(UItem item, int resId) {
        item.iconResId = resId;
        return item;
    }

    private void submitInput() {
        if (inputCell == null || inputCell.editText.getText() == null) return;
        final String raw = inputCell.editText.getText().toString().trim();
        if (raw.isEmpty()) return;
        if (IosgramMusicBots.addSource(raw)) {
            inputCell.editText.setText("");
            AndroidUtilities.hideKeyboard(inputCell.editText);
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        } else {
            BulletinFactory.of(this).createErrorBulletin(
                t("Укажите корректный @username", "Enter a valid @username")).show();
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(t("Добавить источник", "Add Source")));
        if (inputCell != null) {
            items.add(UItem.asCustom(ID_INPUT, inputCell));
        }
        items.add(UItem.asButton(ID_ADD, R.drawable.ios_item_list_icons_add,
            t("Добавить бота или канал", "Add Music Bot or Channel")).accent());
        items.add(UItem.asShadow(t(
            "Укажите @username музыкального бота-парсера (например, @vkmusic_bot, @ymusicbot, @spotdlbot) или канала с аудиозаписями.",
            "Enter @username of a music parser bot (e.g. @vkmusic_bot, @ymusicbot, @spotdlbot) or a music channel.")));

        final ArrayList<IosgramMusicBots.Source> sources = IosgramMusicBots.getSources();
        items.add(UItem.asHeader(t("Подключённые источники", "Connected Sources")));
        if (sources.isEmpty()) {
            items.add(UItem.asShadow(t(
                "Свои боты пока не добавлены. После добавления они будут опрашиваться параллельно при поиске в «Моей музыке».",
                "No custom bots added yet. Once added, they are queried in parallel when searching in My Music.")));
        } else {
            for (int i = 0; i < sources.size(); i++) {
                final IosgramMusicBots.Source s = sources.get(i);
                final String title = s.label != null && !s.label.isEmpty() ? s.label : "@" + s.username;
                items.add(icon(UItem.asCheck(ID_SOURCE_BASE + i, title), R.drawable.ios_item_list_icons_bot)
                    .setChecked(s.enabled));
            }
            items.add(UItem.asShadow(t(
                "Нажмите, чтобы включить или выключить источник. Удерживайте строку для удаления. Поиск отправляет запрос включённым ботам.",
                "Tap to toggle a source on or off. Touch and hold a row to remove it. Search text is sent to enabled bots.")));
        }

        items.add(UItem.asHeader(t("Каталог и обложки", "Catalog & Artwork")));
        items.add(icon(UItem.asCheck(ID_ALBUM_CATALOG,
            t("Искать альбомы наряду с песнями", "Search Albums Alongside Songs")),
            R.drawable.ios_item_list_icons_folder)
            .setChecked(IosgramMusicBots.catalogAlbumSearchEnabled()));
        items.add(icon(UItem.asCheck(ID_STRICT_PROXY_HTTP,
            t("Разрешить прямые запросы при MTProto-прокси", "Allow direct lookups with an MTProto proxy")),
            R.drawable.ios_item_list_icons_photo)
            .setChecked(!IosgramConfig.strictNoDirectHttpUnderMtproto()));
        items.add(UItem.asShadow(t(
            "По умолчанию выключено: при одном только MTProto-прокси обложки и тексты могут раскрыть внешнему серверу IP-адрес. Включайте только если осознанно согласны на прямое соединение.",
            "Off by default: with an MTProto-only proxy, artwork and lyrics lookups can reveal your IP address to the external server. Enable only if you accept direct connections.")));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        if (item.id == ID_ADD) {
            submitInput();
            return;
        }
        if (item.id == ID_ALBUM_CATALOG) {
            final boolean next = !IosgramMusicBots.catalogAlbumSearchEnabled();
            IosgramMusicBots.setCatalogAlbumSearchEnabled(next);
            if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            return;
        }
        if (item.id == ID_STRICT_PROXY_HTTP) {
            final boolean strictNext = !IosgramConfig.strictNoDirectHttpUnderMtproto();
            IosgramConfig.setStrictNoDirectHttpUnderMtproto(strictNext);
            if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(!strictNext);
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            return;
        }
        if (item.id >= ID_SOURCE_BASE) {
            final ArrayList<IosgramMusicBots.Source> sources = IosgramMusicBots.getSources();
            final int idx = item.id - ID_SOURCE_BASE;
            if (idx >= 0 && idx < sources.size()) {
                final IosgramMusicBots.Source s = sources.get(idx);
                s.enabled = !s.enabled;
                IosgramMusicBots.saveSources(sources);
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(s.enabled);
                if (onChanged != null) onChanged.run();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        if (item != null && item.id >= ID_SOURCE_BASE) {
            final ArrayList<IosgramMusicBots.Source> sources = IosgramMusicBots.getSources();
            final int idx = item.id - ID_SOURCE_BASE;
            if (idx >= 0 && idx < sources.size()) {
                final String uname = sources.get(idx).username;
                ItemOptions.makeOptions(this, view)
                    .add(R.drawable.msg_delete, t("Удалить @" + uname, "Remove @" + uname), true, () -> {
                        final ArrayList<IosgramMusicBots.Source> cur = IosgramMusicBots.getSources();
                        if (idx < cur.size()) {
                            cur.remove(idx);
                            IosgramMusicBots.saveSources(cur);
                            if (onChanged != null) onChanged.run();
                            if (listView != null && listView.adapter != null) {
                                listView.adapter.update(true);
                            }
                        }
                    })
                    .setGravity(Gravity.RIGHT)
                    .show();
                return true;
            }
        }
        return false;
    }
}
