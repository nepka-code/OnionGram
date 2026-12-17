package com.oniongram;

import android.content.Context;
import android.content.SharedPreferences;

public class OnionConfig {
    private static final String PREFS_NAME = "oniongram_prefs";

    public static final String CHANNEL_USERNAME = "@onion_gramm";
    public static final String CHANNEL_URL = "https://t.me/onion_gramm";
    public static final String CHAT_USERNAME = "@oniongramchat";
    public static final String CHAT_URL = "https://t.me/oniongramchat";
    public static final String VERSION_LABEL = "2.0.0";

    // Tor Browser & Proxy Settings
    public static final String KEY_TOR_ENABLED = "tor_routing_enabled";
    public static final String KEY_TOR_PROXY_HOST = "tor_proxy_host";
    public static final String KEY_TOR_PROXY_PORT = "tor_proxy_port";
    public static final String KEY_TOR_STEALTH_MODE = "tor_stealth_browser";

    // UI & Customization (Spark default, Winter snow, Liquid Glass, Avatar Rings)
    public static final String KEY_UI_DARK_MODE = "ui_dark_mode";
    public static final String KEY_UI_AMOLED_MODE = "ui_amoled_mode";
    public static final String KEY_UI_SPARK_THEME = "ui_spark_theme";
    public static final String KEY_UI_WINTER_THEME = "ui_winter_theme";
    public static final String KEY_UI_AVATAR_RING = "ui_avatar_ring";
    public static final String KEY_UI_LIQUID_GLASS = "ui_liquid_glass";
    public static final String KEY_LG_REFRACTION = "lg_refraction";
    public static final String KEY_LG_BLUR = "lg_blur";
    public static final String KEY_LG_CHROMA = "lg_chroma";
    public static final String KEY_LG_EDGE_HIGHLIGHT = "lg_edge_highlight";
    public static final String KEY_LG_SPECULAR = "lg_specular";
    public static final String KEY_LG_FRESNEL = "lg_fresnel";
    public static final String KEY_LG_Z_RADIUS = "lg_z_radius";
    public static final String KEY_LG_BEVEL_MODE = "lg_bevel_mode";
    public static final String KEY_UI_ACCENT_COLOR = "ui_accent_color";
    public static final String KEY_UI_CARD_RADIUS = "ui_card_radius";
    public static final String KEY_UI_FONT_SIZE = "ui_font_size";
    public static final String KEY_UI_SQUARE_AVATARS = "ui_square_avatars";
    public static final String KEY_UI_HIDE_PHONE = "ui_hide_phone";
    public static final String KEY_UI_HIDE_STORIES = "ui_hide_stories";
    public static final String KEY_UI_LOCAL_PREMIUM = "ui_local_premium";

    // FunStat / Telelog OSINT Integration Settings
    public static final String KEY_FUNSTAT_API_TOKEN = "funstat_api_token";
    public static final String KEY_FUNSTAT_ENABLED = "funstat_osint_enabled";
    public static final String KEY_FUNSTAT_NAME_HISTORY = "funstat_name_history";
    public static final String KEY_FUNSTAT_COMMON_GROUPS = "funstat_common_groups";
    public static final String KEY_FUNSTAT_AUTO_CONFIRM_PAID = "funstat_confirm_paid";

    // Anti-Block & Network + onionRouter Engine (No VPN)
    public static final String KEY_AB_DPI_BYPASS = "ab_dpi_bypass";
    public static final String KEY_AB_MTPROTO_FALLBACK = "ab_mtproto_fallback";
    public static final String KEY_AB_FORCE_DOWNLOAD = "ab_force_download";
    public static final String KEY_AB_DISABLE_ADS = "ab_disable_ads";
    public static final String KEY_MTP_AUTO_START = "mtp_auto_start";
    public static final String KEY_MTP_LOCAL_PORT = "mtp_local_port";
    public static final String KEY_ROUTER_PROFILE = "router_profile";
    public static final String KEY_ROUTER_DPI_MODE = "router_dpi_mode";
    public static final String KEY_ROUTER_STRICT_HMAC = "router_strict_hmac";
    public static final String KEY_ROUTER_AUTO_FAILOVER = "router_auto_failover";
    public static final String KEY_ROUTER_TCP_NODELAY = "router_tcp_nodelay";
    public static final String KEY_ROUTER_PREFER_443 = "router_prefer_443";
    public static final String KEY_ROUTER_AUTO_ROTATE = "router_auto_rotate";
    public static final String KEY_ROUTER_CUSTOM_LINK = "router_custom_link";

