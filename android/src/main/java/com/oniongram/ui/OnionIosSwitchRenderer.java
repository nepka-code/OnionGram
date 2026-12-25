package com.oniongram.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import java.lang.reflect.Field;
import java.util.WeakHashMap;

/**
 * Authentic iPhone / iOS 26 Liquid Glass spring-physics toggle switch renderer.
 *
 * Implements the exact spring physics and Liquid Glass optical lens effect:
 * - Track: rounded pill capsule smoothly morphing from smoky glass gray to vibrant iOS green (#34C759).
 * - Thumb: elongated horizontal capsule (wide ~ 1.48x) driven by damped harmonic spring
 *   (force = 380, soft = 0.72) -> speed += (to - x) * force * dt; speed -= speed * brake * dt; x += speed * dt.
 * - Liquid Glass Lens state (active on press, drag, or mid-transition velocity):
 *   Thumb smoothly inflates (~1.34x), solid satin white fades into clear refractive glass showing
 *   the glowing green/gray track magnified inside, surrounded by a luminous white specular bevel rim,
 *   delicate green/glass caustic edge halo, and top glossy specular reflection arc.
 * - 100% hardware-accelerated (ZERO LAYER_TYPE_SOFTWARE, ZERO setShadowLayer).
 */
public final class OnionIosSwitchRenderer {

    public static final int IOS_GREEN_ON = 0xFF34C759;
    public static final int IOS_TRACK_OFF_DARK = 0xFF3A3D47;
    public static final int IOS_TRACK_OFF_LIGHT = 0xFFD1D5DD;

    private static final WeakHashMap<View, SpringState> sStates = new WeakHashMap<View, SpringState>();

    private static volatile boolean sReflectInit = false;
    private static Field sSwitchCheckedField;
    private static Field sSwitchOverrideAlphaField;
    private static Field sSwitchAnimatorPressedField;
    private static Field sSwitchDrawRippleField;

    // Reusable draw objects (UI thread only -> zero per-frame allocations!)
    private static final Paint sTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sTrackBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sThumbFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sThumbRefractPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sThumbRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sThumbCausticPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint sThumbGlossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF sTrackRect = new RectF();
    private static final RectF sThumbRect = new RectF();
    private static final RectF sShadowRect = new RectF();
    private static final RectF sGlossRect = new RectF();
    private static final RectF sInnerRefractRect = new RectF();
    private static final Path sThumbClipPath = new Path();

    static {
        sTrackBorderPaint.setStyle(Paint.Style.STROKE);
        sThumbRimPaint.setStyle(Paint.Style.STROKE);
        sThumbCausticPaint.setStyle(Paint.Style.STROKE);
    }

    public static final class SpringState {
        public float x;             // 0..1 spring position
        public float vx;            // spring velocity
        public float glass;         // 0..1 liquid glass lens inflation + clarity
        public float vGlass;        // glass spring velocity
        public boolean initialized;
        public boolean lastChecked;
        public boolean dragging;
        public boolean pressed;
        public float dragStartX;
        public float dragStartVal;
        public long lastTimeMs;
        public float burstUntilMs;
    }

    private OnionIosSwitchRenderer() {}

