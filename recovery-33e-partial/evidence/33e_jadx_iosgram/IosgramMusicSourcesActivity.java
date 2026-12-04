package org.telegram.ui.iosgram;

import android.content.Context;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;
import java.util.ArrayList;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$drawable;
import org.telegram.ui.Cells.EditTextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramMusicSourcesActivity extends UniversalFragment {
    private static final int ID_ADD = 2;
    private static final int ID_ALBUM_CATALOG = 3;
    private static final int ID_INPUT = 1;
    private static final int ID_SOURCE_BASE = 1000;
    private static final int ID_STRICT_PROXY_HTTP = 4;
    private EditTextCell inputCell;
    private final Runnable onChanged;

    public static /* synthetic */ void $r8$lambda$3FNKD5usWpDdLF6DEVIjW888z6s(IosgramMusicSourcesActivity r0, int r1) {
        r0.lambda$onLongClick$1(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$A5-nAPkOAv2MtJrB-k35eiqF6ts, reason: not valid java name */
    public static /* synthetic */ boolean m3825$r8$lambda$A5nAPkOAv2MtJrBk35eiqF6ts(IosgramMusicSourcesActivity r0, TextView r1, int r2, KeyEvent r3) {
        return r0.lambda$createView$0(r1, r2, r3);
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramMusicSourcesActivity() {
        this(null);
    }

    public IosgramMusicSourcesActivity(Runnable r1) {
        this.onChanged = r1;
    }

    public static String title() {
        return IosgramConfig.t("Источники музыки", "Music Sources");
    }

    protected CharSequence getTitle() {
        return title();
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public View createView(Context r9) {
        setHasOwnBackground(true);
        EditTextCell r1 = new EditTextCell(r9, IosgramConfig.t("@username или ссылка t.me/…", "@username or t.me/… link"), false, false, -1, getResourceProvider());
        this.inputCell = r1;
        r1.editText.setInputType(524289);
        this.inputCell.editText.setImeOptions(6);
        IosFonts.textViewSetTypeface(this.inputCell.editText, IosFonts.regular());
        this.inputCell.setDivider(true);
        this.inputCell.editText.setOnEditorActionListener(new IosgramMusicSourcesActivity$$ExternalSyntheticLambda1(this));
        this.fragmentView = super.createView(r9);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        return this.fragmentView;
    }

    private /* synthetic */ boolean lambda$createView$0(TextView r1, int r2, KeyEvent r3) {
        if (r2 != 6) goto L6;
        submitInput();
        return true;
    L6:
        return false;
    }

    private static UItem icon(UItem r0, int r1) {
        r0.iconResId = r1;
        return r0;
    }

    private void submitInput() {
        EditTextCell r0 = this.inputCell;
        if (r0 != null) goto L5;
        return;
    L5:
        if (r0.editText.getText() == null) goto L22;
        String r1 = this.inputCell.editText.getText().toString().trim();
        if (r1.isEmpty() == false) goto L9;
        return;
    L9:
        if (IosgramMusicBots.addSource(r1) == false) goto L19;
        this.inputCell.editText.setText("");
        AndroidUtilities.hideKeyboard(this.inputCell.editText);
        Runnable r2 = this.onChanged;
        if (r2 == null) goto L14;
        r2.run();
    L14:
        if (this.listView != null) goto L16;
        return;
    L16:
        if (this.listView.adapter == null) goto L25;
        this.listView.adapter.update(true);
        return;
    L25:
        return;
    L19:
        BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Укажите корректный @username", "Enter a valid @username")).show();
        return;
    }

    protected void fillItems(ArrayList<UItem> r6, UniversalAdapter r7) {
        r6.add(UItem.asHeader(IosgramConfig.t("Добавить источник", "Add Source")));
        EditTextCell r5 = this.inputCell;
        if (r5 == null) goto L5;
        r6.add(UItem.asCustom(1, r5));
    L5:
        r6.add(UItem.asButton(2, R$drawable.ios_item_list_icons_add, IosgramConfig.t("Добавить бота или канал", "Add Music Bot or Channel")).accent());
        r6.add(UItem.asShadow(IosgramConfig.t("Укажите @username музыкального бота-парсера (например, @vkmusic_bot, @ymusicbot) или канала с аудиозаписями.", "Enter @username of a music parser bot (e.g. @vkmusic_bot, @ymusicbot) or a music channel.")));
        ArrayList<IosgramMusicBots.Source> r8 = IosgramMusicBots.getSources();
        r6.add(UItem.asHeader(IosgramConfig.t("Подключённые источники", "Connected Sources")));
        if (r8.isEmpty() == false) goto L8;
        r6.add(UItem.asShadow(IosgramConfig.t("Свои боты пока не добавлены. После добавления они будут опрашиваться параллельно при поиске в «Моей музыке».", "No custom bots added yet. Once added, they are queried in parallel when searching in My Music.")));
    L13:
        r6.add(UItem.asHeader(IosgramConfig.t("Каталог и обложки", "Catalog & Artwork")));
        r6.add(icon(UItem.asCheck(3, IosgramConfig.t("Искать альбомы наряду с песнями", "Search Albums Alongside Songs")), R$drawable.ios_item_list_icons_folder).setChecked(IosgramMusicBots.catalogAlbumSearchEnabled()));
        r6.add(icon(UItem.asCheck(4, IosgramConfig.t("Обложки и тексты при прокси", "Artwork & Lyrics Over Proxy")), R$drawable.ios_item_list_icons_photo).setChecked(!IosgramConfig.strictNoDirectHttpUnderMtproto()));
        r6.add(UItem.asShadow(IosgramConfig.t("Если выключить «Обложки и тексты при прокси», при активном MTProto-прокси внешние запросы обложек (iTunes) и текстов песен (LRCLIB) не отправляются в обход Telegram.", "When «Artwork & Lyrics Over Proxy» is off and an MTProto proxy is active, external cover art (iTunes) and lyrics (LRCLIB) lookups are blocked so nothing bypasses Telegram.")));
        return;
    L8:
        int r0 = 0;
    L10:
        if (r0 >= r8.size()) goto L12;
        IosgramMusicBots.Source r1 = r8.get(r0);
        r6.add(icon(UItem.asCheck(r0 + 1000, "@" + r1.username), R$drawable.ios_item_list_icons_bot).setChecked(r1.enabled));
        r0 = r0 + 1;
        goto L10
    L12:
        r6.add(UItem.asShadow(IosgramConfig.t("Нажмите, чтобы включить или выключить источник. Удерживайте строку для удаления.", "Tap to toggle a source on or off. Touch and hold a row to remove it.")));
        goto L13
    }

    protected void onClick(UItem r1, View r2, int r3, float r4, float r5) {
        if (r1 != null) goto L4;
        return;
    L4:
        if (r1.id != 2) goto L8;
        submitInput();
        return;
    L8:
        if (r1.id != 3) goto L22;
        boolean r6 = !IosgramMusicBots.catalogAlbumSearchEnabled();
        IosgramMusicBots.setCatalogAlbumSearchEnabled(r6);
        if ((r2 instanceof TextCheckCell) == false) goto L12;
        ((TextCheckCell) r2).setChecked(r6);
    L12:
        Runnable r7 = this.onChanged;
        if (r7 == null) goto L16;
        r7.run();
    L16:
        if (this.listView != null) goto L18;
        return;
    L18:
        if (this.listView.adapter == null) goto L52;
        this.listView.adapter.update(true);
        return;
    L52:
        return;
    L22:
        if (r1.id != 4) goto L33;
        boolean r8 = IosgramConfig.strictNoDirectHttpUnderMtproto();
        IosgramConfig.setStrictNoDirectHttpUnderMtproto(!r8);
        if ((r2 instanceof TextCheckCell) == false) goto L27;
        ((TextCheckCell) r2).setChecked(r8);
    L27:
        if (this.listView != null) goto L29;
        return;
    L29:
        if (this.listView.adapter == null) goto L54;
        this.listView.adapter.update(true);
        return;
    L54:
        return;
    L33:
        if (r1.id < 1000) goto L55;
        ArrayList<IosgramMusicBots.Source> r9 = IosgramMusicBots.getSources();
        int r10 = r1.id - 1000;
        if (r10 >= 0) goto L37;
        return;
    L37:
        if (r10 >= r9.size()) goto L57;
        IosgramMusicBots.Source r11 = r9.get(r10);
        r11.enabled = !r11.enabled;
        IosgramMusicBots.saveSources(r9);
        if ((r2 instanceof TextCheckCell) == false) goto L41;
        ((TextCheckCell) r2).setChecked(r11.enabled);
    L41:
        Runnable r12 = this.onChanged;
        if (r12 == null) goto L45;
        r12.run();
    L45:
        if (this.listView != null) goto L47;
        return;
    L47:
        if (this.listView.adapter == null) goto L59;
        this.listView.adapter.update(true);
        return;
    L59:
        return;
    L57:
        return;
    }

    protected boolean onLongClick(UItem r3, View r4, int r5, float r6, float r7) {
        if (r3 != null) goto L4;
        return false;
    L4:
        if (r3.id < 1000) goto L13;
        ArrayList<IosgramMusicBots.Source> r8 = IosgramMusicBots.getSources();
        final int r9 = r3.id - 1000;
        if (r9 >= 0) goto L8;
        return false;
    L8:
        if (r9 >= r8.size()) goto L15;
        String r10 = r8.get(r9).username;
        ItemOptions.makeOptions(this, r4).add(R$drawable.msg_delete, IosgramConfig.t("Удалить @" + r10, "Remove @" + r10), true, new IosgramMusicSourcesActivity$$ExternalSyntheticLambda0(this, r9)).setGravity(5).show();
        return true;
    L15:
        return false;
    L13:
        return false;
    }

    private /* synthetic */ void lambda$onLongClick$1(int r3) {
        ArrayList<IosgramMusicBots.Source> r0 = IosgramMusicBots.getSources();
        if (r3 >= r0.size()) goto L13;
        r0.remove(r3);
        IosgramMusicBots.saveSources(r0);
        Runnable r4 = this.onChanged;
        if (r4 == null) goto L8;
        r4.run();
    L8:
        if (this.listView != null) goto L10;
        return;
    L10:
        if (this.listView.adapter == null) goto L15;
        this.listView.adapter.update(true);
        return;
    L15:
        return;
    }
}
