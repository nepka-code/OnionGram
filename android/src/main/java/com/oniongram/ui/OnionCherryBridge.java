package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import com.oniongram.AyuBridge;
import com.oniongram.OnionConfig;
import java.lang.reflect.Method;
import java.util.ArrayList;

/**
 * Unified Settings Bridge for CherryGram 13.4.6 -> onionGram 4.0.0.
 * Injects onionGram's signature sections (3D Models + Color, Profile Photo/Color Backdrop,
 * Liquid Glass, onionRouter, Funstat OSINT, onionHost, and official channel/chat links)
 * directly into CherryGram's native CGPreferencesEntry using CherryGram's own colorful
 * gradient cells (SettingsActivity$ଚ$㐉) so there is ONE seamless unified "Настройки onionGram".
 */
public final class OnionCherryBridge {

    public static final int ID_ONION_CUSTOM = 401;
    public static final int ID_ONION_ROUTER = 402;
    public static final int ID_ONION_FUNSTAT = 403;
    public static final int ID_ONION_HOST = 404;
    public static final int ID_ONION_CHANNEL = 405;
    public static final int ID_ONION_CHAT = 406;

    private OnionCherryBridge() {}

    /**
     * Called at the start of CGPreferencesEntry.fillItems(ArrayList, UniversalAdapter).
     * Adds the unified onionGram 4.0.0 top section using CherryGram's native UItem & SettingCell factory!
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addTopOnionItems(Object fragment, ArrayList items) {
        if (items == null) return;
        try {
            Class<?> uItemCls = Class.forName("org.telegram.ui.Components.\u1d8b"); // UItem
            Class<?> factoryCls = Class.forName("org.telegram.ui.SettingsActivity$\u0b1a$\u3409"); // SettingCell$Factory
            Method asHeader = uItemCls.getMethod("\u022e", CharSequence.class);
            Method ofCell = factoryCls.getMethod("\u360c",
                    int.class, int.class, int.class, int.class,
                    CharSequence.class, CharSequence.class, boolean.class);

            Context ctx = resolveContext(fragment);
            int icPalette = resId(ctx, "msg_theme", "msg_customize", "msg_settings");
            int icGlobe = resId(ctx, "msg_language", "msg_location", "msg_link2");
            int icChart = resId(ctx, "msg_stats", "msg_info", "msg_search");
            int icServer = resId(ctx, "msg_storage", "msg_data", "msg_settings");

            items.add(asHeader.invoke(null, "onionGram " + OnionConfig.VERSION_LABEL));

            items.add(ofCell.invoke(null,
                    ID_ONION_CUSTOM,
                    0xFF7C3AED, 0xFF38BDF8,
                    icPalette,
                    "Кастомизация, 3D-модели и фон",
                    "Liquid Glass, 3D-значки 360° + цвет, фото и цвет фона профиля",
                    Boolean.TRUE));

            items.add(ofCell.invoke(null,
                    ID_ONION_ROUTER,
                    0xFF059669, 0xFF10B981,
                    icGlobe,
                    "onionRouter (без VPN)",
                    "Обход блокировок, DPI и белых списков",
                    Boolean.TRUE));

            items.add(ofCell.invoke(null,
                    ID_ONION_FUNSTAT,
                    0xFFD97706, 0xFFF59E0B,
                    icChart,
                    "Анализ Funstat",
                    "OSINT-профиль, история имён и общие группы",
                    Boolean.TRUE));

            items.add(ofCell.invoke(null,
                    ID_ONION_HOST,
                    0xFF2563EB, 0xFF6366F1,
                    icServer,
                    "onionHost",
                    "Локальный прокси-сервер прямо внутри onionGram",
                    Boolean.TRUE));
        } catch (Throwable ignored) {
        }
    }

    /**
     * Called at the end of CGPreferencesEntry.fillItems(ArrayList, UniversalAdapter).
     * Adds official onionGram links (@onion_gramm & @oniongramchat).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addBottomOnionLinks(Object fragment, ArrayList items) {
        if (items == null) return;
        try {
            Class<?> uItemCls = Class.forName("org.telegram.ui.Components.\u1d8b");
            Class<?> factoryCls = Class.forName("org.telegram.ui.SettingsActivity$\u0b1a$\u3409");
            Method asHeader = uItemCls.getMethod("\u022e", CharSequence.class);
            Method ofCell = factoryCls.getMethod("\u360c",
                    int.class, int.class, int.class, int.class,
                    CharSequence.class, CharSequence.class, boolean.class);

            Context ctx = resolveContext(fragment);
            int icChannel = resId(ctx, "msg_channel", "msg_notifications", "msg_info");
            int icChat = resId(ctx, "msg_groups", "msg_discussion", "msg_info");

            items.add(asHeader.invoke(null, "Ссылки onionGram"));

            items.add(ofCell.invoke(null,
                    ID_ONION_CHANNEL,
                    0xFF0EA5E9, 0xFF38BDF8,
                    icChannel,
                    "Официальный канал",
                    OnionConfig.CHANNEL_USERNAME,
                    Boolean.TRUE));

            items.add(ofCell.invoke(null,
                    ID_ONION_CHAT,
                    0xFF8B5CF6, 0xFFA855F7,
                    icChat,
                    "Чат сообщества",
                    OnionConfig.CHAT_USERNAME,
                    Boolean.TRUE));
        } catch (Throwable ignored) {
        }
    }

    /**
     * Called at the start of CGPreferencesEntry.onClick(UItem, View, int, float, float).
     * Returns true if the clicked ID belongs to onionGram (401..406).
     */
    public static boolean handleOnionClick(Object fragment, int id) {
        if (id < 401 || id > 406) return false;
        try {
            Context ctx = resolveContext(fragment);
            if (ctx == null) return true;
            switch (id) {
                case ID_ONION_CUSTOM:
                    launchPrefs(ctx, "customization");
                    return true;
                case ID_ONION_ROUTER:
                    launchPrefs(ctx, "router");
                    return true;
                case ID_ONION_FUNSTAT:
                    launchPrefs(ctx, "funstat");
                    return true;
                case ID_ONION_HOST: {
                    Intent i = new Intent(ctx, OnionHostActivity.class);
                    if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(i);
                    return true;
                }
                case ID_ONION_CHANNEL:
                    AyuBridge.openTelegramUrl(ctx, OnionConfig.CHANNEL_URL);
                    return true;
                case ID_ONION_CHAT:
                    AyuBridge.openTelegramUrl(ctx, OnionConfig.CHAT_URL);
                    return true;
                default:
                    return false;
            }
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static void launchPrefs(Context ctx, String route) {
        Intent i = new Intent(ctx, OnionGramPreferencesActivity.class);
        i.putExtra("route", route);
        if (!(ctx instanceof Activity)) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        ctx.startActivity(i);
    }

    private static Context resolveContext(Object fragment) {
        if (fragment == null) return null;
        try {
            Method m = fragment.getClass().getMethod("getParentActivity");
            Object a = m.invoke(fragment);
            if (a instanceof Context) return (Context) a;
        } catch (Throwable ignored) {}
        try {
            Method m = fragment.getClass().getMethod("getContext");
            Object c = m.invoke(fragment);
            if (c instanceof Context) return (Context) c;
        } catch (Throwable ignored) {}
        return null;
    }

    private static int resId(Context ctx, String... names) {
        if (ctx == null || names == null) return 0;
        String pkg = ctx.getPackageName();
        for (String n : names) {
            int id = ctx.getResources().getIdentifier(n, "drawable", pkg);
            if (id != 0) return id;
        }
        return 0;
    }
}
