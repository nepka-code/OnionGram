package com.oniongram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import com.oniongram.OnionConfig;
import com.oniongram.sync.OnionCloudSync;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 60/120fps Animated Profile Header Backdrop drawn directly inside ProfileActivity$TopView.onDraw().
 * Works both for own profile AND for OTHER onionGram users' profiles via OnionCloudSync!
 * Styles: "spark" (Звёздная пыль), "winter" (Зимний снег), "aurora" (Северное сияние),
 *         "nebula" (Космическая туманность), "matrix" (Кибер-поток), "none" (Выкл).
 */
public final class OnionProfileBackdrop {

    private static final Paint p1 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint p2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint p3 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path path = new Path();
    private static final java.util.WeakHashMap<View, String> styleCache = new java.util.WeakHashMap<View, String>();
    private static volatile long styleCacheResetAt = 0L;

    static {
        p1.setStyle(Paint.Style.FILL);
        p2.setStyle(Paint.Style.FILL);
        p3.setStyle(Paint.Style.STROKE);
        p3.setStrokeCap(Paint.Cap.ROUND);
    }

    private OnionProfileBackdrop() {}

    /**
     * Hook called at the end of ProfileActivity$TopView.onDraw(Canvas).
     */
    public static void drawOnProfileTopView(Object topViewObj, Canvas canvas) {
        if (!(topViewObj instanceof View) || canvas == null) return;
        View topView = (View) topViewObj;
        int w = topView.getWidth();
        int h = topView.getHeight();
        if (w <= 0 || h <= 0) return;

        try {
            Context ctx = topView.getContext();
            if (ctx == null) return;
            long now = SystemClock.uptimeMillis();
            if (now - styleCacheResetAt > 12000L) {
                styleCache.clear();
                styleCacheResetAt = now;
            }
            String style = styleCache.get(topView);
            if (style == null) {
                Object profileAct = getField(topViewObj, "this$0");
                if (profileAct == null) return;
                style = resolveBackdropStyle(ctx, profileAct);
                if (style == null) style = "none";
                styleCache.put(topView, style);
            }
            if ("none".equals(style)) return;

            float d = ctx.getResources().getDisplayMetrics().density;
            float t = (now % 12000L) / 12000f;
            float rad = (float) (t * Math.PI * 2.0);

            canvas.save();
            // Clip to header visible height
            float drawH = Math.min(h, Math.max(w * 0.72f, 260f * d));
            canvas.clipRect(0f, 0f, w, drawH);

            if ("aurora".equals(style)) {
                drawAurora(canvas, w, drawH, d, rad);
            } else if ("winter".equals(style)) {
                drawWinter(canvas, w, drawH, d, t, rad);
            } else if ("nebula".equals(style)) {
                drawNebula(canvas, w, drawH, d, rad);
            } else if ("matrix".equals(style)) {
                drawMatrix(canvas, w, drawH, d, t, rad);
            } else {
                drawSparkDust(canvas, w, drawH, d, t, rad);
            }

            canvas.restore();
            // Only schedule next frame while attached and visible on screen
            if (topView.isAttachedToWindow() && topView.isShown()) {
                topView.postInvalidateDelayed(50L);
            }
        } catch (Throwable ignored) {}
    }

