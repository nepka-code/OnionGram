package org.telegram.ui.Components;

import android.view.View;

public class UItem {
    public int id;
    public View view;
    public boolean checked;
    public CharSequence text;
    public CharSequence subtext;
    public Object object;

    public static UItem asHeader(CharSequence text) { return null; }
    public static UItem asShadow() { return null; }
    public static UItem asShadow(CharSequence text) { return null; }
    public static UItem asCustom(View view) { return null; }
    public static UItem asCustom(int id, View view) { return null; }
    public static UItem asCustomShadow(View view, int id) { return null; }
    public static UItem asButton(int id, CharSequence text) { return null; }
    public static UItem asButton(int id, int iconResId, CharSequence text) { return null; }
    public static UItem asButton(int id, CharSequence text, CharSequence value) { return null; }
    public static UItem asButton(int id, int iconResId, CharSequence text, CharSequence value) { return null; }
    public static UItem asButtonWithSubtext(int id, int iconResId, CharSequence text, CharSequence subtext, int height, int margin) { return null; }
    public static UItem asCheck(int id, CharSequence text) { return null; }
    public static UItem asCheck(int id, CharSequence text, CharSequence subtext, boolean animated) { return null; }

    public UItem setChecked(boolean checked) { return this; }
    public UItem setEnabled(boolean enabled) { return this; }
    public UItem setIcon(int iconResId) { return this; }
    public UItem accent() { return this; }
    public UItem red() { return this; }
}
