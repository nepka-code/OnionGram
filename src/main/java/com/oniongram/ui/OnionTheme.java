package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
import com.oniongram.AppThemeBridge;
import com.oniongram.OnionConfig;

/**
 * Unified Telegram/OnionGram HTML-inspired theme, custom switch, vector icons,
 * cards, and toast notifications shared across Preferences, OSINT Dossier, and Tools.
 */
public final class OnionTheme {

    public static final String[] ACCENT_NAMES = {
            "Синий", "Белый", "Серый", "Spark", "Onion", "Циан", "Изумруд", "Рубин", "Янтарь", "Розовый"
    };
    public static final String[] ACCENT_HEXES = {
            "#3B82F6", "#ECEEF2", "#9CA3AF", "#D4D4D8", "#8B5CF6", "#06B6D4", "#10B981", "#EF4444", "#F59E0B", "#EC4899"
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
    public static final int ICON_ROUTER = 10;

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
    public final int textSection;
    public final int divider;
    public final int inputBg;
    public final int backBtnBg;
    public final int switchOff;
    public final int accent;
    public final int cardRadiusDp;
    public final int fontSizeSp;
    public final float density;
    private OnionLiquidGlass.BackdropProvider backdropProvider;
    private final java.util.List<View> glassViews = new java.util.ArrayList<>();

    private OnionTheme(Context ctx, OnionConfig cfg) {
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.spark = cfg.isSparkTheme();
        this.winter = cfg.isWinterTheme();
        this.liquidGlass = cfg.isLiquidGlass();
        this.cardRadiusDp = Math.max(8, Math.min(cfg.getCardRadiusDp(), 20));
        this.fontSizeSp = cfg.getFontSizeSp();

        // Sync 1:1 with Telegram's LIVE active theme so transition from SettingsActivity -> onionGram is seamless!
        Integer tgBg = AppThemeBridge.readThemeColor("key_windowBackgroundGray");
        Integer tgCard = AppThemeBridge.readThemeColor("key_windowBackgroundWhite");
        Integer tgHeader = AppThemeBridge.readThemeColor("key_actionBarDefault");
        Integer tgText = AppThemeBridge.readThemeColor("key_windowBackgroundWhiteBlackText");
        Integer tgSub = AppThemeBridge.readThemeColor("key_windowBackgroundWhiteGrayText");
        Integer tgSec = AppThemeBridge.readThemeColor("key_windowBackgroundWhiteBlueHeader");
        Integer tgDiv = AppThemeBridge.readThemeColor("key_divider");
        Integer tgAcc = AppThemeBridge.readThemeColor("key_chats_actionBackground");

        boolean detectedDark = this.spark || this.winter || cfg.isDarkMode();
        if (tgBg != null) {
            double lum = (0.299 * Color.red(tgBg) + 0.587 * Color.green(tgBg) + 0.114 * Color.blue(tgBg)) / 255.0;
            detectedDark = lum < 0.48;
        }
        this.dark = detectedDark;
        this.amoled = this.dark && (this.spark || this.winter || cfg.isAmoledMode() || (tgBg != null && (tgBg & 0x00FFFFFF) == 0));

        int fallbackAccent = safeParseColor(cfg.getAccentColorHex(), 0xFF3B82F6);
        this.accent = tgAcc != null ? tgAcc : fallbackAccent;

        if (!dark) {
            this.bg = tgBg != null ? tgBg : 0xFFF2F2F7;
            this.headerBg = tgHeader != null ? tgHeader : this.bg;
            this.cardBg = tgCard != null ? tgCard : 0xFFFFFFFF;
            this.cardStroke = 0x00000000;
            this.textPrimary = tgText != null ? tgText : 0xFF111113;
            this.textSecondary = tgSub != null ? tgSub : 0xFF6C6C70;
            this.textSection = tgSec != null ? tgSec : this.accent;
            this.divider = tgDiv != null ? tgDiv : 0x14000000;
            this.inputBg = 0xFFEFEFF4;
            this.backBtnBg = 0x00000000;
            this.switchOff = 0xFFD1D1D6;
        } else {
            this.bg = tgBg != null ? tgBg : (this.amoled ? 0xFF000000 : 0xFF101216);
            this.headerBg = tgHeader != null ? tgHeader : this.bg;
            int rawCard = tgCard != null ? tgCard : (this.amoled ? 0xFF121316 : 0xFF1C1E24);
            // If AMOLED made both bg and card identical pure black, lift card subtly like native Telegram AMOLED
            if ((rawCard & 0x00FFFFFF) == (this.bg & 0x00FFFFFF)) {
                rawCard = 0xFF121317;
            }
            this.cardBg = rawCard;
            this.cardStroke = 0x00000000;
            this.textPrimary = tgText != null ? tgText : 0xFFFFFFFF;
            this.textSecondary = tgSub != null ? tgSub : 0xFF8A8E96;
            this.textSection = tgSec != null ? tgSec : this.accent;
            this.divider = tgDiv != null ? tgDiv : 0x12FFFFFF;
            this.inputBg = 0xFF1A1C22;
            this.backBtnBg = 0x00000000;
            this.switchOff = 0xFF2C2F36;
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

    /**
     * Real physical Liquid Glass surface (AGSL RuntimeShader on API 33+, beveled Canvas on API 24-32).
     */
    public Drawable createLiquidGlassDrawable(Context ctx, View owner, int radiusDp) {
        OnionLiquidGlass.LiquidGlassDrawable lg = new OnionLiquidGlass.LiquidGlassDrawable(
                ctx, owner, backdropProvider, dark, winter, dp(radiusDp));
        if (owner != null && !glassViews.contains(owner)) {
            glassViews.add(owner);
        }
        return lg;
    }

    public Drawable cardDrawableFor(Context ctx, View owner) {
        if (liquidGlass) {
            return createLiquidGlassDrawable(ctx, owner, cardRadiusDp);
        }
        return cardDrawable();
    }

    public void invalidateGlassCards() {
        for (int i = glassViews.size() - 1; i >= 0; i--) {
            View v = glassViews.get(i);
            if (v == null || !v.isAttachedToWindow()) {
                if (v == null) glassViews.remove(i);
                continue;
            }
            v.invalidate();
        }
    }

    public int contrastTextFor(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        return lum > 0.62 ? 0xFF111113 : 0xFFFFFFFF;
    }

    public Drawable glassSurfaceFor(Context ctx, View owner, int radiusDp) {
        if (liquidGlass) {
            return createLiquidGlassDrawable(ctx, owner, radiusDp);
        }
        GradientDrawable d = new GradientDrawable();
        d.setColor(inputBg);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    public GradientDrawable cardDrawable() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(cardBg);
        if (cardStroke != 0) {
            d.setStroke(dp(1), cardStroke);
        }
        d.setCornerRadius(dp(cardRadiusDp));
        return d;
    }

    /** Attaches Spark pure-black Starfield, Winter falling snow, OR neutral micro-grid backdrop behind glass cards */
    public void attachVisualBackdrop(FrameLayout rootOverlay) {
        if (rootOverlay == null) return;
        SparkStarfieldView sf = SparkStarfieldView.attachIfEnabled(rootOverlay, this);
        if (sf != null) {
            this.backdropProvider = sf;
            sf.setOnBackdropFrame(this::invalidateGlassCards);
        }
    }

    public GradientDrawable inputDrawable() {
        GradientDrawable d = new GradientDrawable();
        if (liquidGlass) {
            d.setColor(dark ? 0x660E1016 : 0x80FFFFFF);
            d.setCornerRadius(dp(14));
            d.setStroke(Math.max(1, dp(1)), dark ? 0x26FFFFFF : 0x1A000000);
        } else {
            d.setColor(inputBg);
            d.setCornerRadius(dp(14));
        }
        return d;
    }

    public GradientDrawable pillDrawable(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    /**
     * Renders our real textured OnionGram app icon inside a crisp exteraGram squircle (84dp, 23dp radius).
     */
    public FrameLayout createAppIconView(Context ctx, int sizeDp) {
        FrameLayout wrap = new FrameLayout(ctx);
        int sz = dp(sizeDp);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        wrap.setElevation(dp(8));

        final float cornerPx = dp(Math.round(sizeDp * 0.274f));
        View iconView = new View(ctx) {
            private Bitmap bmp;
            private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path clip = new Path();
            private final RectF rf = new RectF();
            private final OnionSquircleLogoDrawable fallback = new OnionSquircleLogoDrawable();

            {
                rimPaint.setStyle(Paint.Style.STROKE);
                rimPaint.setColor(0x28FFFFFF);
                rimPaint.setStrokeWidth(1.2f * density);
                try {
                    int resId = ctx.getResources().getIdentifier("intro_ayugram_logo", "drawable", ctx.getPackageName());
                    if (resId != 0) {
                        bmp = BitmapFactory.decodeResource(ctx.getResources(), resId);
                    }
                } catch (Throwable ignored) {
                }
            }

            @Override
            protected void onDraw(Canvas canvas) {
                rf.set(0, 0, getWidth(), getHeight());
                if (bmp != null && !bmp.isRecycled()) {
                    canvas.save();
                    clip.reset();
                    clip.addRoundRect(rf, cornerPx, cornerPx, Path.Direction.CW);
                    canvas.clipPath(clip);
                    canvas.drawBitmap(bmp, null, rf, bmpPaint);
                    canvas.restore();
                    rf.inset(0.6f * density, 0.6f * density);
                    canvas.drawRoundRect(rf, cornerPx, cornerPx, rimPaint);
                } else {
                    fallback.setBounds(0, 0, getWidth(), getHeight());
                    fallback.draw(canvas);
                }
            }
        };
        wrap.addView(iconView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return wrap;
    }

    public LinearLayout createCard(Context ctx) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardDrawableFor(ctx, card));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(18);
        card.setLayoutParams(lp);
        return card;
    }

    public TextView createSectionLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(textSection);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(dp(12), dp(2), dp(12), dp(9));
        return tv;
    }

    public View createRowDivider(Context ctx, int leftMarginDp) {
        return createRowDivider(ctx, leftMarginDp, 0);
    }

    public View createRowDivider(Context ctx, int leftMarginDp, int rightMarginDp) {
        View v = new View(ctx);
        v.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(leftMarginDp);
        lp.rightMargin = dp(rightMarginDp);
        v.setLayoutParams(lp);
        return v;
    }

    public FrameLayout createCircleBackButton(Context ctx, Runnable onClick) {
        FrameLayout btn = new FrameLayout(ctx);
        if (liquidGlass) {
            btn.setBackground(createLiquidGlassDrawable(ctx, btn, 21));
            btn.setElevation(dp(4));
            btn.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        } else {
            btn.setBackgroundColor(Color.TRANSPARENT);
            btn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        }

        ImageView arrow = new ImageView(ctx);
        arrow.setImageDrawable(new BackArrowDrawable(textPrimary, density));
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER);
        btn.addView(arrow, alp);
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    /**
     * Authentic iPhone / iOS 26 Liquid Glass spring-physics switch (100% hardware-accelerated,
     * interactive finger press + drag + refractive glass capsule inflation).
     */
    public static final class TgSwitch extends View {
        private boolean checked;
        private int accentColor;
        private int offColor;
        private final float d;
        private final OnionIosSwitchRenderer.SpringState springState;
        private Runnable onUserToggle;

        public TgSwitch(Context ctx, boolean initial, int accentColor, int offColor) {
            super(ctx);
            this.checked = initial;
            this.accentColor = accentColor;
            this.offColor = offColor;
            this.d = ctx.getResources().getDisplayMetrics().density;
            this.springState = OnionIosSwitchRenderer.getState(this, initial);
        }

        public void setOnUserToggle(Runnable r) {
            this.onUserToggle = r;
        }

        public void setChecked(boolean c) {
            if (this.checked != c) {
                this.checked = c;
                this.springState.lastChecked = c;
                this.springState.burstUntilMs = android.os.SystemClock.uptimeMillis() + 240f;
            }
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
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            OnionIosSwitchRenderer.prepareParentClip(this);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent ev) {
            if (onUserToggle != null) {
                return OnionIosSwitchRenderer.handleInteractiveTouch(this, ev, springState, checked, onUserToggle);
            }
            if (ev != null) {
                int a = ev.getActionMasked();
                if (a == android.view.MotionEvent.ACTION_DOWN) {
                    springState.pressed = true;
                    invalidate();
                } else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                    springState.pressed = false;
                    invalidate();
                }
            }
            return super.onTouchEvent(ev);
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            setMeasuredDimension(Math.round(54 * d), Math.round(30 * d));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            boolean anim = OnionIosSwitchRenderer.stepAndDraw(
                    this,
                    canvas,
                    springState,
                    checked,
                    OnionIosSwitchRenderer.IOS_GREEN_ON,
                    offColor,
                    true
            );
            if (anim) {
                postInvalidateOnAnimation();
            }
        }
    }

    public static void showTelegramToast(FrameLayout rootOverlay, OnionTheme t, String message) {
        if (rootOverlay == null || message == null) return;
        Context ctx = rootOverlay.getContext();

        View existing = rootOverlay.findViewWithTag("onion_toast");
        if (existing != null) {
            rootOverlay.removeView(existing);
        }

        LinearLayout toast = new LinearLayout(ctx);
        toast.setTag("onion_toast");
        toast.setOrientation(LinearLayout.HORIZONTAL);
        toast.setGravity(Gravity.CENTER_VERTICAL);
        if (t.liquidGlass) {
            toast.setBackground(t.glassSurfaceFor(ctx, toast, 16));
        } else {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xF5202024);
            bg.setCornerRadius(t.dp(16));
            toast.setBackground(bg);
        }
        toast.setPadding(t.dp(16), t.dp(12), t.dp(16), t.dp(12));
        toast.setElevation(t.dp(8));

        View dot = new View(ctx);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(t.accent);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(t.dp(8), t.dp(8));
        dlp.rightMargin = t.dp(10);
        toast.addView(dot, dlp);

        TextView tv = new TextView(ctx);
        tv.setText(message);
        tv.setTextColor(t.dark || !t.liquidGlass ? Color.WHITE : t.textPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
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
                case ICON_ROUTER:
                    // Sleek vector onionRouter network-hub icon (outer ring + inner ring + 3 routing nodes)
                    c.drawCircle(12 * s, 12 * s, 9.2f * s, paint);
                    c.drawCircle(12 * s, 12 * s, 4.5f * s, paint);
                    c.drawCircle(12 * s, 12 * s, 1.3f * s, paint);
                    c.drawLine(12 * s, 2.8f * s, 12 * s, 7.5f * s, paint);
                    c.drawLine(16.0f * s, 14.3f * s, 20.0f * s, 16.6f * s, paint);
                    c.drawLine(8.0f * s, 14.3f * s, 4.0f * s, 16.6f * s, paint);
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
