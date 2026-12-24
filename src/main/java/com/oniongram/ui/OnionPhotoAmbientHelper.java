package com.oniongram.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.TextureView;
import android.view.View;
import android.widget.Toast;

import com.oniongram.OnionConfig;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Adaptive edge color ambient glow for ANY opened photo or video in PhotoViewer.
 * Samples top, bottom, left, right edge colors of the currently displayed bitmap/video frame
 * and renders a smooth ambient edge glow around the screen borders.
 * Toggleable directly from PhotoViewer's 3-dots overflow menu.
 */
public final class OnionPhotoAmbientHelper {

    public static final int MENU_ID_AMBIENT_GLOW = 9901;

    private static int cachedBmpHash = 0;
    private static int cachedTop = 0;
    private static int cachedBottom = 0;
    private static int cachedLeft = 0;
    private static int cachedRight = 0;
    private static long lastVideoSampleMs = 0L;

    private static final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public static String getMenuTitle(Context ctx) {
        boolean on = ctx == null || OnionConfig.getInstance(ctx).isPhotoAmbientGlowEnabled();
        return on ? "Подсветка краёв: Вкл" : "Подсветка краёв: Выкл";
    }

    public static boolean handleMenuClick(int id, Object photoViewer, Context ctx) {
        if (id != MENU_ID_AMBIENT_GLOW) return false;
        if (ctx == null) return true;
        OnionConfig cfg = OnionConfig.getInstance(ctx);
        boolean next = !cfg.isPhotoAmbientGlowEnabled();
        cfg.setPhotoAmbientGlowEnabled(next);
        Toast.makeText(ctx, next ? "Подсветка краёв включена" : "Подсветка краёв выключена", Toast.LENGTH_SHORT).show();
        try {
            Object container = getField(photoViewer, "containerView");
            if (container instanceof View) {
                ((View) container).invalidate();
            }
        } catch (Throwable ignored) {}
        return true;
    }

    /**
     * Called during PhotoViewer container drawing to render adaptive color edges behind the photo/video.
     */
    public static void drawAmbientGlow(Canvas canvas, View container, Object photoViewer) {
        if (canvas == null || container == null || photoViewer == null) return;
        Context ctx = container.getContext();
        if (ctx == null || !OnionConfig.getInstance(ctx).isPhotoAmbientGlowEnabled()) return;

        int w = container.getWidth();
        int h = container.getHeight();
        if (w <= 0 || h <= 0) return;

        if (!updateColorsFromPhotoViewer(photoViewer)) return;

        float topH = Math.min(h * 0.34f, 340f);
        float botH = Math.min(h * 0.34f, 340f);
        float sideW = Math.min(w * 0.24f, 180f);

        // Top ambient edge
        edgePaint.setShader(new LinearGradient(0, 0, 0, topH,
                withAlpha(cachedTop, 165), withAlpha(cachedTop, 0), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, topH, edgePaint);

        // Bottom ambient edge
        edgePaint.setShader(new LinearGradient(0, h, 0, h - botH,
                withAlpha(cachedBottom, 165), withAlpha(cachedBottom, 0), Shader.TileMode.CLAMP));
        canvas.drawRect(0, h - botH, w, h, edgePaint);

        // Left ambient edge
        edgePaint.setShader(new LinearGradient(0, 0, sideW, 0,
                withAlpha(cachedLeft, 130), withAlpha(cachedLeft, 0), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, sideW, h, edgePaint);

        // Right ambient edge
        edgePaint.setShader(new LinearGradient(w, 0, w - sideW, 0,
                withAlpha(cachedRight, 130), withAlpha(cachedRight, 0), Shader.TileMode.CLAMP));
        canvas.drawRect(w - sideW, 0, w, h, edgePaint);

        edgePaint.setShader(null);
    }

    private static boolean updateColorsFromPhotoViewer(Object photoViewer) {
        try {
            Object tv = getField(photoViewer, "videoTextureView");
            if (tv instanceof TextureView && ((TextureView) tv).isAvailable()) {
                long now = System.currentTimeMillis();
                if (now - lastVideoSampleMs > 300L || cachedTop == 0) {
                    Bitmap vbmp = ((TextureView) tv).getBitmap(24, 24);
                    if (vbmp != null) {
                        lastVideoSampleMs = now;
                        sampleEdgeColors(vbmp);
                        cachedBmpHash = 0;
                        vbmp.recycle();
                    }
                }
                if (cachedTop != 0) return true;
            }
        } catch (Throwable ignored) {}

        try {
            Object imgRec = getField(photoViewer, "centerImage");
            if (imgRec != null) {
                Method m = imgRec.getClass().getMethod("getBitmap");
                Object b = m.invoke(imgRec);
                if (b instanceof Bitmap && !((Bitmap) b).isRecycled()) {
                    Bitmap bmp = (Bitmap) b;
                    if (bmp.getWidth() >= 4 && bmp.getHeight() >= 4) {
                        int hash = System.identityHashCode(bmp) ^ (bmp.getWidth() * 31 + bmp.getHeight());
                        if (hash != cachedBmpHash) {
                            sampleEdgeColors(bmp);
                            cachedBmpHash = hash;
                        }
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return cachedTop != 0;
    }

    private static void sampleEdgeColors(Bitmap bmp) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        cachedTop = boostColor(avgRegion(bmp, 0, 0, bw, Math.max(1, bh / 5)));
        cachedBottom = boostColor(avgRegion(bmp, 0, bh - Math.max(1, bh / 5), bw, bh));
        cachedLeft = boostColor(avgRegion(bmp, 0, 0, Math.max(1, bw / 5), bh));
        cachedRight = boostColor(avgRegion(bmp, bw - Math.max(1, bw / 5), 0, bw, bh));
    }

    private static int avgRegion(Bitmap bmp, int x0, int y0, int x1, int y1) {
        long r = 0, g = 0, b = 0;
        int count = 0;
        int stepX = Math.max(1, (x1 - x0) / 8);
        int stepY = Math.max(1, (y1 - y0) / 8);
        for (int y = y0; y < y1; y += stepY) {
            for (int x = x0; x < x1; x += stepX) {
                int px = bmp.getPixel(x, y);
                r += Color.red(px);
                g += Color.green(px);
                b += Color.blue(px);
                count++;
            }
        }
        if (count == 0) return 0xFF2A3242;
        return Color.rgb((int) (r / count), (int) (g / count), (int) (b / count));
    }

    private static int boostColor(int rgb) {
        float[] hsv = new float[3];
        Color.colorToHSV(rgb, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.35f + 0.08f); // richer ambient saturation
        hsv[2] = Math.max(0.28f, Math.min(0.85f, hsv[2] * 1.15f)); // visible even on dark photos
        return Color.HSVToColor(hsv);
    }

    private static int withAlpha(int rgb, int a) {
        return (rgb & 0x00FFFFFF) | ((a & 0xFF) << 24);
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
}
