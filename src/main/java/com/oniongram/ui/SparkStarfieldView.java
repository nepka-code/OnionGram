package com.oniongram.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import com.oniongram.OnionConfig;
import java.lang.reflect.Field;
import java.util.Random;

/**
 * Dual-mode animated atmospheric backdrop for OnionGram:
 *  - SPARK theme (default): Pure AMOLED #000000 + twinkling parallax stars + shooting meteors.
 *  - WINTER theme: Deep winter night #040812 + softly falling, swaying snowflakes & frost bokeh.
 *  - Mode 1 (opaqueBackground=true): Full backdrop for OnionGram screens.
 *  - Mode 2 (opaqueBackground=false, 100% touch-passthrough): Live floating stars or falling snow
 *    directly over Telegram's LaunchActivity (chat list, chats, settings).
 */
public final class SparkStarfieldView extends View implements OnionLiquidGlass.BackdropProvider {

    private static final int PARTICLE_COUNT = 96;
    private static final int METEOR_COUNT = 3;
    private static final int TAG_SPARK_OVERLAY = 0x53504152;
    private static final float BACKDROP_SCALE = 0.33f;

    private final boolean opaqueBackground;
    private boolean winterMode;
    private boolean lightStars = false;
    private boolean staticBackdropOnly = false;
    private boolean darkBackdrop = true;
    private int accentColor = 0xFF8B5CF6;

    private Bitmap backdropBmp;
    private Canvas backdropCanvas;
    private final Paint nebulaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Runnable onBackdropFrame;

    private final float[] sx = new float[PARTICLE_COUNT];
    private final float[] sy = new float[PARTICLE_COUNT];
    private final float[] sr = new float[PARTICLE_COUNT];
    private final float[] sv = new float[PARTICLE_COUNT];
    private final float[] sp = new float[PARTICLE_COUNT];
    private final int[] sc = new int[PARTICLE_COUNT];

    private final float[] mx = new float[METEOR_COUNT];
    private final float[] my = new float[METEOR_COUNT];
    private final float[] mv = new float[METEOR_COUNT];

    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint meteorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint meteorTailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flakePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private ValueAnimator animator;
    private float tick = 0f;
    private long lastFrameNs = 0L;
    private float cachedNebulaR = -1f;

