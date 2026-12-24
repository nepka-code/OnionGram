package com.oniongram;

import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Applies OnionGram customization to the WHOLE Telegram client (not only OnionGram screens)
 * by talking to org.telegram.ui.ActionBar.Theme through reflection:
 *  - day / dark / AMOLED base theme
 *  - accent color override for buttons, switches, links, counters, headers
 * Every call is wrapped in try/catch: a missing field never crashes the app.
 */
public final class AppThemeBridge {

    private static final String THEME_CLASS = "org.telegram.ui.ActionBar.Theme";
    private static final String NC_CLASS = "org.telegram.messenger.NotificationCenter";

    private static final String[] ACCENT_KEYS = {
            "key_chats_actionBackground",
            "key_chats_actionPressedBackground",
            "key_chats_unreadCounter",
            "key_chats_unreadCounterMuted",
            "key_windowBackgroundWhiteBlueHeader",
            "key_windowBackgroundWhiteBlueText",
            "key_windowBackgroundWhiteBlueText2",
            "key_windowBackgroundWhiteBlueText3",
            "key_windowBackgroundWhiteBlueText4",
            "key_windowBackgroundWhiteBlueText5",
            "key_windowBackgroundWhiteBlueText6",
            "key_windowBackgroundWhiteBlueText7",
            "key_windowBackgroundWhiteBlueIcon",
            "key_windowBackgroundWhiteLinkText",
            "key_windowBackgroundWhiteValueText",
            "key_chat_messageLinkIn",
            "key_chat_messageLinkOut",
            "key_switchTrackChecked",
            "key_switch2TrackChecked",
            "key_switchTrackBlueChecked",
            "key_switchTrackBlueThumbChecked",
            "key_checkbox",
            "key_checkboxSquareBackground",
            "key_dialogTextBlue",
            "key_dialogTextBlue2",
            "key_dialogTextBlue4",
            "key_dialogButton",
            "key_dialogButtonSelector",
            "key_dialogFloatingButton",
            "key_featuredStickers_addButton",
            "key_featuredStickers_buttonText",
            "key_actionBarTabLine",
            "key_actionBarTabActiveText",
            "key_actionBarTabSelector",
            "key_player_progress",
            "key_chat_inReplyLine",
            "key_chat_outReplyLine",
            "key_chat_inPreviewInstantText",
            "key_chat_inSentClock",
            "key_chat_outSentCheck",
            "key_chat_outSentCheckSelected",
            "key_chats_sentCheck",
            "key_chat_serviceBackground",
            "key_chat_recordedVoiceProgress",
            "key_chat_recordedVoiceDot",
            "key_chat_inLoader",
            "key_chat_outLoader",
            "key_inappPlayerPerformer"
    };

    private static boolean observerInstalled = false;

    private AppThemeBridge() {}

    private static Class<?> themeClass() throws Exception {
        return Class.forName(THEME_CLASS);
    }

    public static Integer readThemeColor(String keyField) {
        try {
            Class<?> t = themeClass();
            Field f = t.getField(keyField);
            int key = f.getInt(null);
            Method m = t.getMethod("getColor", int.class);
            Object r = m.invoke(null, key);
            if (r instanceof Integer) {
                return (Integer) r;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static Boolean isCurrentThemeNight() {
        try {
            Class<?> t = themeClass();
            Method m = t.getMethod("isCurrentThemeNight");
            Object r = m.invoke(null);
            if (r instanceof Boolean) return (Boolean) r;
        } catch (Throwable ignored) {}
        return null;
    }

    public static void applyAccentQuiet(String hex) {
        applyAccentSilently(hex);
    }

    /** Called from OnionBoot (Application.onCreate) and after every settings change. */
    public static void applyAll(Context ctx) {
        if (ctx == null) return;
        final OnionConfig cfg = OnionConfig.getInstance(ctx);
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                if (cfg.isThemeAppliedAppWide()) {
                    applyBaseTheme(cfg.isDarkMode(), cfg.isAmoledMode());
                }
            } catch (Throwable ignored) {
            }
            try {
                if (cfg.isAccentAppliedAppWide()) {
                    applyAccent(cfg.getAccentColorHex());
                }
            } catch (Throwable ignored) {
            }
        });
    }

