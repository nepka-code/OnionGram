package com.oniongram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import com.oniongram.OnionConfig;
import java.lang.reflect.Method;

/**
 * Draws customizable festive & stylish rings + miniature badges (🎄, ❄️, ✨, ⭐, 👑, 🔥, 💎, 🌸, 💧)
 * around user & chat avatars in Telegram's DialogCell and BackupImageView!
 * Zero-allocation in draw path for buttery-smooth 120Hz scrolling.
 */
public final class OnionAvatarDecor {

    public static final String[][] RING_PRESETS = {
            {"none", "Без кольца", "○"},
            {"winter_tree", "Ёлочка (Зима)", "🎄"},
            {"winter_snow", "Снежинка", "❄️"},
            {"garland", "Гирлянда", "✨"},
            {"spark_star", "Звезда Spark", "⭐"},
            {"liquid_glass", "Liquid Glass", "💧"},
            {"crown", "Корона VIP", "👑"},
            {"fire", "Огонь", "🔥"},
            {"neon", "Неон", "💎"},
            {"sakura", "Сакура", "🌸"}
    };

    private static volatile String cachedStyle = "none";
    private static volatile long lastCheckMs = 0L;

    private static final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static Method mGetX, mGetY, mGetW, mGetH;
    private static boolean methodsResolved = false;

    static {
        ringPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStyle(Paint.Style.STROKE);
        badgeBgPaint.setStyle(Paint.Style.FILL);
        badgeTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    private OnionAvatarDecor() {}

    public static void refresh(Context ctx) {
        if (ctx == null) return;
        try {
            cachedStyle = OnionConfig.getInstance(ctx).getAvatarRingStyle();
            lastCheckMs = System.currentTimeMillis();
        } catch (Throwable ignored) {}
    }

    private static String getStyle(Context ctx) {
        long now = System.currentTimeMillis();
        if (ctx != null && now - lastCheckMs > 1500L) {
            refresh(ctx);
        }
        return cachedStyle;
    }

    /** Called from DialogCell.smali right after avatarImage.draw(canvas). */
    public static void drawOnReceiver(Object receiver, Canvas canvas) {
        if (receiver == null || canvas == null) return;
        String style = cachedStyle;
        if (style == null || "none".equals(style)) return;
        try {
            if (!methodsResolved) {
                Class<?> cls = receiver.getClass();
                mGetX = cls.getMethod("getImageX");
                mGetY = cls.getMethod("getImageY");
                mGetW = cls.getMethod("getImageWidth");
                mGetH = cls.getMethod("getImageHeight");
                methodsResolved = true;
            }
            float x = (Float) mGetX.invoke(receiver);
            float y = (Float) mGetY.invoke(receiver);
            float w = (Float) mGetW.invoke(receiver);
            float h = (Float) mGetH.invoke(receiver);
            if (w < 48f || h < 48f || Math.abs(w - h) > w * 0.25f) return;
            drawRing(canvas, x + w * 0.5f, y + h * 0.5f, Math.min(w, h) * 0.5f, style);
        } catch (Throwable ignored) {}
    }

    /** Called from BackupImageView.smali right after imageReceiver.draw(canvas). */
    public static void drawOnView(View view, Canvas canvas) {
        if (view == null || canvas == null) return;
        String style = getStyle(view.getContext());
        if (style == null || "none".equals(style)) return;
        int w = view.getWidth();
        int h = view.getHeight();
        float d = view.getResources().getDisplayMetrics().density;
        // Only decorate square avatar-sized views (28dp..96dp) — skip tiny icons & large photos!
        float minPx = 28f * d;
        float maxPx = 96f * d;
        if (w < minPx || h < minPx || w > maxPx || h > maxPx) return;
        if (Math.abs(w - h) > Math.max(w, h) * 0.12f) return;
        drawRing(canvas, w * 0.5f, h * 0.5f, Math.min(w, h) * 0.5f - 1.5f * d, style);
    }

    private static void drawRing(Canvas canvas, float cx, float cy, float radius, String style) {
        if (radius <= 6f) return;
        int ringColor;
        int glowColor;
        String badge;

        switch (style) {
            case "winter_tree":
                ringColor = 0xFF7DD3FC;
                glowColor = 0x5538BDF8;
                badge = "🎄";
                break;
            case "winter_snow":
                ringColor = 0xFFE0F2FE;
                glowColor = 0x5593C5FD;
                badge = "❄️";
                break;
            case "garland":
                ringColor = 0xFFFDE047;
                glowColor = 0x55FACC15;
                badge = "✨";
                break;
            case "spark_star":
                ringColor = 0xFFE4E4E7;
                glowColor = 0x55FFFFFF;
                badge = "⭐";
                break;
            case "liquid_glass":
                ringColor = 0xCCFFFFFF;
                glowColor = 0x44A5F3FC;
                badge = "";
                break;
            case "crown":
                ringColor = 0xFFFBBF24;
                glowColor = 0x55F59E0B;
                badge = "👑";
                break;
            case "fire":
                ringColor = 0xFFFB923C;
                glowColor = 0x55EA580C;
                badge = "🔥";
                break;
            case "neon":
                ringColor = 0xFF22D3EE;
                glowColor = 0x55A855F7;
                badge = "💎";
                break;
            case "sakura":
                ringColor = 0xFFF9A8D4;
                glowColor = 0x55EC4899;
                badge = "🌸";
                break;
            default:
                return;
        }

        float strokeW = Math.max(2.2f, radius * 0.085f);
        glowPaint.setStrokeWidth(strokeW * 2.1f);
        glowPaint.setColor(glowColor);
        canvas.drawCircle(cx, cy, radius, glowPaint);

        ringPaint.setStrokeWidth(strokeW);
        ringPaint.setColor(ringColor);
        canvas.drawCircle(cx, cy, radius, ringPaint);

        if (!badge.isEmpty()) {
            float bx = cx + radius * 0.72f;
            float by = cy + radius * 0.72f;
            float br = Math.max(8f, radius * 0.34f);
            badgeBgPaint.setColor(0xD80A0A0C);
            canvas.drawCircle(bx, by, br, badgeBgPaint);
            badgeTextPaint.setColor(Color.WHITE);
            badgeTextPaint.setTextSize(br * 1.35f);
            float baseline = by - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f;
            canvas.drawText(badge, bx, baseline, badgeTextPaint);
        }
    }
}
