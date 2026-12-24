package com.oniongram.sync;

import android.content.Context;
import android.content.SharedPreferences;

import com.oniongram.OnionConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * OnionCloudSync — Zero-config real-time peer sync for ALL onionGram users:
 *  1. Syncs free animated profile badges ("snow", "star", "crystal", "bolt", "moon", "flame")
 *     AND animated profile header backdrops ("spark", "winter", "aurora", "nebula", "matrix")
 *     so OTHER onionGram users see your customization in your profile, chats, and dialog list!
 *  2. Syncs channel reposts across all onionGram users so everyone sees real total repost
 *     counts ("↻ N"), contacts who reposted, and other users' Profile "Репосты" tabs (with privacy).
 *
 * Uses local persistent cache (0ms read) + background HTTPS sync over ntfy.sh cached event channels.
 */
public final class OnionCloudSync {

    private static final String TOPIC_PROFILES = "https://ntfy.sh/oniongram_v3_profiles_sync_7c2e";
    private static final String TOPIC_REPOSTS = "https://ntfy.sh/oniongram_v3_reposts_sync_7c2e";

    private static final String PREFS_NAME = "oniongram_cloud_sync_v3";
    private static final String KEY_PROFILES_JSON = "profiles_cache";
    private static final String KEY_REPOSTS_JSON = "reposts_cache";
    private static final String KEY_LAST_PULL_MS = "last_pull_ms";
    private static final long PULL_INTERVAL_MS = 2 * 60 * 1000L; // 2 min

    public static final class UserProfileCosmetics {
        public long userId;
        public String username;
        public String freeBadge;   // "none" | "snow" | "star" | "crystal" | "bolt" | "moon" | "flame"
        public String backdrop;    // "none" | "spark" | "winter" | "aurora" | "nebula" | "matrix"
        public int repostsPrivacy; // 0=all, 1=contacts, 2=nobody
        public long updatedAt;
    }

    public static final class SyncedRepost {
        public long channelId;
        public String channelTitle;
        public String channelUsername;
        public int msgId;
        public String text;
        public String mediaLabel;
        public int views;
        public long dateSec;
        public long userId;
        public String displayName;
        public String username;
        public int privacy; // 0=all, 1=contacts, 2=nobody
        public long atMs;
    }

    private static final ConcurrentHashMap<Long, UserProfileCosmetics> profilesById = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, UserProfileCosmetics> profilesByUser = new ConcurrentHashMap<>();

    // Key: abs(channelId) + "_" + msgId -> map of reposterUserId -> SyncedRepost
    private static final ConcurrentHashMap<String, ConcurrentHashMap<Long, SyncedRepost>> repostsByMsg = new ConcurrentHashMap<>();
    // Key: reposterUserId -> list of their reposted posts
    private static final ConcurrentHashMap<Long, List<SyncedRepost>> repostsByUser = new ConcurrentHashMap<>();

    private static final AtomicBoolean loaded = new AtomicBoolean(false);
    private static final AtomicBoolean pulling = new AtomicBoolean(false);
    private static volatile long lastOwnPublishMs = 0L;

    private OnionCloudSync() {}

    public static void ensureInit(Context ctx) {
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        if (loaded.compareAndSet(false, true)) {
            loadLocalCache(app);
        }
        if (!OnionConfig.getInstance(app).isCloudSyncEnabled()) return;
        SharedPreferences sp = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long last = sp.getLong(KEY_LAST_PULL_MS, 0L);
        if (System.currentTimeMillis() - last > PULL_INTERVAL_MS) {
            pullAllAsync(app);
        }
    }

    public static UserProfileCosmetics getUserCosmetics(long userId, String username) {
        if (userId != 0L) {
            UserProfileCosmetics c = profilesById.get(Math.abs(userId));
            if (c != null) return c;
        }
        if (username != null && !username.trim().isEmpty()) {
            String u = username.trim().toLowerCase(Locale.US);
            if (u.startsWith("@")) u = u.substring(1);
            UserProfileCosmetics c = profilesByUser.get(u);
            if (c != null) return c;
        }
        return null;
    }

    public static boolean hasAnyReposts() {
        return !repostsByMsg.isEmpty();
    }

    public static List<SyncedRepost> getRepostersForMessage(long channelId, int msgId) {
        ConcurrentHashMap<Long, SyncedRepost> m = repostsByMsg.get(Math.abs(channelId) + "_" + msgId);
        if (m == null || m.isEmpty()) return Collections.emptyList();
        return new ArrayList<>(m.values());
    }

