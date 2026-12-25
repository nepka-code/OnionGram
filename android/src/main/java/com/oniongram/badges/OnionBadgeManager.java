package com.oniongram.badges;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.oniongram.OnionConfig;
import com.oniongram.sync.OnionCloudSync;
import com.oniongram.ui.Onion3DAssets;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * onionGram v3.0.0 Badges System:
 *
 *  ADMIN / OFFICIAL BADGES (issued ONLY from owner's laptop via GitHub registry):
 *   - swifft : Original verified account / onion team administration (4-point platinum-violet star)
 *   - spark  : Spark project official channels & bots — Spark OSINT bot + PC app, part of onion team
 *              (4-point shooting star with 3 diagonal speed trails)
 *
 *  PREMIUM SUPPORTER BADGE (issued ONLY from owner's laptop after supporting via @Lixce):
 *   - nova   : Premium supporter badge (8-rayed radiant Nova star, coral-gold glow)
 *
 *  FREE USER BADGES (selectable by anyone for FREE in Settings -> Основные -> Значок профиля,
 *                    with live animation & unique personal serial #N):
 *   - free_snow    : Снежинка
 *   - free_star    : Звезда (обычная)
 *   - free_crystal : Кристалл
 *   - free_bolt    : Молния
 *   - free_moon    : Луна
 *   - free_flame   : Искра
 */
public final class OnionBadgeManager {

    private static final String REGISTRY_URL =
            "https://raw.githubusercontent.com/nepka-code/OnionGram/main/badges/registry.json";
    private static final String PREFS_NAME = "oniongram_badges_cache";
    private static final String KEY_JSON = "registry_json";
    private static final String KEY_LAST_SYNC = "last_sync_ms";
    private static final long SYNC_INTERVAL_MS = 10 * 60 * 1000L;

    // 1. Swifft = Original verified account / onion team administration (laptop-only)
    private static final List<String> swifftUsers = Collections.synchronizedList(new ArrayList<String>());
    private static final List<Long> swifftIds = Collections.synchronizedList(new ArrayList<Long>());

    // 2. Spark = Spark project official channels & bots (laptop-only)
    private static final List<String> sparkUsers = Collections.synchronizedList(new ArrayList<String>());
    private static final List<Long> sparkIds = Collections.synchronizedList(new ArrayList<Long>());

    // 3. Support = Official onionGram Support agent badge (laptop-only, animated, NO number)
    private static final List<String> supportUsers = Collections.synchronizedList(new ArrayList<String>());
    private static final List<Long> supportIds = Collections.synchronizedList(new ArrayList<Long>());

    // 4. Nova = Premium supporter badge (laptop-only, via @Lixce)
    private static final List<String> novaUsers = Collections.synchronizedList(new ArrayList<String>());
    private static final List<Long> novaIds = Collections.synchronizedList(new ArrayList<Long>());

    private static final AtomicBoolean initialized = new AtomicBoolean(false);
    private static final AtomicBoolean syncing = new AtomicBoolean(false);

    static {
        swifftUsers.add("onion_gramm");
        swifftUsers.add("oniongramchat");
        swifftUsers.add("lixce");
        sparkUsers.add("spark_searchrobot");
    }

    public static void ensureInit(Context ctx) {
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        SharedPreferences sp = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (initialized.compareAndSet(false, true)) {
            String cached = sp.getString(KEY_JSON, null);
            if (cached != null && !cached.isEmpty()) {
                parseRegistryJson(cached);
            }
        }
        long last = sp.getLong(KEY_LAST_SYNC, 0L);
        if (System.currentTimeMillis() - last > SYNC_INTERVAL_MS) {
            syncAsync(app);
        }
    }

    public static void syncAsync(final Context app) {
        if (!syncing.compareAndSet(false, true)) return;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    URL url = new URL(REGISTRY_URL + "?t=" + (System.currentTimeMillis() / 60000L));
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(6000);
                    conn.setReadTimeout(6000);
                    conn.setRequestProperty("User-Agent", "onionGram-Android/" + OnionConfig.VERSION_LABEL);
                    if (conn.getResponseCode() == 200) {
                        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line).append('\n');
                        br.close();
                        String body = sb.toString();
                        if (parseRegistryJson(body)) {
                            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                    .edit()
                                    .putString(KEY_JSON, body)
                                    .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
                                    .apply();
                        }
                    }
                    conn.disconnect();
                } catch (Throwable ignored) {
                } finally {
                    syncing.set(false);
                }
            }
        }, "OnionBadgeSync");
        t.setDaemon(true);
        t.start();
    }

    private static boolean parseRegistryJson(String raw) {
        try {
            JSONObject root = new JSONObject(raw);
            Set<String> swU = new LinkedHashSet<String>();
            Set<Long> swI = new LinkedHashSet<Long>();
            Set<String> spU = new LinkedHashSet<String>();
            Set<Long> spI = new LinkedHashSet<Long>();
            Set<String> supU = new LinkedHashSet<String>();
            Set<Long> supI = new LinkedHashSet<Long>();
            Set<String> nvU = new LinkedHashSet<String>();
            Set<Long> nvI = new LinkedHashSet<Long>();

            swU.add("onion_gramm");
            swU.add("oniongramchat");
            swU.add("lixce");
            spU.add("spark_searchrobot");

            JSONObject swf = root.optJSONObject("swifft");
            if (swf != null) {
                readStringArray(swf.optJSONArray("usernames"), swU);
                readLongArray(swf.optJSONArray("ids"), swI);
            }
            JSONObject spk = root.optJSONObject("spark");
            if (spk != null) {
                readStringArray(spk.optJSONArray("usernames"), spU);
                readLongArray(spk.optJSONArray("ids"), spI);
            }
            JSONObject sup = root.optJSONObject("support");
            if (sup != null) {
                readStringArray(sup.optJSONArray("usernames"), supU);
                readLongArray(sup.optJSONArray("ids"), supI);
            }
            JSONObject nv = root.optJSONObject("nova");
            if (nv != null) {
                readStringArray(nv.optJSONArray("usernames"), nvU);
                readLongArray(nv.optJSONArray("ids"), nvI);
            }

            synchronized (swifftUsers) { swifftUsers.clear(); swifftUsers.addAll(swU); }
            synchronized (swifftIds) { swifftIds.clear(); swifftIds.addAll(swI); }
            synchronized (sparkUsers) { sparkUsers.clear(); sparkUsers.addAll(spU); }
            synchronized (sparkIds) { sparkIds.clear(); sparkIds.addAll(spI); }
            synchronized (supportUsers) { supportUsers.clear(); supportUsers.addAll(supU); }
            synchronized (supportIds) { supportIds.clear(); supportIds.addAll(supI); }
            synchronized (novaUsers) { novaUsers.clear(); novaUsers.addAll(nvU); }
            synchronized (novaIds) { novaIds.clear(); novaIds.addAll(nvI); }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void readStringArray(JSONArray arr, Set<String> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, "").trim().toLowerCase(Locale.US);
            if (s.startsWith("@")) s = s.substring(1);
            if (!s.isEmpty()) out.add(s);
        }
    }

    private static void readLongArray(JSONArray arr, Set<Long> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            long v = arr.optLong(i, 0L);
            if (v != 0L) out.add(Math.abs(v));
        }
    }

    public static String getBadgeType(long peerId, String username) {
        long absId = Math.abs(peerId);
        String uname = username == null ? "" : username.trim().toLowerCase(Locale.US);
        if (uname.startsWith("@")) uname = uname.substring(1);

        // Priority: spark -> swifft -> support -> nova
        if ((absId != 0L && sparkIds.contains(absId)) || (!uname.isEmpty() && sparkUsers.contains(uname))) {
            return "spark";
        }
        if ((absId != 0L && swifftIds.contains(absId)) || (!uname.isEmpty() && swifftUsers.contains(uname))) {
            return "swifft";
        }
        if ((absId != 0L && supportIds.contains(absId)) || (!uname.isEmpty() && supportUsers.contains(uname))) {
            return "support";
        }
        if ((absId != 0L && novaIds.contains(absId)) || (!uname.isEmpty() && novaUsers.contains(uname))) {
            return "nova";
        }
        return null;
    }

    public static int getBadgeNumber(String type, long peerId, String username) {
        if (type != null && type.startsWith("free_")) {
            long seed = Math.abs(peerId);
            if (seed == 0L && username != null) seed = Math.abs((long) username.hashCode());
            return (int) ((seed % 8999L) + 100L);
        }
        long absId = Math.abs(peerId);
        String uname = username == null ? "" : username.trim().toLowerCase(Locale.US);
        if (uname.startsWith("@")) uname = uname.substring(1);

        List<String> uList;
        List<Long> iList;
        if ("spark".equals(type)) {
            uList = sparkUsers;
            iList = sparkIds;
        } else if ("swifft".equals(type)) {
            uList = swifftUsers;
            iList = swifftIds;
        } else {
            uList = novaUsers;
            iList = novaIds;
        }

        synchronized (uList) {
            int idx = uname.isEmpty() ? -1 : uList.indexOf(uname);
            if (idx >= 0) return idx + 1;
        }
        synchronized (iList) {
            int idx = absId == 0L ? -1 : iList.indexOf(absId);
            if (idx >= 0) return idx + 1;
        }
        return 1;
    }

    public static Drawable createBadgeDrawable(Context ctx, final String type, final int color, final int sizePx) {
        final float density = ctx != null ? ctx.getResources().getDisplayMetrics().density : 3f;
        return new AnimatedBadgeDrawable(type, sizePx, density);
    }

    private static final Handler SHARED_MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static final class AnimatedBadgeDrawable extends Drawable {
        final String type;
        private final int sizePx;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long lastDrawTime = 0L;
        private boolean tickScheduled = false;

        private final Runnable ticker = new Runnable() {
            @Override
            public void run() {
                tickScheduled = false;
                try {
                    if (SystemClock.uptimeMillis() - lastDrawTime < 400L && getCallback() != null) {
                        invalidateSelf();
                    }
                } catch (Throwable ignored) {}
            }
        };

        AnimatedBadgeDrawable(String type, int sizePx, float density) {
            this.type = type != null ? type : "swifft";
            this.sizePx = sizePx;
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            sparklePaint.setStyle(Paint.Style.FILL);
        }

        @Override
        public void draw(Canvas canvas) {
            if (canvas == null) return;
            try {
                lastDrawTime = SystemClock.uptimeMillis();
                if (!tickScheduled && getCallback() != null) {
                    tickScheduled = true;
                    SHARED_MAIN_HANDLER.postDelayed(ticker, 50L);
                }

            Rect b = getBounds();
            float w = b.width() > 0 ? b.width() : sizePx;
            float h = b.height() > 0 ? b.height() : sizePx;
            float s = Math.min(w, h);
            float ox = b.left + (w - s) * 0.5f;
            float oy = b.top + (h - s) * 0.5f;
            float k = s / 24f;

            float t = (lastDrawTime % 3000L) / 3000f;
            float rad = (float) (t * Math.PI * 2.0);
            float pulse = 1.0f + 0.06f * (float) Math.sin(rad);
            float tilt = 6f * (float) Math.sin(rad);

            canvas.save();
            canvas.translate(ox, oy);

            if ("spark".equals(type)) {
                // SPARK (Admin / Official Spark channels & bots): 4-point shooting star + 3 diagonal speed trails
                float cx = 14.6f * k, cy = 9.4f * k;
                drawGlow(canvas, cx, cy, 10.5f * k, 0x588B5CF6);
                float trailPulse = 0.65f + 0.35f * (float) Math.sin(rad * 2f);
                strokePaint.setStrokeWidth(Math.max(1.4f, 1.95f * k));
                strokePaint.setShader(new LinearGradient(11f * k, 13f * k, 3.5f * k, 20.5f * k,
                        0xFFC4B5FD, 0x3338BDF8, Shader.TileMode.CLAMP));
                strokePaint.setAlpha((int) (235 * trailPulse));
                canvas.drawLine(7.2f * k, 12.6f * k, 4.4f * k, 15.4f * k, strokePaint);
                canvas.drawLine(10.6f * k, 13.8f * k, 4.2f * k, 20.2f * k, strokePaint);
                canvas.drawLine(11.6f * k, 17.2f * k, 8.8f * k, 20.0f * k, strokePaint);
                strokePaint.setShader(null);
                strokePaint.setAlpha(255);

                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(tilt);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-6.5f * k, -6.5f * k, 6.5f * k, 6.5f * k,
                        new int[]{0xFFFFFFFF, 0xFFA78BFA, 0xFF38BDF8}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(build4PointStar(0f, 0f, 6.8f * k), fillPaint);
                canvas.restore();

                drawMiniSparkle(canvas, 5.2f * k, 5.0f * k, 2.0f * k, 0xFFBAE6FD, tw(rad, 0f));
                drawMiniSparkle(canvas, 20.6f * k, 16.5f * k, 1.8f * k, 0xFFC4B5FD, tw(rad, 1.6f));
            } else if ("nova".equals(type)) {
                // NOVA (Premium Supporter): 8-rayed radiant double Nova star in coral-gold-rose
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 11f * k, 0x58FF5E62);

                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(45f + t * 360f * 0.25f);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-7f * k, -7f * k, 7f * k, 7f * k,
                        new int[]{0xFFFFE29F, 0xFFFF719A}, null, Shader.TileMode.CLAMP));
                canvas.drawPath(build4PointStar(0f, 0f, 7.2f * k), fillPaint);
                canvas.restore();

                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(tilt * 0.7f);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-9f * k, -9f * k, 9f * k, 9f * k,
                        new int[]{0xFFFFF3C4, 0xFFFF758C, 0xFFFF3B4E}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(build4PointStar(0f, 0f, 9.2f * k), fillPaint);
                sparklePaint.setColor(0xBBFFFFFF);
                canvas.drawPath(build4PointStar(-0.5f * k, -0.5f * k, 3.6f * k), sparklePaint);
                canvas.restore();

                drawMiniSparkle(canvas, 4.0f * k, 4.6f * k, 2.0f * k, 0xFFFFD194, tw(rad, 0.2f));
                drawMiniSparkle(canvas, 20.4f * k, 5.0f * k, 1.8f * k, 0xFFFF8A80, tw(rad, 1.7f));
                drawMiniSparkle(canvas, 19.6f * k, 19.6f * k, 2.0f * k, 0xFFFFB4A2, tw(rad, 3.1f));
            } else if ("support".equals(type)) {
                // SUPPORT (Official onionGram Support): animated emerald-teal shield with check + sparkles (NO number)
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 11f * k, 0x5810B981);
                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(tilt * 0.5f);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-7.5f * k, -9f * k, 7.5f * k, 9f * k,
                        new int[]{0xFFA7F3D0, 0xFF10B981, 0xFF0891B2}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(buildShield(0f, 0f, 9.0f * k), fillPaint);

                // Crisp white check inside shield
                strokePaint.setShader(null);
                strokePaint.setColor(0xFFFFFFFF);
                strokePaint.setStrokeWidth(Math.max(1.6f, 2.1f * k));
                Path chk = new Path();
                chk.moveTo(-3.4f * k, 0.2f * k);
                chk.lineTo(-0.8f * k, 2.8f * k);
                chk.lineTo(3.8f * k, -2.6f * k);
                canvas.drawPath(chk, strokePaint);
                canvas.restore();

                drawMiniSparkle(canvas, 4.2f * k, 4.8f * k, 2.0f * k, 0xFFA7F3D0, tw(rad, 0.1f));
                drawMiniSparkle(canvas, 20.0f * k, 5.0f * k, 1.8f * k, 0xFF67E8F9, tw(rad, 1.7f));
                drawMiniSparkle(canvas, 19.6f * k, 19.0f * k, 1.9f * k, 0xFF34D399, tw(rad, 3.2f));
            } else if ("free_snow".equals(type)) {
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 10.5f * k, 0x4838BDF8);
                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(t * 60f);
                canvas.scale(pulse, pulse);
                drawSnowflake(canvas, 8.6f * k, 1.65f * k, strokePaint, 0xFFBAE6FD);
                canvas.restore();
                drawMiniSparkle(canvas, 4.2f * k, 4.8f * k, 1.8f * k, 0xFFE0F2FE, tw(rad, 0.4f));
                drawMiniSparkle(canvas, 20.0f * k, 19.2f * k, 1.8f * k, 0xFF7DD3FC, tw(rad, 2.0f));
            } else if ("free_star".equals(type)) {
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 10.5f * k, 0x48FBBF24);
                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(tilt);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-8f * k, -8f * k, 8f * k, 8f * k,
                        new int[]{0xFFFEF08A, 0xFFF59E0B}, null, Shader.TileMode.CLAMP));
                canvas.drawPath(build5PointStar(0f, 0f, 8.8f * k, 4.0f * k), fillPaint);
                canvas.restore();
                drawMiniSparkle(canvas, 4.4f * k, 5.0f * k, 1.8f * k, 0xFFFEF08A, tw(rad, 0.3f));
                drawMiniSparkle(canvas, 20.0f * k, 18.8f * k, 1.8f * k, 0xFFFCD34D, tw(rad, 1.9f));
            } else if ("free_crystal".equals(type)) {
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 10.5f * k, 0x4822D3EE);
                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(tilt * 0.7f);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-7f * k, -9f * k, 7f * k, 9f * k,
                        new int[]{0xFFE0F2FE, 0xFF22D3EE, 0xFF2563EB}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(buildCrystal(0f, 0f, 8.8f * k), fillPaint);
                canvas.restore();
                drawMiniSparkle(canvas, 4.6f * k, 5.2f * k, 1.8f * k, 0xFFA5F3FC, tw(rad, 0.6f));
                drawMiniSparkle(canvas, 19.8f * k, 18.8f * k, 1.7f * k, 0xFFFFFFFF, tw(rad, 2.3f));
            } else if ("free_bolt".equals(type)) {
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 10.5f * k, 0x48F59E0B);
                canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-6f * k, -9f * k, 6f * k, 9f * k,
                        new int[]{0xFFFEF9C3, 0xFFFACC15, 0xFFEA580C}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(buildBolt(0f, 0f, 9.2f * k), fillPaint);
                canvas.restore();
                drawMiniSparkle(canvas, 4.8f * k, 6.2f * k, 1.7f * k, 0xFFFEF08A, tw(rad, 0.8f));
                drawMiniSparkle(canvas, 19.6f * k, 17.6f * k, 1.7f * k, 0xFFFDBA74, tw(rad, 2.5f));
            } else if ("free_moon".equals(type)) {
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 10.5f * k, 0x44818CF8);
                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(tilt * 0.8f);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-8f * k, -8f * k, 8f * k, 8f * k,
                        new int[]{0xFFEEF2FF, 0xFFA5B4FC, 0xFF6366F1}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(buildCrescent(0f, 0f, 8.2f * k), fillPaint);
                canvas.restore();
                drawMiniSparkle(canvas, 17.8f * k, 6.4f * k, 2.1f * k, 0xFFE0E7FF, tw(rad, 0.2f));
                drawMiniSparkle(canvas, 20.0f * k, 11.4f * k, 1.5f * k, 0xFFC7D2FE, tw(rad, 1.8f));
            } else if ("free_flame".equals(type)) {
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 10.5f * k, 0x48F97316);
                canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(pulse, 1.0f + 0.08f * (float) Math.sin(rad * 2f));
                fillPaint.setShader(new LinearGradient(0f, -9f * k, 0f, 9f * k,
                        new int[]{0xFFFEF08A, 0xFFFB923C, 0xFFEF4444}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(buildFlame(0f, 0f, 8.8f * k), fillPaint);
                canvas.restore();
                drawMiniSparkle(canvas, 5.0f * k, 5.6f * k, 1.7f * k, 0xFFFDBA74, tw(rad, 0.4f));
                drawMiniSparkle(canvas, 19.6f * k, 6.4f * k, 1.6f * k, 0xFFFEF08A, tw(rad, 2.2f));
            } else {
                // SWIFFT (Admin / Original verified account of onion team): luminous 4-point platinum-violet star
                float cx = 12f * k, cy = 12f * k;
                drawGlow(canvas, cx, cy, 10.5f * k, 0x55A78BFA);
                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(tilt * 0.8f);
                canvas.scale(pulse, pulse);
                fillPaint.setShader(new LinearGradient(-8.5f * k, -8.5f * k, 8.5f * k, 8.5f * k,
                        new int[]{0xFFFFFFFF, 0xFFC4B5FD, 0xFF7C3AED}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(build4PointStar(0f, 0f, 8.8f * k), fillPaint);
                sparklePaint.setColor(0x99FFFFFF);
                canvas.drawPath(build4PointStar(-0.6f * k, -0.6f * k, 4.0f * k), sparklePaint);
                canvas.restore();

                drawMiniSparkle(canvas, 4.2f * k, 5.2f * k, 2.0f * k, 0xFFE9D5FF, tw(rad, 0f));
                drawMiniSparkle(canvas, 20.2f * k, 4.8f * k, 1.8f * k, 0xFFFFFFFF, tw(rad, 1.6f));
                drawMiniSparkle(canvas, 19.6f * k, 19.4f * k, 2.0f * k, 0xFFA78BFA, tw(rad, 3.0f));
            }

            canvas.restore();
            } catch (Throwable ignored) {}
        }

        private float tw(float rad, float off) {
            return 0.25f + 0.75f * Math.abs((float) Math.sin(rad + off));
        }

        private void drawGlow(Canvas c, float cx, float cy, float r, int color) {
            glowPaint.setShader(new RadialGradient(cx, cy, r,
                    new int[]{color, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, glowPaint);
        }

        private void drawMiniSparkle(Canvas canvas, float x, float y, float r, int color, float alphaFrac) {
            sparklePaint.setColor(color);
            sparklePaint.setAlpha(Math.max(25, Math.min(255, (int) (255 * alphaFrac))));
            canvas.drawPath(build4PointStar(x, y, r * (0.75f + 0.35f * alphaFrac)), sparklePaint);
        }

        @Override public int getIntrinsicWidth() { return sizePx; }
        @Override public int getIntrinsicHeight() { return sizePx; }
        @Override public void setAlpha(int alpha) { fillPaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { /* keep vibrant animated gradient */ }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // --- VECTOR SHAPE BUILDERS ---
    private static Path build4PointStar(float cx, float cy, float r) {
        Path p = new Path();
        p.moveTo(cx, cy - r);
        p.quadTo(cx, cy, cx + r, cy);
        p.quadTo(cx, cy, cx, cy + r);
        p.quadTo(cx, cy, cx - r, cy);
        p.quadTo(cx, cy, cx, cy - r);
        p.close();
        return p;
    }

    private static Path buildRounded4PointStar(float cx, float cy, float r, float pinch) {
        Path p = new Path();
        float c = r * pinch;
        p.moveTo(cx, cy - r);
        p.cubicTo(cx + c * 0.45f, cy - c, cx + c, cy - c * 0.45f, cx + r, cy);
        p.cubicTo(cx + c, cy + c * 0.45f, cx + c * 0.45f, cy + c, cx, cy + r);
        p.cubicTo(cx - c * 0.45f, cy + c, cx - c, cy + c * 0.45f, cx - r, cy);
        p.cubicTo(cx - c, cy - c * 0.45f, cx - c * 0.45f, cy - c, cx, cy - r);
        p.close();
        return p;
    }

    private static Path build5PointStar(float cx, float cy, float outerR, float innerR) {
        Path p = new Path();
        for (int i = 0; i < 10; i++) {
            double ang = Math.toRadians(-90.0 + i * 36.0);
            float rad = (i % 2 == 0) ? outerR : innerR;
            float x = cx + (float) Math.cos(ang) * rad;
            float y = cy + (float) Math.sin(ang) * rad;
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    private static Path buildCrystal(float cx, float cy, float r) {
        Path p = new Path();
        p.moveTo(cx, cy - r);
        p.lineTo(cx + r * 0.72f, cy);
        p.lineTo(cx, cy + r);
        p.lineTo(cx - r * 0.72f, cy);
        p.close();
        return p;
    }

    private static Path buildBolt(float cx, float cy, float r) {
        Path p = new Path();
        p.moveTo(cx + r * 0.12f, cy - r);
        p.lineTo(cx - r * 0.65f, cy + r * 0.08f);
        p.lineTo(cx - r * 0.04f, cy + r * 0.08f);
        p.lineTo(cx - r * 0.22f, cy + r);
        p.lineTo(cx + r * 0.65f, cy - r * 0.12f);
        p.lineTo(cx + r * 0.04f, cy - r * 0.12f);
        p.close();
        return p;
    }

    private static Path buildCrescent(float cx, float cy, float r) {
        Path p = new Path();
        RectF outer = new RectF(cx - r, cy - r, cx + r, cy + r);
        p.addArc(outer, 40f, 280f);
        p.cubicTo(cx - r * 0.25f, cy - r * 0.45f, cx - r * 0.25f, cy + r * 0.45f,
                cx + (float) (r * Math.cos(Math.toRadians(40f))),
                cy + (float) (r * Math.sin(Math.toRadians(40f))));
        p.close();
        return p;
    }

    private static Path buildFlame(float cx, float cy, float r) {
        Path p = new Path();
        p.moveTo(cx, cy - r);
        p.cubicTo(cx + r * 0.75f, cy - r * 0.2f, cx + r * 0.85f, cy + r * 0.65f, cx, cy + r);
        p.cubicTo(cx - r * 0.85f, cy + r * 0.65f, cx - r * 0.75f, cy - r * 0.2f, cx, cy - r);
        p.close();
        return p;
    }

    private static Path buildShield(float cx, float cy, float r) {
        Path p = new Path();
        p.moveTo(cx, cy - r);
        p.lineTo(cx + r * 0.84f, cy - r * 0.60f);
        p.lineTo(cx + r * 0.84f, cy + r * 0.05f);
        p.cubicTo(cx + r * 0.84f, cy + r * 0.58f, cx + r * 0.45f, cy + r * 0.88f, cx, cy + r);
        p.cubicTo(cx - r * 0.45f, cy + r * 0.88f, cx - r * 0.84f, cy + r * 0.58f, cx - r * 0.84f, cy + r * 0.05f);
        p.lineTo(cx - r * 0.84f, cy - r * 0.60f);
        p.close();
        return p;
    }

    private static void drawSnowflake(Canvas c, float r, float strokeW, Paint p, int color) {
        p.setShader(null);
        p.setColor(color);
        p.setStrokeWidth(strokeW);
        for (int i = 0; i < 6; i++) {
            c.save();
            c.rotate(i * 60f);
            c.drawLine(0f, 0f, 0f, -r, p);
            float b = r * 0.56f;
            float br = r * 0.28f;
            c.drawLine(0f, -b, -br, -b - br * 0.7f, p);
            c.drawLine(0f, -b, br, -b - br * 0.7f, p);
            c.restore();
        }
    }

    /**
     * Hook called from ProfileActivity.updateProfileData() to attach official/premium/free animated badge next to name.
     */
    public static void attachToProfile(final Object profileActivity) {
        if (profileActivity == null) return;
        try {
            final Activity act = (Activity) invokeNoArg(profileActivity, "getParentActivity");
            if (act == null) return;
            ensureInit(act);

            long peerId = 0L;
            String username = null;
            String displayName = null;
            boolean isOwnProfile = false;

            long uid = getLongField(profileActivity, "userId");
            long cid = getLongField(profileActivity, "chatId");
            if (uid != 0L) {
                peerId = uid;
                Object mc = invokeNoArg(profileActivity, "getMessagesController");
                if (mc != null) {
                    Object user = invokeOneArg(mc, "getUser", Long.class, Long.valueOf(uid));
                    username = extractUsername(user);
                    displayName = extractDisplayName(user, username);
                }
                try {
                    Object uc = invokeNoArg(profileActivity, "getUserConfig");
                    if (uc != null) {
                        Object myId = invokeNoArg(uc, "getClientUserId");
                        if (myId instanceof Number && ((Number) myId).longValue() == uid) {
                            isOwnProfile = true;
                        }
                    }
                } catch (Throwable ignored) {}
            } else if (cid != 0L) {
                peerId = cid;
                Object mc = invokeNoArg(profileActivity, "getMessagesController");
                if (mc != null) {
                    Object chat = invokeOneArg(mc, "getChat", Long.class, Long.valueOf(cid));
                    username = extractUsername(chat);
                    displayName = extractChatTitle(chat, username);
                }
            }

            String badgeType = resolveBadgeType(act, peerId, username, isOwnProfile);
            if (badgeType == null) return;

            final String finalType = badgeType;
            final int badgeNum = getBadgeNumber(finalType, peerId, username);
            final String resolvedName = (displayName != null && !displayName.trim().isEmpty())
                    ? displayName.trim()
                    : (username != null && !username.isEmpty() ? username : "Пользователь");

            Object arrObj = getObjectField(profileActivity, "nameTextView");
            if (!(arrObj instanceof Object[])) return;
            final Object[] nameViews = (Object[]) arrObj;
            final int sizePx = Math.round(23f * act.getResources().getDisplayMetrics().density);

            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    for (Object nv : nameViews) {
                        if (nv == null) continue;
                        try {
                            Drawable d = createBadgeDrawable(act, finalType, Color.WHITE, sizePx);
                            d.setBounds(0, 0, sizePx, sizePx);
                            invokeOneArg(nv, "setRightDrawable", Drawable.class, d);
                            try {
                                invokeOneArg(nv, "setRightDrawableOnClick", View.OnClickListener.class, new View.OnClickListener() {
                                    @Override
                                    public void onClick(View v) {
                                        showBadgeBottomSheet(act, finalType, resolvedName, badgeNum);
                                    }
                                });
                            } catch (Throwable ignored) {}
                        } catch (Throwable ignored) {}
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * Resolves badge type across ALL layers:
     * 1. Official / Admin / Support / Premium registry (spark, swifft, support, nova)
     * 2. Local free badge on own profile
     * 3. OnionCloudSync peer cosmetics so OTHER onionGram users' free badges are visible everywhere!
     */
    public static String resolveBadgeType(Context ctx, long peerId, String username, boolean isOwnProfile) {
        String reg = getBadgeType(peerId, username);
        if (reg != null) return reg;
        if (isOwnProfile && ctx != null) {
            String freeStyle = OnionConfig.getInstance(ctx).getFreeBadgeStyle();
            if (freeStyle != null && !"none".equals(freeStyle)) {
                return "free_" + freeStyle;
            }
        }
        OnionCloudSync.UserProfileCosmetics c = OnionCloudSync.getUserCosmetics(peerId, username);
        if (c != null && c.freeBadge != null && !"none".equals(c.freeBadge)) {
            return "free_" + c.freeBadge;
        }
        return null;
    }

    /**
     * Hook called at the end of ChatActivity.updateTitle():
     * Attaches animated Swifft / Spark / Support / Nova / Free badge directly next to the chat/channel name!
     */
    public static void attachToChatHeader(final Object chatActivity) {
        if (chatActivity == null) return;
        try {
            final Activity act = (Activity) invokeNoArg(chatActivity, "getParentActivity");
            if (act == null) return;
            ensureInit(act);
            OnionCloudSync.ensureInit(act);

            long peerId = 0L;
            String username = null;
            String displayName = null;
            boolean isOwn = false;

            Object curUser = getObjectField(chatActivity, "currentUser");
            Object curChat = getObjectField(chatActivity, "currentChat");
            if (curUser != null) {
                peerId = getLongField(curUser, "id");
                username = extractUsername(curUser);
                displayName = extractDisplayName(curUser, username);
                try {
                    Object uc = invokeNoArg(chatActivity, "getUserConfig");
                    if (uc != null) {
                        Object myId = invokeNoArg(uc, "getClientUserId");
                        if (myId instanceof Number && ((Number) myId).longValue() == peerId) isOwn = true;
                    }
                } catch (Throwable ignored) {}
            } else if (curChat != null) {
                peerId = getLongField(curChat, "id");
                username = extractUsername(curChat);
                displayName = extractChatTitle(curChat, username);
            }

            final String badgeType = resolveBadgeType(act, peerId, username, isOwn);
            if (badgeType == null) return;

            final int badgeNum = getBadgeNumber(badgeType, peerId, username);
            final String resolvedName = (displayName != null && !displayName.trim().isEmpty())
                    ? displayName.trim() : (username != null ? username : "onionGram");

            Object avatarContainer = getObjectField(chatActivity, "avatarContainer");
            if (avatarContainer == null) return;
            final Object titleTv = invokeNoArg(avatarContainer, "getTitleTextView");
            if (titleTv == null) return;

            final int sizePx = Math.round(19f * act.getResources().getDisplayMetrics().density);
            SHARED_MAIN_HANDLER.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        // Avoid re-attaching & thrashing layout every time ChatActivity.updateTitle() runs while typing!
                        Object existing = invokeNoArg(titleTv, "getRightDrawable");
                        if (existing instanceof AnimatedBadgeDrawable && badgeType.equals(((AnimatedBadgeDrawable) existing).type)) {
                            return;
                        }
                        Drawable d = createBadgeDrawable(act, badgeType, Color.WHITE, sizePx);
                        d.setBounds(0, 0, sizePx, sizePx);
                        invokeOneArg(titleTv, "setRightDrawable", Drawable.class, d);
                        try {
                            View.OnClickListener clk = new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    showBadgeBottomSheet(act, badgeType, resolvedName, badgeNum);
                                }
                            };
                            invokeOneArg(titleTv, "setRightDrawableOnClick", View.OnClickListener.class, clk);
                        } catch (Throwable ignored) {}
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}
    }

    // Fast drawable cache per badge type for DialogCell.onDraw()
    private static final java.util.concurrent.ConcurrentHashMap<String, Drawable> dialogDrawables =
            new java.util.concurrent.ConcurrentHashMap<String, Drawable>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, String> dialogPeerBadgeCache =
            new java.util.concurrent.ConcurrentHashMap<Long, String>();
    private static volatile long dialogCacheClearAt = 0L;

    public static void clearDialogBadgeCache() {
        dialogPeerBadgeCache.clear();
    }

    // Cached reflection Field handles for DialogCell.onDraw() (ZERO reflection lookups per frame!)
    private static volatile boolean dlgFieldsResolved = false;
    private static Field fDlgId;
    private static Field fDlgAccount;
    private static Field fDlgNameLayout;
    private static Field fDlgNameLeft;
    private static Field fDlgNameTop;

    private static Field resolveFieldOnce(Class<?> c, String name) {
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    /**
     * Ultra-fast hook called at the end of DialogCell.onDraw(Canvas):
     * Draws Swifft / Spark / Support / Nova / Free animated badge right next to the chat name in the chat list!
     */
    public static void drawDialogBadge(Object dialogCell, Canvas canvas) {
        if (!(dialogCell instanceof View) || canvas == null) return;
        try {
            View cell = (View) dialogCell;
            if (!dlgFieldsResolved) {
                Class<?> dc = dialogCell.getClass();
                fDlgId = resolveFieldOnce(dc, "currentDialogId");
                fDlgAccount = resolveFieldOnce(dc, "currentAccount");
                fDlgNameLayout = resolveFieldOnce(dc, "nameLayout");
                fDlgNameLeft = resolveFieldOnce(dc, "nameLeft");
                fDlgNameTop = resolveFieldOnce(dc, "nameTop");
                dlgFieldsResolved = true;
            }
            if (fDlgId == null || fDlgNameLayout == null) return;

            long now = SystemClock.uptimeMillis();
            if (now - dialogCacheClearAt > 15000L) {
                dialogPeerBadgeCache.clear();
                dialogCacheClearAt = now;
            }

            long dialogId = fDlgId.getLong(dialogCell);
            if (dialogId == 0L) return;

            String badgeType = dialogPeerBadgeCache.get(dialogId);
            if (badgeType == null) {
                Context ctx = cell.getContext();
                if (ctx == null) return;
                long absId = Math.abs(dialogId);
                String uname = null;
                boolean isOwn = false;
                try {
                    int acc = fDlgAccount != null ? fDlgAccount.getInt(dialogCell) : 0;
                    Class<?> mcCls = Class.forName("org.telegram.messenger.MessagesController");
                    Object mc = mcCls.getMethod("getInstance", int.class).invoke(null, acc);
                    if (dialogId > 0L) {
                        Object user = mcCls.getMethod("getUser", Long.class).invoke(mc, Long.valueOf(dialogId));
                        uname = extractUsername(user);
                        Class<?> ucCls = Class.forName("org.telegram.messenger.UserConfig");
                        Object uc = ucCls.getMethod("getInstance", int.class).invoke(null, acc);
                        Object myId = ucCls.getMethod("getClientUserId").invoke(uc);
                        if (myId instanceof Number && ((Number) myId).longValue() == dialogId) isOwn = true;
                    } else {
                        Object chat = mcCls.getMethod("getChat", Long.class).invoke(mc, Long.valueOf(absId));
                        uname = extractUsername(chat);
                    }
                } catch (Throwable ignored) {}
                String resolved = resolveBadgeType(ctx, absId, uname, isOwn);
                badgeType = resolved != null ? resolved : "";
                dialogPeerBadgeCache.put(dialogId, badgeType);
            }
            if (badgeType.isEmpty()) return;

            Object layoutObj = fDlgNameLayout.get(dialogCell);
            if (!(layoutObj instanceof android.text.StaticLayout)) return;
            android.text.StaticLayout nl = (android.text.StaticLayout) layoutObj;
            if (nl.getLineCount() <= 0) return;

            float d = cell.getResources().getDisplayMetrics().density;
            int nameLeft = fDlgNameLeft != null ? fDlgNameLeft.getInt(dialogCell) : 0;
            int nameTop = fDlgNameTop != null ? fDlgNameTop.getInt(dialogCell) : 0;
            if (nameTop <= 0) nameTop = Math.round(13f * d);

            float lineW = nl.getLineWidth(0);
            int size = Math.round(16f * d);
            int bx = Math.round(nameLeft + lineW + 4f * d);
            int maxRight = cell.getWidth() - Math.round(68f * d);
            if (bx + size > maxRight) return;
            int by = nameTop + Math.max(0, (nl.getLineBottom(0) - size) / 2);

            Drawable dr = dialogDrawables.get(badgeType);
            if (dr == null) {
                dr = createBadgeDrawable(cell.getContext(), badgeType, Color.WHITE, size);
                dialogDrawables.put(badgeType, dr);
            }
            dr.setBounds(bx, by, bx + size, by + size);
            dr.draw(canvas);
        } catch (Throwable ignored) {}
    }

    public static void showBadgeInfoDialog(final Activity act, final String badgeType) {
        showBadgeBottomSheet(act, badgeType, "onionGram", 1);
    }

    /**
     * Full exteraGram-style animated BottomSheet with interactive 3D moving hero icon,
     * twinkling starfield, serial pill (#N), tier-specific perks, and direct CTA.
     */
    public static void showBadgeBottomSheet(final Activity act, final String badgeType, final String displayName, final int number) {
        if (act == null || act.isFinishing()) return;
        final String type = badgeType != null ? badgeType : "swifft";
        final boolean isNova = "nova".equals(type);
        final boolean isSpark = "spark".equals(type);
        final boolean isSwifft = "swifft".equals(type);
        final boolean isSupport = "support".equals(type);
        final boolean isFree = type.startsWith("free_");
        final float d = act.getResources().getDisplayMetrics().density;

        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(act);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(0xFF161618);
        float topR = 24f * d;
        sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        sheet.setBackground(sheetBg);

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(act);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(Math.round(20 * d), Math.round(8 * d), Math.round(20 * d), Math.round(16 * d));

        // 1. Interactive 3D Animated Moving Hero Stage (60/120fps, zero lag!)
        final BadgeHeroView heroView = new BadgeHeroView(act, type, number);
        content.addView(heroView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(196 * d)));

        // 1b. Live 3D Model Color Picker Row (instant hardware ColorMatrixColorFilter!)
        final OnionConfig badgeCfg = OnionConfig.getInstance(act);
        final int[] palette = new int[]{
                0,          // Original Bob 3D material
                0xFFFFD700, // Gold
                0xFFFF3B5C, // Crimson
                0xFF22D3EE, // Neon Cyan
                0xFFA855F7, // Violet
                0xFF10B981, // Emerald
                0xFFF472B6, // Rose
                0xFF3B82F6, // Sapphire
                0xFFE2E8F0  // Platinum / Silver
        };
        LinearLayout colorRow = new LinearLayout(act);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crLp.bottomMargin = Math.round(12 * d);
        final View[] swatchViews = new View[palette.length];
        for (int ci = 0; ci < palette.length; ci++) {
            final int colVal = palette[ci];
            final int idx = ci;
            View dot = new View(act);
            int sz = Math.round(24 * d);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(sz, sz);
            dlp.leftMargin = Math.round(4 * d);
            dlp.rightMargin = Math.round(4 * d);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(colVal == 0 ? 0xFF2C2C32 : colVal);
            boolean sel = (badgeCfg.getBadge3dColor() == colVal);
            bg.setStroke(Math.round((sel ? 2.4f : 1.0f) * d), sel ? 0xFFFFFFFF : 0x55FFFFFF);
            dot.setBackground(bg);
            dot.setOnClickListener(v -> {
                badgeCfg.setBadge3dColor(colVal);
                heroView.setCustomTintColor(colVal);
                for (int k = 0; k < swatchViews.length; k++) {
                    if (swatchViews[k] != null && swatchViews[k].getBackground() instanceof GradientDrawable) {
                        boolean s = (k == idx);
                        ((GradientDrawable) swatchViews[k].getBackground()).setStroke(
                                Math.round((s ? 2.4f : 1.0f) * d), s ? 0xFFFFFFFF : 0x55FFFFFF);
                    }
                }
            });
            swatchViews[ci] = dot;
            colorRow.addView(dot, dlp);
        }
        content.addView(colorRow, crLp);

        // 2. Gradient Serial Pill ("Nova #1", "Spark #1", "Swifft #1", "Снежинка #4210", etc.)
        TextView pill = new TextView(act);
        pill.setText(getPillLabel(type, number));
        pill.setTextColor(Color.WHITE);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pill.setPadding(Math.round(16 * d), Math.round(6 * d), Math.round(16 * d), Math.round(6 * d));
        GradientDrawable pillBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, getPillGradient(type));
        pillBg.setCornerRadius(999f);
        pill.setBackground(pillBg);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.bottomMargin = Math.round(14 * d);
        content.addView(pill, pillLp);

        // 3. Headline with colored displayName
        TextView headline = new TextView(act);
        headline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        headline.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        headline.setGravity(Gravity.CENTER);
        headline.setLineSpacing(2f * d, 1.05f);

        String suffix;
        int nameHighlight;
        if (isNova) {
            suffix = " поддерживает\nonionGram";
            nameHighlight = 0xFFFF5A5F;
        } else if (isSupport) {
            suffix = " — официальная\nподдержка onionGram";
            nameHighlight = 0xFF34D399;
        } else if (isSpark) {
            suffix = " — официальный\nпроект Spark";
            nameHighlight = 0xFF38BDF8;
        } else if (isSwifft) {
            suffix = " — оригинальный\nаккаунт onion";
            nameHighlight = 0xFFA78BFA;
        } else {
            suffix = " использует\nonionGram";
            nameHighlight = getPrimaryAccent(type);
        }

        SpannableStringBuilder ssb = new SpannableStringBuilder(displayName + suffix);
        ssb.setSpan(new ForegroundColorSpan(nameHighlight), 0, displayName.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ssb.setSpan(new ForegroundColorSpan(Color.WHITE), displayName.length(), ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        headline.setText(ssb);
        content.addView(headline);

        // 4. Subtitle
        TextView sub = new TextView(act);
        if (isNova) sub.setText("Премиум-метка Nova даёт:");
        else if (isSupport) sub.setText("Официальная служба поддержки пользователей:");
        else if (isSpark) sub.setText("Официальная экосистема команды onion:");
        else if (isSwifft) sub.setText("Подтверждённый оригинальный статус:");
        else sub.setText("Бесплатный значок профиля onionGram:");
        sub.setTextColor(0xFFB4B6BD);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Math.round(10 * d);
        subLp.bottomMargin = Math.round(16 * d);
        content.addView(sub, subLp);

        // 5. Tier-specific feature rows
        if (isNova) {
            content.addView(makeFeatureRow(act, d, ICON_BADGE,
                    "Премиум-значок Nova",
                    "Подвижная восьмилучевая звезда с вашим номером рядом с именем — её видят все в onionGram."));
            content.addView(makeFeatureRow(act, d, ICON_ROUTER,
                    "Приоритетный onionRouter",
                    "Быстрый доступ к выделенным Fake-TLS узлам и стабильной работе без VPN."));
            content.addView(makeFeatureRow(act, d, ICON_SPARK,
                    "Особые темы и эффекты",
                    "Приоритетные пресеты Spark, Winter и расширенного Liquid Glass."));
            content.addView(makeFeatureRow(act, d, ICON_EARLY,
                    "Ранние сборки onionGram",
                    "Закрытый доступ к тестовым версиям и новым функциям до официального релиза."));

            addSectionTitle(act, d, content, "Как получить Nova");
            content.addView(makeFeatureRow(act, d, ICON_SUPPORT,
                    "Поддержать проект",
                    "Подойдёт любая поддержка — донат, помощь в тестировании или развитии onionGram."));
            content.addView(makeFeatureRow(act, d, ICON_SEND,
                    "Написать администратору",
                    "Напишите @Lixce в Telegram и расскажите о вашем вкладе в проект."));
            content.addView(makeFeatureRow(act, d, ICON_HEART,
                    "Получить метку Nova",
                    "После подтверждения в вашем профиле появится номерной премиум-значок Nova."));
        } else if (isSupport) {
            content.addView(makeFeatureRow(act, d, ICON_SHIELD,
                    "Официальная поддержка onionGram",
                    "Подтверждает, что перед вами настоящий агент службы поддержки проекта onionGram."));
            content.addView(makeFeatureRow(act, d, ICON_SEND,
                    "Помощь пользователям",
                    "Консультации по настройке клиента, onionRouter, обновлениям и решению проблем."));
            content.addView(makeFeatureRow(act, d, ICON_BADGE,
                    "Защита от мошенников",
                    "Настоящая поддержка никогда не просит коды входа из Telegram и облачные пароли."));
            content.addView(makeFeatureRow(act, d, ICON_KEY,
                    "Выдача только с мастер-узла",
                    "Специальный знак поддержки подписывается и выдаётся исключительно командой onion."));
        } else if (isSpark) {
            content.addView(makeFeatureRow(act, d, ICON_SPARK,
                    "Официальная метка Spark",
                    "Выдаётся исключительно официальным каналам и ботам проекта Spark."));
            content.addView(makeFeatureRow(act, d, ICON_ROUTER,
                    "Экосистема Spark OSINT",
                    "В проект Spark входит Spark OSINT: OSINT-бот в Telegram и отдельная программа для ПК."));
            content.addView(makeFeatureRow(act, d, ICON_SHIELD,
                    "Главная команда onion",
                    "Команда onion развивает 2 проекта: Spark и клиент onionGram."));
            content.addView(makeFeatureRow(act, d, ICON_KEY,
                    "Выдача только с мастер-узла",
                    "Метка Spark выдаётся исключительно администрацией для официальных каналов и ботов."));
        } else if (isSwifft) {
            content.addView(makeFeatureRow(act, d, ICON_BADGE,
                    "Оригинальный аккаунт Swifft",
                    "Подтверждает подлинный аккаунт администрации команды onion и официальные ресурсы onionGram."));
            content.addView(makeFeatureRow(act, d, ICON_SHIELD,
                    "Главная команда onion",
                    "Команда onion создаёт и развивает 2 флагманских проекта: Spark (Spark OSINT) и onionGram."));
            content.addView(makeFeatureRow(act, d, ICON_EARLY,
                    "Прямые обновления и анонсы",
                    "Проверенный источник новостей, сборок и официальной поддержки пользователей."));
            content.addView(makeFeatureRow(act, d, ICON_KEY,
                    "Выдача только с мастер-узла",
                    "Метка Swifft подписывается и выдаётся исключительно администрацией команды onion."));
        } else {
            content.addView(makeFeatureRow(act, d, ICON_BADGE,
                    "Бесплатный номерной значок",
                    "Уникальный подвижный значок с вашим личным номером #" + number + " прямо рядом с именем."));
            content.addView(makeFeatureRow(act, d, ICON_SPARK,
                    "Несколько стилей на выбор",
                    "Снежинка, Звезда, Кристалл, Молния, Луна и Искра — меняйте бесплатно в Настройках -> Основные."));
            content.addView(makeFeatureRow(act, d, ICON_HEART,
                    "Хотите премиум-метку Nova?",
                    "Поддержите проект onionGram через @Lixce, чтобы получить эксклюзивную восьмилучевую звезду Nova."));
        }

        scroll.addView(content);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 6. Sticky bottom CTA
        FrameLayout btnWrap = new FrameLayout(act);
        btnWrap.setPadding(Math.round(16 * d), Math.round(10 * d), Math.round(16 * d), Math.round(18 * d));
        btnWrap.setBackgroundColor(0xFF161618);

        TextView cta = new TextView(act);
        if (isNova) cta.setText("Поддержать проект (@Lixce)");
        else if (isSupport) cta.setText("Официальный чат @oniongramchat");
        else if (isFree) cta.setText("Получить премиум Nova (@Lixce)");
        else cta.setText("Официальный канал @onion_gramm");
        cta.setTextColor(Color.WHITE);
        cta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        cta.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        cta.setGravity(Gravity.CENTER);
        GradientDrawable ctaBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, getPillGradient(type));
        ctaBg.setCornerRadius(26f * d);
        cta.setBackground(ctaBg);
        cta.setOnClickListener(v -> {
            dialog.dismiss();
            String url = isSupport ? OnionConfig.CHAT_URL
                    : ((isNova || isFree) ? "https://t.me/Lixce" : OnionConfig.CHANNEL_URL);
            openTelegramLink(act, url);
        });
        btnWrap.addView(cta, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(50 * d)));
        sheet.addView(btnWrap);

        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.84f);
        FrameLayout root = new FrameLayout(act);
        root.addView(sheet, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxH, Gravity.BOTTOM));

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = 0.62f;
            w.setAttributes(wlp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }

        sheet.setTranslationY(240f * d);
        sheet.setAlpha(0f);
        dialog.show();
        sheet.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(260)
                .setInterpolator(new DecelerateInterpolator(2.2f))
                .start();
    }

    private static void addSectionTitle(Context ctx, float d, LinearLayout parent, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(14 * d);
        lp.bottomMargin = Math.round(14 * d);
        parent.addView(tv, lp);
    }

    private static String getPillLabel(String type, int number) {
        if ("support".equals(type)) return "Поддержка onionGram";
        if ("nova".equals(type)) return "Nova #" + number;
        if ("spark".equals(type)) return "Spark #" + number;
        if ("swifft".equals(type)) return "Swifft #" + number;
        if ("free_snow".equals(type)) return "Снежинка #" + number;
        if ("free_star".equals(type)) return "Звезда #" + number;
        if ("free_crystal".equals(type)) return "Кристалл #" + number;
        if ("free_bolt".equals(type)) return "Молния #" + number;
        if ("free_moon".equals(type)) return "Луна #" + number;
        if ("free_flame".equals(type)) return "Искра #" + number;
        return "onionGram #" + number;
    }

    private static int[] getPillGradient(String type) {
        if ("support".equals(type)) return new int[]{0xFF059669, 0xFF06B6D4};
        if ("nova".equals(type)) return new int[]{0xFFFF3B4E, 0xFFFF9A62};
        if ("spark".equals(type)) return new int[]{0xFF7C3AED, 0xFF0EA5E9};
        if ("swifft".equals(type)) return new int[]{0xFF6D28D9, 0xFFA78BFA};
        if ("free_snow".equals(type)) return new int[]{0xFF0284C7, 0xFF38BDF8};
        if ("free_star".equals(type)) return new int[]{0xFFD97706, 0xFFFBBF24};
        if ("free_crystal".equals(type)) return new int[]{0xFF2563EB, 0xFF22D3EE};
        if ("free_bolt".equals(type)) return new int[]{0xFFEA580C, 0xFFFACC15};
        if ("free_moon".equals(type)) return new int[]{0xFF4F46E5, 0xFF818CF8};
        if ("free_flame".equals(type)) return new int[]{0xFFDC2626, 0xFFFB923C};
        return new int[]{0xFF7C3AED, 0xFFA78BFA};
    }

    private static int getPrimaryAccent(String type) {
        int[] g = getPillGradient(type);
        return g[1];
    }

    private static void openTelegramLink(Activity act, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.setPackage(act.getPackageName());
            act.startActivity(i);
        } catch (Throwable t) {
            try {
                act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Throwable ignored) {}
        }
    }

    private static final int ICON_BADGE = 1;
    private static final int ICON_ROUTER = 2;
    private static final int ICON_SPARK = 3;
    private static final int ICON_EARLY = 4;
    private static final int ICON_SUPPORT = 5;
    private static final int ICON_SEND = 6;
    private static final int ICON_HEART = 7;
    private static final int ICON_SHIELD = 8;
    private static final int ICON_KEY = 9;

    private static LinearLayout makeFeatureRow(Context ctx, float d, int iconKind, String title, String subtitle) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = Math.round(16 * d);
        row.setLayoutParams(rlp);

        OutlineIconView icon = new OutlineIconView(ctx, iconKind);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d));
        ilp.topMargin = Math.round(2 * d);
        ilp.rightMargin = Math.round(16 * d);
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        col.addView(t);

        TextView s = new TextView(ctx);
        s.setText(subtitle);
        s.setTextColor(0xFF8E929B);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        s.setLineSpacing(2f * d, 1f);
        s.setPadding(0, Math.round(2 * d), 0, 0);
        col.addView(s);

        row.addView(col);
        return row;
    }

    private static final class OutlineIconView extends View {
        private final int kind;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        OutlineIconView(Context ctx, int kind) {
            super(ctx);
            this.kind = kind;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(0xFFE6E8EE);
        }

        @Override
        protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight());
            float k = s / 24f;
            p.setStrokeWidth(1.85f * k);
            switch (kind) {
                case ICON_BADGE:
                    c.drawPath(build4PointStar(12f * k, 12f * k, 8.5f * k), p);
                    break;
                case ICON_ROUTER:
                    c.drawCircle(12f * k, 12f * k, 8.5f * k, p);
                    c.drawOval(new RectF(7.5f * k, 3.5f * k, 16.5f * k, 20.5f * k), p);
                    c.drawLine(3.8f * k, 12f * k, 20.2f * k, 12f * k, p);
                    break;
                case ICON_SPARK:
                    c.drawPath(build4PointStar(14.5f * k, 9.5f * k, 6f * k), p);
                    c.drawLine(6.8f * k, 13.2f * k, 4.2f * k, 15.8f * k, p);
                    c.drawLine(10.2f * k, 14.2f * k, 4.4f * k, 20.0f * k, p);
                    break;
                case ICON_EARLY: {
                    Path meg = new Path();
                    meg.moveTo(4f * k, 10f * k);
                    meg.lineTo(10f * k, 10f * k);
                    meg.lineTo(18.5f * k, 5.5f * k);
                    meg.lineTo(18.5f * k, 18.5f * k);
                    meg.lineTo(10f * k, 14f * k);
                    meg.lineTo(4f * k, 14f * k);
                    meg.close();
                    c.drawPath(meg, p);
                    c.drawLine(8f * k, 14.5f * k, 9.5f * k, 19.5f * k, p);
                    break;
                }
                case ICON_SUPPORT:
                    c.drawCircle(12f * k, 12f * k, 8.5f * k, p);
                    c.drawLine(12f * k, 7.5f * k, 12f * k, 16.5f * k, p);
                    c.drawLine(8.5f * k, 12f * k, 15.5f * k, 12f * k, p);
                    break;
                case ICON_SEND: {
                    Path plane = new Path();
                    plane.moveTo(20f * k, 4.5f * k);
                    plane.lineTo(3.5f * k, 11f * k);
                    plane.lineTo(10.5f * k, 13.5f * k);
                    plane.lineTo(13f * k, 20.5f * k);
                    plane.close();
                    c.drawPath(plane, p);
                    c.drawLine(10.5f * k, 13.5f * k, 20f * k, 4.5f * k, p);
                    break;
                }
                case ICON_HEART: {
                    Path h = new Path();
                    h.moveTo(12f * k, 19.5f * k);
                    h.cubicTo(4f * k, 14.5f * k, 3.5f * k, 7.5f * k, 8f * k, 6f * k);
                    h.cubicTo(10.2f * k, 5.3f * k, 11.4f * k, 6.8f * k, 12f * k, 8.2f * k);
                    h.cubicTo(12.6f * k, 6.8f * k, 13.8f * k, 5.3f * k, 16f * k, 6f * k);
                    h.cubicTo(20.5f * k, 7.5f * k, 20f * k, 14.5f * k, 12f * k, 19.5f * k);
                    c.drawPath(h, p);
                    break;
                }
                case ICON_SHIELD: {
                    Path sh = new Path();
                    sh.moveTo(12f * k, 3.2f * k);
                    sh.lineTo(19.5f * k, 6.5f * k);
                    sh.lineTo(19.5f * k, 12.2f * k);
                    sh.cubicTo(19.5f * k, 16.8f * k, 16f * k, 19.8f * k, 12f * k, 21f * k);
                    sh.cubicTo(8f * k, 19.8f * k, 4.5f * k, 16.8f * k, 4.5f * k, 12.2f * k);
                    sh.lineTo(4.5f * k, 6.5f * k);
                    sh.close();
                    c.drawPath(sh, p);
                    break;
                }
                case ICON_KEY:
                default:
                    c.drawCircle(8.5f * k, 12f * k, 4f * k, p);
                    c.drawLine(12.5f * k, 12f * k, 20.5f * k, 12f * k, p);
                    c.drawLine(17.5f * k, 12f * k, 17.5f * k, 15.5f * k, p);
                    c.drawLine(20.5f * k, 12f * k, 20.5f * k, 15f * k, p);
                    break;
            }
        }
    }

    private static final class BadgeHeroView extends View {
        private final String type;
        private final int badgeNumber;
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint secondaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint specPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect srcRectA = new Rect();
        private final RectF bmpDst = new RectF();
        private final Path sparkPath = new Path();
        private Bitmap spinAtlas;
        private Bitmap hero3dBitmap;

        private int customTintColor = 0;
        private RadialGradient cachedGlow;
        private int cachedGlowColor = 0;
        private float cachedGlowR = -1f;

        private ValueAnimator anim;
        private float phase = 0f;
        private float yawDeg = 342f;       // start at flattering -18° 3/4 hero angle
        private float yawVelocity = 6.5f;  // subtle introductory showcase spin on open
        private float pitchTilt = 0f;      // elastic vertical tilt from finger drag
        private boolean dragging = false;
        private float lastTouchX = 0f;
        private float lastTouchY = 0f;
        private long lastTickNs = 0L;

        private final float[][] sparkles = new float[][]{
                {0.18f, 0.20f, 3.2f, 0.0f}, {0.82f, 0.18f, 3.6f, 0.8f},
                {0.26f, 0.42f, 2.4f, 1.5f}, {0.74f, 0.36f, 2.8f, 2.1f},
                {0.14f, 0.65f, 3.0f, 2.7f}, {0.86f, 0.62f, 3.4f, 3.3f},
                {0.32f, 0.78f, 2.6f, 4.0f}, {0.68f, 0.80f, 2.8f, 4.7f},
                {0.44f, 0.14f, 2.2f, 5.2f}, {0.58f, 0.16f, 2.5f, 1.1f},
                {0.22f, 0.86f, 2.0f, 3.8f}, {0.79f, 0.84f, 2.3f, 0.4f},
        };

        BadgeHeroView(Context ctx, String type, int badgeNumber) {
            super(ctx);
            this.type = type;
            this.badgeNumber = badgeNumber;
            this.customTintColor = OnionConfig.getInstance(ctx).getBadge3dColor();
            applyTintFilter();

            // Instant cache hit OR zero-lag async decode on background thread (NEVER blocks UI thread!)
            this.spinAtlas = Onion3DAssets.getCachedSpinAtlas(type);
            if (this.spinAtlas == null) {
                Onion3DAssets.loadBadgeSpinAtlasAsync(ctx, type, new Onion3DAssets.LoadCallback() {
                    @Override
                    public void onLoaded(Bitmap atlas) {
                        if (atlas != null && !atlas.isRecycled()) {
                            spinAtlas = atlas;
                            invalidate();
                        } else {
                            hero3dBitmap = Onion3DAssets.getBadgeBitmap(getContext(), type);
                            invalidate();
                        }
                    }
                });
            }
            rimPaint.setStyle(Paint.Style.STROKE);
            trailPaint.setStyle(Paint.Style.STROKE);
            trailPaint.setStrokeCap(Paint.Cap.ROUND);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        }

        public void setCustomTintColor(int argb) {
            this.customTintColor = argb;
            this.cachedGlow = null;
            applyTintFilter();
            invalidate();
        }

        private void applyTintFilter() {
            bmpPaint.setColorFilter(Onion3DAssets.get3dTintFilter(customTintColor));
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (anim == null) {
                anim = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2.0));
                anim.setDuration(4200);
                anim.setRepeatCount(ValueAnimator.INFINITE);
                anim.setInterpolator(new LinearInterpolator());
                anim.addUpdateListener(a -> {
                    long now = System.nanoTime();
                    float dt = (lastTickNs == 0L) ? 0.016f : Math.min(0.05f, (now - lastTickNs) / 1_000_000_000f);
                    lastTickNs = now;
                    phase = (Float) a.getAnimatedValue();
                    if (!dragging) {
                        // Gentle continuous 3D orbit (~36 deg/s) + smooth fling inertia decay
                        yawDeg += (36f * dt) + yawVelocity;
                        if (Math.abs(yawVelocity) > 0.06f) {
                            yawVelocity *= 0.94f;
                        } else {
                            yawVelocity = 0f;
                        }
                        pitchTilt *= 0.88f;
                    }
                    yawDeg = ((yawDeg % 360f) + 360f) % 360f;
                    postInvalidateOnAnimation();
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
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int act = event.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                dragging = true;
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                yawVelocity = 0f;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dx = event.getX() - lastTouchX;
                float dy = event.getY() - lastTouchY;
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                float deltaYaw = dx * 0.90f;
                yawDeg = ((yawDeg + deltaYaw) % 360f + 360f) % 360f;
                yawVelocity = Math.max(-22f, Math.min(22f, deltaYaw * 0.82f));
                pitchTilt = Math.max(-18f, Math.min(18f, pitchTilt + dy * 0.12f));
                postInvalidateOnAnimation();
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                if (Math.abs(yawVelocity) < 1.5f) {
                    yawVelocity = 10f;
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void drawTinyStar(Canvas c, float cx, float cy, float r) {
            float ir = r * 0.28f;
            sparkPath.reset();
            sparkPath.moveTo(cx, cy - r);
            sparkPath.lineTo(cx + ir, cy - ir);
            sparkPath.lineTo(cx + r, cy);
            sparkPath.lineTo(cx + ir, cy + ir);
            sparkPath.lineTo(cx, cy + r);
            sparkPath.lineTo(cx - ir, cy + ir);
            sparkPath.lineTo(cx - r, cy);
            sparkPath.lineTo(cx - ir, cy - ir);
            sparkPath.close();
            c.drawPath(sparkPath, sparkPaint);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float d = getResources().getDisplayMetrics().density;
            float cx = w * 0.5f;
            float cy = h * 0.52f;
            float bobY = (float) Math.sin(phase) * 6f * d;

            int[] grad = getPillGradient(type);
            int accentPrimary = (customTintColor != 0) ? (customTintColor | 0xFF000000) : grad[0];
            int accentBright = (customTintColor != 0) ? (customTintColor | 0xFF000000) : grad[1];

            // Zero-allocation sparkle pass (reuses sparkPath)
            sparkPaint.setColor(accentBright);
            for (int i = 0; i < sparkles.length; i++) {
                float sx = sparkles[i][0] * w;
                float sy = sparkles[i][1] * h;
                float sr = sparkles[i][2] * d;
                float off = sparkles[i][3];
                float tw = 0.2f + 0.8f * Math.abs((float) Math.sin(phase + off));
                sparkPaint.setAlpha((int) (205 * tw));
                drawTinyStar(canvas, sx, sy, sr * (0.7f + 0.4f * tw));
            }

            // Cached ambient halo shader (ZERO per-frame RadialGradient allocation!)
            float glowR = 78f * d;
            if (cachedGlow == null || cachedGlowColor != accentPrimary || Math.abs(cachedGlowR - glowR) > 1f) {
                int g0 = (0x4C << 24) | (accentPrimary & 0x00FFFFFF);
                int g1 = (0x1A << 24) | (accentBright & 0x00FFFFFF);
                cachedGlow = new RadialGradient(0f, 0f, glowR,
                        new int[]{g0, g1, 0x00000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
                cachedGlowColor = accentPrimary;
                cachedGlowR = glowR;
            }
            canvas.save();
            canvas.translate(cx, cy + bobY);
            glowPaint.setShader(cachedGlow);
            canvas.drawCircle(0f, 0f, glowR, glowPaint);
            canvas.restore();

            // 1. LAG-FREE 60/120fps 360° Bob 3D Turntable (single pre-scaled GPU draw + hardware tint filter!)
            if (spinAtlas != null && !spinAtlas.isRecycled()) {
                int cols = Onion3DAssets.SPIN_COLS;
                int rows = Onion3DAssets.SPIN_ROWS;
                int total = Onion3DAssets.SPIN_FRAMES;
                int cellW = spinAtlas.getWidth() / cols;
                int cellH = spinAtlas.getHeight() / rows;
                if (cellW > 0 && cellH > 0) {
                    int idx = Math.round((yawDeg / 360f) * total) % total;
                    if (idx < 0) idx += total;
                    int cA = idx % cols, rA = idx / cols;
                    srcRectA.set(cA * cellW, rA * cellH, (cA + 1) * cellW, (rA + 1) * cellH);

                    float halfImg = 82f * d;
                    float tiltZ = (float) Math.sin(phase) * 3.0f + pitchTilt * 0.35f;
                    float scaleY = 1.0f - Math.abs(pitchTilt) * 0.008f;

                    bmpDst.set(-halfImg, -halfImg, halfImg, halfImg);
                    canvas.save();
                    canvas.translate(cx, cy + bobY + pitchTilt * 0.45f * d);
                    canvas.rotate(tiltZ);
                    canvas.scale(1.0f, Math.max(0.84f, scaleY));
                    bmpPaint.setAlpha(255);
                    canvas.drawBitmap(spinAtlas, srcRectA, bmpDst, bmpPaint);
                    canvas.restore();
                    return;
                }
            }

            // 2. Static 3D PNG fallback while async atlas loads (1st frame only)
            if (hero3dBitmap != null && !hero3dBitmap.isRecycled()) {
                float halfImg = 78f * d;
                float tilt = (float) Math.sin(phase) * 6f;
                bmpDst.set(-halfImg, -halfImg, halfImg, halfImg);
                canvas.save();
                canvas.translate(cx, cy + bobY);
                canvas.rotate(tilt);
                canvas.drawBitmap(hero3dBitmap, null, bmpDst, bmpPaint);
                canvas.restore();
                return;
            }

            float r = 52f * d;
            if ("spark".equals(type)) {
                float trPulse = 0.7f + 0.3f * (float) Math.sin(phase * 2f);
                trailPaint.setStrokeWidth(4.5f * d);
                trailPaint.setShader(new LinearGradient(
                        cx - 12f * d, cy + bobY + 12f * d, cx - 64f * d, cy + bobY + 62f * d,
                        0xDDC4B5FD, 0x0038BDF8, Shader.TileMode.CLAMP));
                trailPaint.setAlpha((int) (230 * trPulse));
                canvas.drawLine(cx - 24f * d, cy + bobY + 8f * d, cx - 52f * d, cy + bobY + 34f * d, trailPaint);
                canvas.drawLine(cx - 10f * d, cy + bobY + 18f * d, cx - 54f * d, cy + bobY + 60f * d, trailPaint);
                canvas.drawLine(cx + 2f * d, cy + bobY + 32f * d, cx - 26f * d, cy + bobY + 58f * d, trailPaint);
            }

            float gentleTilt = (float) Math.sin(phase) * 9f + yawDeg;
            float scaleX = 0.90f + 0.10f * (float) Math.cos(phase + Math.toRadians(yawDeg * 2f));
            float scaleY = 0.96f + 0.04f * (float) Math.sin(phase * 2f);

            canvas.save();
            canvas.translate(cx, cy + bobY);
            canvas.rotate(gentleTilt);
            canvas.scale(scaleX, scaleY);

            if ("support".equals(type)) {
                // Animated 3D Emerald-Teal Support Shield with glowing white checkmark (NO number!)
                Path shield = buildShield(0f, 0f, r * 0.96f);
                mainPaint.setShader(new LinearGradient(-r * 0.7f, -r * 0.9f, r * 0.7f, r * 0.9f,
                        new int[]{0xFFD1FAE5, 0xFF10B981, 0xFF0891B2}, new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(shield, mainPaint);

                specPaint.setShader(new RadialGradient(-10f * d, -14f * d, r * 0.75f,
                        new int[]{0x99FFFFFF, 0x18FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawCircle(-4f * d, -6f * d, r * 0.46f, specPaint);

                rimPaint.setStrokeWidth(1.8f * d);
                rimPaint.setColor(0x66FFFFFF);
                canvas.drawPath(shield, rimPaint);

                // Crisp glowing checkmark inside shield (no serial number)
                trailPaint.setShader(null);
                trailPaint.setAlpha(255);
                trailPaint.setColor(0xFFFFFFFF);
                trailPaint.setStrokeWidth(5.2f * d);
                Path chk = new Path();
                chk.moveTo(-16f * d, 2f * d);
                chk.lineTo(-4f * d, 14f * d);
                chk.lineTo(18f * d, -12f * d);
                canvas.drawPath(chk, trailPaint);
            } else if ("nova".equals(type)) {
                // NOVA (Premium Supporter): 8-rayed radiant double Nova star
                canvas.save();
                canvas.rotate(45f + (float) Math.toDegrees(phase * 0.5f));
                Path diag = buildRounded4PointStar(0f, 0f, r * 0.80f, 0.32f);
                secondaryPaint.setShader(new LinearGradient(-r, -r, r, r,
                        new int[]{0xFFFFF3C4, 0xFFFF8E53, 0xFFFF3B4E}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(diag, secondaryPaint);
                canvas.restore();

                Path mainStar = buildRounded4PointStar(0f, 0f, r, 0.34f);
                mainPaint.setShader(new LinearGradient(-r * 0.75f, -r * 0.85f, r * 0.75f, r * 0.85f,
                        new int[]{0xFFFFF7D6, 0xFFFF9A8B, 0xFFFF3B4E}, new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(mainStar, mainPaint);
                drawGlossAndNumber(canvas, d, mainStar, r, 0xAA7F1D1D);
            } else if ("free_snow".equals(type)) {
                canvas.rotate((float) Math.toDegrees(phase * 0.5f));
                drawSnowflake(canvas, r * 0.88f, 5.2f * d, trailPaint, 0xFFBAE6FD);
                textPaint.setTextSize(11.5f * d);
                textPaint.setColor(0xFFFFFFFF);
                canvas.drawText("#" + badgeNumber, 0f, 4f * d, textPaint);
            } else {
                Path shape;
                if ("free_star".equals(type)) shape = build5PointStar(0f, 0f, r * 0.95f, r * 0.44f);
                else if ("free_crystal".equals(type)) shape = buildCrystal(0f, 0f, r * 0.95f);
                else if ("free_bolt".equals(type)) shape = buildBolt(0f, 0f, r * 0.95f);
                else if ("free_moon".equals(type)) shape = buildCrescent(0f, 0f, r * 0.86f);
                else if ("free_flame".equals(type)) shape = buildFlame(0f, 0f, r * 0.92f);
                else shape = buildRounded4PointStar(0f, 0f, r, 0.34f);

                mainPaint.setShader(new LinearGradient(-r * 0.75f, -r * 0.85f, r * 0.75f, r * 0.85f,
                        new int[]{0xFFFFFFFF, grad[1], grad[0]}, new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(shape, mainPaint);
                drawGlossAndNumber(canvas, d, shape, r, 0xBB1E1B4B);
            }

            canvas.restore();
        }

        private void drawGlossAndNumber(Canvas canvas, float d, Path outer, float r, int numColor) {
            specPaint.setShader(new RadialGradient(-10f * d, -14f * d, r * 0.75f,
                    new int[]{0x99FFFFFF, 0x18FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(-4f * d, -6f * d, r * 0.48f, specPaint);

            rimPaint.setStrokeWidth(1.6f * d);
            rimPaint.setColor(0x55FFFFFF);
            canvas.drawPath(outer, rimPaint);

            textPaint.setTextSize(11.5f * d);
            textPaint.setColor(numColor);
            canvas.drawText("#" + badgeNumber, 0f, 4.5f * d, textPaint);
        }
    }

    private static String extractDisplayName(Object user, String fallbackUsername) {
        if (user == null) return fallbackUsername;
        try {
            Object fn = getObjectField(user, "first_name");
            Object ln = getObjectField(user, "last_name");
            StringBuilder sb = new StringBuilder();
            if (fn instanceof String && !((String) fn).trim().isEmpty()) sb.append(((String) fn).trim());
            if (ln instanceof String && !((String) ln).trim().isEmpty()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(((String) ln).trim());
            }
            if (sb.length() > 0) return sb.toString();
        } catch (Throwable ignored) {}
        return fallbackUsername;
    }

    private static String extractChatTitle(Object chat, String fallbackUsername) {
        if (chat == null) return fallbackUsername;
        try {
            Object t = getObjectField(chat, "title");
            if (t instanceof String && !((String) t).trim().isEmpty()) return ((String) t).trim();
        } catch (Throwable ignored) {}
        return fallbackUsername;
    }

    private static String extractUsername(Object tlObj) {
        if (tlObj == null) return null;
        try {
            Object u = getObjectField(tlObj, "username");
            if (u instanceof String && !((String) u).isEmpty()) return (String) u;
            Object list = getObjectField(tlObj, "usernames");
            if (list instanceof java.util.List) {
                for (Object item : (java.util.List<?>) list) {
                    Object iu = getObjectField(item, "username");
                    if (iu instanceof String && !((String) iu).isEmpty()) return (String) iu;
                }
            }
        } catch (Throwable ignored) {}
        return null;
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

    private static Object invokeOneArg(Object target, String name, Class<?> paramType, Object arg) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name, paramType);
                m.setAccessible(true);
                return m.invoke(target, arg);
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static Object getObjectField(Object target, String name) {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static long getLongField(Object target, String name) {
        Object o = getObjectField(target, name);
        return (o instanceof Number) ? ((Number) o).longValue() : 0L;
    }
}
