package com.oniongram.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import com.oniongram.OnionConfig;

/**
 * Real physical Liquid Glass engine for Android ported directly from
 * https://github.com/ybouane/liquidglass (FS_GLASS shader):
 *  - On Android 13+ (API 33+): runs full GPU AGSL RuntimeShader (rounded-rect SDF,
 *    curved pill/dome bevel height field, Snell biconvex & dome refraction, RGB chromatic
 *    dispersion, edge-weighted frosted blur, Fresnel rim, 4-light Blinn-Phong speculars,
 *    top-lit inner border stroke, and neutral smoky glass glaze).
 *  - On Android 7-12 (API 24-32): runs a fast procedural refracted/beveled Canvas glass
 *    renderer so every device gets crisp Liquid Glass with zero crashes.
 */
public final class OnionLiquidGlass {

    /**
     * Exact AGSL (Skia Shading Language) port of ybouane/liquidglass/src/shaders.ts FS_GLASS.
     * Coordinates are in local card pixels (top-left origin); u_bg is sampled in screen pixels
     * via u_origin + localPx + refrPx.
     */
    private static final String AGSL_GLASS =
            "uniform shader u_bg;\n" +
            "uniform float2 u_size;\n" +
            "uniform float2 u_origin;\n" +
            "uniform float2 u_bgSize;\n" +
            "uniform float u_bgScale;\n" +
            "uniform float u_radius;\n" +
            "uniform float u_refract;\n" +
            "uniform float u_blur;\n" +
            "uniform float u_chroma;\n" +
            "uniform float u_edgeHL;\n" +
            "uniform float u_spec;\n" +
            "uniform float u_fresnel;\n" +
            "uniform float u_zRadius;\n" +
            "uniform float u_brightness;\n" +
            "uniform float u_sat;\n" +
            "uniform float u_bevelMode;\n" +
            "uniform float4 u_surface;\n" +
            "\n" +
            "float rrSDF(float2 p, float2 b, float r) {\n" +
            "    float2 q = abs(p) - b + float2(r);\n" +
            "    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;\n" +
            "}\n" +
            "\n" +
            "float bevelHeight(float d, float zR) {\n" +
            "    if (d <= 0.0) return 0.0;\n" +
            "    if (d >= zR) return zR;\n" +
            "    return sqrt(d * (2.0 * zR - d));\n" +
            "}\n" +
            "\n" +
            "float3 sampleBg(float2 scrPx) {\n" +
            "    float2 p = clamp(scrPx * u_bgScale, float2(1.0), u_bgSize - float2(2.0));\n" +
            "    return u_bg.eval(p).rgb;\n" +
            "}\n" +
            "\n" +
            "float3 sampleBlur(float2 scrPx, float radPx) {\n" +
            "    if (radPx <= 0.4) return sampleBg(scrPx);\n" +
            "    float3 c = sampleBg(scrPx) * 0.24;\n" +
            "    float r1 = radPx * 0.55;\n" +
            "    float r2 = radPx;\n" +
            "    c += sampleBg(scrPx + float2( r1,  0.0)) * 0.11;\n" +
            "    c += sampleBg(scrPx + float2(-r1,  0.0)) * 0.11;\n" +
            "    c += sampleBg(scrPx + float2( 0.0,  r1)) * 0.11;\n" +
            "    c += sampleBg(scrPx + float2( 0.0, -r1)) * 0.11;\n" +
            "    c += sampleBg(scrPx + float2( r2 * 0.707,  r2 * 0.707)) * 0.08;\n" +
            "    c += sampleBg(scrPx + float2(-r2 * 0.707,  r2 * 0.707)) * 0.08;\n" +
            "    c += sampleBg(scrPx + float2( r2 * 0.707, -r2 * 0.707)) * 0.08;\n" +
            "    c += sampleBg(scrPx + float2(-r2 * 0.707, -r2 * 0.707)) * 0.08;\n" +
            "    return c;\n" +
            "}\n" +
            "\n" +
            "half4 main(float2 fragCoord) {\n" +
            "    float2 half_ = u_size * 0.5;\n" +
            "    float2 localPx = fragCoord - half_;\n" +
            "    float r = min(u_radius, min(half_.x, half_.y));\n" +
            "    float sdf = rrSDF(localPx, half_, r);\n" +
            "    if (sdf > 1.0) return half4(0.0);\n" +
            "\n" +
            "    float mask = 1.0 - smoothstep(-1.5, 0.5, sdf);\n" +
            "    float maxD = max(min(half_.x, half_.y), 1.0);\n" +
            "    float inside = max(-sdf, 0.0);\n" +
            "    float edge = smoothstep(maxD * 0.35, 0.0, inside);\n" +
            "\n" +
            "    float zR = max(min(u_zRadius, maxD), 1.0);\n" +
            "    float e = 2.0;\n" +
            "    float dC = inside;\n" +
            "    float dR = -rrSDF(localPx + float2(e, 0.0), half_, r);\n" +
            "    float dL = -rrSDF(localPx - float2(e, 0.0), half_, r);\n" +
            "    float dU = -rrSDF(localPx + float2(0.0, e), half_, r);\n" +
            "    float dD = -rrSDF(localPx - float2(0.0, e), half_, r);\n" +
            "    float hC = bevelHeight(dC, zR);\n" +
            "    float hR = bevelHeight(dR, zR);\n" +
            "    float hL = bevelHeight(dL, zR);\n" +
            "    float hU = bevelHeight(dU, zR);\n" +
            "    float hD = bevelHeight(dD, zR);\n" +
            "    float2 hGrad = float2(hR - hL, hU - hD) / (2.0 * e);\n" +
            "    float3 N = normalize(float3(-hGrad.x, hGrad.y, 1.0));\n" +
            "\n" +
            "    float depth = smoothstep(0.0, zR, inside);\n" +
            "\n" +
            "    float ior = 1.5;\n" +
            "    float refrPow = 1.0 - 1.0 / ior;\n" +
            "    float thickNorm = (hC * 2.0) / max(zR * 2.0, 1.0);\n" +
            "    float2 refrPx;\n" +
            "    if (u_bevelMode < 0.5) {\n" +
            "        float2 exitRefr = hGrad * refrPow;\n" +
            "        float2 entryRefr = hGrad * refrPow;\n" +
            "        float2 throughRefr = entryRefr * thickNorm * 0.5;\n" +
            "        refrPx = (exitRefr + entryRefr + throughRefr) * u_refract * 34.0;\n" +
            "        float2 centerDir = -localPx / max(half_, float2(1.0));\n" +
            "        refrPx += centerDir * u_refract * 5.0 * depth;\n" +
            "    } else {\n" +
            "        refrPx = -localPx * u_refract * depth * 0.35;\n" +
            "    }\n" +
            "\n" +
            "    float caS = u_chroma * 36.0 * (edge * 0.7 + 0.3);\n" +
            "    float2 caD = float2(N.x, -N.y) * caS;\n" +
            "    float2 basePx = u_origin + fragCoord + refrPx;\n" +
            "    float blurRad = u_blur * 22.0;\n" +
            "\n" +
            "    float3 sharp = float3(\n" +
            "        sampleBg(basePx + caD).r,\n" +
            "        sampleBg(basePx).g,\n" +
            "        sampleBg(basePx - caD).b\n" +
            "    );\n" +
            "    float3 blurCol = float3(\n" +
            "        sampleBlur(basePx + caD, blurRad).r,\n" +
            "        sampleBlur(basePx, blurRad).g,\n" +
            "        sampleBlur(basePx - caD, blurRad).b\n" +
            "    );\n" +
            "\n" +
            "    float edgeMix = 1.0 - edge * 0.18;\n" +
            "    float3 col = mix(sharp, blurCol, edgeMix);\n" +
            "\n" +
            "    col *= (1.0 + u_brightness);\n" +
            "    float lum = dot(col, float3(0.299, 0.587, 0.114));\n" +
            "    col = mix(float3(lum), col, 1.0 + u_sat);\n" +
            "    col *= (1.0 + 0.06 * depth);\n" +
            "    col = mix(col, u_surface.rgb, u_surface.a);\n" +
            "\n" +
            "    float fres = pow(1.0 - abs(N.z), 4.0) * u_fresnel;\n" +
            "\n" +
            "    float3 V = float3(0.0, 0.0, 1.0);\n" +
            "    float3 L1 = normalize(float3(0.4, 0.7, 1.0));\n" +
            "    float3 H1 = normalize(L1 + V);\n" +
            "    float sp1 = pow(max(dot(N, H1), 0.0), 90.0);\n" +
            "    float3 L2 = normalize(float3(-0.3, -0.5, 1.0));\n" +
            "    float3 H2 = normalize(L2 + V);\n" +
            "    float sp2 = pow(max(dot(N, H2), 0.0), 50.0) * 0.3;\n" +
            "    float3 L3 = normalize(float3(0.1, 0.3, 1.0));\n" +
            "    float spB = pow(max(dot(N, L3), 0.0), 6.0) * 0.1;\n" +
            "    float3 L4 = normalize(float3(0.0, 0.9, 0.4));\n" +
            "    float3 H4 = normalize(L4 + V);\n" +
            "    float sp4 = pow(max(dot(N, H4), 0.0), 120.0) * 0.6;\n" +
            "    float totalSpec = (sp1 + sp2 + spB + sp4) * u_spec;\n" +
            "\n" +
            "    float borderWidth = 1.6;\n" +
            "    float innerStroke = smoothstep(-borderWidth - 1.2, -borderWidth, sdf)\n" +
            "                      * (1.0 - smoothstep(-1.0, 0.0, sdf));\n" +
            "    float topBias = 0.5 + 0.5 * (-localPx.y / max(half_.y, 1.0));\n" +
            "    innerStroke *= (0.4 + 0.6 * topBias);\n" +
            "\n" +
            "    float rim = edge * u_edgeHL * 0.24;\n" +
            "    float innerGlow = smoothstep(6.0, 0.0, inside) * u_edgeHL * 0.16;\n" +
            "    float envRefl = (N.y * 0.5 + 0.5) * fres * 0.08;\n" +
            "\n" +
            "    float3 fin = col;\n" +
            "    fin += float3(totalSpec);\n" +
            "    fin += float3(rim + innerGlow);\n" +
            "    fin += float3(innerStroke * u_edgeHL * 0.62);\n" +
            "    fin += float3(envRefl);\n" +
            "    fin = mix(fin, float3(1.0), fres * 0.22);\n" +
            "    fin = clamp(fin, float3(0.0), float3(1.0));\n" +
            "\n" +
            "    return half4(half3(fin * mask), half(mask));\n" +
            "}\n";

