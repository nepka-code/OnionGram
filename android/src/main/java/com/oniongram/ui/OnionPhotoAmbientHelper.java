package com.oniongram.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.TextureView;
import android.view.View;
import android.widget.Toast;

import com.oniongram.OnionConfig;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Full-Backdrop Adaptive Ambient Glow for ANY opened photo or video in PhotoViewer.
 * Fills the ENTIRE black letterbox area (100% of top, bottom, left, right background)
 * with smooth multi-zone ambient colors sampled live from the photo or playing video,
 * while keeping the photo/video itself 100% crisp and untouched.
 * Toggleable directly from PhotoViewer's 3-dots overflow menu.
 */
public final class OnionPhotoAmbientHelper {

    public static final int MENU_ID_AMBIENT_GLOW = 9901;

    private static int cachedBmpHash = 0;
    private static int targetTop = 0;
    private static int targetBottom = 0;
    private static int targetLeft = 0;
    private static int targetRight = 0;
    private static int targetCenter = 0;

    // Smoothly interpolated live colors for silky video scene transitions
    private static int curTop = 0;
    private static int curBottom = 0;
    private static int curLeft = 0;
    private static int curRight = 0;
    private static int curCenter = 0;

    private static long lastVideoSampleMs = 0L;
    private static boolean lastWasVideo = false;
    private static int lastBmpW = 0;
    private static int lastBmpH = 0;

    private static final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF mediaRect = new RectF();

    // Cached Field handles for zero per-frame reflection overhead
    private static volatile boolean pvFieldsResolved = false;
    private static Field fVideoTex;
    private static Field fAspectLayout;
    private static Field fCenterImage;
    private static Field fScale;
    private static Field fTransX;
    private static Field fTransY;
    private static Field fBgDrawable;

    public static String getMenuTitle(Context ctx) {
        boolean on = ctx == null || OnionConfig.getInstance(ctx).isPhotoAmbientGlowEnabled();
        return on ? "Подсветка фона: Вкл" : "Подсветка фона: Выкл";
    }

    public static boolean handleMenuClick(int id, Object photoViewer, Context ctx) {
        if (id != MENU_ID_AMBIENT_GLOW) return false;
        if (ctx == null) return true;
        OnionConfig cfg = OnionConfig.getInstance(ctx);
        boolean next = !cfg.isPhotoAmbientGlowEnabled();
        cfg.setPhotoAmbientGlowEnabled(next);
        Toast.makeText(ctx, next ? "Подсветка фона включена" : "Подсветка фона выключена", Toast.LENGTH_SHORT).show();
        try {
            Object container = getFieldSlow(photoViewer, "containerView");
            if (container instanceof View) {
                ((View) container).invalidate();
            }
        } catch (Throwable ignored) {}
        return true;
    }

    private static void resolveFieldsOnce(Object photoViewer) {
        if (pvFieldsResolved || photoViewer == null) return;
        Class<?> c = photoViewer.getClass();
        fVideoTex = findField(c, "videoTextureView");
        fAspectLayout = findField(c, "aspectRatioFrameLayout");
        fCenterImage = findField(c, "centerImage");
        fScale = findField(c, "scale");
        fTransX = findField(c, "translationX");
        fTransY = findField(c, "translationY");
        fBgDrawable = findField(c, "backgroundDrawable");
        pvFieldsResolved = true;
    }

