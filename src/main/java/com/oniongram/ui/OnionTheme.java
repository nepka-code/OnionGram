package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.oniongram.OnionConfig;

/**
 * Unified Telegram/OnionGram HTML-inspired theme, custom switch, vector icons,
 * cards, and toast notifications shared across Preferences, OSINT Dossier, and Tools.
 */
public final class OnionTheme {

    public static final String[] ACCENT_NAMES = {
            "Telegram", "Белый", "Серый", "Spark", "Onion", "Циан", "Изумруд", "Рубин", "Янтарь", "Розовый"
    };
    public static final String[] ACCENT_HEXES = {
            "#3A82C4", "#E2E8F0", "#9CA3AF", "#D4D4D8", "#8B5CF6", "#06B6D4", "#10B981", "#EF4444", "#F59E0B", "#EC4899"
    };

    public static final int ICON_TOR = 1;
    public static final int ICON_PALETTE = 2;
    public static final int ICON_FUNSTAT = 3;
    public static final int ICON_ANTIBLOCK = 4;
    public static final int ICON_PRIVACY = 5;
    public static final int ICON_TOOLS = 6;
    public static final int ICON_CHANNEL = 7;
    public static final int ICON_GLOBE = 8;
    public static final int ICON_HOST = 9;

    public final boolean dark;
    public final boolean amoled;
    public final boolean spark;
    public final boolean winter;
    public final boolean liquidGlass;
    public final int bg;
    public final int headerBg;
    public final int cardBg;
    public final int cardStroke;
    public final int textPrimary;
    public final int textSecondary;
    public final int divider;
    public final int inputBg;
    public final int switchOff;
    public final int accent;
    public final int cardRadiusDp;
    public final int fontSizeSp;
    public final float density;

    private OnionTheme(Context ctx, OnionConfig cfg) {
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.spark = cfg.isSparkTheme();
        this.winter = cfg.isWinterTheme();
        this.liquidGlass = cfg.isLiquidGlass();
        this.dark = this.spark || this.winter || cfg.isDarkMode();
        this.amoled = this.dark && !this.spark && !this.winter && cfg.isAmoledMode();
        this.accent = safeParseColor(cfg.getAccentColorHex(), 0xFFE4E4E7);
        this.cardRadiusDp = Math.min(cfg.getCardRadiusDp(), 18);
        this.fontSizeSp = cfg.getFontSizeSp();

        if (this.winter) {
            this.bg = 0xFF070709;
            this.headerBg = 0xAA070709;
            this.cardBg = 0x821E1E21;
            this.cardStroke = 0x22FFFFFF;
            this.textPrimary = 0xFFF5F5F7;
            this.textSecondary = 0xFF8E8E93;
            this.divider = 0x16FFFFFF;
            this.inputBg = 0x881A1A1D;
            this.switchOff = 0xFF2E2E32;
        } else if (this.spark) {
            this.bg = 0xFF000000;
            this.headerBg = 0xAA000000;
            this.cardBg = 0x821C1C1F;
            this.cardStroke = 0x20FFFFFF;
            this.textPrimary = 0xFFFFFFFF;
            this.textSecondary = 0xFF8E8E93;
            this.divider = 0x14FFFFFF;
            this.inputBg = 0x881A1A1D;
            this.switchOff = 0xFF2E2E32;
        } else if (!dark) {
            this.bg = this.liquidGlass ? 0xFFE6EEF8 : 0xFFF1F2F4;
            this.headerBg = this.liquidGlass ? 0x88FFFFFF : 0xEAF1F2F4;
            this.cardBg = this.liquidGlass ? 0x7AFFFFFF : 0xFFFFFFFF;
            this.cardStroke = this.liquidGlass ? 0xBBFFFFFF : 0x0A000000;
            this.textPrimary = 0xFF18191B;
            this.textSecondary = 0xFF64748B;
            this.divider = 0x24000000;
            this.inputBg = this.liquidGlass ? 0x66FFFFFF : 0xFFF1F2F4;
            this.switchOff = 0xFFD4D7DC;
        } else if (!amoled) {
            this.bg = this.liquidGlass ? 0xFF0B0E17 : 0xFF121316;
            this.headerBg = this.liquidGlass ? 0x77161B29 : 0xEA121316;
            this.cardBg = this.liquidGlass ? 0x661E2436 : 0xFF1C1E22;
            this.cardStroke = this.liquidGlass ? 0x55FFFFFF : 0x10FFFFFF;
            this.textPrimary = 0xFFF1F2F4;
            this.textSecondary = 0xFF8A8F98;
            this.divider = 0x18FFFFFF;
            this.inputBg = this.liquidGlass ? 0x55141824 : 0xFF141619;
            this.switchOff = 0xFF3A3D45;
        } else {
            this.bg = 0xFF000000;
            this.headerBg = 0xCC000000;
            this.cardBg = this.liquidGlass ? 0x55161822 : 0xFF0D0E11;
            this.cardStroke = this.liquidGlass ? 0x55FFFFFF : 0x14FFFFFF;
            this.textPrimary = 0xFFF1F2F4;
            this.textSecondary = 0xFF8A8F98;
            this.divider = 0x14FFFFFF;
            this.inputBg = 0xFF141619;
            this.switchOff = 0xFF3A3D45;
        }
    }