    // Privacy & AyuGram Engine
    public static final String KEY_GHOST_MODE = "ayu_ghost_mode";
    public static final String KEY_HIDE_TYPING = "ayu_hide_typing";
    public static final String KEY_STRIP_EXIF = "priv_strip_exif";
    public static final String KEY_ANTI_DELETE = "ayu_anti_delete";
    public static final String KEY_ANTI_EDIT = "ayu_anti_edit";
    public static final String KEY_SAVE_VIEW_ONCE = "ayu_save_view_once";
    public static final String KEY_HIDE_SCREENSHOT = "ayu_hide_screenshot";

    // Encrypted Vault
    public static final String KEY_VAULT_PIN_HASH = "vault_pin_hash";
    public static final String KEY_VAULT_DATA = "vault_notes_json";

    // User enters their own Funstat / Telelog API token in Settings -> Анализ Funstat
    public static final String DEFAULT_FUNSTAT_TOKEN = "";

    private final SharedPreferences prefs;
    private static volatile OnionConfig instance;

    private OnionConfig(Context context) {
        Context appCtx = context.getApplicationContext();
        this.prefs = (appCtx != null ? appCtx : context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static OnionConfig getInstance(Context context) {
        if (instance == null) {
            synchronized (OnionConfig.class) {
                if (instance == null) {
                    instance = new OnionConfig(context);
                }
            }
        }
        return instance;
    }

    public SharedPreferences getPrefs() {
        return prefs;
    }

    // --- TOR SETTINGS ---
    public boolean isTorRoutingEnabled() {
        return prefs.getBoolean(KEY_TOR_ENABLED, true);
    }

    public void setTorRoutingEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_TOR_ENABLED, enabled).apply();
    }

    public String getTorProxyHost() {
        String host = prefs.getString(KEY_TOR_PROXY_HOST, "127.0.0.1");
        return (host == null || host.trim().isEmpty()) ? "127.0.0.1" : host.trim();
    }

    public void setTorProxyHost(String host) {
        String clean = (host == null || host.trim().isEmpty()) ? "127.0.0.1" : host.trim();
        prefs.edit().putString(KEY_TOR_PROXY_HOST, clean).apply();
    }

    public int getTorProxyPort() {
        int port = prefs.getInt(KEY_TOR_PROXY_PORT, 9050);
        return (port <= 0 || port > 65535) ? 9050 : port;
    }

    public void setTorProxyPort(int port) {
        prefs.edit().putInt(KEY_TOR_PROXY_PORT, (port <= 0 || port > 65535) ? 9050 : port).apply();
    }

    public boolean isTorStealthBrowser() {
        return prefs.getBoolean(KEY_TOR_STEALTH_MODE, true);
    }

    public void setTorStealthBrowser(boolean stealth) {
        prefs.edit().putBoolean(KEY_TOR_STEALTH_MODE, stealth).apply();
    }

    // --- UI & CUSTOMIZATION (Default after install: Spark + Liquid Glass + AMOLED Dark) ---
    public boolean isDarkMode() {
        return prefs.getBoolean(KEY_UI_DARK_MODE, true);
    }

    public void setDarkMode(boolean dark) {
        prefs.edit().putBoolean(KEY_UI_DARK_MODE, dark).apply();
    }

    public boolean isAmoledMode() {
        return prefs.getBoolean(KEY_UI_AMOLED_MODE, true);
    }

    public void setAmoledMode(boolean amoled) {
        prefs.edit().putBoolean(KEY_UI_AMOLED_MODE, amoled).apply();
    }

    public boolean isSparkTheme() {
        return prefs.getBoolean(KEY_UI_SPARK_THEME, true);
    }

    public void setSparkTheme(boolean spark) {
        SharedPreferences.Editor e = prefs.edit().putBoolean(KEY_UI_SPARK_THEME, spark);
        if (spark) {
            e.putBoolean(KEY_UI_WINTER_THEME, false);
            e.putBoolean(KEY_UI_LIQUID_GLASS, true);
            e.putBoolean(KEY_UI_DARK_MODE, true);
            e.putBoolean(KEY_UI_AMOLED_MODE, true);
        }
        e.apply();
    }

    public boolean isWinterTheme() {
        return prefs.getBoolean(KEY_UI_WINTER_THEME, false);
    }