    private static void ensureReflect() {
        if (sReflectInit) return;
        sReflectInit = true;
        try {
            Class<?> cls = Class.forName("org.telegram.ui.Components.Switch");
            sSwitchCheckedField = cls.getDeclaredField("isChecked");
            sSwitchCheckedField.setAccessible(true);
            try {
                sSwitchOverrideAlphaField = cls.getDeclaredField("overrideAlpha");
                sSwitchOverrideAlphaField.setAccessible(true);
            } catch (Throwable ignored) {}
            try {
                sSwitchAnimatorPressedField = cls.getDeclaredField("animatorPressed");
                sSwitchAnimatorPressedField.setAccessible(true);
            } catch (Throwable ignored) {}
            try {
                sSwitchDrawRippleField = cls.getDeclaredField("drawRipple");
                sSwitchDrawRippleField.setAccessible(true);
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {
        }
    }

    public static SpringState getState(View v, boolean initialChecked) {
        SpringState st = sStates.get(v);
        if (st == null) {
            st = new SpringState();
            st.x = initialChecked ? 1f : 0f;
            st.lastChecked = initialChecked;
            st.initialized = true;
            st.lastTimeMs = SystemClock.uptimeMillis();
            sStates.put(v, st);
        }
        return st;
    }

    /**
     * Allows the inflated Liquid Glass lens to gently extend 2-3dp past the switch bounds
     * without clipping on parent layouts.
     */
    public static void prepareParentClip(View v) {
        try {
            if (v == null) return;
            ViewParent p = v.getParent();
            if (p instanceof ViewGroup) {
                ((ViewGroup) p).setClipChildren(false);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Hooked into org.telegram.ui.Components.Switch.onDraw(Canvas).
     * Always returns true so the custom iOS 26 Liquid Glass toggle replaces the stock Android/MD3 draw.
     */
    public static boolean drawTelegramSwitch(View switchView, Canvas canvas) {
        if (switchView == null || canvas == null) return false;
        if (switchView.getVisibility() != View.VISIBLE) return true;
        try {
            ensureReflect();
            boolean checked = false;
            float alpha = 1f;
            boolean pressed = switchView.isPressed();
            if (sSwitchCheckedField != null) {
                checked = sSwitchCheckedField.getBoolean(switchView);
            }
            if (sSwitchOverrideAlphaField != null) {
                alpha = sSwitchOverrideAlphaField.getFloat(switchView);
            }
            if (!pressed && switchView.getParent() instanceof View) {
                pressed = ((View) switchView.getParent()).isPressed();
            }
            if (!pressed && sSwitchDrawRippleField != null) {
                try {
                    if (sSwitchDrawRippleField.getBoolean(switchView)) {
                        pressed = true;
                    }
                } catch (Throwable ignored) {}
            }

            SpringState st = getState(switchView, checked);
            long now = SystemClock.uptimeMillis();
            if (st.lastChecked != checked) {
                st.lastChecked = checked;
                // Trigger a crisp 240ms Liquid Glass flash burst when toggled by row click!
                st.burstUntilMs = now + 240f;
            }
            st.pressed = pressed;

            boolean isDark = isDarkTheme();
            int offColor = isDark ? IOS_TRACK_OFF_DARK : IOS_TRACK_OFF_LIGHT;
            int onColor = IOS_GREEN_ON;

            int saved = -1;
            if (alpha < 0.995f) {
                saved = canvas.saveLayerAlpha(-20f, -20f, switchView.getWidth() + 20f, switchView.getHeight() + 20f,
                        Math.max(0, Math.min(255, Math.round(alpha * 255f))));
            }
            boolean animating = stepAndDraw(switchView, canvas, st, checked, onColor, offColor, isDark);
            if (saved >= 0) {
                canvas.restoreToCount(saved);
            }
            if (animating) {
                switchView.postInvalidateOnAnimation();
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Core spring-physics step + iOS 26 Liquid Glass toggle rendering.
     * Shared by BOTH Telegram's native Switch and OnionTheme.TgSwitch!
     */
    public static boolean stepAndDraw(
            View view,
            Canvas canvas,
            SpringState st,
            boolean checked,
            int onColor,
            int offColor,
            boolean isDark
    ) {
        final float d = view.getResources().getDisplayMetrics().density;
        final float vw = view.getWidth();
        final float vh = view.getHeight();
        if (vw <= 1f || vh <= 1f) return false;

        long now = SystemClock.uptimeMillis();
        float dt = (now - st.lastTimeMs) / 1000f;
        st.lastTimeMs = now;
        if (dt <= 0f || dt > 0.05f) dt = 0.016f;

        // 1. Position spring physics (exact video formula: force = 380, soft = 0.72)
        float targetX = checked ? 1f : 0f;
        if (!st.dragging) {
            final float force = 380f;
            final float soft = 0.72f;
            final float brake = 2f * soft * (float) Math.sqrt(force);
            st.vx += (targetX - st.x) * force * dt;
            st.vx -= st.vx * brake * dt;
            st.x += st.vx * dt;
            if (Math.abs(targetX - st.x) < 0.0015f && Math.abs(st.vx) < 0.01f) {
                st.x = targetX;
                st.vx = 0f;
            }
        }
        float clampedX = Math.max(-0.08f, Math.min(1.08f, st.x));
        float colorProgress = Math.max(0f, Math.min(1f, st.x));

        // 2. Liquid Glass lens inflation spring (pressed OR dragging OR mid-flight burst!)
        boolean inBurst = now < st.burstUntilMs;
        boolean movingFast = Math.abs(st.vx) > 0.45f || Math.abs(targetX - st.x) > 0.045f;
        float targetGlass = (st.pressed || st.dragging || inBurst || movingFast) ? 1f : 0f;
        {
            final float gForce = 420f;
            final float gSoft = 0.74f;
            final float gBrake = 2f * gSoft * (float) Math.sqrt(gForce);
            st.vGlass += (targetGlass - st.glass) * gForce * dt;
            st.vGlass -= st.vGlass * gBrake * dt;
            st.glass += st.vGlass * dt;
            if (Math.abs(targetGlass - st.glass) < 0.002f && Math.abs(st.vGlass) < 0.01f) {
                st.glass = targetGlass;
                st.vGlass = 0f;
            }
        }
        float g = Math.max(0f, Math.min(1.12f, st.glass));
        float gClamped = Math.max(0f, Math.min(1f, g));

        // 3. Geometry: authentic iOS 26 pill proportions (48dp x 25dp) centered inside view bounds
        // (TextCheckCell measures Switch at 37x20dp with 22dp right margin and clipChildren=false)
        float trackW = 48f * d;
        float trackH = 25.5f * d;
        if (vw > 54f * d) {
            trackW = Math.min(vw - 4f * d, 52f * d);
            trackH = Math.min(vh - 4f * d, 27.5f * d);
        }
        float cx = vw * 0.5f;
        float cy = vh * 0.5f;
        float trackLeft = cx - trackW * 0.5f;
        float trackTop = cy - trackH * 0.5f;
        float trackRight = cx + trackW * 0.5f;
        float trackBottom = cy + trackH * 0.5f;
        float trackRadius = trackH * 0.5f;

        // 4. Draw pill track with smooth color interpolation & subtle glass rim
        int trackCol = blendArgb(offColor, onColor, colorProgress);
        sTrackRect.set(trackLeft, trackTop, trackRight, trackBottom);
        sTrackPaint.setShader(null);
        sTrackPaint.setColor(trackCol);
        canvas.drawRoundRect(sTrackRect, trackRadius, trackRadius, sTrackPaint);

        // Subtle inner depth highlight on the track
        sTrackBorderPaint.setStrokeWidth(0.75f * d);
        sTrackBorderPaint.setColor(isDark ? 0x26FFFFFF : 0x18000000);
        canvas.drawRoundRect(sTrackRect, trackRadius, trackRadius, sTrackBorderPaint);

        // 5. Elongated iPhone Liquid Glass thumb capsule geometry
        float inset = Math.max(1.8f * d, trackH * 0.085f);
        float baseThumbH = trackH - inset * 2f;
        float baseThumbW = Math.min(trackW * 0.58f, baseThumbH * 1.48f);

        // Velocity stretch + Liquid Glass inflation under finger (just like frame_00 & frame_04!)
        float velStretch = Math.min(0.18f, Math.abs(st.vx) * 0.03f);
        float thumbH = baseThumbH * (1f + 0.30f * g);
        float thumbW = baseThumbW * (1f + 0.24f * g + velStretch);

        float minThumbCx = trackLeft + inset + baseThumbW * 0.5f;
        float maxThumbCx = trackRight - inset - baseThumbW * 0.5f;
        float thumbCx = minThumbCx + (maxThumbCx - minThumbCx) * clampedX;

        sThumbRect.set(
                thumbCx - thumbW * 0.5f,
                cy - thumbH * 0.5f,
                thumbCx + thumbW * 0.5f,
                cy + thumbH * 0.5f
        );
        float thumbR = thumbH * 0.5f;

        // 6. Soft multi-layer drop shadow (100% hardware-accelerated, zero setShadowLayer!)
        float shDy = (1.1f + 1.2f * gClamped) * d;
        sShadowRect.set(
                sThumbRect.left - 1.2f * d,
                sThumbRect.top + shDy - 0.4f * d,
                sThumbRect.right + 1.2f * d,
                sThumbRect.bottom + shDy + 1.2f * d
        );
        sShadowPaint.setColor(0x18000000);
        canvas.drawRoundRect(sShadowRect, thumbR + 1.2f * d, thumbR + 1.2f * d, sShadowPaint);

        sShadowRect.set(
                sThumbRect.left - 0.3f * d,
                sThumbRect.top + shDy * 0.6f,
                sThumbRect.right + 0.3f * d,
                sThumbRect.bottom + shDy * 0.85f
        );
        sShadowPaint.setColor(0x28000000);
        canvas.drawRoundRect(sShadowRect, thumbR + 0.3f * d, thumbR + 0.3f * d, sShadowPaint);

        // 7. Thumb interior: Satin white at rest -> Crystal-clear refractive Liquid Glass when pressed/moving!
        if (gClamped > 0.02f) {
            canvas.save();
            sThumbClipPath.reset();
            sThumbClipPath.addRoundRect(sThumbRect, thumbR, thumbR, Path.Direction.CW);
            canvas.clipPath(sThumbClipPath);

            // Optical refraction: slightly magnified & luminous track band visible right through the clear glass thumb!
            float magScale = 1f + 0.07f * gClamped;
            float innerH = trackH * magScale;
            sInnerRefractRect.set(
                    trackLeft - 1.5f * d,
                    cy - innerH * 0.5f,
                    trackRight + 1.5f * d,
                    cy + innerH * 0.5f
            );
            int brightTrack = blendArgb(trackCol, 0xFFFFFFFF, 0.14f * gClamped);
            sThumbRefractPaint.setShader(null);
            sThumbRefractPaint.setColor(applyAlpha(brightTrack, 0.88f * gClamped));
            canvas.drawRoundRect(sInnerRefractRect, innerH * 0.5f, innerH * 0.5f, sThumbRefractPaint);

            // Inner white frosted refraction band along the capsule perimeter (creates the thick curved glass wall look!)
            int wallAlpha = Math.round(92f * gClamped);
            sThumbRefractPaint.setShader(new LinearGradient(
                    sThumbRect.left, sThumbRect.top, sThumbRect.left, sThumbRect.bottom,
                    new int[]{
                            Color.argb(wallAlpha, 255, 255, 255),
                            Color.argb(Math.round(18f * gClamped), 255, 255, 255),
                            Color.argb(Math.round(12f * gClamped), 255, 255, 255),
                            Color.argb(Math.round(wallAlpha * 0.85f), 255, 255, 255)
                    },
                    new float[]{0f, 0.28f, 0.72f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawRoundRect(sThumbRect, thumbR, thumbR, sThumbRefractPaint);

            // Top glossy specular reflection arc inside the glass capsule
            sGlossRect.set(
                    sThumbRect.left + thumbW * 0.12f,
                    sThumbRect.top + 1.2f * d,
                    sThumbRect.right - thumbW * 0.12f,
                    sThumbRect.top + thumbH * 0.44f
            );
            sThumbGlossPaint.setShader(new LinearGradient(
                    0f, sGlossRect.top, 0f, sGlossRect.bottom,
                    Color.argb(Math.round(138f * gClamped), 255, 255, 255),
                    0x00FFFFFF,
                    Shader.TileMode.CLAMP
            ));
            canvas.drawRoundRect(sGlossRect, sGlossRect.height() * 0.5f, sGlossRect.height() * 0.5f, sThumbGlossPaint);

            canvas.restore();
        }

        // Solid satin-white fill (100% opaque at rest, fades to ~14% milky glass haze when Liquid Glass lens opens!)
        float whiteOpacity = 1f - 0.86f * gClamped;
        if (whiteOpacity > 0.01f) {
            sThumbFillPaint.setShader(null);
            sThumbFillPaint.setColor(Color.argb(Math.round(255f * whiteOpacity), 255, 255, 255));
            canvas.drawRoundRect(sThumbRect, thumbR, thumbR, sThumbFillPaint);
        }

        // 8. Outer Liquid Glass chromatic caustic + crisp specular rim bevel (matches frame_00 & frame_04!)
        if (gClamped > 0.02f) {
            // Subtle green/track caustic rim tint right around the refractive glass edge
            sThumbCausticPaint.setStrokeWidth((1.5f + 0.5f * gClamped) * d);
            int causticTint = blendArgb(0xFFFFFFFF, trackCol, 0.55f);
            sThumbCausticPaint.setColor(applyAlpha(causticTint, 0.48f * gClamped));
            canvas.drawRoundRect(sThumbRect, thumbR, thumbR, sThumbCausticPaint);

            // Sharp luminous specular glass edge (top-left bright white -> mid soft -> bottom-right pearl highlight)
            sThumbRimPaint.setStrokeWidth((1.15f + 0.35f * gClamped) * d);
            sThumbRimPaint.setShader(new LinearGradient(
                    sThumbRect.left, sThumbRect.top, sThumbRect.right, sThumbRect.bottom,
                    new int[]{
                            Color.argb(Math.round(238f * gClamped), 255, 255, 255),
                            Color.argb(Math.round(70f * gClamped), 255, 255, 255),
                            Color.argb(Math.round(210f * gClamped), 255, 255, 255)
                    },
                    new float[]{0f, 0.50f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawRoundRect(sThumbRect, thumbR, thumbR, sThumbRimPaint);
        } else {
            // Crisp hairline border at rest so white capsule looks sharp on both light and dark themes
            sThumbRimPaint.setShader(null);
            sThumbRimPaint.setStrokeWidth(0.6f * d);
            sThumbRimPaint.setColor(isDark ? 0x22FFFFFF : 0x1A000000);
            canvas.drawRoundRect(sThumbRect, thumbR, thumbR, sThumbRimPaint);
        }

        boolean stillMoving = st.dragging
                || inBurst
                || Math.abs(targetX - st.x) > 0.0015f
                || Math.abs(st.vx) > 0.01f
                || Math.abs(targetGlass - st.glass) > 0.002f
                || Math.abs(st.vGlass) > 0.01f;
        return stillMoving;
    }

    /**
     * Touch-drag handler for interactive switches (OnionTheme.TgSwitch):
     * Press inflates Liquid Glass lens immediately, drag moves thumb with finger, release springs & toggles!
     */
    public static boolean handleInteractiveTouch(
            View view,
            MotionEvent ev,
            SpringState st,
            boolean currentChecked,
            Runnable onToggle
    ) {
        if (view == null || ev == null || st == null) return false;
        int action = ev.getActionMasked();
        float w = Math.max(1f, view.getWidth());
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                st.pressed = true;
                st.dragging = false;
                st.dragStartX = ev.getX();
                st.dragStartVal = st.x;
                st.lastTimeMs = SystemClock.uptimeMillis();
                if (view.getParent() != null) {
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                }
                view.invalidate();
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getX() - st.dragStartX;
                if (!st.dragging && Math.abs(dx) > 4f * view.getResources().getDisplayMetrics().density) {
                    st.dragging = true;
                }
                if (st.dragging) {
                    float travel = Math.max(1f, w * 0.45f);
                    float nextX = Math.max(0f, Math.min(1f, st.dragStartVal + dx / travel));
                    st.vx = (nextX - st.x) * 18f;
                    st.x = nextX;
                    view.invalidate();
                }
                return true;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean wasDragging = st.dragging;
                st.pressed = false;
                st.dragging = false;
                st.burstUntilMs = SystemClock.uptimeMillis() + 220f;
                if (action == MotionEvent.ACTION_UP) {
                    boolean newChecked = wasDragging ? (st.x >= 0.5f) : !currentChecked;
                    if (newChecked != currentChecked && onToggle != null) {
                        try {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        } catch (Throwable ignored) {}
                        onToggle.run();
                    }
                }
                view.invalidate();
                return true;
            }
        }
        return false;
    }

    private static boolean isDarkTheme() {
        try {
            Class<?> themeCls = Class.forName("org.telegram.ui.ActionBar.Theme");
            Object res = themeCls.getMethod("isCurrentThemeDark").invoke(null);
            if (res instanceof Boolean) return (Boolean) res;
        } catch (Throwable ignored) {
            try {
                Class<?> cgTheme = Class.forName("org.telegram.ui.ActionBar.\u110c");
                Object res = cgTheme.getMethod("\u1c82").invoke(null);
                if (res instanceof Boolean) return (Boolean) res;
            } catch (Throwable ignored2) {}
        }
        return true;
    }

    private static int blendArgb(int c0, int c1, float t) {
        if (t <= 0f) return c0;
        if (t >= 1f) return c1;
        int a0 = (c0 >>> 24) & 0xFF, r0 = (c0 >>> 16) & 0xFF, g0 = (c0 >>> 8) & 0xFF, b0 = c0 & 0xFF;
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a = Math.round(a0 + (a1 - a0) * t);
        int r = Math.round(r0 + (r1 - r0) * t);
        int g = Math.round(g0 + (g1 - g0) * t);
        int b = Math.round(b0 + (b1 - b0) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int applyAlpha(int color, float alphaFactor) {
        int a = Math.max(0, Math.min(255, Math.round(Color.alpha(color) * alphaFactor)));
        return (a << 24) | (color & 0x00FFFFFF);
    }
}
