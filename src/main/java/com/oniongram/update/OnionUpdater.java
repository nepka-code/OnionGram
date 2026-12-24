package com.oniongram.update;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.oniongram.OnionConfig;
import com.oniongram.sync.OnionCloudSync;
import com.oniongram.ui.OnionIntroView;
import com.oniongram.ui.OnionTheme;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-App Updater for onionGram:
 * Checks GitHub Releases (nepka-code/OnionGram/releases/latest) asynchronously on startup
 * (throttled to once every 3 hours) or manually from Settings -> Основные, and displays
 * a smooth Telegram-style BottomSheet with changelog & 1-tap APK download.
 */
public final class OnionUpdater {

    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/nepka-code/OnionGram/releases/latest";
    private static final String RELEASES_FALLBACK_URL =
            "https://github.com/nepka-code/OnionGram/releases/latest";
    private static final long CHECK_INTERVAL_MS = 3L * 60L * 60L * 1000L; // 3 hours

    private static final AtomicBoolean checking = new AtomicBoolean(false);
    private static volatile boolean shownThisSession = false;

    private OnionUpdater() {}

    /**
     * Hook called from DialogsActivity.onResume() — also triggers OnionCloudSync peer sync!
     */
    public static void checkOnStartup(final Object dialogsFragment) {
        if (dialogsFragment == null) return;
        try {
            final Activity act = (Activity) invokeNoArg(dialogsFragment, "getParentActivity");
            if (act == null || act.isFinishing()) return;

            // 1. Trigger global OnionCloudSync pull + own profile publish
            OnionCloudSync.ensureInit(act);
            try {
                Object uc = invokeNoArg(dialogsFragment, "getUserConfig");
                if (uc != null) {
                    Object idObj = invokeNoArg(uc, "getClientUserId");
                    Object curUser = invokeNoArg(uc, "getCurrentUser");
                    long myId = (idObj instanceof Number) ? ((Number) idObj).longValue() : 0L;
                    String myUname = "";
                    if (curUser != null) {
                        java.lang.reflect.Field f = curUser.getClass().getField("username");
                        Object u = f.get(curUser);
                        if (u instanceof String) myUname = (String) u;
                    }
                    if (myId != 0L) {
                        OnionCloudSync.maybeRepublishOwnProfile(act, myId, myUname);
                    }
                }
            } catch (Throwable ignored) {}

            // 2. Check GitHub Releases (throttled)
            if (shownThisSession) return;
            OnionConfig cfg = OnionConfig.getInstance(act);
            if (System.currentTimeMillis() - cfg.getLastUpdateCheckMs() < CHECK_INTERVAL_MS) return;
            checkAsync(act, false);
        } catch (Throwable ignored) {}
    }

    public static void checkManual(final Activity act) {
        if (act == null || act.isFinishing()) return;
        Toast.makeText(act, "Проверка обновлений onionGram...", Toast.LENGTH_SHORT).show();
        checkAsync(act, true);
    }

    private static void checkAsync(final Activity act, final boolean manual) {
        if (!checking.compareAndSet(false, true)) return;
        final Context app = act.getApplicationContext();
        Thread t = new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(LATEST_RELEASE_API).openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(7000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "onionGram-Android/" + OnionConfig.VERSION_LABEL);

                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line).append('\n');
                    br.close();

