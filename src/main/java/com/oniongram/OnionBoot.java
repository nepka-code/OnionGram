package com.oniongram;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.oniongram.net.OnionMtpEngine;
import com.oniongram.ui.OnionAvatarDecor;
import com.oniongram.ui.SparkStarfieldView;

/**
 * Entry point hooked into org.telegram.messenger.ApplicationLoader.onCreate (smali).
 * Ensures default Spark + Real Liquid Glass (AGSL + native ForceBlur/GlassOutline)
 * and optional Local MTP Proxy auto-start are active immediately on launch.
 */
public final class OnionBoot {

    private OnionBoot() {}

    public static void init(Context context) {
        try {
            if (context == null) return;
            final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            OnionAvatarDecor.refresh(app);

            Handler h = new Handler(Looper.getMainLooper());
            h.postDelayed(() -> {
                OnionConfig cfg = OnionConfig.getInstance(app);
                AppThemeBridge.installThemeObserver(app);
                AyuBridge.applyTelegramLiquidGlass(app, cfg.isLiquidGlass());
                if (cfg.isSparkTheme() || cfg.isWinterTheme() || cfg.isDarkMode()) {
                    AppThemeBridge.applyBaseTheme(true, cfg.isAmoledMode() || cfg.isSparkTheme() || cfg.isWinterTheme());
                }
                AppThemeBridge.applyAll(app);
                SparkStarfieldView.syncWithTelegram(app);
                OnionAvatarDecor.refresh(app);
                if (cfg.isMtpAutoStart() && !"direct".equals(cfg.getRouterProfile()) && !OnionMtpEngine.getInstance().isRunning()) {
                    OnionMtpEngine.getInstance().startAsync(app, null);
                }
            }, 1400);
            h.postDelayed(() -> {
                OnionConfig cfg = OnionConfig.getInstance(app);
                AyuBridge.applyTelegramLiquidGlass(app, cfg.isLiquidGlass());
                AppThemeBridge.applyAll(app);
                SparkStarfieldView.syncWithTelegram(app);
            }, 3500);
        } catch (Throwable ignored) {
        }
    }
}
