package com.oniongram.emergency;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Offline-First Store-and-Forward network client for Onionresh Emergency Mode (RU-SPB / Cloudflare Tunnel).
 */
public final class OnionreshClient {

    public static final String DEFAULT_CLOUD_URL = "https://spark-ai.us.ci";
    public static final String DEFAULT_RU_SPB_URL = "http://91.206.14.113:8090";
    public static final String DEFAULT_LAN_URL = "http://192.168.101.8:8090";
    public static final String DEFAULT_TUNNEL_URL = DEFAULT_CLOUD_URL;

    private static final String PREFS = "onionresh_identity";

    public interface Listener {
        void onEmergencyUpdate();
    }

    private static volatile OnionreshClient instance;

    private final Context appContext;
    private final SharedPreferences prefs;
    private final EmergencyDb db;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();

    private OnionCrypto.Identity identity;
    private volatile boolean running = false;
    private volatile boolean activeForeground = false;
    private volatile boolean serverOnline = false;
    private volatile String activeNode = "RU-SPB";
    private volatile int lastPingMs = -1;
    private volatile boolean registered = false;
    private volatile int consecutiveFailures = 0;
    private Thread syncThread;

    private OnionreshClient(Context ctx) {
        this.appContext = ctx.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.db = EmergencyDb.getInstance(appContext);
        ensureIdentity();
    }

    public static OnionreshClient getInstance(Context ctx) {
        if (instance == null) {
            synchronized (OnionreshClient.class) {
                if (instance == null) {
                    instance = new OnionreshClient(ctx);
                }
            }
        }
        return instance;
    }

