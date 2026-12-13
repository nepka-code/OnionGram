package com.oniongram;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Reflection bridge connecting OnionGram UI directly to AyuGram and exteraGram engines.
 */
public final class AyuBridge {

    private AyuBridge() {}

    private static int getSelectedAccount() {
        try {
            Class<?> ucClass = Class.forName("org.telegram.messenger.UserConfig");
            Field f = ucClass.getDeclaredField("selectedAccount");
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static Boolean isGhostModeActive() {
        try {
            int account = getSelectedAccount();
            Class<?> ctrlClass = Class.forName("com.radolyn.ayugram.controllers.AyuGhostController");
            Method getInst = ctrlClass.getMethod("getInstance", int.class);
            Object ctrl = getInst.invoke(null, account);
            if (ctrl != null) {
                Method isActive = ctrlClass.getMethod("isGhostModeActive");
                Object res = isActive.invoke(ctrl);
                if (res instanceof Boolean) {
                    return (Boolean) res;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean setGhostMode(boolean enabled) {
        try {
            int account = getSelectedAccount();
            Class<?> ctrlClass = Class.forName("com.radolyn.ayugram.controllers.AyuGhostController");
            Class<?> bfClass = Class.forName("org.telegram.ui.Components.BulletinFactory");
            Method getInst = ctrlClass.getMethod("getInstance", int.class);
            Object ctrl = getInst.invoke(null, account);
            if (ctrl != null) {
                Method setGhost = ctrlClass.getMethod("setGhostMode", boolean.class, bfClass);
                setGhost.invoke(ctrl, enabled, null);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static Boolean getAyuBoolean(String getterName) {
        try {
            Class<?> cfgClass = Class.forName("com.radolyn.ayugram.AyuConfig");
            Method m = cfgClass.getMethod(getterName);
            Object res = m.invoke(null);
            if (res instanceof Boolean) {
                return (Boolean) res;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean setAyuBoolean(String setterName, boolean value) {
        try {
            Class<?> cfgClass = Class.forName("com.radolyn.ayugram.AyuConfig");
            Method m = cfgClass.getMethod(setterName, boolean.class);
            m.invoke(null, value);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Boolean getExteraBoolean(String getterName) {
        try {
            Class<?> cfgClass = Class.forName("com.exteragram.messenger.ExteraConfig");
            Method m = cfgClass.getMethod(getterName);
            Object res = m.invoke(null);
            if (res instanceof Boolean) {
                return (Boolean) res;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean setExteraBoolean(String setterName, boolean value) {
        try {
            Class<?> cfgClass = Class.forName("com.exteragram.messenger.ExteraConfig");
            Method m = cfgClass.getMethod(setterName, boolean.class);
            m.invoke(null, value);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Float getAvatarCorners() {
        try {
            Class<?> cfgClass = Class.forName("com.exteragram.messenger.ExteraConfig");
            Method m = cfgClass.getMethod("getAvatarCorners");
            Object res = m.invoke(null);
            if (res instanceof Float) {
                return (Float) res;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean setAvatarCorners(float corners) {
        try {
            Class<?> cfgClass = Class.forName("com.exteragram.messenger.ExteraConfig");
            Method m = cfgClass.getMethod("setAvatarCorners", float.class);
            m.invoke(null, corners);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean setAyuGhostPref(Context context, String keySuffix, boolean value) {
        try {
            if (context == null) return false;
            Class<?> ucClass = Class.forName("org.telegram.messenger.UserConfig");
            int acc = getSelectedAccount();
            Method getInst = ucClass.getMethod("getInstance", int.class);
            Object uc = getInst.invoke(null, acc);
            long uid = 0;
            if (uc != null) {
                Method getId = ucClass.getMethod("getClientUserId");
                uid = (Long) getId.invoke(uc);
            }
            SharedPreferences sp = context.getApplicationContext().getSharedPreferences("ayughostconfig", Context.MODE_PRIVATE);
            if (uid != 0) {
                sp.edit().putBoolean(keySuffix + "_" + uid, value).apply();
            }
            sp.edit().putBoolean(keySuffix, value).apply();
            Class<?> agc = Class.forName("com.radolyn.ayugram.AyuGhostConfig");
            Method reload = agc.getMethod("reloadGhostConfig");
            reload.invoke(null);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setTelegramFontSize(Context context, int spSize) {
        try {
            Class<?> sc = Class.forName("org.telegram.messenger.SharedConfig");
            Field f = sc.getField("fontSize");
            f.setInt(null, spSize);
            if (context != null) {
                SharedPreferences sp = context.getApplicationContext()
                        .getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                sp.edit().putInt("fons_size", spSize).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void setTelegramBubbleRadius(Context context, int radiusDp) {
        try {
            int clamped = Math.max(0, Math.min(17, radiusDp));
            Class<?> sc = Class.forName("org.telegram.messenger.SharedConfig");
            Field f = sc.getField("bubbleRadius");
            f.setInt(null, clamped);
            if (context != null) {
                SharedPreferences sp = context.getApplicationContext()
                        .getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                sp.edit().putInt("bubbleRadius", clamped).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean switchLauncherIcon(Context context, String aliasClassName) {
        if (context == null) return false;
        String pkg = context.getPackageName();
        String[] aliases = {
                "org.telegram.ui.LaunchActivity",
                "com.exteragram.messenger.AmethystIcon",
                "com.exteragram.messenger.CyberpunkIcon",
                "com.exteragram.messenger.AuroraIcon",
                "com.exteragram.messenger.SunsetIcon",
                "com.exteragram.messenger.GoogleIcon"
        };
        try {
            PackageManager pm = context.getPackageManager();
            for (String a : aliases) {
                int state = a.equals(aliasClassName)
                        ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
                if ("org.telegram.ui.LaunchActivity".equals(a) && a.equals(aliasClassName)) {
                    state = PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
                }
                try {
                    pm.setComponentEnabledSetting(
                            new ComponentName(pkg, a),
                            state,
                            PackageManager.DONT_KILL_APP
                    );
                } catch (Throwable ignored) {
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void openTelegramUrl(Context context, String url) {
        if (context == null || url == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage(context.getPackageName());
            if (!(context instanceof Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Throwable t) {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                if (!(context instanceof Activity)) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
                context.startActivity(intent);
            } catch (Throwable ignored) {
            }
        }
    }
}