    public static OnionTheme from(Context ctx) {
        return new OnionTheme(ctx, OnionConfig.getInstance(ctx));
    }

    public int dp(int val) {
        return Math.round(val * density);
    }

    /**
     * Fixes Android 15/16 forced edge-to-edge overlap under status bar & gesture nav bar.
     * Applies clean status bar icon contrast and exact system bar + cutout insets.
     */
    @SuppressWarnings("deprecation")
    public void applySystemBars(Activity activity, View rootView, View headerView, View... bottomPaddedViews) {
        if (activity == null) return;
        try {
            Window w = activity.getWindow();
            if (w != null) {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(bg);
                w.setNavigationBarColor(bg);
                View decor = w.getDecorView();
                if (decor != null) {
                    int flags = decor.getSystemUiVisibility();
                    if (!dark) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) {
                            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                        }
                    } else {
                        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) {
                            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                        }
                    }
                    decor.setSystemUiVisibility(flags);
                }
            }
        } catch (Throwable ignored) {
        }

        // Remember original base padding ONCE so repeated onResume calls NEVER accumulate padding!
        int storedTop = dp(10);
        if (headerView != null) {
            Object tag = headerView.getTag(0x6f6e0101);
            if (tag instanceof Integer) {
                storedTop = (Integer) tag;
            } else {
                storedTop = headerView.getPaddingTop();
                headerView.setTag(0x6f6e0101, storedTop);
            }
        }
        final int baseHeaderTop = storedTop;
        final int baseHeaderLeft = headerView != null ? headerView.getPaddingLeft() : dp(16);
        final int baseHeaderRight = headerView != null ? headerView.getPaddingRight() : dp(16);
        final int baseHeaderBottom = headerView != null ? headerView.getPaddingBottom() : dp(10);

        // Apply immediate fallback status bar padding before first insets dispatch
        int fallbackTop = getStatusBarHeightFallback(activity);
        if (headerView != null && fallbackTop > 0) {
            headerView.setPadding(baseHeaderLeft, baseHeaderTop + fallbackTop, baseHeaderRight, baseHeaderBottom);
        }

        if (rootView != null) {
            rootView.setOnApplyWindowInsetsListener((v, insets) -> {
                int top = 0;
                int bottom = 0;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets sb = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    top = sb.top;
                    bottom = sb.bottom;
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                if (headerView != null) {
                    headerView.setPadding(baseHeaderLeft, baseHeaderTop + top, baseHeaderRight, baseHeaderBottom);
                }
                if (bottomPaddedViews != null) {
                    for (View bv : bottomPaddedViews) {
                        if (bv != null) {
                            bv.setPadding(bv.getPaddingLeft(), bv.getPaddingTop(), bv.getPaddingRight(), dp(28) + bottom);
                        }
                    }
                }
                return insets;
            });
            rootView.requestApplyInsets();
        }
    }

    private int getStatusBarHeightFallback(Context ctx) {
        try {
            int resId = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resId > 0) {
                return ctx.getResources().getDimensionPixelSize(resId);
            }
        } catch (Throwable ignored) {
        }
        return dp(28);
    }

    private static int safeParseColor(String hex, int fallback) {
        try {
            return Color.parseColor(hex);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public GradientDrawable cardDrawable() {
        GradientDrawable d;
        if (liquidGlass || spark || winter) {
            // Neutral translucent smoky-gray glass (no blue tint)
            int topC = dark ? 0x8A262629 : 0xB8FFFFFF;
            int botC = dark ? 0x6E161618 : 0x8CEAEAEF;
            d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{topC, botC});
            d.setStroke(dp(1), cardStroke);
        } else {
            d = new GradientDrawable();
            d.setColor(cardBg);
            d.setStroke(dp(1), cardStroke);
        }
        d.setCornerRadius(dp(cardRadiusDp));
        return d;
    }

    /** Attaches Spark pure-black Starfield, Winter falling snow, OR Liquid Glass mesh glow orbs behind cards */
    public void attachVisualBackdrop(FrameLayout rootOverlay) {
        if (rootOverlay == null) return;
        if (spark || winter) {
            SparkStarfieldView.attachIfEnabled(rootOverlay, this);
        } else if (liquidGlass) {
            View mesh = new View(rootOverlay.getContext()) {
                private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas canvas) {
                    int w = getWidth(), h = getHeight();
                    if (w <= 0 || h <= 0) return;
                    canvas.drawColor(bg);
                    int c1 = (accent & 0x00FFFFFF) | (dark ? 0x44000000 : 0x38000000);
                    int c2 = dark ? 0x448B5CF6 : 0x3238BDF8;
                    int c3 = dark ? 0x3306B6D4 : 0x2CE879F9;
                    p.setShader(new android.graphics.RadialGradient(w * 0.2f, h * 0.18f, w * 0.65f, c1, 0x00000000, Shader.TileMode.CLAMP));
                    canvas.drawCircle(w * 0.2f, h * 0.18f, w * 0.65f, p);
                    p.setShader(new android.graphics.RadialGradient(w * 0.85f, h * 0.55f, w * 0.7f, c2, 0x00000000, Shader.TileMode.CLAMP));
                    canvas.drawCircle(w * 0.85f, h * 0.55f, w * 0.7f, p);
                    p.setShader(new android.graphics.RadialGradient(w * 0.35f, h * 0.88f, w * 0.65f, c3, 0x00000000, Shader.TileMode.CLAMP));
                    canvas.drawCircle(w * 0.35f, h * 0.88f, w * 0.65f, p);
                }
            };
            rootOverlay.addView(mesh, 0, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
    }

    public GradientDrawable inputDrawable() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(inputBg);
        d.setCornerRadius(dp(12));
        d.setStroke(dp(1), divider);
        return d;
    }

    public GradientDrawable pillDrawable(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    public LinearLayout createCard(Context ctx) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardDrawable());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(16);
        card.setLayoutParams(lp);
        return card;
    }

    public TextView createSectionLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(accent);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(12), 0, dp(12), dp(8));
        return tv;
    }

    public View createRowDivider(Context ctx, int leftMarginDp) {
        View v = new View(ctx);
        v.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(leftMarginDp);
        v.setLayoutParams(lp);
        return v;
    }

    public FrameLayout createCircleBackButton(Context ctx, Runnable onClick) {
        FrameLayout btn = new FrameLayout(ctx);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(dark ? (amoled ? 0xFF141519 : 0xE61C1E22) : 0xEBFFFFFF);
        bg.setStroke(dp(1), cardStroke);
        btn.setBackground(bg);
        btn.setElevation(dark ? 0f : dp(2));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
        btn.setLayoutParams(lp);

        ImageView arrow = new ImageView(ctx);
        arrow.setImageDrawable(new BackArrowDrawable(textPrimary, density));
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER);
        btn.addView(arrow, alp);
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    /**
     * Telegram-style animated pill switch (44x24dp) matching .tg-switch in HTML.
     */
    public static final class TgSwitch extends View {
        private boolean checked;
        private int accentColor;
        private int offColor;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float d;

        public TgSwitch(Context ctx, boolean initial, int accentColor, int offColor) {
            super(ctx);
            this.checked = initial;
            this.accentColor = accentColor;
            this.offColor = offColor;
            this.d = ctx.getResources().getDisplayMetrics().density;
            thumbPaint.setColor(Color.WHITE);
            thumbPaint.setShadowLayer(2f * d, 0f, 1f * d, 0x38000000);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        public void setChecked(boolean c) {
            this.checked = c;
            invalidate();
        }

        public boolean isChecked() {
            return checked;
        }

        public void updateColors(int accentColor, int offColor) {
            this.accentColor = accentColor;
            this.offColor = offColor;
            invalidate();
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            setMeasuredDimension(Math.round(44 * d), Math.round(24 * d));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            rect.set(0, 0, w, h);
            trackPaint.setColor(checked ? accentColor : offColor);
            canvas.drawRoundRect(rect, h / 2f, h / 2f, trackPaint);

            float r = 10f * d;
            float cx = checked ? (w - 2f * d - r) : (2f * d + r);
            float cy = h / 2f;
            canvas.drawCircle(cx, cy, r, thumbPaint);
        }
    }

    public static void showTelegramToast(FrameLayout rootOverlay, OnionTheme t, String message) {
        if (rootOverlay == null || message == null) return;
        Context ctx = rootOverlay.getContext();

        // Remove previous toast if any
        View existing = rootOverlay.findViewWithTag("onion_toast");
        if (existing != null) {
            rootOverlay.removeView(existing);
        }

        LinearLayout toast = new LinearLayout(ctx);
        toast.setTag("onion_toast");
        toast.setOrientation(LinearLayout.HORIZONTAL);
        toast.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(t.dark ? 0xF22C2F36 : 0xF225282E);
        bg.setCornerRadius(t.dp(16));
        toast.setBackground(bg);
        toast.setPadding(t.dp(16), t.dp(10), t.dp(16), t.dp(10));
        toast.setElevation(t.dp(6));

        TextView check = new TextView(ctx);
        check.setText("✓");
        check.setTextColor(0xFF5CA4E6);
        check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        check.setTypeface(Typeface.DEFAULT_BOLD);
        check.setPadding(0, 0, t.dp(8), 0);
        toast.addView(check);

        TextView tv = new TextView(ctx);
        tv.setText(message);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        toast.addView(tv);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = t.dp(24);
        lp.leftMargin = t.dp(16);
        lp.rightMargin = t.dp(16);

        toast.setAlpha(0f);
        toast.setTranslationY(t.dp(18));
        rootOverlay.addView(toast, lp);
        toast.animate().alpha(1f).translationY(0f).setDuration(200).start();

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (toast.getParent() == rootOverlay) {
                toast.animate().alpha(0f).translationY(t.dp(18)).setDuration(200)
                        .withEndAction(() -> rootOverlay.removeView(toast)).start();
            }
        }, 2300);
    }

    /**
     * Exact SVG-style squircle logo from HTML: dark graphite gradient + paper plane + trails.
     */
    public static final class OnionSquircleLogoDrawable extends Drawable {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint planePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public OnionSquircleLogoDrawable() {
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setColor(0x20FFFFFF);

            planePaint.setStyle(Paint.Style.STROKE);
            planePaint.setColor(0xFFE4E4E7);
            planePaint.setStrokeCap(Paint.Cap.ROUND);
            planePaint.setStrokeJoin(Paint.Join.ROUND);

            trailPaint.setStyle(Paint.Style.STROKE);
            trailPaint.setColor(0xDCE4E4E7);
            trailPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            RectF b = new RectF(getBounds());
            float s = Math.min(b.width(), b.height()) / 100f;
            float r = 24f * s;

            bgPaint.setShader(new LinearGradient(
                    b.left + 15f * s, b.top, b.left + 85f * s, b.top + 100f * s,
                    new int[]{0xFF4D4D50, 0xFF333336, 0xFF1E1E20},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));

            RectF card = new RectF(b.left + s, b.top + s, b.right - s, b.bottom - s);
            c.drawRoundRect(card, r, r, bgPaint);
            borderPaint.setStrokeWidth(1.5f * s);
            c.drawRoundRect(card, r, r, borderPaint);

            // Speed trails
            trailPaint.setStrokeWidth(2.4f * s);
            c.drawLine(b.left + 28 * s, b.top + 45 * s, b.left + 14 * s, b.top + 59 * s, trailPaint);
            trailPaint.setStrokeWidth(2.8f * s);
            c.drawLine(b.left + 38 * s, b.top + 53 * s, b.left + 11 * s, b.top + 80 * s, trailPaint);
            trailPaint.setStrokeWidth(2.6f * s);
            c.drawLine(b.left + 42 * s, b.top + 62 * s, b.left + 15 * s, b.top + 89 * s, trailPaint);
            c.drawLine(b.left + 50 * s, b.top + 67 * s, b.left + 23 * s, b.top + 94 * s, trailPaint);
            trailPaint.setStrokeWidth(2.4f * s);
            c.drawLine(b.left + 62 * s, b.top + 68 * s, b.left + 46 * s, b.top + 84 * s, trailPaint);

            // Paper plane outline
            planePaint.setStrokeWidth(2.8f * s);
            Path p = new Path();
            p.moveTo(b.left + 77 * s, b.top + 23 * s);
            p.lineTo(b.left + 27 * s, b.top + 42 * s);
            p.lineTo(b.left + 42 * s, b.top + 50 * s);
            p.close();

            p.moveTo(b.left + 77 * s, b.top + 23 * s);
            p.lineTo(b.left + 65 * s, b.top + 66 * s);
            p.lineTo(b.left + 47 * s, b.top + 54 * s);
            p.close();

            p.moveTo(b.left + 42 * s, b.top + 50 * s);
            p.lineTo(b.left + 45 * s, b.top + 64 * s);
            p.lineTo(b.left + 53 * s, b.top + 58 * s);
            c.drawPath(p, planePaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class BackArrowDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        BackArrowDrawable(int color, float d) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            float s = Math.min(getBounds().width(), getBounds().height()) / 24f;
            Path p = new Path();
            p.moveTo(19 * s, 12 * s);
            p.lineTo(5 * s, 12 * s);
            p.moveTo(12 * s, 19 * s);
            p.lineTo(5 * s, 12 * s);
            p.lineTo(12 * s, 5 * s);
            c.drawPath(p, paint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Clean vector category icons drawn directly on Canvas (matching the HTML SVGs).
     */
    public static final class CategoryIconDrawable extends Drawable {
        private final int type;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public CategoryIconDrawable(int type, int color, float density) {
            this.type = type;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.85f * density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            float s = Math.min(getBounds().width(), getBounds().height()) / 24f;
            Path p = new Path();
            switch (type) {
                case ICON_TOR:
                    c.drawCircle(12 * s, 12 * s, 9 * s, paint);
                    c.drawOval(new RectF(8 * s, 3 * s, 16 * s, 21 * s), paint);
                    c.drawCircle(12 * s, 12 * s, 2.2f * s, paint);
                    break;
                case ICON_PALETTE:
                    c.drawCircle(12 * s, 12 * s, 9 * s, paint);
                    c.drawCircle(9 * s, 9 * s, 1.3f * s, paint);
                    c.drawCircle(15 * s, 9 * s, 1.3f * s, paint);
                    c.drawCircle(8.5f * s, 14 * s, 1.3f * s, paint);
                    c.drawCircle(14.5f * s, 15 * s, 1.8f * s, paint);
                    break;
                case ICON_FUNSTAT:
                    p.moveTo(3 * s, 3 * s); p.lineTo(3 * s, 20 * s); p.lineTo(21 * s, 20 * s);
                    p.moveTo(6 * s, 15 * s); p.lineTo(10 * s, 11 * s); p.lineTo(14 * s, 14 * s); p.lineTo(19 * s, 8 * s);
                    c.drawPath(p, paint);
                    c.drawCircle(19 * s, 8 * s, 1.5f * s, paint);
                    break;
                case ICON_ANTIBLOCK:
                    c.drawRoundRect(new RectF(4 * s, 11 * s, 20 * s, 21 * s), 2.5f * s, 2.5f * s, paint);
                    c.drawArc(new RectF(7.5f * s, 4 * s, 16.5f * s, 14 * s), 180f, 155f, false, paint);
                    break;
                case ICON_PRIVACY:
                    p.moveTo(12 * s, 21.5f * s);
                    p.lineTo(5 * s, 16 * s);
                    p.lineTo(5 * s, 6 * s);
                    p.lineTo(12 * s, 3 * s);
                    p.lineTo(19 * s, 6 * s);
                    p.lineTo(19 * s, 16 * s);
                    p.close();
                    p.moveTo(9 * s, 12 * s); p.lineTo(11.2f * s, 14.2f * s); p.lineTo(15.2f * s, 9.8f * s);
                    c.drawPath(p, paint);
                    break;
                case ICON_TOOLS:
                    c.drawRoundRect(new RectF(4 * s, 4 * s, 10.5f * s, 10.5f * s), 2 * s, 2 * s, paint);
                    c.drawRoundRect(new RectF(13.5f * s, 4 * s, 20 * s, 10.5f * s), 2 * s, 2 * s, paint);
                    c.drawRoundRect(new RectF(4 * s, 13.5f * s, 10.5f * s, 20 * s), 2 * s, 2 * s, paint);
                    c.drawRoundRect(new RectF(13.5f * s, 13.5f * s, 20 * s, 20 * s), 2 * s, 2 * s, paint);
                    break;
                case ICON_CHANNEL:
                    p.moveTo(3 * s, 11 * s); p.lineTo(20 * s, 5 * s); p.lineTo(20 * s, 18 * s); p.lineTo(3 * s, 14 * s); p.close();
                    p.moveTo(7 * s, 15 * s); p.lineTo(8.5f * s, 19.5f * s); p.lineTo(11.5f * s, 19.5f * s); p.lineTo(10.5f * s, 16 * s);
                    c.drawPath(p, paint);
                    break;
                case ICON_HOST:
                    c.drawRoundRect(new RectF(2.5f * s, 3.5f * s, 21.5f * s, 10.5f * s), 2 * s, 2 * s, paint);
                    c.drawRoundRect(new RectF(2.5f * s, 13.5f * s, 21.5f * s, 20.5f * s), 2 * s, 2 * s, paint);
                    c.drawCircle(6 * s, 7 * s, 0.9f * s, paint);
                    c.drawCircle(6 * s, 17 * s, 0.9f * s, paint);
                    c.drawLine(10 * s, 7 * s, 18 * s, 7 * s, paint);
                    c.drawLine(10 * s, 17 * s, 18 * s, 17 * s, paint);
                    break;
                default:
                    c.drawCircle(12 * s, 12 * s, 9.5f * s, paint);
                    c.drawOval(new RectF(8 * s, 2.5f * s, 16 * s, 21.5f * s), paint);
                    c.drawLine(2.5f * s, 12 * s, 21.5f * s, 12 * s, paint);
                    break;
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