    private synchronized void ensureIdentity() {
        String oid = prefs.getString("onion_id", "");
        String pub = prefs.getString("pub_b64", "");
        String priv = prefs.getString("priv_b64", "");
        if (!oid.isEmpty() && !pub.isEmpty() && !priv.isEmpty()) {
            identity = new OnionCrypto.Identity(oid, pub, priv);
            return;
        }
        try {
            identity = OnionCrypto.generateIdentity();
            prefs.edit()
                    .putString("onion_id", identity.onionId)
                    .putString("pub_b64", identity.pubKeyB64)
                    .putString("priv_b64", identity.privKeyB64)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    public OnionCrypto.Identity getIdentity() {
        return identity;
    }

    public EmergencyDb getDb() {
        return db;
    }

    public String getServerUrl() {
        String u = prefs.getString("relay_url", DEFAULT_LAN_URL);
        if (u == null || u.trim().isEmpty()) return DEFAULT_LAN_URL;
        return u.trim().replaceAll("/+$", "");
    }

    public static String getActiveRelayUrl(Context ctx) {
        return getInstance(ctx).getServerUrl();
    }

    public String getDisplayName() {
        return prefs.getString("my_name", "OnionUser");
    }

    public void setDisplayName(String name) {
        String clean = (name == null || name.trim().isEmpty()) ? "OnionUser" : name.trim();
        prefs.edit().putString("my_name", clean).apply();
        registered = false;
        triggerImmediateSync();
    }

    public void setServerUrl(String url) {
        String clean = (url == null || url.trim().isEmpty()) ? DEFAULT_LAN_URL : url.trim().replaceAll("/+$", "");
        prefs.edit().putString("relay_url", clean).apply();
        registered = false;
        triggerImmediateSync();
    }

    public boolean isServerOnline() {
        return serverOnline;
    }

    public String getActiveNode() {
        return activeNode;
    }

    public int getLastPingMs() {
        return lastPingMs;
    }

    public String getStatusBannerText() {
        int queued = db.getOutboxCount();
        if (serverOnline && lastPingMs >= 0) {
            return "ЭКСТРЕННЫЙ РЕЖИМ • " + activeNode + " • " + lastPingMs + " мс"
                    + (queued > 0 ? (" • В очереди: " + queued) : "");
        }
        return "Ожидание сети • В очереди: " + queued;
    }

    public synchronized void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public synchronized void removeListener(Listener l) {
        listeners.remove(l);
    }

    private void notifyListeners() {
        mainHandler.post(() -> {
            List<Listener> copy;
            synchronized (this) {
                copy = new ArrayList<>(listeners);
            }
            for (Listener l : copy) {
                try { l.onEmergencyUpdate(); } catch (Throwable ignored) {}
            }
        });
    }

    /**
     * Keeps a lightweight, battery-friendly persistent connection/heartbeat to the OnionGram server
     * for the entire app lifetime. Automatically boosts to fast 3s sync when Onionresh UI is open.
     */
    public synchronized void startBackgroundKeepAlive() {
        if (running) return;
        running = true;
        syncThread = new Thread(() -> {
            while (running) {
                try {
                    syncOnce();
                    if (serverOnline) {
                        consecutiveFailures = 0;
                    } else {
                        consecutiveFailures = Math.min(consecutiveFailures + 1, 5);
                    }
                } catch (Throwable ignored) {
                    consecutiveFailures = Math.min(consecutiveFailures + 1, 5);
                }
                long sleepMs;
                boolean fg = activeForeground || !listeners.isEmpty();
                if (fg) {
                    sleepMs = serverOnline ? 3000L : 5500L;
                } else {
                    // Persistent low-power keep-alive while user is in regular Telegram chats
                    sleepMs = serverOnline ? 22000L : Math.min(45000L, 8000L * (consecutiveFailures + 1));
                }
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException ignored) {
                }
            }
        }, "OnionGram-ServerKeeper");
        syncThread.setDaemon(true);
        syncThread.setPriority(Thread.MIN_PRIORITY + 1);
        syncThread.start();
    }

    public synchronized void startSyncLoop() {
        activeForeground = true;
        if (!running) {
            startBackgroundKeepAlive();
        } else if (syncThread != null) {
            syncThread.interrupt(); // Wake immediately for fast foreground sync
        }
    }

    public synchronized void stopSyncLoop() {
        // Keep persistent server connection alive in low-power background mode
        activeForeground = false;
    }

    public void triggerImmediateSync() {
        new Thread(this::syncOnce, "Onionresh-Kick").start();
    }

    private void syncOnce() {
        String base = getServerUrl();
        // 1. Health & Ping with automatic multi-node failover (configured -> spark-ai.us.ci -> RU-SPB -> LAN)
        String[] candidates = new String[]{base, DEFAULT_CLOUD_URL, DEFAULT_RU_SPB_URL, DEFAULT_LAN_URL};
        String workingBase = null;
        for (String cand : candidates) {
            if (cand == null || cand.isEmpty()) continue;
            long t0 = System.currentTimeMillis();
            try {
                JSONObject h = httpJson("GET", cand + "/api/v1/health", null);
                if (h.optBoolean("ok", false)) {
                    serverOnline = true;
                    lastPingMs = (int) (System.currentTimeMillis() - t0);
                    activeNode = h.optString("node", "RU-SPB");
                    workingBase = cand;
                    if (!cand.equals(base)) {
                        prefs.edit().putString("relay_url", cand).apply();
                        registered = false;
                    }
                    break;
                }
            } catch (Throwable ignored) {
            }
        }
        if (workingBase == null) {
            serverOnline = false;
            notifyListeners();
            return;
        }
        base = workingBase;

        // 2. Ensure registered on relay
        if (!registered && identity != null) {
            try {
                JSONObject req = new JSONObject();
                req.put("onion_id", identity.onionId);
                req.put("pubkey_b64", identity.pubKeyB64);
                req.put("display_name", prefs.getString("my_name", "OnionUser"));
                JSONObject res = httpJson("POST", base + "/api/v1/register", req);
                if (res.optBoolean("ok", false)) {
                    registered = true;
                }
            } catch (Throwable ignored) {
            }
        }

        // 3. Flush due outbox_queue messages with exponential backoff
        long now = System.currentTimeMillis();
        for (EmergencyDb.QueuedEnvelope q : db.getDueOutbox(now)) {
            try {
                JSONObject body = new JSONObject();
                body.put("msg_uuid", q.msgUuid);
                body.put("from_onion_id", identity.onionId);
                body.put("to_onion_id", q.toOnionId);
                body.put("kind", q.kind);
                body.put("ciphertext_b64", q.ciphertextB64);
                body.put("iv_b64", q.ivB64);
                body.put("created_at", q.createdAt);

                JSONObject r = httpJson("POST", base + "/api/v1/send", body);
                if (r.optBoolean("ok", false)) {
                    db.removeOutbox(q.msgUuid);
                    db.updateMessageStatus(q.msgUuid, "sent");
                }
            } catch (Throwable e) {
                int nextRetries = q.retries + 1;
                long backoffMs = Math.min(30000L, 2000L * (1L << Math.min(4, nextRetries)));
                db.scheduleOutboxRetry(q.msgUuid, nextRetries, System.currentTimeMillis() + backoffMs);
            }
        }

        // 4. Pull incoming E2EE envelopes & send ACK so server deletes them
        if (identity != null) {
            try {
                String pullUrl = base + "/api/v1/pull?onion_id=" + URLEncoder.encode(identity.onionId, "UTF-8");
                JSONObject pulled = httpJson("GET", pullUrl, null);
                JSONArray arr = pulled.optJSONArray("messages");
                if (arr != null && arr.length() > 0) {
                    JSONArray ackList = new JSONArray();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.getJSONObject(i);
                        String uuid = item.optString("msg_uuid", "");
                        String fromId = item.optString("from_onion_id", "").toUpperCase();
                        String kind = item.optString("kind", "text");
                        String ct = item.optString("ciphertext_b64", "");
                        String iv = item.optString("iv_b64", "");
                        long ts = item.optLong("created_at", System.currentTimeMillis());

                        EmergencyDb.Contact sender = db.getContact(fromId);
                        if (sender == null || sender.pubKeyB64 == null || sender.pubKeyB64.isEmpty()) {
                            sender = lookupContactBlocking(fromId);
                        }
                        if (sender != null && sender.pubKeyB64 != null && !sender.pubKeyB64.isEmpty()) {
                            try {
                                String plaintext = OnionCrypto.decrypt(identity.privKeyB64, sender.pubKeyB64, ct, iv);
                                EmergencyDb.Message m = new EmergencyDb.Message();
                                m.msgUuid = uuid;
                                m.peerId = fromId;
                                m.incoming = true;
                                m.kind = kind;
                                m.body = plaintext;
                                m.status = "delivered";
                                m.createdAt = ts;
                                db.insertMessage(m, true);
                                ackList.put(uuid);
                            } catch (Throwable decErr) {
                                ackList.put(uuid);
                            }
                        }
                    }
                    if (ackList.length() > 0) {
                        JSONObject ackReq = new JSONObject();
                        ackReq.put("onion_id", identity.onionId);
                        ackReq.put("msg_uuids", ackList);
                        httpJson("POST", base + "/api/v1/ack", ackReq);
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        notifyListeners();
    }

    public EmergencyDb.Contact lookupContactBlocking(String query) {
        if (query == null || query.trim().isEmpty()) return null;
        String clean = query.trim().toUpperCase();
        // Allow instant self-chat ("Заметки / Тест E2EE") even offline
        if (identity != null && clean.equalsIgnoreCase(identity.onionId)) {
            db.upsertContact(identity.onionId, "Заметки (Тест E2EE)", identity.pubKeyB64);
            return db.getContact(identity.onionId);
        }
        // Check local cache first if already known
        EmergencyDb.Contact cached = db.getContact(clean);
        try {
            String url = getServerUrl() + "/api/v1/lookup?q=" + URLEncoder.encode(clean, "UTF-8");
            JSONObject r = httpJson("GET", url, null);
            if (r.optBoolean("found", false)) {
                String oid = r.optString("onion_id", "").toUpperCase();
                String pub = r.optString("pubkey_b64", "");
                String name = r.optString("display_name", oid);
                db.upsertContact(oid, name, pub);
                return db.getContact(oid);
            }
        } catch (Throwable ignored) {
        }
        return cached;
    }

    /** Encrypts E2EE message, persists locally, enqueues to outbox_queue, and triggers instant send */
    public boolean sendMessage(String peerOnionId, String kind, String plaintext) {
        EmergencyDb.Contact peer = db.getContact(peerOnionId);
        if (peer == null || peer.pubKeyB64 == null || peer.pubKeyB64.isEmpty() || identity == null) {
            return false;
        }
        try {
            String uuid = UUID.randomUUID().toString();
            long now = System.currentTimeMillis();
            OnionCrypto.EncryptedPayload enc = OnionCrypto.encrypt(identity.privKeyB64, peer.pubKeyB64, plaintext);

            boolean isSelf = peer.onionId.equalsIgnoreCase(identity.onionId);
            EmergencyDb.Message m = new EmergencyDb.Message();
            m.msgUuid = uuid;
            m.peerId = peer.onionId;
            m.incoming = false;
            m.kind = kind;
            m.body = isSelf ? OnionCrypto.decrypt(identity.privKeyB64, peer.pubKeyB64, enc.ciphertextB64, enc.ivB64) : plaintext;
            m.status = isSelf ? "delivered" : "queued";
            m.createdAt = now;
            db.insertMessage(m, false);

            if (!isSelf) {
                EmergencyDb.QueuedEnvelope q = new EmergencyDb.QueuedEnvelope();
                q.msgUuid = uuid;
                q.toOnionId = peer.onionId;
                q.kind = kind;
                q.ciphertextB64 = enc.ciphertextB64;
                q.ivB64 = enc.ivB64;
                q.createdAt = now;
                q.retries = 0;
                q.nextRetryAt = 0;
                db.enqueueOutbox(q);
                triggerImmediateSync();
            }

            notifyListeners();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static JSONObject httpJson(String method, String urlStr, JSONObject body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod(method);
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(9000);
            conn.setRequestProperty("Accept", "application/json");
            if (body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
            }
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (is != null) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
            }
            return new JSONObject(sb.length() > 0 ? sb.toString() : "{}");
        } finally {
            conn.disconnect();
        }
    }
}
