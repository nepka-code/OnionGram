package com.oniongram;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.oniongram.ui.OnionAvatarDecor;
import com.oniongram.ui.SparkStarfieldView;

/**
 * Entry point hooked into org.telegram.messenger.ApplicationLoader.onCreate (smali).
 * Ensures default Spark + Liquid Glass theme (or Winter snow) and Avatar Rings are active immediately on launch.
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
                if (cfg.isSparkTheme() || cfg.isWinterTheme() || cfg.isDarkMode()) {
                    AppThemeBridge.applyBaseTheme(true, cfg.isAmoledMode() || cfg.isSparkTheme() || cfg.isWinterTheme());
                }
                AppThemeBridge.applyAll(app);
                SparkStarfieldView.syncWithTelegram(app);
                OnionAvatarDecor.refresh(app);
            }, 1400);
            h.postDelayed(() -> {
                AppThemeBridge.applyAll(app);
                SparkStarfieldView.syncWithTelegram(app);
            }, 3500);
        } catch (Throwable ignored) {
        }
    }
}