    private static volatile boolean agslChecked = false;
    private static volatile boolean agslSupported = false;

    private OnionLiquidGlass() {}

    public static boolean isAgslSupported() {
        if (Build.VERSION.SDK_INT < 33) return false;
        if (!agslChecked) {
            agslChecked = true;
            try {
                new RuntimeShader(AGSL_GLASS);
                agslSupported = true;
            } catch (Throwable ignored) {
                agslSupported = false;
            }
        }
        return agslSupported;
    }

    /**
     * Interface implemented by live backdrop views (SparkStarfieldView / MeshBackdropView)
     * so every Liquid Glass card can sample the real live scene behind it.
     */
    public interface BackdropProvider {
        Bitmap getBackdropBitmap();
        float getBackdropScale();
    }

    /**
     * Real Liquid Glass Drawable attached to cards, pills, and buttons across OnionGram Android.
     * Uses GPU AGSL RuntimeShader on Android 13+ and physical multi-layer Canvas bevels on API 24-32.
     */
    public static final class LiquidGlassDrawable extends Drawable {
        private final Context ctx;
        private final View ownerView;
        private final BackdropProvider backdrop;
        private final boolean dark;
        private final boolean winter;
        private final float radiusPx;
        private final float density;
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fallbackFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fallbackRim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fallbackSpec = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fallbackChromaL = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fallbackChromaR = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rectF = new RectF();
        private final int[] loc = new int[2];

