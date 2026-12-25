package com.oniongram;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.oniongram.badges.OnionBadgeManager;
import com.oniongram.net.OnionMtpEngine;
import com.oniongram.reposts.OnionRepostsManager;
import com.oniongram.sync.OnionCloudSync;
import com.oniongram.ui.OnionAvatarDecor;
import com.oniongram.ui.SparkStarfieldView;

/**
 * Entry point hooked into org.telegram.messenger.ApplicationLoader.onCreate (smali).
 * Initializes crash diagnostics, cached badges/reposts off-UI-thread, safe Liquid Glass,
 * Spark/Winter atmospheric backdrop, and optional Local MTP Proxy auto-start —
 * NEVER tearing down active ChatActivity fragments mid-typing or forcing unstable ForceBlur.
 */
public final class OnionBoot {

    public static volatile boolean sForceLiquidGlass = true;

    private OnionBoot() {}

    public static boolean isLiquidGlassForced() {
        return sForceLiquidGlass;
    }

    public static void init(Context context) {
        try {
            if (context == null) return;
            final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            OnionCrashGuard.install(app);
            OnionAvatarDecor.refresh(app);

            // Read Liquid Glass flag SYNCHRONOUSLY via SharedPreferences ONLY (zero Telegram class reflection during Application.onCreate!)
            try {
                OnionConfig cfgSync = OnionConfig.getInstance(app);
                sForceLiquidGlass = cfgSync.isLiquidGlass();
            } catch (Throwable ignored) {}

            // Warm caches on background thread so onDraw hooks NEVER touch disk / SharedPreferences on UI thread!
            Thread warm = new Thread(new Runnable() {
                @Override
                public void run() {
                    try { OnionBadgeManager.ensureInit(app); } catch (Throwable ignored) {}
                    try { OnionCloudSync.ensureInit(app); } catch (Throwable ignored) {}
                    try { OnionRepostsManager.warmupAsync(app); } catch (Throwable ignored) {}
                }
            }, "OnionWarmup");
            warm.setDaemon(true);
            warm.start();

            Handler h = new Handler(Looper.getMainLooper());
            // Post first Liquid Glass reflection pass onto main Looper AFTER ApplicationLoader.onCreate() finishes initializing SharedConfig!
            h.post(() -> {
                try {
                    AyuBridge.applyTelegramLiquidGlass(app, sForceLiquidGlass);
                } catch (Throwable ignored) {}
            });
            h.postDelayed(() -> {
                try {
                    OnionConfig cfg = OnionConfig.getInstance(app);
                    AppThemeBridge.installThemeObserver(app);
                    // Safe Liquid Glass sync (does NOT force hardware ForceBlur on incompatible GPUs!)
                    AyuBridge.applyTelegramLiquidGlass(app, cfg.isLiquidGlass());
                    // Only apply base theme if current Telegram theme actually differs from configured dark/light mode
                    if (cfg.isThemeAppliedAppWide()) {
                        boolean wantDark = cfg.isSparkTheme() || cfg.isWinterTheme() || cfg.isDarkMode();
                        Boolean curNight = AppThemeBridge.isCurrentThemeNight();
                        if (curNight == null || curNight.booleanValue() != wantDark) {
                            AppThemeBridge.applyBaseTheme(wantDark, cfg.isAmoledMode() || cfg.isSparkTheme() || cfg.isWinterTheme());
                        }
                    }
                    if (cfg.isAccentAppliedAppWide()) {
                        AppThemeBridge.applyAccentQuiet(cfg.getAccentColorHex());
                    }
                    SparkStarfieldView.syncWithTelegram(app);
                    OnionAvatarDecor.refresh(app);
                    if (cfg.isMtpAutoStart() && !"direct".equals(cfg.getRouterProfile()) && !OnionMtpEngine.getInstance().isRunning()) {
                        OnionMtpEngine.getInstance().startAsync(app, null);
                    }
                } catch (Throwable ignored) {}
            }, 1600);
        } catch (Throwable ignored) {
        }
    }
}
