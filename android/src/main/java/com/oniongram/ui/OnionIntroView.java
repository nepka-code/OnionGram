package com.oniongram.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

/**
 * 100% hardware-accelerated (RenderNode/iBlur3 safe!) animated intro & settings hero for onionGram:
 * Displays the original textured onionGram squircle cover (intro_ayugram_logo) with smooth levitation,
 * breathing ambient aura, rotating orbital rings, floating silver particles, and crisp glass rim.
 */
public final class OnionIntroView extends View {

    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dropShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF logoRect = new RectF();
    private final RectF arcRect1 = new RectF();
    private final RectF arcRect2 = new RectF();
    private final Path clipPath = new Path();
    private Bitmap logoBitmap;

    private float cachedAuraR = -1f;
    private float cachedShadowR = -1f;
    private ValueAnimator animator;
    private float phase = 0f;
    private long lastFrameNs = 0L;

    public static void attach(FrameLayout container) {
        if (container == null) return;
        try {
            Context ctx = container.getContext();
            float d = ctx.getResources().getDisplayMetrics().density;
            OnionIntroView view = new OnionIntroView(ctx);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    Math.round(240 * d),
                    Math.round(200 * d),
                    Gravity.CENTER
            );
            container.addView(view, lp);
        } catch (Throwable ignored) {
        }
    }

    public OnionIntroView(Context context) {
        super(context);
        // Hardware-safe layer (NO LAYER_TYPE_SOFTWARE / NO setShadowLayer so BasePreferencesActivity RenderNode never crashes!)
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);

        ringPaint2.setStyle(Paint.Style.STROKE);
        ringPaint2.setStrokeCap(Paint.Cap.ROUND);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setColor(0x40FFFFFF);

        try {
            int resId = context.getResources().getIdentifier(
                    "intro_ayugram_logo", "drawable", context.getPackageName());
            if (resId != 0) {
                logoBitmap = BitmapFactory.decodeResource(context.getResources(), resId);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2.0));
            animator.setDuration(5400);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                long now = System.nanoTime();
                if (now - lastFrameNs < 24_000_000L) return;
                lastFrameNs = now;
                phase = (Float) a.getAnimatedValue();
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
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (canvas == null) return;
        try {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            float d = getResources().getDisplayMetrics().density;
            float cx = w * 0.5f;
            float cy = h * 0.5f;

            float bobY = (float) Math.sin(phase) * 6.0f * d;
            float pulse = 0.5f + 0.5f * (float) Math.sin(phase * 2f);
            float logoSize = Math.min(w, h) * 0.62f;
            float half = logoSize * 0.5f;
            float corner = logoSize * 0.25f;

            // 1. Breathing ambient glow (cached RadialGradient — zero per-frame allocations)
            float auraR = Math.max(8f, half * 1.40f);
            if (Math.abs(auraR - cachedAuraR) > 1f) {
                cachedAuraR = auraR;
                glowPaint.setShader(new RadialGradient(
                        0f, 0f, auraR,
                        new int[]{0x38E4E4E7, 0x16A1A1AA, 0x00000000},
                        new float[]{0.0f, 0.56f, 1.0f},
                        Shader.TileMode.CLAMP
                ));
            }
            canvas.save();
            canvas.translate(cx, cy + bobY);
            float auraScale = 0.96f + 0.08f * pulse;
            canvas.scale(auraScale, auraScale);
            canvas.drawCircle(0f, 0f, auraR, glowPaint);
            canvas.restore();

            // 2. Two clean monochrome orbital rings
            float ringR1 = half * 1.24f;
            ringPaint.setStrokeWidth(1.5f * d);
            ringPaint.setColor(0x30E4E4E7);
            canvas.save();
            canvas.rotate((float) Math.toDegrees(phase), cx, cy + bobY);
            arcRect1.set(cx - ringR1, cy + bobY - ringR1, cx + ringR1, cy + bobY + ringR1);
            canvas.drawArc(arcRect1, -30f, 130f, false, ringPaint);
            canvas.drawArc(arcRect1, 150f, 110f, false, ringPaint);
            canvas.restore();

            float ringR2 = half * 1.38f;
            ringPaint2.setStrokeWidth(1.1f * d);
            ringPaint2.setColor(0x20A1A1AA);
            canvas.save();
            canvas.rotate((float) -Math.toDegrees(phase * 0.7f), cx, cy + bobY);
            arcRect2.set(cx - ringR2, cy + bobY - ringR2, cx + ringR2, cy + bobY + ringR2);
            canvas.drawArc(arcRect2, 20f, 90f, false, ringPaint2);
            canvas.drawArc(arcRect2, 210f, 80f, false, ringPaint2);
            canvas.restore();

            // 3. Neutral silver-white floating light particles
            for (int i = 0; i < 6; i++) {
                float t = ((phase / (float) (Math.PI * 2.0)) + i / 6f) % 1f;
                float px = cx - half * (0.6f + t * 0.85f) + (i % 3) * 14f * d;
                float py = cy + bobY + half * (0.55f + t * 0.75f) - (i % 2) * 12f * d;
                int alpha = (int) (Math.sin(t * Math.PI) * 135);
                particlePaint.setColor(Color.argb(Math.max(0, Math.min(255, alpha)), 228, 228, 231));
                canvas.drawCircle(px, py, (1.6f + (i % 2)) * d, particlePaint);
            }

            // 4. Hardware-safe soft drop shadow underneath squircle
            float shR = Math.max(8f, half * 1.18f);
            if (Math.abs(shR - cachedShadowR) > 1f) {
                cachedShadowR = shR;
                dropShadowPaint.setShader(new RadialGradient(
                        0f, 0f, shR,
                        new int[]{0x55000000, 0x22000000, 0x00000000},
                        new float[]{0f, 0.65f, 1f},
                        Shader.TileMode.CLAMP
                ));
            }
            canvas.save();
            canvas.translate(cx, cy + bobY + 8f * d);
            canvas.drawCircle(0f, 0f, shR, dropShadowPaint);
            canvas.restore();

            // 5. Original textured onionGram squircle artwork
            logoRect.set(cx - half, cy + bobY - half, cx + half, cy + bobY + half);
            canvas.save();
            clipPath.reset();
            clipPath.addRoundRect(logoRect, corner, corner, Path.Direction.CW);
            canvas.clipPath(clipPath);
            if (logoBitmap != null && !logoBitmap.isRecycled()) {
                canvas.drawBitmap(logoBitmap, null, logoRect, bmpPaint);
            } else {
                fallbackPaint.setShader(new LinearGradient(
                        logoRect.left, logoRect.top, logoRect.right, logoRect.bottom,
                        0xFF3E3F44, 0xFF17181B, Shader.TileMode.CLAMP));
                canvas.drawRect(logoRect, fallbackPaint);
            }
            canvas.restore();

            // 6. Subtle glass rim highlight
            borderPaint.setStrokeWidth(1.4f * d);
            canvas.drawRoundRect(logoRect, corner, corner, borderPaint);
        } catch (Throwable ignored) {}
    }
}