    private static String resolveBackdropStyle(Context ctx, Object profileAct) {
        try {
            long uid = getLongField(profileAct, "userId");
            long cid = getLongField(profileAct, "chatId");
            if (uid == 0L && cid == 0L) return "none";

            boolean isOwn = false;
            if (uid != 0L) {
                Object uc = invokeNoArg(profileAct, "getUserConfig");
                if (uc != null) {
                    Object myId = invokeNoArg(uc, "getClientUserId");
                    if (myId instanceof Number && ((Number) myId).longValue() == uid) {
                        isOwn = true;
                    }
                }
            }
            if (isOwn) {
                return OnionConfig.getInstance(ctx).getProfileBackdropStyle();
            }

            // Look up other onionGram user's synced backdrop!
            OnionCloudSync.ensureInit(ctx);
            String uname = null;
            if (uid != 0L) {
                Object mc = invokeNoArg(profileAct, "getMessagesController");
                if (mc != null) {
                    Object user = invokeOneArg(mc, "getUser", Long.class, Long.valueOf(uid));
                    Object u = getField(user, "username");
                    if (u instanceof String) uname = (String) u;
                }
            }
            OnionCloudSync.UserProfileCosmetics c = OnionCloudSync.getUserCosmetics(uid != 0L ? uid : cid, uname);
            if (c != null && c.backdrop != null && !"none".equals(c.backdrop)) {
                return c.backdrop;
            }
        } catch (Throwable ignored) {}
        return "none";
    }