    /**
     * Called during PhotoViewer$FrameLayoutDrawer.onDraw(Canvas):
     * Fills the ENTIRE black area around/behind the photo or video with rich adaptive color glow!
     */
    public static void drawAmbientGlow(Canvas canvas, View container, Object photoViewer) {
        if (canvas == null || container == null || photoViewer == null) return;
        try {
            Context ctx = container.getContext();
            if (ctx == null || !OnionConfig.getInstance(ctx).isPhotoAmbientGlowEnabled()) return;

            int w = container.getWidth();
            int h = container.getHeight();
            if (w <= 0 || h <= 0) return;

            resolveFieldsOnce(photoViewer);

            // Sync opacity with PhotoViewer's black backdrop alpha (smooth fade during open/dismiss swipe!)
            float bgAlpha = 1f;
            if (fBgDrawable != null) {
                Object bg = fBgDrawable.get(photoViewer);
                if (bg instanceof Drawable) {
                    int a = ((Drawable) bg).getAlpha();
                    if (a <= 4) return;
                    bgAlpha = a / 255f;
                }
            }

            if (!updateColorsFromPhotoViewer(photoViewer)) return;

            // Smooth color interpolation (fast snap on photo change, silky flow on video playback)
            float blend = lastWasVideo ? 0.22f : 1.0f;
            if (curTop == 0) blend = 1.0f;
            curTop = lerpColor(curTop, targetTop, blend);
            curBottom = lerpColor(curBottom, targetBottom, blend);
            curLeft = lerpColor(curLeft, targetLeft, blend);
            curRight = lerpColor(curRight, targetRight, blend);
            curCenter = lerpColor(curCenter, targetCenter, blend);

            // For VIDEO: FrameLayoutDrawer.onDraw runs BEFORE dispatchDraw (child videoTextureView draws ON TOP),
            // so painting the full (0,0,w,h) canvas lights 100% of the entire black area around the video cleanly!
            // For PHOTO: PhotoViewer.onDraw just drew the photo on this canvas, so we clip OUT the exact
            // photo rectangle and fill 100% of the surrounding black letterbox area!
            boolean isVideoVisible = false;
            if (lastWasVideo && fAspectLayout != null) {
                Object af = fAspectLayout.get(photoViewer);
                if (af instanceof View && ((View) af).getVisibility() == View.VISIBLE
                        && ((View) af).getWidth() > 0 && ((View) af).getHeight() > 0) {
                    isVideoVisible = true;
                }
            }

            canvas.save();
            if (!isVideoVisible) {
                boolean hasRect = computePhotoMediaRect(photoViewer, w, h, mediaRect);
                if (hasRect) {
                    // Clip OUT the photo itself so ONLY the entire surrounding black area gets painted!
                    if (Build.VERSION.SDK_INT >= 26) {
                        canvas.clipOutRect(mediaRect);
                    } else {
                        // API 24-25 fallback: draw the 4 surrounding black regions cleanly
                        drawAmbientInRects(canvas, w, h, bgAlpha, mediaRect);
                        canvas.restore();
                        return;
                    }
                } else {
                    canvas.restore();
                    return;
                }
            }

            drawFullAmbientMesh(canvas, w, h, bgAlpha);
            canvas.restore();

            // Keep live ambient flow updating smoothly while video plays
            if (isVideoVisible && container.isAttachedToWindow() && container.isShown()) {
                container.postInvalidateDelayed(90L);
            }
        } catch (Throwable ignored) {}
    }

    private static void drawAmbientInRects(Canvas canvas, int w, int h, float bgAlpha, RectF hole) {
        if (hole.top > 0) {
            canvas.save();
            canvas.clipRect(0, 0, w, hole.top);
            drawFullAmbientMesh(canvas, w, h, bgAlpha);
            canvas.restore();
        }
        if (hole.bottom < h) {
            canvas.save();
            canvas.clipRect(0, hole.bottom, w, h);
            drawFullAmbientMesh(canvas, w, h, bgAlpha);
            canvas.restore();
        }
        if (hole.left > 0) {
            canvas.save();
            canvas.clipRect(0, Math.max(0, hole.top), hole.left, Math.min(h, hole.bottom));
            drawFullAmbientMesh(canvas, w, h, bgAlpha);
            canvas.restore();
        }
        if (hole.right < w) {
            canvas.save();
            canvas.clipRect(hole.right, Math.max(0, hole.top), w, Math.min(h, hole.bottom));
            drawFullAmbientMesh(canvas, w, h, bgAlpha);
            canvas.restore();
        }
    }