    public void setWinterTheme(boolean winter) {
        SharedPreferences.Editor e = prefs.edit().putBoolean(KEY_UI_WINTER_THEME, winter);
        if (winter) {
            e.putBoolean(KEY_UI_SPARK_THEME, false);
            e.putBoolean(KEY_UI_LIQUID_GLASS, true);
            e.putBoolean(KEY_UI_DARK_MODE, true);
            e.putBoolean(KEY_UI_AMOLED_MODE, true);
        }
        e.apply();
    }

    public String getAvatarRingStyle() {
        String r = prefs.getString(KEY_UI_AVATAR_RING, "none");
        return (r == null || r.isEmpty()) ? "none" : r;
    }

    public void setAvatarRingStyle(String style) {
        prefs.edit().putString(KEY_UI_AVATAR_RING, (style == null || style.isEmpty()) ? "none" : style).apply();
    }

    public boolean isLiquidGlass() {
        return prefs.getBoolean(KEY_UI_LIQUID_GLASS, true);
    }

    public void setLiquidGlass(boolean glass) {
        prefs.edit().putBoolean(KEY_UI_LIQUID_GLASS, glass).apply();
    }

    public float getLgRefraction() {
        return prefs.getFloat(KEY_LG_REFRACTION, 0.78f);
    }

    public void setLgRefraction(float v) {
        prefs.edit().putFloat(KEY_LG_REFRACTION, Math.max(0f, Math.min(1.6f, v))).apply();
    }

    public float getLgBlur() {
        return prefs.getFloat(KEY_LG_BLUR, 0.28f);
    }

    public void setLgBlur(float v) {
        prefs.edit().putFloat(KEY_LG_BLUR, Math.max(0f, Math.min(1f, v))).apply();
    }

    public float getLgChroma() {
        return prefs.getFloat(KEY_LG_CHROMA, 0.08f);
    }

    public void setLgChroma(float v) {
        prefs.edit().putFloat(KEY_LG_CHROMA, Math.max(0f, Math.min(0.30f, v))).apply();
    }

    public float getLgEdgeHighlight() {
        return prefs.getFloat(KEY_LG_EDGE_HIGHLIGHT, 0.28f);
    }

    public void setLgEdgeHighlight(float v) {
        prefs.edit().putFloat(KEY_LG_EDGE_HIGHLIGHT, Math.max(0f, Math.min(1f, v))).apply();
    }

    public float getLgSpecular() {
        return prefs.getFloat(KEY_LG_SPECULAR, 0.30f);
    }

    public void setLgSpecular(float v) {
        prefs.edit().putFloat(KEY_LG_SPECULAR, Math.max(0f, Math.min(1f, v))).apply();
    }

    public float getLgFresnel() {
        return prefs.getFloat(KEY_LG_FRESNEL, 1.05f);
    }

    public void setLgFresnel(float v) {
        prefs.edit().putFloat(KEY_LG_FRESNEL, Math.max(0f, Math.min(2f, v))).apply();
    }

    public int getLgZRadius() {
        return prefs.getInt(KEY_LG_Z_RADIUS, 24);
    }

    public void setLgZRadius(int v) {
        prefs.edit().putInt(KEY_LG_Z_RADIUS, Math.max(6, Math.min(56, v))).apply();
    }

    public int getLgBevelMode() {
        return prefs.getInt(KEY_LG_BEVEL_MODE, 0);
    }

    public void setLgBevelMode(int mode) {
        prefs.edit().putInt(KEY_LG_BEVEL_MODE, mode == 1 ? 1 : 0).apply();
    }

    public String getAccentColorHex() {
        String c = prefs.getString(KEY_UI_ACCENT_COLOR, "#D4D4D8");
        return (c == null || c.isEmpty()) ? "#D4D4D8" : c;
    }

    public void setAccentColorHex(String hex) {
        prefs.edit().putString(KEY_UI_ACCENT_COLOR, hex != null ? hex : "#3A82C4").apply();
    }

    public int getCardRadiusDp() {
        return prefs.getInt(KEY_UI_CARD_RADIUS, 20);
    }

    public void setCardRadiusDp(int dpVal) {
        int clamped = Math.max(8, Math.min(28, dpVal));
        prefs.edit().putInt(KEY_UI_CARD_RADIUS, clamped).apply();
    }

    public int getFontSizeSp() {
        return prefs.getInt(KEY_UI_FONT_SIZE, 15);
    }

    public void setFontSizeSp(int spVal) {
        int clamped = Math.max(12, Math.min(20, spVal));
        prefs.edit().putInt(KEY_UI_FONT_SIZE, clamped).apply();
    }

