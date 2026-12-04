package org.telegram.ui.iosgram;

import android.content.Context;
import android.view.View;
import java.util.ArrayList;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramMaterialActivity extends UniversalFragment {
    private static final int[] MODES = null;

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem r1, View r2, int r3, float r4, float r5) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramMaterialActivity() {
    }

    static {
        MODES = new int[]{0, 1, 2};
    }

    public static CharSequence title() {
        return IosgramConfig.t("Материал", "Material");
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
        r7.add(UItem.asHeader(IosgramConfig.t("Стекло: нижняя панель, кнопки, плашки", "Glass: Bottom Bar, Buttons, Pills")));
        int r6 = IosgramMaterial.get();
        int[] r9 = MODES;
        int r0 = r9.length;
        int r2 = 0;
    L3:
        if (r2 >= r0) goto L9;
        int r3 = r9[r2];
        UItem r4 = UItem.asRadio(r3 + 100, IosgramMaterial.name(r3));
        if (r3 != r6) goto L7;
        boolean r5 = true;
    L8:
        r7.add(r4.setChecked(r5));
        r2 = r2 + 1;
        goto L3
    L7:
        r5 = false;
        goto L8
    L9:
        StringBuilder r10 = new StringBuilder();
        r10.append(IosgramMaterial.description(r6));
        r10.append("\n\n");
        r10.append(IosgramConfig.t("Плееры, шторки и меню всегда размываются, как контекстное меню, — от этого выбора они не зависят.", "Players, sheets and menus always use the context-menu blur — this choice doesn't affect them."));
        if (IosgramMaterial.glassSupported() == false) goto L12;
        String r11 = "";
    L13:
        r10.append(r11);
        r7.add(UItem.asShadow(r10.toString()));
        return;
    L12:
        r11 = "\n" + IosgramConfig.t("Жидкое стекло доступно на Android 13 и новее.", "Liquid Glass needs Android 13 or newer.");
        goto L13
    }

    protected void onClick(UItem r1, View r2, int r3, float r4, float r5) {
        int r6 = r1.id - 100;
        if (r6 >= 0) goto L5;
        return;
    L5:
        if (r6 <= 2) goto L7;
        return;
    L7:
        if (r6 != IosgramMaterial.get()) goto L9;
        return;
    L9:
        if (r6 == 1) goto L11;
    L12:
        IosgramMaterial.set(r6);
        if (getParentLayout() == null) goto L16;
        getParentLayout().rebuildAllFragmentViews(false, false);
    L16:
        if (this.listView != null) goto L18;
        return;
    L18:
        if (this.listView.adapter == null) goto L26;
        this.listView.adapter.update(true);
        return;
    L26:
        return;
    L11:
        if (IosgramMaterial.glassSupported() == true) goto L12;
    }
}