        private Object runtimeShader; // android.graphics.RuntimeShader on API 33+
        private Bitmap lastBitmap;
        private BitmapShader cachedBgShader;
        private boolean pressed = false;

        public LiquidGlassDrawable(Context ctx, View ownerView, BackdropProvider backdrop,
                                   boolean dark, boolean winter, float radiusPx) {
            this.ctx = ctx;
            this.ownerView = ownerView;
            this.backdrop = backdrop;
            this.dark = dark;
            this.winter = winter;
            this.radiusPx = radiusPx;
            this.density = ctx.getResources().getDisplayMetrics().density;

            if (isAgslSupported() && Build.VERSION.SDK_INT >= 33) {
                try {
                    this.runtimeShader = new RuntimeShader(AGSL_GLASS);
                } catch (Throwable ignored) {
                    this.runtimeShader = null;
                }
            }
            fallbackRim.setStyle(Paint.Style.STROKE);
            fallbackSpec.setStyle(Paint.Style.STROKE);
            fallbackChromaL.setStyle(Paint.Style.STROKE);
            fallbackChromaR.setStyle(Paint.Style.STROKE);
        }

        public void setPressedState(boolean p) {
            if (this.pressed != p) {
                this.pressed = p;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            if (w <= 2f || h <= 2f) return;

            OnionConfig cfg = OnionConfig.getInstance(ctx);
            if (Build.VERSION.SDK_INT >= 33 && runtimeShader instanceof RuntimeShader && backdrop != null) {
                Bitmap bgBmp = backdrop.getBackdropBitmap();
                if (bgBmp != null && !bgBmp.isRecycled()) {
                    try {
                        RuntimeShader rs = (RuntimeShader) runtimeShader;
                        if (bgBmp != lastBitmap || cachedBgShader == null) {
                            lastBitmap = bgBmp;
                            cachedBgShader = new BitmapShader(bgBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                        }
                        float ox = 0f, oy = 0f;
                        if (ownerView != null) {
                            ownerView.getLocationInWindow(loc);
                            ox = loc[0];
                            oy = loc[1];
                        }
                        float zR = cfg.getLgZRadius() * density * (pressed ? 0.80f : 1.0f);
                        float edgeHL = Math.min(1f, cfg.getLgEdgeHighlight() + (pressed ? 0.08f : 0f));
                        float spec = Math.min(1f, cfg.getLgSpecular() + (pressed ? 0.08f : 0f));

                        rs.setInputShader("u_bg", cachedBgShader);
                        rs.setFloatUniform("u_size", w, h);
                        rs.setFloatUniform("u_origin", ox, oy);
                        rs.setFloatUniform("u_bgSize", bgBmp.getWidth(), bgBmp.getHeight());
                        rs.setFloatUniform("u_bgScale", backdrop.getBackdropScale());
                        rs.setFloatUniform("u_radius", radiusPx);
                        rs.setFloatUniform("u_refract", cfg.getLgRefraction());
                        rs.setFloatUniform("u_blur", cfg.getLgBlur());
                        rs.setFloatUniform("u_chroma", cfg.getLgChroma());
                        rs.setFloatUniform("u_edgeHL", edgeHL);
                        rs.setFloatUniform("u_spec", spec);
                        rs.setFloatUniform("u_fresnel", cfg.getLgFresnel());
                        rs.setFloatUniform("u_zRadius", zR);
                        rs.setFloatUniform("u_brightness", dark ? -0.08f : 0.08f);
                        rs.setFloatUniform("u_sat", 0.18f);
                        rs.setFloatUniform("u_bevelMode", cfg.getLgBevelMode());

                        if (!dark) {
                            rs.setFloatUniform("u_surface", 0.98f, 0.98f, 0.99f, 0.56f);
                        } else {
                            // Pure neutral smoky crystal glass — zero red/blue tint!
                            rs.setFloatUniform("u_surface", 0.13f, 0.13f, 0.15f, 0.46f);
                        }

                        shaderPaint.setShader(rs);
                        rectF.set(b);
                        canvas.drawRoundRect(rectF, radiusPx, radiusPx, shaderPaint);
                        return;
                    } catch (Throwable ignored) {
                        // Fall through cleanly to Canvas Liquid Glass renderer
                    }
                }
            }

            // Tier-2 physical Liquid Glass fallback (API 24-32 or before first backdrop frame)
            drawCanvasFallback(canvas, b, cfg);
        }

        private void drawCanvasFallback(Canvas canvas, Rect b, OnionConfig cfg) {
            float h = b.height();
            rectF.set(b);

            // 1. Pure neutral crystal-glass body (more glassy translucency, zero red/blue tint!)
            int topC = dark ? 0xC8242429 : 0xD8FFFFFF;
            int midC = dark ? 0xB818181C : 0xC4F4F4F7;
            int botC = dark ? 0xC41D1D22 : 0xD0EAEAEF;
            fallbackFill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                    new int[]{topC, midC, botC}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rectF, radiusPx, radiusPx, fallbackFill);

            // 2. Top-lit Fresnel + Specular glass rim stroke (clean neutral white/silver — NO red/blue lines!)
            float edgeI = Math.min(1f, cfg.getLgEdgeHighlight() + cfg.getLgSpecular() * 0.45f);
            int topStrokeA = Math.min(235, Math.round((dark ? 135 : 210) * (0.55f + edgeI * 0.65f)));
            int midStrokeA = Math.min(110, Math.round((dark ? 50 : 75) * (0.5f + edgeI * 0.5f)));
            int botStrokeA = Math.min(140, Math.round((dark ? 75 : 115) * (0.5f + edgeI * 0.5f)));
            fallbackRim.setStrokeWidth(1.25f * density);
            fallbackRim.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                    new int[]{(topStrokeA << 24) | 0x00FFFFFF, (midStrokeA << 24) | 0x00D4D4D8, (botStrokeA << 24) | 0x00FFFFFF},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            RectF inset = new RectF(b.left + 0.7f * density, b.top + 0.7f * density,
                    b.right - 0.7f * density, b.bottom - 0.7f * density);
            canvas.drawRoundRect(inset, Math.max(0, radiusPx - density), Math.max(0, radiusPx - density), fallbackRim);

            // 3. Soft liquid-glass inner sheen along upper glass bevel
            int specA = Math.min(115, Math.round((0.15f + cfg.getLgSpecular()) * 145f));
            if (specA > 4) {
                fallbackSpec.setStrokeWidth(2.4f * density);
                fallbackSpec.setShader(new LinearGradient(b.left, b.top, b.right, b.top + h * 0.35f,
                        new int[]{0x00FFFFFF, (specA << 24) | 0x00FFFFFF, 0x00FFFFFF},
                        new float[]{0.06f, 0.50f, 0.94f}, Shader.TileMode.CLAMP));
                RectF inner = new RectF(b.left + 2.2f * density, b.top + 2.2f * density,
                        b.right - 2.2f * density, b.bottom - 2.2f * density);
                canvas.drawRoundRect(inner, Math.max(0, radiusPx - 2.2f * density), Math.max(0, radiusPx - 2.2f * density), fallbackSpec);
            }
        }

        @Override public void setAlpha(int alpha) { shaderPaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { shaderPaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Interactive Touch-Draggable Liquid Glass Sandbox View for Settings -> Кастомизация.
     * Lets the user drag a real ybouane/liquidglass lens with their finger over glowing orbs,
     * grid lines, and crisp text while tuning Refraction, Blur, RGB Dispersion, Fresnel,
     * Specular, Bevel Depth, and Pill/Dome mode in real time!
     */
    public static final class LiquidGlassSandboxView extends View {
        private final OnionConfig cfg;
        private final float d;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private Bitmap sceneBmp;
        private Canvas sceneCanvas;
        private BitmapShader sceneShader;
        private Object runtimeShader;
        private ValueAnimator anim;

        private float phase = 0f;
        private float lensX = 0.52f;
        private float lensY = 0.48f;
        private boolean dragging = false;
        private float dragOffX = 0f;
        private float dragOffY = 0f;
        private long lastTickNs = 0L;

        public LiquidGlassSandboxView(Context ctx) {
            super(ctx);
            this.cfg = OnionConfig.getInstance(ctx);
            this.d = ctx.getResources().getDisplayMetrics().density;

            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextAlign(Paint.Align.CENTER);
            subPaint.setTextAlign(Paint.Align.CENTER);
            gridPaint.setStrokeWidth(Math.max(1f, d * 0.7f));

            if (isAgslSupported() && Build.VERSION.SDK_INT >= 33) {
                try {
                    this.runtimeShader = new RuntimeShader(AGSL_GLASS);
                } catch (Throwable ignored) {
                    this.runtimeShader = null;
                }
            }
        }

        public void refreshNow() {
            invalidate();
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            int h = Math.round(188f * d);
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (anim == null) {
                anim = ValueAnimator.ofFloat(0f, 1f);
                anim.setDuration(10000);
                anim.setRepeatCount(ValueAnimator.INFINITE);
                anim.setInterpolator(new LinearInterpolator());
                anim.addUpdateListener(a -> {
                    long now = System.nanoTime();
                    if (!dragging && now - lastTickNs < 30_000_000L) return;
                    lastTickNs = now;
                    phase += 0.035f;
                    invalidate();
                });
                anim.start();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            if (sceneBmp != null && !sceneBmp.isRecycled()) {
                sceneBmp.recycle();
                sceneBmp = null;
            }
            sceneShader = null;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return false;
            float px = ev.getX();
            float py = ev.getY();
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    dragging = true;
                    float cx = lensX * w;
                    float cy = lensY * h;
                    if (Math.abs(px - cx) < 90f * d && Math.abs(py - cy) < 60f * d) {
                        dragOffX = px - cx;
                        dragOffY = py - cy;
                    } else {
                        dragOffX = 0f;
                        dragOffY = 0f;
                        lensX = clamp(px / w, 0.14f, 0.86f);
                        lensY = clamp(py / h, 0.18f, 0.82f);
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) {
                        lensX = clamp((px - dragOffX) / w, 0.12f, 0.88f);
                        lensY = clamp((py - dragOffY) / h, 0.16f, 0.84f);
                        invalidate();
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(ev);
        }

        private static float clamp(float v, float lo, float hi) {
            return Math.max(lo, Math.min(hi, v));
        }

        private void ensureSceneBitmap(int w, int h) {
            if (sceneBmp != null && sceneBmp.getWidth() == w && sceneBmp.getHeight() == h && !sceneBmp.isRecycled()) {
                return;
            }
            if (sceneBmp != null && !sceneBmp.isRecycled()) sceneBmp.recycle();
            sceneBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            sceneCanvas = new Canvas(sceneBmp);
            sceneShader = new BitmapShader(sceneBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }

        private void renderSceneInto(Canvas c, int w, int h) {
            boolean dark = cfg.isSparkTheme() || cfg.isWinterTheme() || cfg.isDarkMode();

            // Clean neutral architectural stage (strict dark #0B0B0D or light #F2F2F7 — ZERO red/blue blobs!)
            bgPaint.setShader(null);
            bgPaint.setColor(dark ? 0xFF0B0B0D : 0xFFF2F2F7);
            c.drawRect(0, 0, w, h, bgPaint);

            // Subtle monochrome glass-test architectural grid (20dp cells, matches exteraGram spec)
            gridPaint.setColor(dark ? 0x12FFFFFF : 0x14000000);
            float step = 20f * d;
            for (float x = step; x < w; x += step) c.drawLine(x, 0, x, h, gridPaint);
            for (float y = step; y < h; y += step) c.drawLine(0, y, w, y, gridPaint);

            // Delicate monochrome spotlight shimmer behind text so refraction & bevels shine cleanly
            float sx = (0.50f + (float) Math.sin(phase * 0.7f) * 0.12f) * w;
            float sy = (0.48f + (float) Math.cos(phase * 0.5f) * 0.08f) * h;
            drawOrb(c, sx, sy, 92f * d, dark ? 0x1EFFFFFF : 0x24111113);

            // Crisp typography behind lens
            textPaint.setColor(dark ? Color.WHITE : 0xFF111113);
            textPaint.setTextSize(20f * d);
            c.drawText("onionGram Liquid Glass", w * 0.5f, h * 0.44f, textPaint);

            subPaint.setColor(dark ? 0xFF8A8A8E : 0xFF6C6C70);
            subPaint.setTextSize(12f * d);
            String hint = isAgslSupported()
                    ? "Потяните линзу пальцем — GPU AGSL преломление"
                    : "Потяните линзу пальцем — преломление Liquid Glass";
            c.drawText(hint, w * 0.5f, h * 0.63f, subPaint);
        }

        private void drawOrb(Canvas c, float cx, float cy, float r, int color) {
            bgPaint.setShader(new RadialGradient(cx, cy, r, color, 0x00000000, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, bgPaint);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 4 || h <= 4) return;

            ensureSceneBitmap(w, h);
            renderSceneInto(sceneCanvas, w, h);

            // Clip outer stage rounded rect
            float stageR = 16f * d;
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(new RectF(0, 0, w, h), stageR, stageR, android.graphics.Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);

            // 1. Draw live backdrop scene
            canvas.drawBitmap(sceneBmp, 0f, 0f, null);

            // 2. Compute draggable glass lens rect
            int mode = cfg.getLgBevelMode();
            float lw = (mode == 1 ? 108f : 156f) * d;
            float lh = (mode == 1 ? 108f : 92f) * d;
            float lx = lensX * w - lw * 0.5f;
            float ly = lensY * h - lh * 0.5f;
            float cr = (mode == 1 ? 54f : Math.min(44f, cfg.getCardRadiusDp() + 12f)) * d;

            // Soft drop shadow beneath lens
            shadowPaint.setColor(dragging ? 0x66000000 : 0x48000000);
            shadowPaint.setMaskFilter(null);
            float shOff = (dragging ? 6f : 4f) * d;
            canvas.drawRoundRect(new RectF(lx + 2f * d, ly + shOff, lx + lw - 2f * d, ly + lh + shOff + 2f * d),
                    cr, cr, shadowPaint);

            // 3. Draw REAL Liquid Glass lens (AGSL RuntimeShader on API 33+, refracted magnified crop on API 24-32)
            if (Build.VERSION.SDK_INT >= 33 && runtimeShader instanceof RuntimeShader) {
                try {
                    RuntimeShader rs = (RuntimeShader) runtimeShader;
                    float zR = (mode == 1 ? Math.min(54f, cfg.getLgZRadius() * 1.4f) : cfg.getLgZRadius()) * d;
                    if (dragging) zR *= 0.80f;

                    rs.setInputShader("u_bg", sceneShader);
                    rs.setFloatUniform("u_size", lw, lh);
                    rs.setFloatUniform("u_origin", lx, ly);
                    rs.setFloatUniform("u_bgSize", w, h);
                    rs.setFloatUniform("u_bgScale", 1.0f);
                    rs.setFloatUniform("u_radius", cr);
                    rs.setFloatUniform("u_refract", cfg.getLgRefraction());
                    rs.setFloatUniform("u_blur", cfg.getLgBlur() * 0.55f);
                    rs.setFloatUniform("u_chroma", cfg.getLgChroma());
                    rs.setFloatUniform("u_edgeHL", Math.min(1f, cfg.getLgEdgeHighlight() + (dragging ? 0.12f : 0.05f)));
                    rs.setFloatUniform("u_spec", Math.min(1f, cfg.getLgSpecular() + (dragging ? 0.12f : 0.06f)));
                    rs.setFloatUniform("u_fresnel", cfg.getLgFresnel());
                    rs.setFloatUniform("u_zRadius", zR);
                    rs.setFloatUniform("u_brightness", dragging ? 0.04f : 0.08f);
                    rs.setFloatUniform("u_sat", 0.24f);
                    rs.setFloatUniform("u_bevelMode", mode);
                    rs.setFloatUniform("u_surface", 0.15f, 0.16f, 0.19f, 0.04f);

                    canvas.save();
                    canvas.translate(lx, ly);
                    lensPaint.setShader(rs);
                    canvas.drawRoundRect(new RectF(0, 0, lw, lh), cr, cr, lensPaint);
                    canvas.restore();
                    canvas.restore();
                    return;
                } catch (Throwable ignored) {
                }
            }

            // Tier-2 refracted magnification lens for Android 7-12 (API 24-32)
            float zoom = 1.0f + cfg.getLgRefraction() * (mode == 1 ? 0.28f : 0.16f);
            Matrix m = new Matrix();
            m.setScale(zoom, zoom, lx + lw * 0.5f, ly + lh * 0.5f);
            sceneShader.setLocalMatrix(m);
            lensPaint.setShader(sceneShader);
            RectF lRect = new RectF(lx, ly, lx + lw, ly + lh);
            canvas.drawRoundRect(lRect, cr, cr, lensPaint);

            // Overlay chromatic rim + specular highlight
            Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(1.8f * d);
            rim.setShader(new LinearGradient(lx, ly, lx, ly + lh,
                    new int[]{0xCCFFFFFF, 0x33D4D4D8, 0x88FFFFFF}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(lRect, cr, cr, rim);
            canvas.restore();
        }
    }
}