    public boolean isSquareAvatars() {
        Float live = AyuBridge.getAvatarCorners();
        if (live != null) {
            return live < 18.0f;
        }
        return prefs.getBoolean(KEY_UI_SQUARE_AVATARS, false);
    }

    public void setSquareAvatars(boolean square) {
        prefs.edit().putBoolean(KEY_UI_SQUARE_AVATARS, square).apply();
        AyuBridge.setAvatarCorners(square ? 10.0f : 28.0f);
    }

    public boolean isHidePhoneNumber() {
        Boolean live = AyuBridge.getExteraBoolean("getHidePhoneNumber");
        if (live != null) return live;
        return prefs.getBoolean(KEY_UI_HIDE_PHONE, true);
    }

    public void setHidePhoneNumber(boolean hide) {
        prefs.edit().putBoolean(KEY_UI_HIDE_PHONE, hide).apply();
        AyuBridge.setExteraBoolean("setHidePhoneNumber", hide);
    }

    public boolean isHideStories() {
        Boolean live = AyuBridge.getExteraBoolean("getHideStories");
        if (live != null) return live;
        return prefs.getBoolean(KEY_UI_HIDE_STORIES, false);
    }

    public void setHideStories(boolean hide) {
        prefs.edit().putBoolean(KEY_UI_HIDE_STORIES, hide).apply();
        AyuBridge.setExteraBoolean("setHideStories", hide);
    }

    public boolean isLocalPremiumEnabled() {
        Boolean live = AyuBridge.getAyuBoolean("getLocalPremium");
        if (live != null) return live;
        return prefs.getBoolean(KEY_UI_LOCAL_PREMIUM, true);
    }

