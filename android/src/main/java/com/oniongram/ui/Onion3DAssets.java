package com.oniongram.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.io.InputStream;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Memory-safe cached loader for Bob-rendered 3D studio assets bundled in assets/onion_3d/:
 *  - spin_<type>.webp : 6x4 (24-frame) 360-degree raytraced 3D turntable sprite atlases
 *  - badge_<type>.png : high-res static 3D studio render fallback
 */
public final class Onion3DAssets {

    public static final int SPIN_COLS = 6;
    public static final int SPIN_ROWS = 4;
    public static final int SPIN_FRAMES = SPIN_COLS * SPIN_ROWS; // 24 frames (15 deg per step)

    // Keep up to 3 decoded 3D spin atlases (~18MB max) in memory; older ones auto-evict cleanly
    private static final LruCache<String, Bitmap> SPIN_CACHE = new LruCache<String, Bitmap>(3);
    private static final ConcurrentHashMap<String, Bitmap> STATIC_CACHE = new ConcurrentHashMap<String, Bitmap>();
    private static final ConcurrentHashMap<String, Boolean> MISSING = new ConcurrentHashMap<String, Boolean>();

    private Onion3DAssets() {}

    public static Bitmap getBadgeSpinAtlas(Context ctx, String badgeType) {
        if (ctx == null || badgeType == null || badgeType.isEmpty()) return null;
        String file = "spin_" + badgeType.toLowerCase() + ".webp";
        Bitmap cached = SPIN_CACHE.get(file);
        if (cached != null && !cached.isRecycled()) return cached;
        if (Boolean.TRUE.equals(MISSING.get(file))) return null;

        Bitmap bmp = decodeAsset(ctx, file);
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

        Bitmap bmp = decodeAsset(ctx, file);
        if (bmp != null) {
            STATIC_CACHE.put(file, bmp);
            return bmp;
        }
        MISSING.put(file, Boolean.TRUE);
        return null;
    }

    private static Bitmap decodeAsset(Context ctx, String file) {
        InputStream is = null;
        try {
            is = ctx.getApplicationContext().getAssets().open("onion_3d/" + file);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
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
