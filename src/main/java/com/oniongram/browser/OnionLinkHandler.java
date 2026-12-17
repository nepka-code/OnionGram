package com.oniongram.browser;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import com.oniongram.OnionConfig;
import java.util.Locale;

public class OnionLinkHandler {

    /**
     * Checks strictly whether a URL belongs to the Tor .onion space
     * (onion://, tor://, or any host ending with .onion).
     * Regular clearnet URLs always return false.
     */
    public static boolean isTorLink(String url) {
        if (url == null) return false;
        String trimmed = url.trim();
        if (trimmed.isEmpty()) return false;

        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("onion://") || lower.startsWith("tor://")) {
            return true;
        }

        try {
            String candidate = trimmed;
            if (!lower.contains("://")) {
                if (lower.startsWith("//")) {
                    candidate = "http:" + trimmed;
                } else {
                    candidate = "http://" + trimmed;
                }
            }
            Uri uri = Uri.parse(candidate);
            return isTorHost(uri.getHost());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isTorUri(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        if (scheme != null) {
            String s = scheme.toLowerCase(Locale.ROOT);
            if ("onion".equals(s) || "tor".equals(s)) {
                return true;
            }
        }
        if (isTorHost(uri.getHost())) {
            return true;
        }
        return isTorLink(uri.toString());
    }

    private static boolean isTorHost(String host) {
        if (host == null || host.isEmpty()) return false;
        String h = host.toLowerCase(Locale.ROOT).trim();
        while (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        return h.endsWith(".onion") && h.length() > ".onion".length();
    }

    /**
     * Normalizes onion://, tor://, or schemeless .onion URLs into standard http(s)://*.onion URLs.
     */
    public static String normalizeOnionUrl(String url) {
        if (url == null) return "";
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("onion://")) {
            return "http://" + trimmed.substring("onion://".length());
        }
        if (lower.startsWith("tor://")) {
            return "http://" + trimmed.substring("tor://".length());
        }
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            if (lower.startsWith("//")) {
                return "http:" + trimmed;
            }
            return "http://" + trimmed;
        }
        return trimmed;
    }

    /**
     * Funnel entry point hooked into org.telegram.messenger.browser.Browser.openUrl.
     * Returns true ONLY if the link is a .onion / Tor link (preventing any clearnet leak).
     * Returns false immediately for all regular clearnet URLs.
     */
    public static boolean handleUri(Context context, Uri uri) {
        if (context == null || uri == null) return false;
        if (!isTorUri(uri)) {
            return false;
        }
        return launchOnionBrowser(context, uri.toString());
    }

    public static boolean handleUrl(Context context, String url) {
        return handleLink(context, url);
    }

    public static boolean handleLink(Context context, String url) {
        if (context == null || url == null) return false;
        if (!isTorLink(url)) {
            return false;
        }
        return launchOnionBrowser(context, url);
    }

    private static boolean launchOnionBrowser(Context context, String rawUrl) {
        OnionConfig config = OnionConfig.getInstance(context);
        if (!config.isTorRoutingEnabled()) {
            try {
                Toast.makeText(
                        context,
                        "Маршрутизация .onion отключена в настройках onionGram",
                        Toast.LENGTH_SHORT
                ).show();
            } catch (Throwable ignored) {
            }
            // Return true so a .onion address never leaks to clearnet DNS
            return true;
        }

        String cleanUrl = normalizeOnionUrl(rawUrl);
        Intent intent = new Intent(context, OnionBrowserActivity.class);
        intent.putExtra(OnionBrowserActivity.EXTRA_URL, cleanUrl);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
        return true;
    }
}
