package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import java.lang.reflect.Method;

/**
 * Adds "Onionresh" quick space-switcher item directly into DialogsActivity's overflow menu
 * (right under "Лента" / Feed, as requested).
 */
public final class OnionMenuBridge {

    private OnionMenuBridge() {}

    public static void addEmergencyMenuItem(final Object itemOptions, final Object dialogsFragment) {
        if (itemOptions == null || dialogsFragment == null) return;
        try {
            Context ctx = null;
            try {
                Method getAct = dialogsFragment.getClass().getMethod("getParentActivity");
                Object act = getAct.invoke(dialogsFragment);
                if (act instanceof Context) ctx = (Context) act;
            } catch (Throwable ignored) {
            }
            if (ctx == null) {
                Method getCtx = dialogsFragment.getClass().getMethod("getContext");
                Object c = getCtx.invoke(dialogsFragment);
                if (c instanceof Context) ctx = (Context) c;
            }
            if (ctx == null) return;

            final Context launchCtx = ctx;
            int iconRes = launchCtx.getResources().getIdentifier("msg_secret", "drawable", launchCtx.getPackageName());
            if (iconRes == 0) {
                iconRes = launchCtx.getResources().getIdentifier("msg_shield", "drawable", launchCtx.getPackageName());
            }

            Runnable openOnionresh = () -> {
                try {
                    Intent i = new Intent(launchCtx, OnionEmergencyActivity.class);
                    if (!(launchCtx instanceof Activity)) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    }
                    launchCtx.startActivity(i);
                } catch (Throwable ignored) {
                }
            };

            Method addMethod = itemOptions.getClass().getMethod("add", int.class, CharSequence.class, Runnable.class);
            addMethod.invoke(itemOptions, iconRes, "Onionresh", openOnionresh);
        } catch (Throwable ignored) {
        }
    }

    public static void openOnionPay(final Object settingsFragment) {
        if (settingsFragment == null) return;
        try {
            Context ctx = null;
            try {
                Method getAct = settingsFragment.getClass().getMethod("getParentActivity");
                Object act = getAct.invoke(settingsFragment);
                if (act instanceof Context) ctx = (Context) act;
            } catch (Throwable ignored) {
            }
            if (ctx == null) {
                Method getCtx = settingsFragment.getClass().getMethod("getContext");
                Object c = getCtx.invoke(settingsFragment);
                if (c instanceof Context) ctx = (Context) c;
            }
            if (ctx == null) return;
            Intent i = new Intent(ctx, OnionPayActivity.class);
            if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }
}