    public static SparkStarfieldView attachIfEnabled(FrameLayout rootOverlay, OnionTheme theme) {
        if (rootOverlay == null || theme == null) return null;
        OnionConfig cfg = OnionConfig.getInstance(rootOverlay.getContext());
        boolean anim = cfg.isSparkTheme() || cfg.isWinterTheme();
        if (!anim && !cfg.isLiquidGlass()) return null;
        SparkStarfieldView sf = new SparkStarfieldView(rootOverlay.getContext(), true);
        sf.setWinterMode(cfg.isWinterTheme());
        sf.staticBackdropOnly = !anim;
        sf.darkBackdrop = theme.dark;
        sf.accentColor = theme.accent;
        rootOverlay.addView(sf, 0, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        return sf;
    }

    public void setOnBackdropFrame(Runnable cb) {
        this.onBackdropFrame = cb;
    }

    @Override
    public Bitmap getBackdropBitmap() {
        return backdropBmp;
    }

    @Override
    public float getBackdropScale() {
        return BACKDROP_SCALE;
    }

    /**
     * Attaches or updates live Spark stars OR Winter falling snow directly on Telegram's LaunchActivity.
     */
    public static void syncWithTelegram(final Context ctx) {
        if (ctx == null) return;
        OnionConfig cfg = OnionConfig.getInstance(ctx);
        final boolean spark = cfg.isSparkTheme();
        final boolean winter = cfg.isWinterTheme();
        final boolean enabled = spark || winter;
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                Class<?> laCls = Class.forName("org.telegram.ui.LaunchActivity");
                Field instField = laCls.getField("instance");
                Object inst = instField.get(null);
                if (!(inst instanceof Activity)) return;
                Activity act = (Activity) inst;
                if (act.isFinishing()) return;
                ViewGroup content = act.findViewById(android.R.id.content);
                if (content == null) return;

                View existing = null;
                for (int i = 0; i < content.getChildCount(); i++) {
                    View ch = content.getChildAt(i);
                    if (Integer.valueOf(TAG_SPARK_OVERLAY).equals(ch.getTag())) {
                        existing = ch;
                        break;
                    }
                }
                if (enabled) {
                    if (existing == null) {
                        SparkStarfieldView overlay = new SparkStarfieldView(act, false);
                        overlay.setWinterMode(winter);
                        overlay.setTag(TAG_SPARK_OVERLAY);
                        overlay.setClickable(false);
                        overlay.setFocusable(false);
                        overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        content.addView(overlay, new FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                        ));
                    } else {
                        if (existing instanceof SparkStarfieldView) {
                            ((SparkStarfieldView) existing).setWinterMode(winter);
                        }
                        existing.setVisibility(View.VISIBLE);
                        existing.bringToFront();
                    }
                } else if (existing != null) {
                    content.removeView(existing);
                }
            } catch (Throwable ignored) {
            }
        });
    }

    public SparkStarfieldView(Context context) {
        this(context, true);
    }

    public SparkStarfieldView(Context context, boolean opaqueBackground) {
        super(context);
        this.opaqueBackground = opaqueBackground;
        this.winterMode = OnionConfig.getInstance(context).isWinterTheme();
        Random rnd = new Random(20261212L);
        int[] palette = {0xFFFFFFFF, 0xFFF4F4F5, 0xFFE4E4E7, 0xFFD4D4D8, 0xFFFFFFFF};
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            sx[i] = rnd.nextFloat();
            sy[i] = rnd.nextFloat();
            sr[i] = 0.8f + rnd.nextFloat() * (opaqueBackground ? 2.2f : 1.8f);
            sv[i] = 0.0003f + rnd.nextFloat() * 0.0012f;
            sp[i] = rnd.nextFloat() * 6.28f;
            sc[i] = palette[i % palette.length];
        }
        for (int i = 0; i < METEOR_COUNT; i++) {
            mx[i] = rnd.nextFloat();
            my[i] = rnd.nextFloat() * 0.65f;
            mv[i] = 0.0038f + rnd.nextFloat() * 0.0040f;
        }
        meteorPaint.setStrokeCap(Paint.Cap.ROUND);
        meteorTailPaint.setStrokeCap(Paint.Cap.ROUND);
        flakePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setWinterMode(boolean winter) {
        this.winterMode = winter;
        invalidate();
    }

    public void setLightStars(boolean light) {
        this.lightStars = light;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false; // Always 100% touch-passthrough
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (staticBackdropOnly) return;
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(10000);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                long now = System.nanoTime();
                long minIntervalNs = opaqueBackground ? 28_000_000L : 50_000_000L; // ~35fps screen, ~20fps chat overlay (GPU-safe!)
                if (now - lastFrameNs < minIntervalNs) return;
                lastFrameNs = now;

                int count = opaqueBackground ? PARTICLE_COUNT : 44;
                tick += 0.048f;
                if (winterMode) {
                    for (int i = 0; i < count; i++) {
                        sy[i] += sv[i] * 1.45f;
                        sx[i] += (float) Math.sin(tick * 0.8f + sp[i]) * 0.00055f;
                        if (sy[i] > 1.03f) {
                            sy[i] = -0.03f;
                            sx[i] = (sx[i] + 0.37f) % 1.0f;
                        }
                        if (sx[i] < 0f) sx[i] += 1f;
                        if (sx[i] > 1f) sx[i] -= 1f;
                    }
                } else {
                    for (int i = 0; i < count; i++) {
                        sy[i] -= sv[i];
                        sx[i] += sv[i] * 0.22f;
                        if (sy[i] < 0f) sy[i] += 1f;
                        if (sx[i] > 1f) sx[i] -= 1f;
                    }
                    for (int i = 0; i < METEOR_COUNT; i++) {
                        mx[i] += mv[i];
                        my[i] += mv[i] * 0.65f;
                        if (mx[i] > 1.35f || my[i] > 1.25f) {
                            mx[i] = -0.15f - (i * 0.32f);
                            my[i] = 0.04f + ((i * 0.23f) % 0.58f);
                        }
                    }
                }
                invalidate();
            });
            animator.start();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (animator == null) return;
        if (visibility == View.VISIBLE) {
            if (animator.isPaused()) animator.resume();
        } else {
            if (!animator.isPaused()) animator.pause();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (backdropBmp != null && !backdropBmp.isRecycled()) {
            backdropBmp.recycle();
            backdropBmp = null;
        }
        backdropCanvas = null;
    }

    private void drawAtmosphericScene(Canvas canvas, int w, int h, float d) {
        if (staticBackdropOnly && opaqueBackground) {
            // Pure exteraGram AMOLED black (dark) or clean iOS light gray (#F2F2F7) — zero red/blue blobs!
            canvas.drawColor(darkBackdrop ? 0xFF000000 : 0xFFF2F2F7);
            // Subtle monochrome architectural micro-grid so GPU Liquid Glass refraction bends crisp lines
            nebulaPaint.setShader(null);
            nebulaPaint.setStyle(Paint.Style.STROKE);
            nebulaPaint.setStrokeWidth(Math.max(1f, 0.7f * d));
            nebulaPaint.setColor(darkBackdrop ? 0x0BFFFFFF : 0x0D000000);
            float step = 28f * d;
            for (float x = step; x < w; x += step) canvas.drawLine(x, 0, x, h, nebulaPaint);
            for (float y = step; y < h; y += step) canvas.drawLine(0, y, w, y, nebulaPaint);
            nebulaPaint.setStyle(Paint.Style.FILL);
            return;
        }

        if (winterMode) {
            if (opaqueBackground) {
                // Clean pure AMOLED dark sky (no colored blue/red blobs)
                canvas.drawColor(0xFF000000);
            }
            float alphaScale = opaqueBackground ? 0.95f : 0.72f;
            int count = opaqueBackground ? PARTICLE_COUNT : 44;
            flakePaint.setStrokeWidth(1.1f * d);
            for (int i = 0; i < count; i++) {
                float x = sx[i] * w;
                float y = sy[i] * h;
                float r = sr[i] * d;
                float shimmer = 0.55f + 0.45f * (float) Math.sin(tick + sp[i]);
                int alpha = Math.max(40, Math.min(255, (int) (shimmer * 235 * alphaScale)));
                int col = (alpha << 24) | (i % 3 == 0 ? 0x00E4E4E7 : 0x00FFFFFF);
                if (i % 4 == 0 && r > 1.7f * d) {
                    flakePaint.setColor(col);
                    float arm = r * 2.0f;
                    float diagX = arm * 0.866f;
                    float diagY = arm * 0.5f;
                    canvas.drawLine(x, y - arm, x, y + arm, flakePaint);
                    canvas.drawLine(x - diagX, y - diagY, x + diagX, y + diagY, flakePaint);
                    canvas.drawLine(x - diagX, y + diagY, x + diagX, y - diagY, flakePaint);
                } else {
                    starPaint.setColor(col);
                    canvas.drawCircle(x, y, r, starPaint);
                }
            }
            return;
        }

        // SPARK MODE: Pure AMOLED #000000 + crisp monochrome twinkling stars & silver meteors (zero red/blue blobs!)
        if (opaqueBackground) {
            canvas.drawColor(lightStars ? 0xFFF2F2F7 : 0xFF000000);
            if (!lightStars) {
                // Cached zero-allocation monochrome light gradient translated on canvas
                float ox = w * (0.50f + (float) Math.sin(tick * 0.16f) * 0.08f);
                float oy = h * (0.28f + (float) Math.cos(tick * 0.14f) * 0.06f);
                float rad = Math.max(16f, w * 0.65f);
                if (Math.abs(rad - cachedNebulaR) > 2f) {
                    cachedNebulaR = rad;
                    nebulaPaint.setStyle(Paint.Style.FILL);
                    nebulaPaint.setShader(new RadialGradient(0f, 0f, rad, 0x16FFFFFF, 0x00000000, Shader.TileMode.CLAMP));
                }
                canvas.save();
                canvas.translate(ox, oy);
                canvas.drawCircle(0f, 0f, rad, nebulaPaint);
                canvas.restore();
            }
        }

        float alphaScale = opaqueBackground ? (lightStars ? 0.42f : 1.0f) : 0.65f;
        int count = opaqueBackground ? PARTICLE_COUNT : 44;
        for (int i = 0; i < count; i++) {
            float twinkle = 0.40f + 0.60f * (float) Math.sin(tick + sp[i]);
            int alpha = Math.max(24, Math.min(255, (int) (twinkle * 240 * alphaScale)));
            int c = lightStars ? 0xFF18181B : sc[i];
            float x = sx[i] * w;
            float y = sy[i] * h;
            float r = sr[i] * d;
            if (!lightStars && r > 2.0f * d) {
                glowPaint.setColor((Math.max(8, alpha / 4) << 24) | (c & 0x00FFFFFF));
                canvas.drawCircle(x, y, r * 2.1f, glowPaint);
            }
            starPaint.setColor((alpha << 24) | (c & 0x00FFFFFF));
            canvas.drawCircle(x, y, r, starPaint);
        }

        if (!lightStars) {
            int headAlpha = opaqueBackground ? 0xCC : 0x84;
            int tailAlpha = opaqueBackground ? 0x44 : 0x2A;
            meteorPaint.setStrokeWidth(1.5f * d);
            meteorPaint.setColor((headAlpha << 24) | 0x00E4E4E7);
            meteorTailPaint.setStrokeWidth(1.0f * d);
            meteorTailPaint.setColor((tailAlpha << 24) | 0x00A1A1AA);
            for (int i = 0; i < METEOR_COUNT; i++) {
                float x = mx[i] * w;
                float y = my[i] * h;
                if (x > -50 && x < w + 50 && y > -50 && y < h + 50) {
                    float midX = x - 18f * d;
                    float midY = y - 11.5f * d;
                    float endX = x - 44f * d;
                    float endY = y - 28f * d;
                    canvas.drawLine(midX, midY, endX, endY, meteorTailPaint);
                    canvas.drawLine(x, y, midX, midY, meteorPaint);
                }
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (canvas == null) return;
        try {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float d = getResources().getDisplayMetrics().density;
            drawAtmosphericScene(canvas, w, h, d);

            // Update 1/3-res offscreen backdrop bitmap so AGSL Liquid Glass cards refract live stars & nebulae
            if (opaqueBackground && OnionLiquidGlass.isAgslSupported()) {
                int bw = Math.max(16, Math.round(w * BACKDROP_SCALE));
                int bh = Math.max(16, Math.round(h * BACKDROP_SCALE));
                if (backdropBmp == null || backdropBmp.isRecycled() || backdropBmp.getWidth() != bw || backdropBmp.getHeight() != bh) {
                    if (backdropBmp != null && !backdropBmp.isRecycled()) backdropBmp.recycle();
                    try {
                        backdropBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                        backdropCanvas = new Canvas(backdropBmp);
                    } catch (Throwable ignored) {
                        backdropBmp = null;
                        backdropCanvas = null;
                    }
                }
                if (backdropCanvas != null) {
                    drawAtmosphericScene(backdropCanvas, bw, bh, d * BACKDROP_SCALE);
                    if (onBackdropFrame != null) {
                        onBackdropFrame.run();
                    }
                }
            }
        } catch (Throwable ignored) {}
    }
}