    public static List<SyncedRepost> getRepostsForUser(long userId) {
        List<SyncedRepost> list = repostsByUser.get(Math.abs(userId));
        if (list == null || list.isEmpty()) return Collections.emptyList();
        return new ArrayList<>(list);
    }

    /**
     * Publishes current user's free badge, profile backdrop, and reposts privacy so ALL other
     * onionGram users see them in profiles, chats, and dialog list.
     */
    public static void publishOwnProfileAsync(final Context ctx, final long userId, final String username) {
        if (ctx == null || userId == 0L) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final OnionConfig cfg = OnionConfig.getInstance(app);
        if (!cfg.isCloudSyncEnabled()) return;

        final UserProfileCosmetics c = new UserProfileCosmetics();
        c.userId = Math.abs(userId);
        c.username = cleanUname(username);
        c.freeBadge = cfg.getFreeBadgeStyle();
        c.backdrop = cfg.getProfileBackdropStyle();
        c.repostsPrivacy = cfg.getRepostsPrivacy();
        c.updatedAt = System.currentTimeMillis();

        putProfileLocal(c);
        saveProfilesCache(app);

        long now = System.currentTimeMillis();
        lastOwnPublishMs = now;

        Thread t = new Thread(() -> {
            try {
                JSONObject j = new JSONObject();
                j.put("uid", c.userId);
                j.put("u", c.username);
                j.put("b", c.freeBadge);
                j.put("bg", c.backdrop);
                j.put("rp", c.repostsPrivacy);
                j.put("ts", c.updatedAt);
                postEvent(TOPIC_PROFILES, j.toString());
            } catch (Throwable ignored) {}
        }, "OnionSyncPubProf");
        t.setDaemon(true);
        t.start();
    }

    public static void maybeRepublishOwnProfile(Context ctx, long userId, String username) {
        if (userId == 0L) return;
        if (System.currentTimeMillis() - lastOwnPublishMs > 30 * 60 * 1000L) {
            publishOwnProfileAsync(ctx, userId, username);
        }
    }

    /**
     * Publishes a channel repost add/remove event so other onionGram users see total counts,
     * contact reposters, and the user's Profile Reposts tab.
     */
    public static void publishRepostEventAsync(final Context ctx, final boolean added, final SyncedRepost rep) {
        if (ctx == null || rep == null || rep.channelId == 0L || rep.msgId == 0) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        applyRepostEventLocal(added, rep);
        saveRepostsCache(app);

        if (!OnionConfig.getInstance(app).isCloudSyncEnabled()) return;

        Thread t = new Thread(() -> {
            try {
                JSONObject j = new JSONObject();
                j.put("op", added ? "add" : "del");
                j.put("cid", Math.abs(rep.channelId));
                j.put("ct", trimLen(rep.channelTitle, 80));
                j.put("cu", cleanUname(rep.channelUsername));
                j.put("mid", rep.msgId);
                j.put("tx", trimLen(rep.text, 340));
                j.put("md", trimLen(rep.mediaLabel, 32));
                j.put("vw", rep.views);
                j.put("dt", rep.dateSec);
                j.put("uid", Math.abs(rep.userId));
                j.put("nm", trimLen(rep.displayName, 64));
                j.put("un", cleanUname(rep.username));
                j.put("pr", rep.privacy);
                j.put("at", rep.atMs);
                postEvent(TOPIC_REPOSTS, j.toString());
            } catch (Throwable ignored) {}
        }, "OnionSyncPubRep");
        t.setDaemon(true);
        t.start();
    }

