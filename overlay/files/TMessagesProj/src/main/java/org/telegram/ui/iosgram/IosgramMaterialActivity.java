package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.view.View;

import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** #71 L4: «iOS UI → Материал» — the look of players, sheets and menus: blur / liquid glass / solid. */
public class IosgramMaterialActivity extends UniversalFragment {

    private static final int[] MODES = {IosgramMaterial.BLUR, IosgramMaterial.GLASS, IosgramMaterial.SOLID};

    public static CharSequence title() {
        return t("Материал", "Material");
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
        items.add(UItem.asHeader(t("Стекло: нижняя панель, кнопки, плашки", "Glass: Bottom Bar, Buttons, Pills")));
        final int current = IosgramMaterial.get();
        for (int m : MODES) {
            items.add(UItem.asRadio(100 + m, IosgramMaterial.name(m)).setChecked(m == current));
        }
        items.add(UItem.asShadow(IosgramMaterial.description(current) + "\n\n"
            + t("Поверхности по стандарту iOS 13.5: верхняя шапка — плавное прогрессивное размытие при скролле; нижняя панель — Liquid Glass; алерты, меню, action sheets и уведомления — матовое размытие; обычные шторки — сплошной фон (38 pt). Мини-плеер и экран «Сейчас играет» всегда сохраняют матовое размытие, как у контекстного меню.",
                "iOS 13.5 surface rules: top headers use progressive scroll-edge blur; tab bar uses Liquid Glass; alerts, menus, action sheets and bulletins use frosted blur; standard modal sheets are solid (38 pt). Mini player and Now Playing always keep context-menu frosted blur.")
            + (IosgramMaterial.glassSupported() ? "" : "\n" + t("Жидкое стекло доступно на Android 13 и новее.", "Liquid Glass needs Android 13 or newer."))));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        final int m = item.id - 100;
        if (m < IosgramMaterial.BLUR || m > IosgramMaterial.SOLID || m == IosgramMaterial.get()) return;
        if (m == IosgramMaterial.GLASS && !IosgramMaterial.glassSupported()) return;
        IosgramMaterial.set(m);
        if (getParentLayout() != null) getParentLayout().rebuildAllFragmentViews(false, false);
        if (listView != null && listView.adapter != null) listView.adapter.update(true);
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