    private static void drawSparkDust(Canvas c, float w, float h, float d, float t, float rad) {
        // Subtle celestial aura at top center
        p1.setShader(new RadialGradient(w * 0.5f, h * 0.30f, w * 0.65f,
                new int[]{0x2E8B5CF6, 0x1638BDF8, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p1);
        p1.setShader(null);

        // 28 floating stardust particles
        for (int i = 0; i < 28; i++) {
            float seed = i * 1.61803f;
            float x = ((seed * 197.3f + (float) Math.sin(rad + seed) * 18f) % w + w) % w;
            float y = ((seed * 131.7f - t * h * (0.45f + (i % 3) * 0.22f)) % h + h) % h;
            float tw = 0.25f + 0.75f * Math.abs((float) Math.sin(rad * 2f + seed));
            float r = (1.2f + (i % 3) * 0.9f) * d;
            p2.setColor((i % 3 == 0) ? 0xFFFDE68A : ((i % 3 == 1) ? 0xFFC4B5FD : 0xFFFFFFFF));
            p2.setAlpha((int) (185 * tw));
            c.drawCircle(x, y, r, p2);
        }

        // 2 gentle diagonal micro-comets
        for (int k = 0; k < 2; k++) {
            float ct = (t * 1.8f + k * 0.5f) % 1f;
            float sx = w * (0.25f + k * 0.55f) + ct * w * 0.35f;
            float sy = h * (0.08f + k * 0.14f) + ct * h * 0.42f;
            float alpha = (float) Math.sin(ct * Math.PI);
            p3.setStrokeWidth(1.6f * d);
            p3.setShader(new LinearGradient(sx, sy, sx - 28f * d, sy - 20f * d,
                    0xCCFFFFFF, 0x00A78BFA, Shader.TileMode.CLAMP));
            p3.setAlpha((int) (200 * alpha));
            c.drawLine(sx, sy, sx - 28f * d, sy - 20f * d, p3);
        }
        p3.setShader(null);
    }

    private static void drawWinter(Canvas c, float w, float h, float d, float t, float rad) {
        p1.setShader(new RadialGradient(w * 0.5f, h * 0.22f, w * 0.70f,
                new int[]{0x2838BDF8, 0x10BAE6FD, 0x00000000},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p1);
        p1.setShader(null);

        for (int i = 0; i < 34; i++) {
            float seed = i * 2.17f;
            float speed = 0.5f + (i % 4) * 0.28f;
            float x = ((seed * 173.1f + (float) Math.sin(rad * speed + seed) * 24f * d) % w + w) % w;
            float y = ((seed * 97.3f + t * h * speed) % h + h) % h;
            float r = (1.3f + (i % 4) * 0.75f) * d;
            p2.setColor((i % 2 == 0) ? 0xFFFFFFFF : 0xFFBAE6FD);
            p2.setAlpha(110 + (i % 4) * 32);
            c.drawCircle(x, y, r, p2);
        }
    }

    private static void drawAurora(Canvas c, float w, float h, float d, float rad) {
        // 3 flowing northern-lights ribbons
        int[][] ribbonCols = {
                {0x0010B981, 0x4410B981, 0x3806B6D4, 0x008B5CF6},
                {0x008B5CF6, 0x3A38BDF8, 0x34A855F7, 0x0010B981},
                {0x0006B6D4, 0x3034D399, 0x26C084FC, 0x0006B6D4},
        };
        for (int rIdx = 0; rIdx < 3; rIdx++) {
            path.reset();
            float baseY = h * (0.24f + rIdx * 0.16f);
            float amp = (18f + rIdx * 8f) * d;
            float phaseOff = rIdx * 2.1f;
            path.moveTo(0f, h);
            for (int step = 0; step <= 16; step++) {
                float x = (w / 16f) * step;
                float nx = step / 16f;
                float y = baseY
                        + (float) Math.sin(nx * Math.PI * 2.2 + rad + phaseOff) * amp
                        + (float) Math.cos(nx * Math.PI * 3.5 - rad * 0.7f + phaseOff) * (amp * 0.45f);
                path.lineTo(x, y);
            }
            path.lineTo(w, h);
            path.close();

            p1.setShader(new LinearGradient(0, baseY - amp, w, baseY + 90f * d,
                    ribbonCols[rIdx], new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(path, p1);
        }
        p1.setShader(null);
    }

    private static void drawNebula(Canvas c, float w, float h, float d, float rad) {
        float x1 = w * (0.30f + 0.14f * (float) Math.sin(rad));
        float y1 = h * (0.32f + 0.08f * (float) Math.cos(rad));
        p1.setShader(new RadialGradient(x1, y1, w * 0.52f,
                new int[]{0x428B5CF6, 0x1A6366F1, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x1, y1, w * 0.52f, p1);

        float x2 = w * (0.72f - 0.14f * (float) Math.cos(rad));
        float y2 = h * (0.40f + 0.10f * (float) Math.sin(rad));
        p1.setShader(new RadialGradient(x2, y2, w * 0.48f,
                new int[]{0x38EC4899, 0x16F43F5E, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x2, y2, w * 0.48f, p1);
        p1.setShader(null);

        for (int i = 0; i < 18; i++) {
            float sx = ((i * 83.7f) % w);
            float sy = ((i * 47.3f) % (h * 0.85f));
            float tw = 0.2f + 0.8f * Math.abs((float) Math.sin(rad * 2f + i));
            p2.setColor(0xFFFFFFFF);
            p2.setAlpha((int) (180 * tw));
            c.drawCircle(sx, sy, (1.1f + (i % 2) * 0.7f) * d, p2);
        }
    }

    private static void drawMatrix(Canvas c, float w, float h, float d, float t, float rad) {
        int cols = 14;
        float colW = w / cols;
        p3.setStrokeWidth(1.5f * d);
        for (int i = 0; i < cols; i++) {
            float speed = 1f + (i % 3) * 0.55f;
            float headY = ((i * 53.7f + t * h * speed * 2f) % (h + 70f * d)) - 35f * d;
            float len = (28f + (i % 4) * 14f) * d;
            float x = colW * (i + 0.5f);
            p3.setShader(new LinearGradient(x, headY - len, x, headY,
                    0x0010B981, (i % 2 == 0) ? 0x6610B981 : 0x5538BDF8, Shader.TileMode.CLAMP));
            c.drawLine(x, headY - len, x, headY, p3);
        }
        p3.setShader(null);
    }

    private static Object getField(Object target, String name) {
        if (target == null) return null;
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static long getLongField(Object target, String name) {
        Object o = getField(target, name);
        return (o instanceof Number) ? ((Number) o).longValue() : 0L;
    }

    private static Object invokeNoArg(Object target, String name) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m.invoke(target);
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static Object invokeOneArg(Object target, String name, Class<?> paramType, Object arg) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name, paramType);
                m.setAccessible(true);
                return m.invoke(target, arg);
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
