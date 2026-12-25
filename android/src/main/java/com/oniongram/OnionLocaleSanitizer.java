package com.oniongram;

/**
 * Ultra-fast runtime sanitizer invoked from LocaleController.getStringInternal().
 * Eliminates all user-visible mentions of Telegram / Телеграм / AyuGram / exteraGram / CherryGram
 * (including cloud-downloaded strings, Intro slides, alerts, and settings) while keeping package
 * identifiers (org.telegram.*) and real URLs (telegram.org/me/dog except /dl) intact.
 */
public final class OnionLocaleSanitizer {

    private static final String[] RU_FORMS = {
            "Телеграмом", "Телеграма", "Телеграме", "Телеграму", "Телеграм",
            "телеграмом", "телеграма", "телеграме", "телеграму", "телеграм"
    };

    private static final String[] BRAND_FORMS = {
            "OnionGram", "exteraGram", "AyuGram", "Cherrygram", "CherryGram"
    };

    private OnionLocaleSanitizer() {}

    public static String clean(String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        // Fast path: 0 allocations for 99% of strings
        boolean hasHit =
                s.indexOf("Telegram") >= 0
                        || s.indexOf("telegram.org/dl") >= 0
                        || s.indexOf("Телеграм") >= 0
                        || s.indexOf("телеграм") >= 0
                        || s.indexOf("OnionGram") >= 0
                        || s.indexOf("exteraGram") >= 0
                        || s.indexOf("AyuGram") >= 0
                        || s.indexOf("Cherrygram") >= 0
                        || s.indexOf("CherryGram") >= 0;
        if (!hasHit) {
            return s;
        }

        String out = s;
        if (out.indexOf("telegram.org/dl") >= 0) {
            out = out.replace("https://telegram.org/dl", "https://t.me/onion_gramm");
            out = out.replace("telegram.org/dl", "t.me/onion_gramm");
        }
        if (out.indexOf("Telegram") >= 0) {
            out = replaceTelegramBoundarySafe(out);
        }
        if (out.indexOf("Телеграм") >= 0 || out.indexOf("телеграм") >= 0) {
            for (int i = 0; i < RU_FORMS.length; i++) {
                String form = RU_FORMS[i];
                if (out.indexOf(form) >= 0) {
                    out = out.replace(form, "onionGram");
                }
            }
        }
        for (int i = 0; i < BRAND_FORMS.length; i++) {
            String form = BRAND_FORMS[i];
            if (out.indexOf(form) >= 0) {
                out = out.replace(form, "onionGram");
            }
        }
        return out;
    }

    private static String replaceTelegramBoundarySafe(String s) {
        final String needle = "Telegram";
        final int nLen = needle.length();
        final int len = s.length();
        int idx = s.indexOf(needle);
        if (idx < 0) {
            return s;
        }
        StringBuilder sb = null;
        int last = 0;
        while (idx >= 0) {
            int after = idx + nLen;
            boolean skip = false;
            if (idx > 0 && s.charAt(idx - 1) == '.') {
                skip = true;
            } else if (after + 3 <= len) {
                char c0 = s.charAt(after);
                if (c0 == '.') {
                    if (startsWithAt(s, after, ".org")
                            || startsWithAt(s, after, ".me")
                            || startsWithAt(s, after, ".dog")
                            || startsWithAt(s, after, ".com")) {
                        skip = true;
                    }
                }
            }
            if (!skip) {
                if (sb == null) {
                    sb = new StringBuilder(len + 16);
                }
                sb.append(s, last, idx);
                sb.append("onionGram");
                last = after;
            }
            idx = s.indexOf(needle, after);
        }
        if (sb == null) {
            return s;
        }
        sb.append(s, last, len);
        return sb.toString();
    }

    private static boolean startsWithAt(String s, int offset, String prefix) {
        int pLen = prefix.length();
        if (offset + pLen > s.length()) {
            return false;
        }
        for (int i = 0; i < pLen; i++) {
            if (s.charAt(offset + i) != prefix.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