    public void setLocalPremiumEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_UI_LOCAL_PREMIUM, enabled).apply();
        AyuBridge.setAyuBoolean("setLocalPremium", enabled);
    }

    // --- FUNSTAT / TELELOG OSINT (User provides their own token) ---
    public String getFunstatToken() {
        String tok = prefs.getString(KEY_FUNSTAT_API_TOKEN, "");
        return tok == null ? "" : tok.trim();
    }

    public void setFunstatToken(String token) {
        String clean = token == null ? "" : token.trim();
        prefs.edit().putString(KEY_FUNSTAT_API_TOKEN, clean).apply();
    }

    public boolean isFunstatEnabled() {
        return prefs.getBoolean(KEY_FUNSTAT_ENABLED, true);
    }

    public void setFunstatEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_FUNSTAT_ENABLED, enabled).apply();
    }

    public boolean isFunstatNameHistory() {
        return prefs.getBoolean(KEY_FUNSTAT_NAME_HISTORY, true);
    }

    public void setFunstatNameHistory(boolean v) {
        prefs.edit().putBoolean(KEY_FUNSTAT_NAME_HISTORY, v).apply();
    }

    public boolean isFunstatCommonGroups() {
        return prefs.getBoolean(KEY_FUNSTAT_COMMON_GROUPS, true);
    }

    public void setFunstatCommonGroups(boolean v) {
        prefs.edit().putBoolean(KEY_FUNSTAT_COMMON_GROUPS, v).apply();
    }

    public boolean isConfirmPaidRequests() {
        return prefs.getBoolean(KEY_FUNSTAT_AUTO_CONFIRM_PAID, true);
    }

    public void setConfirmPaidRequests(boolean confirm) {
        prefs.edit().putBoolean(KEY_FUNSTAT_AUTO_CONFIRM_PAID, confirm).apply();
    }

    // --- ANTI-BLOCK ---
    public boolean isDpiBypassEnabled() {
        return prefs.getBoolean(KEY_AB_DPI_BYPASS, true);
    }

    public void setDpiBypassEnabled(boolean v) {
        prefs.edit().putBoolean(KEY_AB_DPI_BYPASS, v).apply();
    }

    public boolean isMtprotoFallbackEnabled() {
        return prefs.getBoolean(KEY_AB_MTPROTO_FALLBACK, true);
    }

    public void setMtprotoFallbackEnabled(boolean v) {
        prefs.edit().putBoolean(KEY_AB_MTPROTO_FALLBACK, v).apply();
    }

    public boolean isForceDownloadEnabled() {
        Boolean live = AyuBridge.getAyuBoolean("getForceShowDownloadButtons");
        if (live != null) return live;
        return prefs.getBoolean(KEY_AB_FORCE_DOWNLOAD, true);
    }

    public void setForceDownloadEnabled(boolean v) {
        prefs.edit().putBoolean(KEY_AB_FORCE_DOWNLOAD, v).apply();
        AyuBridge.setAyuBoolean("setForceShowDownloadButtons", v);
    }

    public boolean isDisableAdsEnabled() {
        Boolean live = AyuBridge.getAyuBoolean("getDisableAds");
        if (live != null) return live;
        return prefs.getBoolean(KEY_AB_DISABLE_ADS, true);
    }

    public void setDisableAdsEnabled(boolean v) {
        prefs.edit().putBoolean(KEY_AB_DISABLE_ADS, v).apply();
        AyuBridge.setAyuBoolean("setDisableAds", v);
    }

    public boolean isMtpAutoStart() {
        return prefs.getBoolean(KEY_MTP_AUTO_START, false);
    }

    public void setMtpAutoStart(boolean v) {
        prefs.edit().putBoolean(KEY_MTP_AUTO_START, v).apply();
    }

    public int getMtpLocalPort() {
        int p = prefs.getInt(KEY_MTP_LOCAL_PORT, 8443);
        return (p < 1024 || p > 65535) ? 8443 : p;
    }

    public void setMtpLocalPort(int port) {
        int clamped = (port < 1024 || port > 65535) ? 8443 : port;
        prefs.edit().putInt(KEY_MTP_LOCAL_PORT, clamped).apply();
    }

    public String getRouterProfile() {
        String s = prefs.getString(KEY_ROUTER_PROFILE, "auto");
        return (s == null || s.isEmpty()) ? "auto" : s;
    }

    public void setRouterProfile(String p) {
        prefs.edit().putString(KEY_ROUTER_PROFILE, p != null ? p : "auto").apply();
    }

    public String getRouterDpiMode() {
        String s = prefs.getString(KEY_ROUTER_DPI_MODE, "standard");
        return (s == null || s.isEmpty()) ? "standard" : s;
    }

    public void setRouterDpiMode(String m) {
        prefs.edit().putString(KEY_ROUTER_DPI_MODE, m != null ? m : "standard").apply();
    }

    public boolean isRouterStrictHmac() {
        return prefs.getBoolean(KEY_ROUTER_STRICT_HMAC, true);
    }

    public void setRouterStrictHmac(boolean v) {
        prefs.edit().putBoolean(KEY_ROUTER_STRICT_HMAC, v).apply();
    }

    public boolean isRouterAutoFailover() {
        return prefs.getBoolean(KEY_ROUTER_AUTO_FAILOVER, true);
    }

    public void setRouterAutoFailover(boolean v) {
        prefs.edit().putBoolean(KEY_ROUTER_AUTO_FAILOVER, v).apply();
    }

    public boolean isRouterTcpNoDelay() {
        return prefs.getBoolean(KEY_ROUTER_TCP_NODELAY, true);
    }

    public void setRouterTcpNoDelay(boolean v) {
        prefs.edit().putBoolean(KEY_ROUTER_TCP_NODELAY, v).apply();
    }

    public boolean isRouterPrefer443() {
        return prefs.getBoolean(KEY_ROUTER_PREFER_443, false);
    }

    public void setRouterPrefer443(boolean v) {
        prefs.edit().putBoolean(KEY_ROUTER_PREFER_443, v).apply();
    }

    public boolean isRouterAutoRotate() {
        return prefs.getBoolean(KEY_ROUTER_AUTO_ROTATE, false);
    }

    public void setRouterAutoRotate(boolean v) {
        prefs.edit().putBoolean(KEY_ROUTER_AUTO_ROTATE, v).apply();
    }

    public String getRouterCustomLink() {
        String s = prefs.getString(KEY_ROUTER_CUSTOM_LINK, "");
        return s == null ? "" : s.trim();
    }

    public void setRouterCustomLink(String link) {
        prefs.edit().putString(KEY_ROUTER_CUSTOM_LINK, link == null ? "" : link.trim()).apply();
    }

    // --- PRIVACY & GHOST ENGINE ---
    public boolean isGhostModeEnabled() {
        Boolean live = AyuBridge.isGhostModeActive();
        if (live != null) return live;
        return prefs.getBoolean(KEY_GHOST_MODE, false);
    }

    public void setGhostModeEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_GHOST_MODE, enabled).apply();
        AyuBridge.setGhostMode(enabled);
    }

    public boolean isHideTypingEnabled() {
        return prefs.getBoolean(KEY_HIDE_TYPING, false);
    }

    public void setHideTypingEnabled(boolean hide) {
        prefs.edit().putBoolean(KEY_HIDE_TYPING, hide).apply();
        AyuBridge.setAyuGhostPref(null, "sendUploadProgress", !hide);
    }

    public boolean isStripExifEnabled() {
        return prefs.getBoolean(KEY_STRIP_EXIF, true);
    }

    public void setStripExifEnabled(boolean v) {
        prefs.edit().putBoolean(KEY_STRIP_EXIF, v).apply();
    }

    public boolean isAntiDeleteEnabled() {
        Boolean live = AyuBridge.getAyuBoolean("getSaveDeletedMessages");
        if (live != null) return live;
        return prefs.getBoolean(KEY_ANTI_DELETE, true);
    }

    public void setAntiDeleteEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ANTI_DELETE, enabled).apply();
        AyuBridge.setAyuBoolean("setSaveDeletedMessages", enabled);
    }

    public boolean isAntiEditEnabled() {
        Boolean live = AyuBridge.getAyuBoolean("getSaveMessagesHistory");
        if (live != null) return live;
        return prefs.getBoolean(KEY_ANTI_EDIT, true);
    }

    public void setAntiEditEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ANTI_EDIT, enabled).apply();
        AyuBridge.setAyuBoolean("setSaveMessagesHistory", enabled);
    }

    public boolean isSaveViewOnceEnabled() {
        Boolean live = AyuBridge.getAyuBoolean("getSaveMedia");
        if (live != null) return live;
        return prefs.getBoolean(KEY_SAVE_VIEW_ONCE, true);
    }

    public void setSaveViewOnceEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SAVE_VIEW_ONCE, enabled).apply();
        AyuBridge.setAyuBoolean("setSaveMedia", enabled);
        if (enabled) {
            AyuBridge.setAyuBoolean("setSaveMediaInPrivateChats", true);
        }
    }

    // --- GENERIC KEY/VALUE (feature catalog, presets, export/import, OnionHost) ---
    public static final String KEY_FOLLOW_TG_THEME = "ui_follow_tg_theme";
    public static final String KEY_ACCENT_APPLY = "ui_accent_apply_app";
    public static final String KEY_THEME_APPLY = "ui_theme_apply_app";
    public static final String KEY_HOST_TOKEN = "host_bot_token";
    public static final String KEY_HOST_RULES = "host_bot_rules";
    public static final String KEY_HOST_PROXY_PORT = "host_local_proxy_port";
    public static final String KEY_HOST_ROUTE_BOT = "host_route_bot_via_proxy";

    public boolean getBool(String key, boolean def) {
        return prefs.getBoolean(key, def);
    }

    public void setBool(String key, boolean v) {
        prefs.edit().putBoolean(key, v).apply();
    }

    public int getInt(String key, int def) {
        return prefs.getInt(key, def);
    }

    public void setInt(String key, int v) {
        prefs.edit().putInt(key, v).apply();
    }

    public String getString(String key, String def) {
        String s = prefs.getString(key, def);
        return s == null ? def : s;
    }

    public void setString(String key, String v) {
        prefs.edit().putString(key, v).apply();
    }

    public boolean isFollowTgTheme() {
        return prefs.getBoolean(KEY_FOLLOW_TG_THEME, true);
    }

    public void setFollowTgTheme(boolean v) {
        prefs.edit().putBoolean(KEY_FOLLOW_TG_THEME, v).apply();
    }

    public boolean isAccentAppliedAppWide() {
        return prefs.getBoolean(KEY_ACCENT_APPLY, false);
    }

    public void setAccentAppliedAppWide(boolean v) {
        prefs.edit().putBoolean(KEY_ACCENT_APPLY, v).apply();
    }

    public boolean isThemeAppliedAppWide() {
        return prefs.getBoolean(KEY_THEME_APPLY, false);
    }

    public void setThemeAppliedAppWide(boolean v) {
        prefs.edit().putBoolean(KEY_THEME_APPLY, v).apply();
    }

    public boolean isHideScreenshotEnabled() {
        Boolean live = AyuBridge.getAyuBoolean("getShowScreenshot");
        if (live != null) return !live;
        return prefs.getBoolean(KEY_HIDE_SCREENSHOT, true);
    }

    public void setHideScreenshotEnabled(boolean hide) {
        prefs.edit().putBoolean(KEY_HIDE_SCREENSHOT, hide).apply();
        AyuBridge.setAyuBoolean("setShowScreenshot", !hide);
    }
}
