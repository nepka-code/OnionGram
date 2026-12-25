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

    /**
     * Syncs OnionGram Liquid Glass with ALL of Telegram 13.1 + exteraGram's native GPU blur & glass engines:
     * LiteMode.FLAG_LIQUID_GLASS (0x40000), LiteMode.FLAG_CHAT_BLUR (0x100), ExteraConfig.ForceBlur,
     * GlassMessageMenu, NewChatHeaderStyle, NewNavigationBarStyle, GlassOutlineStyle.GLARE,
     * SharedConfig.useNewBlur, photoViewerBlur, and chatBlur.
     */
    public static void applyTelegramLiquidGlass(Context context, boolean enabled) {
        try {
            OnionBoot.sForceLiquidGlass = enabled;

            // 1. Telegram 13.1/13.4 LiteMode Liquid Glass + Chat Blur flags (unobfuscated + CherryGram R8!)
            try {
                Class<?> lm = Class.forName("org.telegram.messenger.LiteMode");
                Method toggle = lm.getMethod("toggleFlag", int.class, boolean.class);
                toggle.invoke(null, 0x40000, enabled); // FLAG_LIQUID_GLASS
                toggle.invoke(null, 0x100, enabled);   // FLAG_CHAT_BLUR
            } catch (Throwable ignored) {
                try {
                    Class<?> cgLm = Class.forName("org.telegram.messenger.\u3abc");
                    Method toggle = cgLm.getMethod("\u11f7", int.class, boolean.class);
                    toggle.invoke(null, 0x40000, enabled);
                    toggle.invoke(null, 0x100, enabled);
                } catch (Throwable ignored2) {}
            }

            // 2. exteraGram native ForceBlur, Glass Menus, GLARE outline.
            // IMPORTANT: NewChatHeaderStyle & NewNavigationBarStyle are Material 3 FLAT styles
            // that DISABLE Telegram 13.1 Liquid Glass pills (setDrawGlassMiddlePill(false), alpha=0.93f)!
            // Keep both FALSE when Liquid Glass is active so native glass header pills & navbar render!
            setExteraBoolean("setForceBlur", enabled);
            setExteraBoolean("setGlassMessageMenu", enabled);
            setExteraBoolean("setNewChatHeaderStyle", false);
            setExteraBoolean("setNewNavigationBarStyle", false);
            try {
                Class<?> cfgClass = Class.forName("com.exteragram.messenger.ExteraConfig");
                Class<?> styleCls = Class.forName("com.exteragram.messenger.GlassOutlineStyle");
                Object styleVal = Enum.valueOf((Class) styleCls, enabled ? "GLARE" : "HIDDEN");
                Method setStyle = cfgClass.getMethod("setGlassOutlineStyle", styleCls);
                setStyle.invoke(null, styleVal);
            } catch (Throwable ignored) {
            }

            // 3. Telegram SharedConfig new blur + photoViewerBlur + chatBlur
            try {
                Class<?> sc = Class.forName("org.telegram.messenger.SharedConfig");
                try {
                    Field fNew = sc.getField("useNewBlur");
                    fNew.setBoolean(null, enabled);
                } catch (Throwable ignored) {
                }
                try {
                    Field fPhoto = sc.getField("photoViewerBlur");
                    fPhoto.setBoolean(null, enabled);
                } catch (Throwable ignored) {
                }
                try {
                    Method isBlur = sc.getMethod("chatBlurEnabled");
                    Object cur = isBlur.invoke(null);
                    if (cur instanceof Boolean && ((Boolean) cur) != enabled) {
                        Method toggle = sc.getMethod("toggleChatBlur");
                        toggle.invoke(null);
                    }
                } catch (Throwable ignored) {
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Applies an active Local MTProto Proxy (e.g. 127.0.0.1:8443 + Fake-TLS secret) directly into
     * Telegram's native ConnectionsManager and SharedConfig so OnionGram connects without VPN.
     */
    public static boolean applyTelegramMtpProxy(Context context, String host, int port, String secret) {
        try {
            Class<?> psCls = Class.forName("org.telegram.utils.proxy.ProxySettings");
            Class<?> typeCls = Class.forName("org.telegram.utils.proxy.ProxySettings$Type");
            Object mtprotoType = Enum.valueOf((Class) typeCls, "MTPROTO");

            Object builder = psCls.getMethod("builder").invoke(null);
            Class<?> bCls = builder.getClass();
            bCls.getMethod("setType", typeCls).invoke(builder, mtprotoType);
            bCls.getMethod("setAddress", String.class).invoke(builder, host);
            bCls.getMethod("setPort", int.class).invoke(builder, port);
            bCls.getMethod("setSecret", String.class).invoke(builder, secret != null ? secret : "");
            bCls.getMethod("setUser", String.class).invoke(builder, "");
            bCls.getMethod("setPassword", String.class).invoke(builder, "");
            Object ps = bCls.getMethod("build").invoke(builder);

            // Persist in mainconfig SharedPreferences
            try {
                SharedPreferences sp = null;
                try {
                    Class<?> mc = Class.forName("org.telegram.messenger.MessagesController");
                    sp = (SharedPreferences) mc.getMethod("getGlobalMainSettings").invoke(null);
                } catch (Throwable ignored) {
                }
                if (sp == null && context != null) {
                    sp = context.getApplicationContext().getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                }
                if (sp != null) {
                    SharedPreferences.Editor ed = sp.edit();
                    ed.putBoolean("proxy_enabled", true);
                    ed.putString("proxy_ip", host);
                    ed.putInt("proxy_port", port);
                    ed.putString("proxy_secret", secret != null ? secret : "");
                    ed.putString("proxy_user", "");
                    ed.putString("proxy_pass", "");
                    try {
                        int typeInt = (Integer) psCls.getMethod("typeToInt", typeCls).invoke(null, mtprotoType);
                        ed.putInt("proxy_type", typeInt);
                    } catch (Throwable ignored) {
                    }
                    ed.apply();
                }
            } catch (Throwable ignored) {
            }

            // Update SharedConfig.currentProxy & proxyList
            try {
                Class<?> sc = Class.forName("org.telegram.messenger.SharedConfig");
                Class<?> piCls = Class.forName("org.telegram.messenger.SharedConfig$ProxyInfo");
                Object info = piCls.getConstructor(psCls).newInstance(ps);
                try {
                    sc.getField("currentProxy").set(null, info);
                } catch (Throwable ignored) {
                }
                try {
                    Object listObj = sc.getField("proxyList").get(null);
                    if (listObj instanceof java.util.List) {
                        java.util.List list = (java.util.List) listObj;
                        // Remove old local 127.0.0.1 entry before prepending fresh one
                        for (int i = list.size() - 1; i >= 0; i--) {
                            Object it = list.get(i);
                            if (it != null) {
                                Object sObj = piCls.getField("settings").get(it);
                                if (sObj != null) {
                                    Object addr = psCls.getMethod("getAddress").invoke(sObj);
                                    if ("127.0.0.1".equals(addr)) {
                                        list.remove(i);
                                    }
                                }
                            }
                        }
                        list.add(0, info);
                    }
                } catch (Throwable ignored) {
                }
            } catch (Throwable ignored) {
            }

            // Apply live to native C++ ConnectionsManager
            Class<?> cm = Class.forName("org.telegram.tgnet.ConnectionsManager");
            cm.getMethod("setProxySettings", boolean.class, psCls).invoke(null, true, ps);
            postProxyChangedNotification();
            return true;
        } catch (Throwable ignored) {
            // CherryGram 13.4.6 / vanilla Telegram direct native_setProxySettings fallback
            try {
                if (context != null) {
                    SharedPreferences sp = context.getApplicationContext().getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                    sp.edit()
                            .putBoolean("proxy_enabled", true)
                            .putString("proxy_ip", host)
                            .putInt("proxy_port", port)
                            .putString("proxy_secret", secret != null ? secret : "")
                            .putString("proxy_user", "")
                            .putString("proxy_pass", "")
                            .apply();
                }
                Class<?> cm = Class.forName("org.telegram.tgnet.ConnectionsManager");
                Method nat = cm.getMethod("native_setProxySettings", int.class, String.class, int.class, String.class, String.class, String.class);
                for (int acc = 0; acc < 4; acc++) {
                    try {
                        nat.invoke(null, acc, host, port, "", "", secret != null ? secret : "");
                    } catch (Throwable ignored2) {}
                }
                return true;
            } catch (Throwable ignored3) {
                return false;
            }
        }
    }

    public static void disableTelegramProxy(Context context) {
        try {
            if (context != null) {
                SharedPreferences sp = context.getApplicationContext().getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
                sp.edit().putBoolean("proxy_enabled", false).apply();
            }
            Class<?> cm = Class.forName("org.telegram.tgnet.ConnectionsManager");
            try {
                Class<?> psCls = Class.forName("org.telegram.utils.proxy.ProxySettings");
                Object empty = psCls.getField("EMPTY").get(null);
                cm.getMethod("setProxySettings", boolean.class, psCls).invoke(null, false, empty);
                postProxyChangedNotification();
            } catch (Throwable ignored2) {
                Method nat = cm.getMethod("native_setProxySettings", int.class, String.class, int.class, String.class, String.class, String.class);
                for (int acc = 0; acc < 4; acc++) {
                    try {
                        nat.invoke(null, acc, "", 0, "", "", "");
                    } catch (Throwable ignored3) {}
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void postProxyChangedNotification() {
        try {
            Class<?> nc = Class.forName("org.telegram.messenger.NotificationCenter");
            Object inst = nc.getMethod("getGlobalInstance").invoke(null);
            int id = nc.getField("proxySettingsChanged").getInt(null);
            nc.getMethod("postNotificationName", int.class, Object[].class).invoke(inst, id, new Object[0]);
        } catch (Throwable ignored) {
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
