package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;
import com.oniongram.OnionConfig;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Entry point called from org.telegram.ui.ProfileActivity$7.onItemClick
 * to open OnionDossierActivity for the currently viewed Telegram profile.
 */
public final class OnionDossierLauncher {

    private OnionDossierLauncher() {}

    public static void open(Object profileFragment) {
        if (profileFragment == null) return;
        try {
            Class<?> fragClass = profileFragment.getClass();
            Method getParentActivity = fragClass.getMethod("getParentActivity");
            Object actObj = getParentActivity.invoke(profileFragment);
            if (!(actObj instanceof Context)) {
                return;
            }
            Context ctx = (Context) actObj;

            if (!OnionConfig.getInstance(ctx).isFunstatEnabled()) {
                Toast.makeText(ctx, "Интеграция FunStat OSINT отключена в настройках onionGram", Toast.LENGTH_SHORT).show();
                return;
            }

            long userId = readLongField(fragClass, profileFragment, "userId");
            long chatId = readLongField(fragClass, profileFragment, "chatId");

            String username = "";
            String displayName = "";

            if (userId != 0) {
                try {
                    Method getMsgCtrl = fragClass.getMethod("getMessagesController");
                    Object msgCtrl = getMsgCtrl.invoke(profileFragment);
                    if (msgCtrl != null) {
                        Method getUser = msgCtrl.getClass().getMethod("getUser", Long.class);
                        Object tlUser = getUser.invoke(msgCtrl, Long.valueOf(userId));
                        if (tlUser != null) {
                            String fn = readStringField(tlUser, "first_name");
                            String ln = readStringField(tlUser, "last_name");
                            displayName = (fn + " " + ln).trim();
                            username = readStringField(tlUser, "username");
                            if (username.isEmpty()) {
                                try {
                                    Class<?> uoClass = Class.forName("org.telegram.messenger.UserObject");
                                    Class<?> tlUserClass = Class.forName("org.telegram.tgnet.TLRPC$User");
                                    Method getPub = uoClass.getMethod("getPublicUsername", tlUserClass);
                                    Object pub = getPub.invoke(null, tlUser);
                                    if (pub instanceof String) {
                                        username = (String) pub;
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }

            Intent intent = new Intent(ctx, OnionDossierActivity.class);
            if (userId != 0) {
                intent.putExtra(OnionDossierActivity.EXTRA_USER_ID, userId);
            } else if (chatId != 0) {
                intent.putExtra(OnionDossierActivity.EXTRA_CHAT_ID, chatId);
            }
            if (!username.isEmpty()) {
                intent.putExtra(OnionDossierActivity.EXTRA_USERNAME, username);
            }
            if (!displayName.isEmpty()) {
                intent.putExtra(OnionDossierActivity.EXTRA_DISPLAY_NAME, displayName);
            }
            if (!(ctx instanceof Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            ctx.startActivity(intent);
        } catch (Throwable t) {
            try {
                // Fallback: if profileFragment itself was passed as a Context
                if (profileFragment instanceof Context) {
                    Context ctx = (Context) profileFragment;
                    Intent intent = new Intent(ctx, OnionDossierActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(intent);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static long readLongField(Class<?> cls, Object target, String fieldName) {
        Class<?> cur = cls;
        while (cur != null && cur != Object.class) {
            try {
                Field f = cur.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.getLong(target);
            } catch (NoSuchFieldException ignored) {
                cur = cur.getSuperclass();
            } catch (Throwable ignored) {
                return 0L;
            }
        }
        return 0L;
    }

    private static String readStringField(Object target, String fieldName) {
        if (target == null) return "";
        Class<?> cur = target.getClass();
        while (cur != null && cur != Object.class) {
            try {
                Field f = cur.getDeclaredField(fieldName);
                f.setAccessible(true);
                Object v = f.get(target);
                return v instanceof String ? ((String) v).trim() : "";
            } catch (NoSuchFieldException ignored) {
                cur = cur.getSuperclass();
            } catch (Throwable ignored) {
                return "";
            }
        }
        return "";
    }
}