    public static void applyBaseTheme(boolean dark, boolean amoled) {
        try {
            Class<?> t = themeClass();
            String name = !dark ? "Blue" : (amoled ? "Night" : "Dark Blue");
            Method getTheme = t.getMethod("getTheme", String.class);
            Object info = getTheme.invoke(null, name);
            if (info == null && !dark) {
                info = getTheme.invoke(null, "Day");
            }
            if (info == null) {
                return;
            }
            // 1. Apply via LaunchActivity.actionBarLayout.animateThemedValues(info, accentId, false, true)
            //    This is Telegram's REAL native theme switch that repaints DialogsActivity, ChatActivity,
            //    SettingsActivity, ActionBar, and bottom nav bar completely with ZERO white glitches!
            int accentId = -1;
            try {
                Field fAccId = info.getClass().getField("currentAccentId");
                accentId = fAccId.getInt(info);
            } catch (Throwable ignored) {
            }

            boolean animatedViaLayout = false;
            try {
                Class<?> laCls = Class.forName("org.telegram.ui.LaunchActivity");
                Object la = laCls.getField("instance").get(null);
                if (la != null) {
                    Field fLayout = laCls.getDeclaredField("actionBarLayout");
                    fLayout.setAccessible(true);
                    Object layout = fLayout.get(la);
                    if (layout != null) {
                        for (Method m : layout.getClass().getMethods()) {
                            if ("animateThemedValues".equals(m.getName()) && m.getParameterTypes().length == 4) {
                                m.invoke(layout, info, accentId, Boolean.FALSE, Boolean.TRUE);
                                animatedViaLayout = true;
                                break;
                            }
                        }
                        if (!animatedViaLayout) {
                            for (Method m : layout.getClass().getMethods()) {
                                if ("animateThemedValues".equals(m.getName()) && m.getParameterTypes().length == 5) {
                                    m.invoke(layout, info, accentId, Boolean.FALSE, Boolean.TRUE, null);
                                    animatedViaLayout = true;
                                    break;
                                }
                            }
                        }
                        // Never call rebuildAllFragmentViews() here — it tears down active ChatActivity/EditText mid-typing!
                    }
                }
            } catch (Throwable ignored) {
            }

            if (!animatedViaLayout) {
                boolean applied = false;
                for (Method m : t.getMethods()) {
                    if ("applyTheme".equals(m.getName())
                            && m.getParameterTypes().length == 3
                            && m.getParameterTypes()[0].isInstance(info)
                            && m.getParameterTypes()[1] == boolean.class
                            && m.getParameterTypes()[2] == boolean.class) {
                        m.invoke(null, info, false, false);
                        applied = true;
                        break;
                    }
                }
                if (!applied) {
                    Method one = t.getMethod("applyTheme", info.getClass());
                    one.invoke(null, info);
                }
            }

            for (Method m : t.getMethods()) {
                if ("saveCurrentTheme".equals(m.getName())
                        && m.getParameterTypes().length == 4
                        && m.getParameterTypes()[0].isInstance(info)) {
                    m.invoke(null, info, false, false, false);
                    break;
                }
            }
            notifyThemeChanged(Boolean.FALSE);
        } catch (Throwable ignored) {
        }
    }