                    JSONObject rel = new JSONObject(sb.toString());
                    final String tag = rel.optString("tag_name", "").trim();
                    final String name = rel.optString("name", "onionGram " + tag).trim();
                    final String body = rel.optString("body", "Исправления ошибок и улучшения стабильности.").trim();
                    String htmlUrl = rel.optString("html_url", RELEASES_FALLBACK_URL);
                    String apkUrl = htmlUrl;
                    JSONArray assets = rel.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.optJSONObject(i);
                            if (a == null) continue;
                            String an = a.optString("name", "").toLowerCase();
                            if (an.endsWith(".apk")) {
                                String dl = a.optString("browser_download_url", "");
                                if (!dl.isEmpty()) {
                                    apkUrl = dl;
                                    break;
                                }
                            }
                        }
                    }

                    OnionConfig cfg = OnionConfig.getInstance(app);
                    cfg.setLastUpdateCheckMs(System.currentTimeMillis());

                    final String finalDlUrl = apkUrl;
                    boolean newer = compareVersions(tag, OnionConfig.VERSION_LABEL) > 0;
                    boolean skipped = !manual && tag.equalsIgnoreCase(cfg.getSkippedUpdateTag());

                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (act.isFinishing()) return;
                        if (newer && !skipped) {
                            shownThisSession = true;
                            showUpdateSheet(act, tag, name, body, finalDlUrl);
                        } else if (manual) {
                            Toast.makeText(act,
                                    "У вас установлена актуальная версия onionGram " + OnionConfig.VERSION_LABEL,
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                } else if (manual) {
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (!act.isFinishing()) {
                            Toast.makeText(act, "Не удалось проверить обновления (проверьте сеть)", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            } catch (Throwable ignored) {
                if (manual) {
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (!act.isFinishing()) {
                            Toast.makeText(act, "Ошибка проверки обновлений", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            } finally {
                if (conn != null) conn.disconnect();
                checking.set(false);
            }
        }, "OnionUpdater");
        t.setDaemon(true);
        t.start();
    }

    private static void showUpdateSheet(final Activity act, final String tag, final String title,
                                        final String changelog, final String downloadUrl) {
        final OnionTheme theme = OnionTheme.from(act);
        final float d = act.getResources().getDisplayMetrics().density;

        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(act);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setGravity(Gravity.CENTER_HORIZONTAL);
        sheet.setPadding(Math.round(20 * d), Math.round(14 * d), Math.round(20 * d), Math.round(20 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.dark ? 0xFF16181D : 0xFFFFFFFF);
        float topR = 24f * d;
        bg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        sheet.setBackground(bg);

        OnionIntroView logo = new OnionIntroView(act);
        sheet.addView(logo, new LinearLayout.LayoutParams(Math.round(108 * d), Math.round(108 * d)));

        TextView pill = new TextView(act);
        pill.setText("Новое обновление • " + tag);
        pill.setTextColor(Color.WHITE);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setPadding(Math.round(14 * d), Math.round(5 * d), Math.round(14 * d), Math.round(5 * d));
        GradientDrawable pillBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF7C3AED, 0xFF38BDF8});
        pillBg.setCornerRadius(999f);
        pill.setBackground(pillBg);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.bottomMargin = Math.round(10 * d);
        sheet.addView(pill, pLp);

        TextView head = new TextView(act);
        head.setText(title.isEmpty() ? ("Доступен onionGram " + tag) : title);
        head.setTextColor(theme.textPrimary);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.5f);
        head.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        head.setGravity(Gravity.CENTER);
        sheet.addView(head);

        ScrollView sv = new ScrollView(act);
        TextView bodyTv = new TextView(act);
        bodyTv.setText(changelog);
        bodyTv.setTextColor(theme.textSecondary);
        bodyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        bodyTv.setLineSpacing(2.5f * d, 1f);
        bodyTv.setPadding(Math.round(4 * d), Math.round(10 * d), Math.round(4 * d), Math.round(14 * d));
        sv.addView(bodyTv);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(170 * d));
        svLp.topMargin = Math.round(6 * d);
        sheet.addView(sv, svLp);

        TextView dlBtn = new TextView(act);
        dlBtn.setText("Скачать обновление");
        dlBtn.setTextColor(Color.WHITE);
        dlBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        dlBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        dlBtn.setGravity(Gravity.CENTER);
        GradientDrawable btnBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF7C3AED, 0xFF2563EB});
        btnBg.setCornerRadius(24f * d);
        dlBtn.setBackground(btnBg);
        dlBtn.setOnClickListener(v -> {
            dialog.dismiss();
            try {
                act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)));
            } catch (Throwable ignored) {}
        });
        LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(48 * d));
        dlLp.topMargin = Math.round(10 * d);
        sheet.addView(dlBtn, dlLp);

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = Math.round(10 * d);
        row.setLayoutParams(rLp);

        TextView later = new TextView(act);
        later.setText("Позже");
        later.setTextColor(theme.textSecondary);
        later.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        later.setGravity(Gravity.CENTER);
        later.setPadding(0, Math.round(8 * d), 0, Math.round(8 * d));
        later.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        later.setOnClickListener(v -> dialog.dismiss());

        TextView skip = new TextView(act);
        skip.setText("Пропустить версию");
        skip.setTextColor(theme.textSecondary);
        skip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        skip.setGravity(Gravity.CENTER);
        skip.setPadding(0, Math.round(8 * d), 0, Math.round(8 * d));
        skip.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        skip.setOnClickListener(v -> {
            OnionConfig.getInstance(act).setSkippedUpdateTag(tag);
            dialog.dismiss();
        });

        row.addView(later);
        row.addView(skip);
        sheet.addView(row);

        dialog.setContentView(sheet);
        dialog.setCanceledOnTouchOutside(true);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = 0.58f;
            w.setAttributes(wlp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        sheet.setTranslationY(200f * d);
        sheet.setAlpha(0f);
        dialog.show();
        sheet.animate().translationY(0f).alpha(1f).setDuration(240)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
    }

    private static int compareVersions(String remoteTag, String localVer) {
        int[] a = parseVer(remoteTag);
        int[] b = parseVer(localVer);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) return Integer.compare(a[i], b[i]);
        }
        return 0;
    }

    private static int[] parseVer(String raw) {
        int[] out = new int[]{0, 0, 0};
        if (raw == null) return out;
        String clean = raw.trim();
        if (clean.startsWith("v") || clean.startsWith("V")) clean = clean.substring(1);
        int dash = clean.indexOf('-');
        if (dash >= 0) clean = clean.substring(0, dash);
        String[] parts = clean.split("\\.");
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            try {
                out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
            } catch (Throwable ignored) {}
        }
        return out;
    }

    private static Object invokeNoArg(Object target, String name) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m.invoke(target);
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