    /**
     * Paints a rich, edge-to-edge full-screen ambient color mesh across 100% of the black area:
     *  1. Full vertical 3-stop gradient (topColor -> centerColor -> bottomColor)
     *  2. Full horizontal side wash (leftColor -> transparent -> rightColor)
     *  3. Dual soft luminous radial glows (upper & lower) for authentic Apple/YouTube Ambient depth!
     */
    private static void drawFullAmbientMesh(Canvas canvas, int w, int h, float bgAlpha) {
        int aMain = Math.round(218f * bgAlpha);
        int aMid = Math.round(190f * bgAlpha);
        int aSide = Math.round(135f * bgAlpha);
        int aOrb = Math.round(145f * bgAlpha);

        // 1. Full-area vertical ambient gradient filling 100% of the black region
        fillPaint.setShader(new LinearGradient(
                0f, 0f, 0f, h,
                new int[]{
                        withAlpha(curTop, aMain),
                        withAlpha(curCenter, aMid),
                        withAlpha(curBottom, aMain)
                },
                new float[]{0f, 0.50f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, w, h, fillPaint);

        // 2. Full-width horizontal side ambient wash
        fillPaint.setShader(new LinearGradient(
                0f, 0f, w, 0f,
                new int[]{
                        withAlpha(curLeft, aSide),
                        withAlpha(curCenter, 0),
                        withAlpha(curRight, aSide)
                },
                new float[]{0f, 0.50f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, w, h, fillPaint);

        // 3. Soft luminous radial glow orbs bleeding naturally from the photo/video into top & bottom areas
        float orbR = Math.max(w, h) * 0.62f;
        fillPaint.setShader(new RadialGradient(
                w * 0.5f, h * 0.22f, orbR,
                new int[]{withAlpha(curTop, aOrb), withAlpha(curTop, 0)},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, w, h, fillPaint);

        fillPaint.setShader(new RadialGradient(
                w * 0.5f, h * 0.78f, orbR,
                new int[]{withAlpha(curBottom, aOrb), withAlpha(curBottom, 0)},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, w, h, fillPaint);

        fillPaint.setShader(null);
    }

    /**
     * Computes exact on-screen fitted rect of PhotoViewer's displayed photo
     * accounting for aspect ratio, zoom scale, and pan translation.
     */
    private static boolean computePhotoMediaRect(Object photoViewer, int viewW, int viewH, RectF out) {
        try {
            int bw = lastBmpW;
            int bh = lastBmpH;
            if (fCenterImage != null) {
                Object imgRec = fCenterImage.get(photoViewer);
                if (imgRec != null) {
                    try {
                        Object rw = imgRec.getClass().getMethod("getBitmapWidth").invoke(imgRec);
                        Object rh = imgRec.getClass().getMethod("getBitmapHeight").invoke(imgRec);
                        if (rw instanceof Number && rh instanceof Number) {
                            int w0 = ((Number) rw).intValue();
                            int h0 = ((Number) rh).intValue();
                            if (w0 > 0 && h0 > 0) {
                                bw = w0;
                                bh = h0;
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            }
            if (bw <= 0 || bh <= 0) return false;

            float scale = 1f;
            float tx = 0f;
            float ty = 0f;
            if (fScale != null) scale = Math.max(0.1f, fScale.getFloat(photoViewer));
            if (fTransX != null) tx = fTransX.getFloat(photoViewer);
            if (fTransY != null) ty = fTransY.getFloat(photoViewer);

            float fit = Math.min((float) viewW / (float) bw, (float) viewH / (float) bh);
            float drawW = bw * fit * scale;
            float drawH = bh * fit * scale;
            float cx = viewW * 0.5f + tx;
            float cy = viewH * 0.5f + ty;

            // Inset by 1px to avoid any 1px black hairline seam between photo and glow
            out.set(cx - drawW * 0.5f + 1f, cy - drawH * 0.5f + 1f,
                    cx + drawW * 0.5f - 1f, cy + drawH * 0.5f - 1f);
            return out.width() > 4f && out.height() > 4f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean updateColorsFromPhotoViewer(Object photoViewer) {
        try {
            if (fVideoTex != null) {
                Object tv = fVideoTex.get(photoViewer);
                if (tv instanceof TextureView && ((TextureView) tv).isAvailable() && ((TextureView) tv).getVisibility() == View.VISIBLE) {
                    lastWasVideo = true;
                    long now = System.currentTimeMillis();
                    if (now - lastVideoSampleMs > 180L || targetTop == 0) {
                        Bitmap vbmp = ((TextureView) tv).getBitmap(24, 24);
                        if (vbmp != null) {
                            lastVideoSampleMs = now;
                            lastBmpW = vbmp.getWidth();
                            lastBmpH = vbmp.getHeight();
                            sampleZones(vbmp);
                            cachedBmpHash = 0;
                            vbmp.recycle();
                        }
                    }
                    if (targetTop != 0) return true;
                }
            }
        } catch (Throwable ignored) {}

        lastWasVideo = false;
        try {
            if (fCenterImage != null) {
                Object imgRec = fCenterImage.get(photoViewer);
                if (imgRec != null) {
                    Method m = imgRec.getClass().getMethod("getBitmap");
                    Object b = m.invoke(imgRec);
                    if (b instanceof Bitmap && !((Bitmap) b).isRecycled()) {
                        Bitmap bmp = (Bitmap) b;
                        int bw = bmp.getWidth();
                        int bh = bmp.getHeight();
                        if (bw >= 4 && bh >= 4) {
                            lastBmpW = bw;
                            lastBmpH = bh;
                            int hash = System.identityHashCode(bmp) ^ (bw * 31 + bh);
                            if (hash != cachedBmpHash) {
                                sampleZones(bmp);
                                cachedBmpHash = hash;
                            }
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return targetTop != 0;
    }

    private static void sampleZones(Bitmap bmp) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        int bandY = Math.max(1, bh / 4);
        int bandX = Math.max(1, bw / 4);
        targetTop = boostColor(avgRegion(bmp, 0, 0, bw, bandY));
        targetBottom = boostColor(avgRegion(bmp, 0, bh - bandY, bw, bh));
        targetLeft = boostColor(avgRegion(bmp, 0, 0, bandX, bh));
        targetRight = boostColor(avgRegion(bmp, bw - bandX, 0, bw, bh));
        targetCenter = boostCenterColor(avgRegion(bmp, bandX, bandY, bw - bandX, bh - bandY));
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
        if (count == 0) return 0xFF283044;
        return Color.rgb((int) (r / count), (int) (g / count), (int) (b / count));
    }

    private static int boostColor(int rgb) {
        float[] hsv = new float[3];
        Color.colorToHSV(rgb, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.38f + 0.08f);
        hsv[2] = Math.max(0.24f, Math.min(0.68f, hsv[2] * 1.05f));
        return Color.HSVToColor(hsv);
    }

    private static int boostCenterColor(int rgb) {
        float[] hsv = new float[3];
        Color.colorToHSV(rgb, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.25f + 0.05f);
        hsv[2] = Math.max(0.16f, Math.min(0.46f, hsv[2] * 0.85f));
        return Color.HSVToColor(hsv);
    }

    private static int lerpColor(int a, int b, float t) {
        if (t >= 0.99f || a == 0) return b;
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        return Color.rgb(
                Math.round(ar + (br - ar) * t),
                Math.round(ag + (bg - ag) * t),
                Math.round(ab + (bb - ab) * t)
        );
    }

    private static int withAlpha(int rgb, int a) {
        return (rgb & 0x00FFFFFF) | ((Math.max(0, Math.min(255, a)) & 0xFF) << 24);
    }

    private static Field findField(Class<?> c, String name) {
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static Object getFieldSlow(Object target, String name) {
        if (target == null) return null;
        Field f = findField(target.getClass(), name);
        if (f == null) return null;
        try { return f.get(target); } catch (Throwable t) { return null; }
    }
}
