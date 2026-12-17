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
 * Custom 60/120fps animated intro hero for OnionGram featuring the new textured squircle logo,
 * smooth levitation, breathing glow aura, rotating Tor/Onion orbital rings, and speed particles.
 */
public final class OnionIntroView extends View {

    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF logoRect = new RectF();
    private final Path clipPath = new Path();
    private Bitmap logoBitmap;

    private ValueAnimator animator;
    private float phase = 0f;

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
        setLayerType(LAYER_TYPE_SOFTWARE, null);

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
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float cx = w * 0.5f;
        float cy = h * 0.5f;

        // Smooth levitation & gentle breathing scale
        float bobY = (float) Math.sin(phase) * 6.5f * d;
        float pulse = 0.5f + 0.5f * (float) Math.sin(phase * 2f);
        float logoSize = Math.min(w, h) * 0.62f;
        float half = logoSize * 0.5f;
        float corner = logoSize * 0.25f;

        // 1. Neutral monochrome breathing ambient glow behind real textured OnionGram icon
        float auraR = half * (1.36f + 0.10f * pulse);
        glowPaint.setShader(new RadialGradient(
                cx, cy + bobY, auraR,
                new int[]{0x38E4E4E7, 0x16A1A1AA, 0x00000000},
                new float[]{0.0f, 0.56f, 1.0f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(cx, cy + bobY, auraR, glowPaint);

        // 2. Two clean monochrome orbital rings
        float ringR1 = half * 1.24f;
        ringPaint.setStrokeWidth(1.5f * d);
        ringPaint.setColor(0x30E4E4E7);
        canvas.save();
        canvas.rotate((float) Math.toDegrees(phase), cx, cy + bobY);
        RectF r1 = new RectF(cx - ringR1, cy + bobY - ringR1, cx + ringR1, cy + bobY + ringR1);
        canvas.drawArc(r1, -30f, 130f, false, ringPaint);
        canvas.drawArc(r1, 150f, 110f, false, ringPaint);
        canvas.restore();

        float ringR2 = half * 1.38f;
        ringPaint2.setStrokeWidth(1.1f * d);
        ringPaint2.setColor(0x20A1A1AA);
        canvas.save();
        canvas.rotate((float) -Math.toDegrees(phase * 0.7f), cx, cy + bobY);
        RectF r2 = new RectF(cx - ringR2, cy + bobY - ringR2, cx + ringR2, cy + bobY + ringR2);
        canvas.drawArc(r2, 20f, 90f, false, ringPaint2);
        canvas.drawArc(r2, 210f, 80f, false, ringPaint2);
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

        // 4. Soft elevation shadow underneath
        shadowPaint.setColor(0x38000000);
        shadowPaint.setShadowLayer(16f * d, 0f, 10f * d, 0x44000000);
        logoRect.set(cx - half, cy + bobY - half, cx + half, cy + bobY + half);
        canvas.drawRoundRect(logoRect, corner, corner, shadowPaint);

        // 5. Crisp new OnionGram squircle artwork
        canvas.save();
        clipPath.reset();
        clipPath.addRoundRect(logoRect, corner, corner, Path.Direction.CW);
        canvas.clipPath(clipPath);
        if (logoBitmap != null && !logoBitmap.isRecycled()) {
            canvas.drawBitmap(logoBitmap, null, logoRect, bmpPaint);
        } else {
            Paint fb = new Paint(Paint.ANTI_ALIAS_FLAG);
            fb.setShader(new LinearGradient(
                    logoRect.left, logoRect.top, logoRect.right, logoRect.bottom,
                    0xFF3E3F44, 0xFF17181B, Shader.TileMode.CLAMP));
            canvas.drawRect(logoRect, fb);
        }
        canvas.restore();

        // 6. Subtle glass rim highlight
        borderPaint.setStrokeWidth(1.4f * d);
        canvas.drawRoundRect(logoRect, corner, corner, borderPaint);
    }
}
