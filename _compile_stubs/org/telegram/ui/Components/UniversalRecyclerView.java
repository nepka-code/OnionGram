package org.telegram.ui.Components;

import android.content.Context;
import android.view.ViewGroup;

public class UniversalRecyclerView extends ViewGroup {
    public final UniversalAdapter adapter = null;

    public UniversalRecyclerView(Context context) {
        super(context);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {}
}
