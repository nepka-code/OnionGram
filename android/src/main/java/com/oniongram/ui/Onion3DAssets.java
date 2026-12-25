package com.oniongram.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.InputStream;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lag-free async cached loader + hardware ColorMatrix recolor engine for Bob-rendered 3D assets:
 *  - spin_<type>.webp : 6x4 (24-frame) 360-degree raytraced 3D turntable sprite atlases
 *  - badge_<type>.png : static 3D studio render fallback
 *
 * Decodes asynchronously on a single background thread with inSampleSize=2 (4x lighter GPU texture
 * upload, zero main-thread stutter, smooth 60/120fps spin) and provides zero-allocation hardware
 * ColorMatrixColorFilter recoloring so any 3D model can be tinted live into any color.
 */
public final class Onion3DAssets {

    public static final int SPIN_COLS = 6;
    public static final int SPIN_ROWS = 4;
    public static final int SPIN_FRAMES = SPIN_COLS * SPIN_ROWS; // 24 frames (15 deg per step)

    private static final LruCache<String, Bitmap> SPIN_CACHE = new LruCache<String, Bitmap>(6);
    private static final ConcurrentHashMap<String, Bitmap> STATIC_CACHE = new ConcurrentHashMap<String, Bitmap>();
    private static final ConcurrentHashMap<String, Boolean> MISSING = new ConcurrentHashMap<String, Boolean>();
    private static final ConcurrentHashMap<Integer, ColorMatrixColorFilter> FILTER_CACHE = new ConcurrentHashMap<Integer, ColorMatrixColorFilter>();
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface LoadCallback {
        void onLoaded(Bitmap atlas);
    }

    private Onion3DAssets() {}

    public static Bitmap getCachedSpinAtlas(String badgeType) {
        if (badgeType == null || badgeType.isEmpty()) return null;
        String file = "spin_" + badgeType.toLowerCase() + ".webp";
        Bitmap cached = SPIN_CACHE.get(file);
        return (cached != null && !cached.isRecycled()) ? cached : null;
    }

    /**
     * Async non-blocking decode of the 24-frame 360° 3D turntable atlas.
     * Returns immediately if cached; otherwise decodes off-UI-thread and posts to callback.
     */
    public static void loadBadgeSpinAtlasAsync(Context ctx, String badgeType, final LoadCallback cb) {
        if (ctx == null || badgeType == null || badgeType.isEmpty()) {
            if (cb != null) cb.onLoaded(null);
            return;
        }
        final String file = "spin_" + badgeType.toLowerCase() + ".webp";
        Bitmap cached = SPIN_CACHE.get(file);
        if (cached != null && !cached.isRecycled()) {
            if (cb != null) cb.onLoaded(cached);
            return;
        }
        if (Boolean.TRUE.equals(MISSING.get(file))) {
            if (cb != null) cb.onLoaded(null);
            return;
        }
        final Context app = ctx.getApplicationContext();
        DECODER.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bmp = SPIN_CACHE.get(file);
                if (bmp == null || bmp.isRecycled()) {
                    bmp = decodeAssetScaled(app, file, 2);
                    if (bmp != null) {
                        SPIN_CACHE.put(file, bmp);
                    } else {
                        MISSING.put(file, Boolean.TRUE);
                    }
                }
                final Bitmap result = bmp;
                if (cb != null) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onLoaded(result);
                        }
                    });
                }
            }
        });
    }

    public static Bitmap getBadgeSpinAtlas(Context ctx, String badgeType) {
        if (ctx == null || badgeType == null || badgeType.isEmpty()) return null;
        String file = "spin_" + badgeType.toLowerCase() + ".webp";
        Bitmap cached = SPIN_CACHE.get(file);
        if (cached != null && !cached.isRecycled()) return cached;
        if (Boolean.TRUE.equals(MISSING.get(file))) return null;

        Bitmap bmp = decodeAssetScaled(ctx.getApplicationContext(), file, 2);
        if (bmp != null) {
            SPIN_CACHE.put(file, bmp);
            return bmp;
        }
        MISSING.put(file, Boolean.TRUE);
        return null;
    }

    public static Bitmap getBadgeBitmap(Context ctx, String badgeType) {
        if (ctx == null || badgeType == null || badgeType.isEmpty()) return null;
        String file = "badge_" + badgeType.toLowerCase() + ".png";
        Bitmap cached = STATIC_CACHE.get(file);
        if (cached != null && !cached.isRecycled()) return cached;
        if (Boolean.TRUE.equals(MISSING.get(file))) return null;

        Bitmap bmp = decodeAssetScaled(ctx.getApplicationContext(), file, 2);
        if (bmp != null) {
            STATIC_CACHE.put(file, bmp);
            return bmp;
        }
        MISSING.put(file, Boolean.TRUE);
        return null;
    }

    /**
     * Builds a cached hardware ColorMatrixColorFilter that recolors any Bob 3D model into
     * targetArgb while preserving studio specular highlights, shadows, and metallic depth.
     * Pass 0 to return null (original 3D material).
     */
    public static ColorMatrixColorFilter get3dTintFilter(int targetArgb) {
        if (targetArgb == 0) return null;
        int key = targetArgb | 0xFF000000;
        ColorMatrixColorFilter cached = FILTER_CACHE.get(key);
        if (cached != null) return cached;

        float tr = Color.red(key) / 255f;
        float tg = Color.green(key) / 255f;
        float tb = Color.blue(key) / 255f;

        // Preserve luminance contrast + white specular highlights while shifting albedo cleanly to (tr, tg, tb)
        // Output channel = lum * (0.35 + 1.05 * target) + subtle bright specular lift
        float rScale = 0.25f + 1.10f * tr;
        float gScale = 0.25f + 1.10f * tg;
        float bScale = 0.25f + 1.10f * tb;

        // Luminance weights (Rec.709) multiplied by target color + 22% original specular preservation
        float keep = 0.16f;
        float tint = 1f - keep;
        float[] mat = new float[]{
                keep + tint * 0.2126f * rScale, tint * 0.7152f * rScale, tint * 0.0722f * rScale, 0f, tr * 22f,
                tint * 0.2126f * gScale, keep + tint * 0.7152f * gScale, tint * 0.0722f * gScale, 0f, tg * 22f,
                tint * 0.2126f * bScale, tint * 0.7152f * bScale, keep + tint * 0.0722f * bScale, 0f, tb * 22f,
                0f, 0f, 0f, 1f, 0f
        };
        ColorMatrixColorFilter filter = new ColorMatrixColorFilter(new ColorMatrix(mat));
        FILTER_CACHE.put(key, filter);
        return filter;
    }

    private static Bitmap decodeAssetScaled(Context ctx, String file, int sampleSize) {
        InputStream is = null;
        try {
            is = ctx.getAssets().open("onion_3d/" + file);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            opts.inSampleSize = Math.max(1, sampleSize);
            return BitmapFactory.decodeStream(is, null, opts);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (is != null) {
                try { is.close(); } catch (Throwable ignored) {}
            }
        }
    }
}
