package org.telegram.ui.ActionBar;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import org.telegram.messenger.MessagesController;

public class BaseFragment {
    public View fragmentView;
    protected int currentAccount;

    public BaseFragment() {}
    public View createView(Context context) { return null; }
    public Activity getParentActivity() { return null; }
    public Context getContext() { return null; }
    public MessagesController getMessagesController() { return null; }
    public int getThemedColor(int key) { return 0; }
    public boolean presentFragment(BaseFragment fragment) { return false; }
    public void finishFragment() {}
    public void onResume() {}
    public void onPause() {}
    public void onFragmentDestroy() {}
}