    public static void applyAccent(String hex) {
        int color;
        try {
            color = Color.parseColor(hex);
        } catch (Throwable t) {
            return;
        }
        try {
            Class<?> t = themeClass();
            // 1. Update active ThemeInfo's ThemeAccent so Telegram regenerates ALL 300+ UI colors
            //    (bottom navigation bar, FAB, badges, chat bubbles, switches, headers, icons)!
            try {
                Method getCur = t.getMethod("getCurrentTheme");
                Object curTheme = getCur.invoke(null);
                if (curTheme != null) {
                    Method getAcc = curTheme.getClass().getMethod("getAccent", boolean.class);
                    Object acc = getAcc.invoke(curTheme, false);
                    if (acc == null) acc = getAcc.invoke(curTheme, true);
                    if (acc != null) {
                        setIntFieldQuiet(acc, "accentColor", color);
                        setIntFieldQuiet(acc, "accentColor2", color);
                        setIntFieldQuiet(acc, "myMessagesAccentColor", color);
                        setIntFieldQuiet(acc, "myMessagesGradientAccentColor1", color);
                        setIntFieldQuiet(acc, "myMessagesGradientAccentColor2", color);
                        setIntFieldQuiet(acc, "myMessagesGradientAccentColor3", color);
                    }
                    // Apply theme from modified accent so every Telegram view recalculates colors
                    for (Method m : t.getMethods()) {
                        if ("applyTheme".equals(m.getName())
                                && m.getParameterTypes().length == 3
                                && m.getParameterTypes()[0].isInstance(curTheme)
                                && m.getParameterTypes()[1] == boolean.class
                                && m.getParameterTypes()[2] == boolean.class) {
                            m.invoke(null, curTheme, false, false);
                            break;
                        }
                    }
                    for (Method m : t.getMethods()) {
                        if ("saveCurrentTheme".equals(m.getName())
                                && m.getParameterTypes().length == 4
                                && m.getParameterTypes()[0].isInstance(curTheme)) {
                            m.invoke(null, curTheme, false, false, false);
                            break;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }

            // 2. Also override key entries directly in currentColors (WITHOUT calling refreshThemeColors!)
            Method setColor = t.getMethod("setColor", int.class, int.class, boolean.class);
            for (String keyName : ACCENT_KEYS) {
                try {
                    int key = t.getField(keyName).getInt(null);
                    setColor.invoke(null, key, color, false);
                } catch (Throwable ignored) {
                }
            }
            notifyThemeChanged(null);
        } catch (Throwable ignored) {
        }
    }

    private static void setIntFieldQuiet(Object obj, String fieldName, int value) {
        try {
            Field f = obj.getClass().getField(fieldName);
            f.setInt(obj, value);
        } catch (Throwable ignored) {
        }
    }

    private static void notifyThemeChanged(Boolean night) {
        try {
            Class<?> nc = Class.forName(NC_CLASS);
            Method getGlobal = nc.getMethod("getGlobalInstance");
            Object inst = getGlobal.invoke(null);
            int id = nc.getField("didSetNewTheme").getInt(null);
            Method post = nc.getMethod("postNotificationName", int.class, Object[].class);
            post.invoke(inst, id, new Object[]{night != null ? night : Boolean.FALSE});
        } catch (Throwable ignored) {
        }
    }

    /**
     * Re-applies OnionGram accent every time Telegram reloads its theme, so the customization
     * survives theme switches / restarts.
     */
    public static synchronized void installThemeObserver(final Context ctx) {
        if (observerInstalled || ctx == null) return;
        try {
            Class<?> nc = Class.forName(NC_CLASS);
            Class<?> delegate = Class.forName(NC_CLASS + "$NotificationCenterDelegate");
            final int didSetNewTheme = nc.getField("didSetNewTheme").getInt(null);
            final Handler h = new Handler(Looper.getMainLooper());
            final Runnable reapply = () -> {
                OnionConfig cfg = OnionConfig.getInstance(ctx);
                if (cfg.isAccentAppliedAppWide()) {
                    applyAccentSilently(cfg.getAccentColorHex());
                }
            };
            Object proxy = Proxy.newProxyInstance(
                    delegate.getClassLoader(),
                    new Class<?>[]{delegate},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object p, Method m, Object[] args) {
                            if ("didReceivedNotification".equals(m.getName()) && args != null && args.length > 0
                                    && args[0] instanceof Integer && ((Integer) args[0]) == didSetNewTheme) {
                                h.removeCallbacks(reapply);
                                h.postDelayed(reapply, 400);
                            }
                            return null;
                        }
                    });
            Method getGlobal = nc.getMethod("getGlobalInstance");
            Object inst = getGlobal.invoke(null);
            Method add = nc.getMethod("addObserver", delegate, int.class);
            add.invoke(inst, proxy, didSetNewTheme);
            observerInstalled = true;
            // keep a strong ref so the proxy is never GC'd
            HOLDER[0] = proxy;
        } catch (Throwable ignored) {
        }
    }

    private static final Object[] HOLDER = new Object[1];

    /** Same as applyAccent but without posting didSetNewTheme (avoids notification loops). */
    private static void applyAccentSilently(String hex) {
        try {
            int color = Color.parseColor(hex);
            Class<?> t = themeClass();
            Method setColor = t.getMethod("setColor", int.class, int.class, boolean.class);
            for (String keyName : ACCENT_KEYS) {
                try {
                    int key = t.getField(keyName).getInt(null);
                    setColor.invoke(null, key, color, false);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