    public static void pullAllAsync(final Context app) {
        if (app == null || !pulling.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                boolean pChanged = pullProfiles();
                boolean rChanged = pullReposts();
                if (pChanged) saveProfilesCache(app);
                if (rChanged) saveRepostsCache(app);
                app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putLong(KEY_LAST_PULL_MS, System.currentTimeMillis())
                        .apply();
            } catch (Throwable ignored) {
            } finally {
                pulling.set(false);
            }
        }, "OnionSyncPull");
        t.setDaemon(true);
        t.start();
    }

    private static boolean pullProfiles() {
        List<String> payloads = fetchEvents(TOPIC_PROFILES);
        if (payloads.isEmpty()) return false;
        boolean any = false;
        for (String payload : payloads) {
            try {
                JSONObject j = new JSONObject(payload);
                long uid = Math.abs(j.optLong("uid", 0L));
                if (uid == 0L) continue;
                long ts = j.optLong("ts", 0L);
                UserProfileCosmetics existing = profilesById.get(uid);
                if (existing != null && existing.updatedAt > ts) continue;
                UserProfileCosmetics c = new UserProfileCosmetics();
                c.userId = uid;
                c.username = cleanUname(j.optString("u", ""));
                c.freeBadge = j.optString("b", "none");
                c.backdrop = j.optString("bg", "none");
                c.repostsPrivacy = j.optInt("rp", 0);
                c.updatedAt = ts;
                putProfileLocal(c);
                any = true;
            } catch (Throwable ignored) {}
        }
        return any;
    }

    private static boolean pullReposts() {
        List<String> payloads = fetchEvents(TOPIC_REPOSTS);
        if (payloads.isEmpty()) return false;
        boolean any = false;
        for (String payload : payloads) {
            try {
                JSONObject j = new JSONObject(payload);
                String op = j.optString("op", "add");
                long cid = Math.abs(j.optLong("cid", 0L));
                int mid = j.optInt("mid", 0);
                long uid = Math.abs(j.optLong("uid", 0L));
                if (cid == 0L || mid == 0 || uid == 0L) continue;

                SyncedRepost r = new SyncedRepost();
                r.channelId = cid;
                r.channelTitle = j.optString("ct", "Канал");
                r.channelUsername = cleanUname(j.optString("cu", ""));
                r.msgId = mid;
                r.text = j.optString("tx", "");
                r.mediaLabel = j.optString("md", "");
                r.views = j.optInt("vw", 0);
                r.dateSec = j.optLong("dt", 0L);
                r.userId = uid;
                r.displayName = j.optString("nm", "Пользователь");
                r.username = cleanUname(j.optString("un", ""));
                r.privacy = j.optInt("pr", 0);
                r.atMs = j.optLong("at", 0L);

                applyRepostEventLocal(!"del".equals(op), r);
                any = true;
            } catch (Throwable ignored) {}
        }
        return any;
    }

    private static void putProfileLocal(UserProfileCosmetics c) {
        if (c == null || c.userId == 0L) return;
        profilesById.put(c.userId, c);
        if (c.username != null && !c.username.isEmpty()) {
            profilesByUser.put(c.username, c);
        }
    }

    private static void applyRepostEventLocal(boolean added, SyncedRepost r) {
        String key = Math.abs(r.channelId) + "_" + r.msgId;
        long uid = Math.abs(r.userId);
        if (added) {
            ConcurrentHashMap<Long, SyncedRepost> m = repostsByMsg.get(key);
            if (m == null) {
                m = new ConcurrentHashMap<>();
                ConcurrentHashMap<Long, SyncedRepost> prev = repostsByMsg.putIfAbsent(key, m);
                if (prev != null) m = prev;
            }
            m.put(uid, r);

            synchronized (repostsByUser) {
                List<SyncedRepost> ul = repostsByUser.get(uid);
                if (ul == null) {
                    ul = new ArrayList<>();
                    repostsByUser.put(uid, ul);
                }
                for (int i = ul.size() - 1; i >= 0; i--) {
                    SyncedRepost cur = ul.get(i);
                    if (Math.abs(cur.channelId) == Math.abs(r.channelId) && cur.msgId == r.msgId) {
                        ul.remove(i);
                    }
                }
                ul.add(0, r);
                if (ul.size() > 60) ul.remove(ul.size() - 1);
            }
        } else {
            ConcurrentHashMap<Long, SyncedRepost> m = repostsByMsg.get(key);
            if (m != null) m.remove(uid);
            synchronized (repostsByUser) {
                List<SyncedRepost> ul = repostsByUser.get(uid);
                if (ul != null) {
                    for (int i = ul.size() - 1; i >= 0; i--) {
                        SyncedRepost cur = ul.get(i);
                        if (Math.abs(cur.channelId) == Math.abs(r.channelId) && cur.msgId == r.msgId) {
                            ul.remove(i);
                        }
                    }
                }
            }
        }
    }

    private static void postEvent(String topicUrl, String payload) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(topicUrl).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "text/plain; charset=UTF-8");
            conn.setRequestProperty("Cache", "yes");
            conn.setRequestProperty("User-Agent", "onionGram/" + OnionConfig.VERSION_LABEL);
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            OutputStream out = conn.getOutputStream();
            out.write(bytes);
            out.flush();
            out.close();
            conn.getResponseCode();
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static List<String> fetchEvents(String topicUrl) {
        List<String> out = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(topicUrl + "/json?poll=1&since=all").openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(7000);
            conn.setRequestProperty("User-Agent", "onionGram/" + OnionConfig.VERSION_LABEL);
            if (conn.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                String line;
                int count = 0;
                while ((line = br.readLine()) != null && count < 400) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    try {
                        JSONObject env = new JSONObject(line);
                        if ("message".equals(env.optString("event"))) {
                            String msg = env.optString("message", "");
                            if (!msg.isEmpty()) {
                                out.add(msg);
                                count++;
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                br.close();
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return out;
    }

    private static void loadLocalCache(Context app) {
        try {
            SharedPreferences sp = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String pRaw = sp.getString(KEY_PROFILES_JSON, "[]");
            JSONArray pa = new JSONArray(pRaw);
            for (int i = 0; i < pa.length(); i++) {
                JSONObject j = pa.optJSONObject(i);
                if (j == null) continue;
                UserProfileCosmetics c = new UserProfileCosmetics();
                c.userId = Math.abs(j.optLong("uid", 0L));
                c.username = cleanUname(j.optString("u", ""));
                c.freeBadge = j.optString("b", "none");
                c.backdrop = j.optString("bg", "none");
                c.repostsPrivacy = j.optInt("rp", 0);
                c.updatedAt = j.optLong("ts", 0L);
                putProfileLocal(c);
            }

            String rRaw = sp.getString(KEY_REPOSTS_JSON, "[]");
            JSONArray ra = new JSONArray(rRaw);
            for (int i = 0; i < ra.length(); i++) {
                JSONObject j = ra.optJSONObject(i);
                if (j == null) continue;
                SyncedRepost r = new SyncedRepost();
                r.channelId = Math.abs(j.optLong("cid", 0L));
                r.channelTitle = j.optString("ct", "Канал");
                r.channelUsername = cleanUname(j.optString("cu", ""));
                r.msgId = j.optInt("mid", 0);
                r.text = j.optString("tx", "");
                r.mediaLabel = j.optString("md", "");
                r.views = j.optInt("vw", 0);
                r.dateSec = j.optLong("dt", 0L);
                r.userId = Math.abs(j.optLong("uid", 0L));
                r.displayName = j.optString("nm", "Пользователь");
                r.username = cleanUname(j.optString("un", ""));
                r.privacy = j.optInt("pr", 0);
                r.atMs = j.optLong("at", 0L);
                if (r.channelId != 0L && r.msgId != 0 && r.userId != 0L) {
                    applyRepostEventLocal(true, r);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void saveProfilesCache(Context app) {
        try {
            JSONArray arr = new JSONArray();
            for (UserProfileCosmetics c : profilesById.values()) {
                JSONObject j = new JSONObject();
                j.put("uid", c.userId);
                j.put("u", c.username != null ? c.username : "");
                j.put("b", c.freeBadge != null ? c.freeBadge : "none");
                j.put("bg", c.backdrop != null ? c.backdrop : "none");
                j.put("rp", c.repostsPrivacy);
                j.put("ts", c.updatedAt);
                arr.put(j);
            }
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_PROFILES_JSON, arr.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static void saveRepostsCache(Context app) {
        try {
            JSONArray arr = new JSONArray();
            int count = 0;
            for (ConcurrentHashMap<Long, SyncedRepost> m : repostsByMsg.values()) {
                for (SyncedRepost r : m.values()) {
                    if (count++ >= 300) break;
                    JSONObject j = new JSONObject();
                    j.put("cid", r.channelId);
                    j.put("ct", r.channelTitle);
                    j.put("cu", r.channelUsername);
                    j.put("mid", r.msgId);
                    j.put("tx", r.text);
                    j.put("md", r.mediaLabel);
                    j.put("vw", r.views);
                    j.put("dt", r.dateSec);
                    j.put("uid", r.userId);
                    j.put("nm", r.displayName);
                    j.put("un", r.username);
                    j.put("pr", r.privacy);
                    j.put("at", r.atMs);
                    arr.put(j);
                }
            }
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_REPOSTS_JSON, arr.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static String cleanUname(String s) {
        if (s == null) return "";
        String t = s.trim().toLowerCase(Locale.US);
        return t.startsWith("@") ? t.substring(1) : t;
    }

    private static String trimLen(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }
}
