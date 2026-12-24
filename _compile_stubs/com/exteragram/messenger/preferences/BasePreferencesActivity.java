package com.exteragram.messenger.preferences;

import android.content.Context;
import android.view.View;
import java.util.ArrayList;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

public abstract class BasePreferencesActivity extends BaseFragment {
    public UniversalRecyclerView listView;

    public BasePreferencesActivity() {}

    public abstract String getTitle();
    public boolean needHideTitle() { return false; }
    public boolean hasHeaderFade() { return true; }
    public int getListTopPadding(int topInset) { return topInset; }
    public View createView(Context context) { return super.createView(context); }
    public abstract void fillItems(ArrayList<UItem> items, UniversalAdapter adapter);
    public abstract void onClick(UItem item, View view, int position, float x, float y);
    public boolean onLongClick(UItem item, View view, int position, float x, float y) { return false; }
    public final void showRestartBulletin() {}
}
