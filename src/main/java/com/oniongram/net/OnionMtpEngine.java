package com.oniongram.net;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import com.oniongram.AyuBridge;
import com.oniongram.OnionConfig;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * onionRouter — Built-in Local Fake-TLS MTProto Proxy & Anti-DPI Router Engine for onionGram Android.
 * Features:
 *  - Fetches fresh Fake-TLS (ee...) relays from 4 CDN feeds + live verified seeds
 *  - Parallel cryptographic Fake-TLS ServerHello HMAC-SHA256 verification
 *  - Configurable DPI ClientHello segmentation (standard 3+5, aggressive 1+2+4, or off)
 *  - Live clickable verified relay pool, port-443 priority, auto-failover on upstream error,
 *    auto-rotation timer, custom tg://proxy link importer, and live event console log
 *  - Automatic injection into Telegram's native ConnectionsManager / SharedConfig proxy stack
 */
public final class OnionMtpEngine {

    public static final class Node {
        public final String host;
        public final int port;
        public final String secret;
        public final String domain;
        public final int pingMs;

        public Node(String host, int port, String secret, int pingMs) {
            this.host = host;
            this.port = port;
            this.secret = secret;
            this.domain = extractDomain(secret);
            this.pingMs = pingMs;
        }
    }

    public interface Callback {
        void onStateChanged(boolean ok, String message);
    }

    public static final class PingResult {
        public final boolean ok;
        public final int tcpMs;
        public final int tlsMs;
        public final int jitterMs;
        public final int okSamples;
        public final int totalSamples;
        public final int lossPct;
        public final String verdict;
        public final String summary;

        public PingResult(boolean ok, int tcpMs, int tlsMs, int jitterMs,
                          int okSamples, int totalSamples, int lossPct,
                          String verdict, String summary) {
            this.ok = ok;
            this.tcpMs = tcpMs;
            this.tlsMs = tlsMs;
            this.jitterMs = jitterMs;
            this.okSamples = okSamples;
            this.totalSamples = totalSamples;
            this.lossPct = lossPct;
            this.verdict = verdict;
            this.summary = summary;
        }
    }

    public interface PingCallback {
        void onResult(PingResult result);
    }

    private static final String[] FEEDS = {
            "https://cdn.jsdelivr.net/gh/ALIILAPRO/MTProtoProxy@main/mtproto.txt",
            "https://fastly.jsdelivr.net/gh/ALIILAPRO/MTProtoProxy@main/mtproto.txt",
            "https://gcore.jsdelivr.net/gh/ALIILAPRO/MTProtoProxy@main/mtproto.txt",
            "https://cdn.jsdelivr.net/gh/SoliSpirit/mtproto@master/all_proxies.txt",
            "https://fastly.jsdelivr.net/gh/SoliSpirit/mtproto@master/all_proxies.txt",
            "https://cdn.jsdelivr.net/gh/hookzof/socks5_list@master/tg/mtproto.json",
            "https://raw.githubusercontent.com/ALIILAPRO/MTProtoProxy/main/mtproto.txt",
            "https://raw.githubusercontent.com/SoliSpirit/mtproto/master/all_proxies.txt",
    };

    // Domains commonly allowed even under strict RU ISP / mobile carrier whitelists
    private static final String[] WHITELIST_DOMAINS = {
            "gosuslugi.ru", "yandex.ru", "ya.ru", "vk.com", "ozon.ru", "wildberries.ru",
            "sberbank.ru", "mail.ru", "tbank.ru", "kinopoisk.ru", "rutube.ru", "max.ru",
            "rzd.ru", "avito.ru", "2gis.ru", "dzen.ru", "ok.ru", "rambler.ru", "yug-link.ru",
            "api.ozon.ru", "cloudflare.com", "apple.com", "google.com", "microsoft.com",
    };

    private static final String[][] FALLBACK_SEEDS = {
            {"freeconnect.lol", "443", "eeec15a78c3842e866c302c8526175a68c7975672d6c696e6b2e7275"},
            {"top.fastprx.top", "443", "ee2eaa3efe26957df17447871a78aa19b0786170692e6f7a6f6e2e7275"},
            {"apple.brenktech.com", "8443", "ee4221a81a2d7e2b542772a118adcd18e96170706c652e6272656e6b746563682e636f6d"},
            {"reed.valencaroast.com", "8443", "ee16c9da495be8fdc1a3b862cca8acd887726565642e76616c656e6361726f6173742e636f6d"},
    };

    private static final String[] X25519_PUBS = {
            "ff70a94a54df59717e9a1946bd51fe81616d67d0430b606bbc8bf240b3f9ef4c",
            "ddf4f6636e2accb470b8b9c2b985d518d19ce8177c3ccf9d0761d0b55e1c6c12",
            "4ed965bea20dd1421abbe2c96012a4a3c6edcf2f0212f28083a7ccaa88dae52a",
    };

    private static final SecureRandom RNG = new SecureRandom();
    private static final Pattern PROXY_RE = Pattern.compile(
            "server=([^&\\s\"'<>]+)&port=(\\d+)&secret=([0-9a-fA-F]{32,160})");

    private static volatile OnionMtpEngine instance;

    public static OnionMtpEngine getInstance() {
        if (instance == null) {
            synchronized (OnionMtpEngine.class) {
                if (instance == null) {
                    instance = new OnionMtpEngine();
                }
            }
        }
        return instance;
    }

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean starting = new AtomicBoolean(false);
    private final AtomicInteger activeConns = new AtomicInteger(0);
    private final AtomicLong totalBytes = new AtomicLong(0);
    private final LinkedList<String> logLines = new LinkedList<>();

    private volatile ServerSocket serverSocket;
    private volatile int localPort = 8443;
    private volatile Node activeNode;
    private volatile List<Node> verifiedPool = new ArrayList<>();
    private volatile int poolIndex = 0;
    private volatile String statusText = "Остановлен";
    private volatile boolean dpiFragmentEnabled = true;
    private volatile String dpiMode = "standard";
    private volatile boolean strictHmac = true;
    private volatile boolean autoFailover = true;
    private volatile boolean tcpNoDelay = true;
    private volatile boolean prefer443 = false;
    private volatile boolean autoRotate = false;
    private volatile boolean whitelistMode = true;
    private volatile String whitelistSni = "auto";
    private volatile boolean netAutoSwitch = true;
    private volatile String activeNetworkType = "Сеть";
    private volatile Context appContextRef;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService relayPool;
    private Runnable rotateTask;
    private Runnable watchdogTask;
    private Runnable netRecoverTask;
    private ConnectivityManager.NetworkCallback networkCallback;
    private final AtomicBoolean netCallbackRegistered = new AtomicBoolean(false);
    private final AtomicInteger watchdogFails = new AtomicInteger(0);

    private OnionMtpEngine() {
        appendLog("onionRouter инициализирован (готов к запуску)");
    }

    public boolean isRunning() { return running.get(); }
    public boolean isStarting() { return starting.get(); }
    public int getLocalPort() { return localPort; }
    public Node getActiveNode() { return activeNode; }
    public int getActiveConnections() { return activeConns.get(); }
    public long getTotalBytes() { return totalBytes.get(); }
    public int getPoolSize() { return verifiedPool.size(); }
    public int getPoolIndex() { return poolIndex; }
    public String getStatusText() { return statusText; }
    public String getActiveNetworkType() { return activeNetworkType; }
    public boolean isWhitelistMode() { return whitelistMode; }

    public List<Node> getVerifiedPoolSnapshot() {
        List<Node> p = verifiedPool;
        return p == null ? Collections.emptyList() : new ArrayList<>(p);
    }

    public String getTgProxyLink() {
        Node n = activeNode;
        if (n == null) return "";
        return "tg://proxy?server=127.0.0.1&port=" + localPort + "&secret=" + n.secret;
    }

    public synchronized String getLogsText() {
        if (logLines.isEmpty()) return "Логи onionRouter пусты.";
        StringBuilder sb = new StringBuilder();
        for (String line : logLines) {
            sb.append(line).append('\n');
        }
        return sb.toString().trim();
    }

    public synchronized void clearLogs() {
        logLines.clear();
        appendLog("Логи очищены");
    }

    private synchronized void appendLog(String msg) {
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        logLines.addLast("[" + ts + "] " + msg);
        while (logLines.size() > 60) {
            logLines.removeFirst();
        }
    }

    public void syncConfig(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        this.appContextRef = app;
        OnionConfig cfg = OnionConfig.getInstance(app);
        this.localPort = cfg.getMtpLocalPort();
        this.dpiFragmentEnabled = cfg.isDpiBypassEnabled();
        this.dpiMode = cfg.getRouterDpiMode();
        this.strictHmac = cfg.isRouterStrictHmac();
        this.autoFailover = cfg.isRouterAutoFailover();
        this.tcpNoDelay = cfg.isRouterTcpNoDelay();
        this.prefer443 = cfg.isRouterPrefer443();
        this.autoRotate = cfg.isRouterAutoRotate();
        this.whitelistMode = cfg.isRouterWhitelistMode();
        this.whitelistSni = cfg.getRouterWhitelistSni();
        this.netAutoSwitch = cfg.isRouterNetAutoSwitch();
        if (this.whitelistMode) {
            this.prefer443 = true; // Strict port-443 priority in Whitelist Bypass mode
        }
        updateNetworkMonitor(app);
        scheduleAutoRotateIfNeeded();
    }

    public void startAsync(final Context ctx, final Callback cb) {
        if (starting.getAndSet(true)) {
            postCb(cb, false, "onionRouter уже ищет узлы...");
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        syncConfig(app);
        this.statusText = "Поиск и криптопроверка Fake-TLS узлов...";
        appendLog("Запуск onionRouter (порт " + localPort + ", DPI=" + dpiMode + ", Whitelist=" + whitelistMode + ", SNI=" + whitelistSni + ", AutoNet=" + netAutoSwitch + ")");

        new Thread(() -> {
            try {
                List<Node> found = discoverAndProbeNodes();
                if (found.isEmpty()) {
                    statusText = "Не найдено доступных узлов (проверьте интернет)";
                    appendLog("Ошибка: 0 живых узлов");
                    starting.set(false);
                    postCb(cb, false, statusText);
                    return;
                }
                verifiedPool = found;
                poolIndex = 0;
                activeNode = found.get(0);
                appendLog("Проверено узлов: " + found.size() + " | выбран " + activeNode.host + ":" + activeNode.port + " (" + activeNode.pingMs + " мс, SNI=" + activeNode.domain + ")");

                if (!ensureLocalServerBound()) {
                    statusText = "Не удалось открыть локальный порт onionRouter";
                    appendLog("Ошибка открытия локального порта " + localPort);
                    starting.set(false);
                    postCb(cb, false, statusText);
                    return;
                }

                AyuBridge.applyTelegramMtpProxy(app, "127.0.0.1", localPort, activeNode.secret);
                statusText = "Активен • 127.0.0.1:" + localPort + " -> " + activeNode.host + " (" + activeNode.pingMs + " мс)";
                appendLog("Мост 127.0.0.1:" + localPort + " запущен и применён в onionGram");
                starting.set(false);
                scheduleAutoRotateIfNeeded();
                postCb(cb, true, "onionRouter запущен (" + activeNode.pingMs + " мс)");
            } catch (Throwable t) {
                statusText = "Ошибка onionRouter: " + t.getMessage();
                appendLog("Исключение: " + t.getMessage());
                starting.set(false);
                postCb(cb, false, statusText);
            }
        }, "OnionRouterStarter").start();
    }

    public void rescanPoolAsync(final Context ctx, final Callback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        syncConfig(app);
        appendLog("Принудительное пересканирование CDN-пула узлов...");
        new Thread(() -> {
            try {
                List<Node> found = discoverAndProbeNodes();
                if (found.isEmpty()) {
                    appendLog("Пересканирование: узлы не найдены");
                    postCb(cb, false, "Не удалось обновить пул узлов");
                    return;
                }
                verifiedPool = found;
                poolIndex = 0;
                activeNode = found.get(0);
                appendLog("Пул обновлён (" + found.size() + " узлов) | лучший: " + activeNode.host + " (" + activeNode.pingMs + " мс)");
                if (running.get()) {
                    AyuBridge.applyTelegramMtpProxy(app, "127.0.0.1", localPort, activeNode.secret);
                    statusText = "Активен • 127.0.0.1:" + localPort + " -> " + activeNode.host + " (" + activeNode.pingMs + " мс)";
                }
                postCb(cb, true, "Найдено " + found.size() + " узлов (лучший " + activeNode.pingMs + " мс)");
            } catch (Throwable t) {
                postCb(cb, false, "Ошибка сканирования: " + t.getMessage());
            }
        }, "OnionRouterRescan").start();
    }

    public void restartAsync(final Context ctx, final Callback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        appendLog("Перезапуск onionRouter (сброс сокетов и обновление пула)...");
        stop(app);
        mainHandler.postDelayed(() -> startAsync(app, cb), 150L);
    }

    public void realPingCheckAsync(final Context ctx, final PingCallback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        syncConfig(app);
        final Node target = activeNode != null
                ? activeNode
                : (verifiedPool != null && !verifiedPool.isEmpty() ? verifiedPool.get(0) : null);
        if (target == null) {
            mainHandler.post(() -> {
                if (cb != null) {
                    cb.onResult(new PingResult(false, 0, 0, 0, 0, 3, 100, "Нет узла",
                            "Сначала нажмите «Вкл» для подбора узла"));
                }
            });
            return;
        }
        appendLog("Реальная проверка пинга (3x): " + target.host + ":" + target.port + " (SNI: " + target.domain + ")...");
        new Thread(() -> {
            final int total = 3;
            List<Integer> tcpList = new ArrayList<>();
            List<Integer> tlsList = new ArrayList<>();
            for (int i = 0; i < total; i++) {
                long t0 = System.nanoTime();
                try (Socket s = new Socket()) {
                    s.setTcpNoDelay(true);
                    s.connect(new InetSocketAddress(target.host, target.port), 3000);
                    int tcpMs = (int) Math.max(1, (System.nanoTime() - t0) / 1_000_000L);
                    boolean ok = verifyFakeTlsRelay(target.host, target.port, target.secret, i);
                    if (ok || !strictHmac) {
                        int tlsMs = (int) Math.max(tcpMs, (System.nanoTime() - t0) / 1_000_000L);
                        tcpList.add(tcpMs);
                        tlsList.add(tlsMs);
                    }
                } catch (Throwable ignored) {
                }
            }
            int okCnt = tlsList.size();
            int lossPct = Math.round(((total - okCnt) * 100f) / total);
            if (okCnt == 0) {
                appendLog("Пинг-тест ПРОВАЛЕН: " + target.host + " (0/" + total + ", потери 100%)");
                PingResult fail = new PingResult(false, 0, 0, 0, 0, total, 100,
                        "Узел недоступен", "Узел недоступен • Потери: 100% (0/" + total + ")");
                mainHandler.post(() -> { if (cb != null) cb.onResult(fail); });
                return;
            }
            int sumTcp = 0, sumTls = 0, minTls = Integer.MAX_VALUE, maxTls = 0;
            for (int v : tcpList) sumTcp += v;
            for (int v : tlsList) {
                sumTls += v;
                if (v < minTls) minTls = v;
                if (v > maxTls) maxTls = v;
            }
            int avgTcp = Math.max(1, sumTcp / okCnt);
            int avgTls = Math.max(1, sumTls / okCnt);
            int jitter = Math.max(0, maxTls - minTls);
            String verdict = (lossPct == 0 && avgTls <= 250) ? "Отлично"
                    : (lossPct == 0 && avgTls <= 550) ? "Стабильно"
                    : (lossPct == 0 ? "Высокий пинг" : "Нестабильно");

            Node updated = new Node(target.host, target.port, target.secret, avgTls);
            if (activeNode != null && activeNode.host.equals(target.host) && activeNode.port == target.port) {
                activeNode = updated;
                if (running.get()) {
                    statusText = "Активен • 127.0.0.1:" + localPort + " -> " + target.host + " (" + avgTls + " мс)";
                }
            }
            String summary = verdict + " • TCP: " + avgTcp + " мс • Fake-TLS: " + avgTls
                    + " мс • Джиттер: " + jitter + " мс • Потери: " + lossPct + "% (" + okCnt + "/" + total + ")";
            appendLog("Пинг " + target.host + ": " + summary);
            PingResult res = new PingResult(true, avgTcp, avgTls, jitter, okCnt, total, lossPct, verdict, summary);
            mainHandler.post(() -> { if (cb != null) cb.onResult(res); });
        }, "OnionRouterRealPing").start();
    }

    public void benchmarkPoolAsync(final Context ctx, final Callback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        syncConfig(app);
        final List<Node> snapshot = getVerifiedPoolSnapshot();
        if (snapshot.isEmpty()) {
            rescanPoolAsync(app, cb);
            return;
        }
        appendLog("Тест задержки для " + snapshot.size() + " узлов пула...");
        new Thread(() -> {
            ExecutorService exec = Executors.newFixedThreadPool(Math.min(8, snapshot.size()));
            try {
                final List<Node> alive = Collections.synchronizedList(new ArrayList<>());
                final CountDownLatch latch = new CountDownLatch(snapshot.size());
                for (int idx = 0; idx < snapshot.size(); idx++) {
                    final Node n = snapshot.get(idx);
                    final int kIdx = idx;
                    exec.execute(() -> {
                        try {
                            long t0 = System.nanoTime();
                            boolean ok;
                            if (strictHmac) {
                                ok = verifyFakeTlsRelay(n.host, n.port, n.secret, kIdx);
                            } else {
                                try (Socket s = new Socket()) {
                                    s.connect(new InetSocketAddress(n.host, n.port), 1800);
                                    ok = true;
                                } catch (Throwable ignored) {
                                    ok = false;
                                }
                            }
                            if (ok) {
                                int ms = (int) Math.max(1, (System.nanoTime() - t0) / 1_000_000L);
                                alive.add(new Node(n.host, n.port, n.secret, ms));
                            }
                        } finally {
                            latch.countDown();
                        }
                    });
                }
                latch.await(6000, TimeUnit.MILLISECONDS);
                if (alive.isEmpty()) {
                    appendLog("Тест узлов: 0 ответов — запуск пересканирования");
                    rescanPoolAsync(app, cb);
                    return;
                }
                Collections.sort(alive, (a, b) -> {
                    if (prefer443) {
                        int pa = a.port == 443 ? 0 : 1;
                        int pb = b.port == 443 ? 0 : 1;
                        if (pa != pb) return Integer.compare(pa, pb);
                    }
                    return Integer.compare(a.pingMs, b.pingMs);
                });
                Node prev = activeNode;
                int nextIdx = 0;
                if (prev != null) {
                    for (int i = 0; i < alive.size(); i++) {
                        if (alive.get(i).host.equals(prev.host) && alive.get(i).port == prev.port) {
                            nextIdx = i;
                            break;
                        }
                    }
                }
                verifiedPool = alive;
                poolIndex = nextIdx;
                activeNode = alive.get(nextIdx);
                if (running.get()) {
                    statusText = "Активен • 127.0.0.1:" + localPort + " -> " + activeNode.host + " (" + activeNode.pingMs + " мс)";
                }
                appendLog("Тест завершён: живых " + alive.size() + "/" + snapshot.size() + " | лучший " + alive.get(0).host + " (" + alive.get(0).pingMs + " мс)");
                postCb(cb, true, "Пинг обновлён (лучший " + alive.get(0).pingMs + " мс)");
            } catch (Throwable t) {
                postCb(cb, false, "Ошибка теста: " + t.getMessage());
            } finally {
                exec.shutdownNow();
            }
        }, "OnionRouterBench").start();
    }

    public String getDiagnosticsReport() {
        Node n = activeNode;
        return "=== onionRouter Diagnostics (onionGram 2.0.0) ===\n"
                + "Status: " + statusText + "\n"
                + "Local: 127.0.0.1:" + localPort + " | Active: " + (n != null ? (n.host + ":" + n.port + " SNI=" + n.domain + " " + n.pingMs + "ms") : "none") + "\n"
                + "Pool: " + getPoolSize() + " | Conns: " + getActiveConnections() + " | Traffic: "
                + String.format(Locale.US, "%.1f KB", getTotalBytes() / 1024.0) + "\n"
                + "DPI: " + dpiMode + " | HMAC: " + strictHmac + " | Failover: " + autoFailover
                + " | TCP_NODELAY: " + tcpNoDelay + " | Prefer443: " + prefer443 + "\n"
                + "--- Logs ---\n" + getLogsText();
    }

    public void selectNodeAsync(final Context ctx, final int index, final Callback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        syncConfig(app);
        new Thread(() -> {
            try {
                List<Node> pool = verifiedPool;
                if (pool == null || index < 0 || index >= pool.size()) {
                    postCb(cb, false, "Узел недоступен");
                    return;
                }
                poolIndex = index;
                activeNode = pool.get(index);
                if (!running.get() && !ensureLocalServerBound()) {
                    postCb(cb, false, "Не удалось открыть порт onionRouter");
                    return;
                }
                AyuBridge.applyTelegramMtpProxy(app, "127.0.0.1", localPort, activeNode.secret);
                statusText = "Активен • 127.0.0.1:" + localPort + " -> " + activeNode.host + " (" + activeNode.pingMs + " мс)";
                appendLog("Ручной выбор узла #" + (index + 1) + ": " + activeNode.host + ":" + activeNode.port + " (" + activeNode.pingMs + " мс)");
                postCb(cb, true, "Узел: " + activeNode.host + " (" + activeNode.pingMs + " мс)");
            } catch (Throwable t) {
                postCb(cb, false, "Ошибка переключения: " + t.getMessage());
            }
        }, "OnionRouterSelect").start();
    }

    public void switchNodeAsync(final Context ctx, final Callback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        if (!running.get()) {
            startAsync(app, cb);
            return;
        }
        List<Node> pool = verifiedPool;
        if (pool == null || pool.size() <= 1) {
            rescanPoolAsync(app, cb);
            return;
        }
        selectNodeAsync(app, (poolIndex + 1) % pool.size(), cb);
    }

    public void importCustomProxyAsync(final Context ctx, final String rawLink, final Callback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        syncConfig(app);
        if (rawLink == null || rawLink.trim().isEmpty()) {
            postCb(cb, false, "Вставьте ссылку tg://proxy или https://t.me/proxy");
            return;
        }
        Matcher m = PROXY_RE.matcher(rawLink.trim());
        if (!m.find()) {
            postCb(cb, false, "Неверный формат ссылки прокси");
            return;
        }
        final String host = m.group(1).trim();
        final int port = Integer.parseInt(m.group(2));
        final String secret = m.group(3).trim();
        appendLog("Импорт пользовательского прокси " + host + ":" + port + "...");

        new Thread(() -> {
            try {
                long t0 = System.nanoTime();
                boolean ok;
                if (secret.toLowerCase(Locale.US).startsWith("ee") && strictHmac) {
                    ok = verifyFakeTlsRelay(host, port, secret, 0);
                } else {
                    try (Socket s = new Socket()) {
                        s.connect(new InetSocketAddress(host, port), 2500);
                        ok = true;
                    } catch (Throwable ignored) {
                        ok = false;
                    }
                }
                if (!ok) {
                    appendLog("Импорт отклонён: узел " + host + ":" + port + " не прошёл проверку");
                    postCb(cb, false, "Узел " + host + ":" + port + " недоступен или секрет невалиден");
                    return;
                }
                int ms = (int) Math.max(1, (System.nanoTime() - t0) / 1_000_000L);
                Node custom = new Node(host, port, secret, ms);
                List<Node> next = new ArrayList<>();
                next.add(custom);
                if (verifiedPool != null) {
                    for (Node old : verifiedPool) {
                        if (!(old.host.equals(host) && old.port == port)) next.add(old);
                    }
                }
                verifiedPool = next;
                poolIndex = 0;
                activeNode = custom;
                OnionConfig.getInstance(app).setRouterCustomLink(rawLink.trim());

                if (!running.get() && !ensureLocalServerBound()) {
                    postCb(cb, false, "Не удалось открыть порт onionRouter");
                    return;
                }
                AyuBridge.applyTelegramMtpProxy(app, "127.0.0.1", localPort, activeNode.secret);
                statusText = "Активен • 127.0.0.1:" + localPort + " -> " + activeNode.host + " (" + activeNode.pingMs + " мс)";
                appendLog("Пользовательский узел подключён: " + host + ":" + port + " (" + ms + " мс)");
                postCb(cb, true, "Подключён свой узел " + host + " (" + ms + " мс)");
            } catch (Throwable t) {
                postCb(cb, false, "Ошибка импорта: " + t.getMessage());
            }
        }, "OnionRouterImport").start();
    }

    public void stop(Context ctx) {
        running.set(false);
        starting.set(false);
        cancelAutoRotate();
        unregisterNetworkMonitor();
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Throwable ignored) {}
        serverSocket = null;
        if (relayPool != null) {
            try { relayPool.shutdownNow(); } catch (Throwable ignored) {}
            relayPool = null;
        }
        activeConns.set(0);
        statusText = "Остановлен";
        appendLog("onionRouter остановлен");
        if (ctx != null) {
            AyuBridge.disableTelegramProxy(ctx);
        }
    }

    private void scheduleAutoRotateIfNeeded() {
        cancelAutoRotate();
        if (!running.get()) return;
        if (autoRotate) {
            rotateTask = () -> {
                if (running.get() && autoRotate && appContextRef != null) {
                    appendLog("Авто-ротация: переключение на следующий узел пула");
                    switchNodeAsync(appContextRef, null);
                    scheduleAutoRotateIfNeeded();
                }
            };
            mainHandler.postDelayed(rotateTask, 30L * 60L * 1000L);
        }
        if (autoFailover) {
            watchdogTask = () -> {
                if (!running.get() || !autoFailover) return;
                final Node cur = activeNode;
                final Context app = appContextRef;
                if (cur != null && app != null) {
                    new Thread(() -> {
                        boolean ok = verifyFakeTlsRelay(cur.host, cur.port, cur.secret, 0);
                        if (ok) {
                            watchdogFails.set(0);
                        } else {
                            int fc = watchdogFails.incrementAndGet();
                            appendLog("Watchdog: узел " + cur.host + " не ответил (" + fc + "/2)");
                            if (fc >= 2 && running.get()) {
                                watchdogFails.set(0);
                                appendLog("Watchdog: авто-переключение на резервный узел");
                                switchNodeAsync(app, null);
                            }
                        }
                    }, "OnionRouterWatchdog").start();
                }
                if (running.get() && autoFailover) {
                    mainHandler.postDelayed(watchdogTask, whitelistMode ? 20_000L : 45_000L);
                }
            };
            mainHandler.postDelayed(watchdogTask, whitelistMode ? 20_000L : 45_000L);
        }
    }

    private void updateNetworkMonitor(final Context app) {
        if (app == null) return;
        if (!netAutoSwitch) {
            unregisterNetworkMonitor();
            return;
        }
        if (!netCallbackRegistered.compareAndSet(false, true)) return;
        try {
            final ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                netCallbackRegistered.set(false);
                return;
            }
            activeNetworkType = detectTransportLabel(cm, cm.getActiveNetwork());
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    String nextType = detectTransportLabel(cm, network);
                    String prev = activeNetworkType;
                    activeNetworkType = nextType;
                    if (running.get() && netAutoSwitch) {
                        appendLog("Смена сети: " + prev + " -> " + nextType + " (авто-реконнект)");
                        scheduleNetworkHandoff(app, nextType);
                    }
                }

                @Override
                public void onLost(Network network) {
                    if (running.get() && netAutoSwitch) {
                        appendLog("Потеря текущей сети (" + activeNetworkType + "), ожидание восстановления...");
                    }
                }

                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    if (caps == null) return;
                    String t = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi"
                            : (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "4G/LTE" : "Сеть");
                    if (!t.equals(activeNetworkType)) {
                        String prev = activeNetworkType;
                        activeNetworkType = t;
                        if (running.get() && netAutoSwitch) {
                            appendLog("Переход " + prev + " -> " + t + " — проверка и подбор быстрого узла");
                            scheduleNetworkHandoff(app, t);
                        }
                    }
                }
            };
            NetworkRequest req = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            cm.registerNetworkCallback(req, networkCallback);
        } catch (Throwable t) {
            netCallbackRegistered.set(false);
        }
    }

    private void unregisterNetworkMonitor() {
        if (netRecoverTask != null) {
            mainHandler.removeCallbacks(netRecoverTask);
            netRecoverTask = null;
        }
        if (netCallbackRegistered.compareAndSet(true, false) && networkCallback != null && appContextRef != null) {
            try {
                ConnectivityManager cm = (ConnectivityManager) appContextRef.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(networkCallback);
            } catch (Throwable ignored) {}
            networkCallback = null;
        }
    }

    private void scheduleNetworkHandoff(final Context app, final String netLabel) {
        if (netRecoverTask != null) mainHandler.removeCallbacks(netRecoverTask);
        netRecoverTask = () -> {
            if (!running.get() || !netAutoSwitch) return;
            new Thread(() -> {
                try {
                    Node cur = activeNode;
                    boolean curOk = false;
                    long ms = 9999;
                    if (cur != null) {
                        long t0 = System.nanoTime();
                        curOk = verifyFakeTlsRelay(cur.host, cur.port, cur.secret, 0);
                        ms = (System.nanoTime() - t0) / 1_000_000L;
                    }
                    if (curOk && ms < 650) {
                        AyuBridge.applyTelegramMtpProxy(app, "127.0.0.1", localPort, cur.secret);
                        appendLog("Сеть " + netLabel + ": активный узел " + cur.host + " стабилен (" + ms + " мс)");
                    } else {
                        appendLog("Сеть " + netLabel + ": переподбор самого быстрого узла...");
                        List<Node> fresh = discoverAndProbeNodes();
                        if (!fresh.isEmpty() && running.get()) {
                            verifiedPool = fresh;
                            poolIndex = 0;
                            activeNode = fresh.get(0);
                            AyuBridge.applyTelegramMtpProxy(app, "127.0.0.1", localPort, activeNode.secret);
                            statusText = "Активен (" + netLabel + ") • 127.0.0.1:" + localPort + " -> " + activeNode.host + " (" + activeNode.pingMs + " мс)";
                            appendLog("Автопереключение (" + netLabel + "): " + activeNode.host + ":" + activeNode.port + " (" + activeNode.pingMs + " мс)");
                        }
                    }
                } catch (Throwable ignored) {}
            }, "OnionNetHandoff").start();
        };
        mainHandler.postDelayed(netRecoverTask, 1100L);
    }

    private static String detectTransportLabel(ConnectivityManager cm, Network net) {
        try {
            if (cm != null && net != null) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                if (caps != null) {
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "4G/LTE";
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
                }
            }
        } catch (Throwable ignored) {}
        return "Сеть";
    }

    private void cancelAutoRotate() {
        if (rotateTask != null) {
            mainHandler.removeCallbacks(rotateTask);
            rotateTask = null;
        }
        if (watchdogTask != null) {
            mainHandler.removeCallbacks(watchdogTask);
            watchdogTask = null;
        }
        watchdogFails.set(0);
    }

    private boolean ensureLocalServerBound() {
        if (startLocalServer(localPort)) return true;
        for (int p : new int[]{8444, 10888, 10889, 0}) {
            if (startLocalServer(p)) return true;
        }
        return false;
    }

    private synchronized boolean startLocalServer(int port) {
        if (running.get() && serverSocket != null && !serverSocket.isClosed() && serverSocket.getLocalPort() == port) {
            return true;
        }
        try {
            if (serverSocket != null) {
                try { serverSocket.close(); } catch (Throwable ignored) {}
            }
            ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 64);
            this.serverSocket = ss;
            this.localPort = ss.getLocalPort();
            this.running.set(true);
            if (relayPool != null) {
                try { relayPool.shutdownNow(); } catch (Throwable ignored) {}
            }
            this.relayPool = Executors.newCachedThreadPool();

            Thread acceptThread = new Thread(() -> {
                while (running.get() && !ss.isClosed()) {
                    try {
                        final Socket client = ss.accept();
                        ExecutorService ep = relayPool;
                        if (ep != null && !ep.isShutdown()) {
                            ep.execute(() -> handleClient(client));
                        } else {
                            closeQuiet(client);
                        }
                    } catch (Throwable ignored) {
                        if (!running.get()) break;
                    }
                }
            }, "OnionRouterAccept");
            acceptThread.setDaemon(true);
            acceptThread.start();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void handleClient(final Socket client) {
        Node target = activeNode;
        if (target == null) {
            closeQuiet(client);
            return;
        }
        Socket upstream = null;
        activeConns.incrementAndGet();
        try {
            client.setTcpNoDelay(tcpNoDelay);
            client.setKeepAlive(true);
            client.setSoTimeout(90_000);

            upstream = connectUpstreamWithFailover(target);
            if (upstream == null) return;
            upstream.setTcpNoDelay(tcpNoDelay);
            upstream.setKeepAlive(true);
            upstream.setSoTimeout(90_000);

            final Socket upRef = upstream;
            final InputStream cIn = client.getInputStream();
            final OutputStream cOut = client.getOutputStream();
            final InputStream uIn = upRef.getInputStream();
            final OutputStream uOut = upRef.getOutputStream();

            final CountDownLatch done = new CountDownLatch(1);
            Thread down = new Thread(() -> {
                try {
                    byte[] buf = new byte[16384];
                    int n;
                    while (running.get() && (n = uIn.read(buf)) > 0) {
                        cOut.write(buf, 0, n);
                        cOut.flush();
                        totalBytes.addAndGet(n);
                    }
                } catch (Throwable ignored) {
                } finally {
                    done.countDown();
                    closeQuiet(client);
                }
            }, "OnionRouterDown");
            down.setDaemon(true);
            down.start();

            byte[] buf = new byte[16384];
            boolean firstPacket = true;
            int n;
            while (running.get() && (n = cIn.read(buf)) > 0) {
                if (firstPacket && (dpiFragmentEnabled || whitelistMode) && !"off".equals(dpiMode) && n > 20) {
                    firstPacket = false;
                    // Keep 5-byte TLS record header intact so relays never drop/stall,
                    // while splitting ClientHello across SNI boundaries to defeat strict DPI/whitelists!
                    if (whitelistMode) {
                        uOut.write(buf, 0, 5); uOut.flush();
                        try { Thread.sleep(3); } catch (InterruptedException ignored) {}
                        uOut.write(buf, 5, 2); uOut.flush();
                        uOut.write(buf, 7, 2); uOut.flush();
                        try { Thread.sleep(3); } catch (InterruptedException ignored) {}
                        uOut.write(buf, 9, 4); uOut.flush();
                        uOut.write(buf, 13, 6); uOut.flush();
                        uOut.write(buf, 19, n - 19); uOut.flush();
                    } else if ("aggressive".equals(dpiMode)) {
                        uOut.write(buf, 0, 5); uOut.flush();
                        uOut.write(buf, 5, 3); uOut.flush();
                        uOut.write(buf, 8, 6); uOut.flush();
                        uOut.write(buf, 14, n - 14); uOut.flush();
                    } else {
                        uOut.write(buf, 0, 5); uOut.flush();
                        uOut.write(buf, 5, 11); uOut.flush();
                        uOut.write(buf, 16, n - 16); uOut.flush();
                    }
                } else {
                    firstPacket = false;
                    uOut.write(buf, 0, n);
                    uOut.flush();
                }
                totalBytes.addAndGet(n);
            }
            done.await(2, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
        } finally {
            activeConns.decrementAndGet();
            closeQuiet(upstream);
            closeQuiet(client);
        }
    }

    private Socket connectUpstreamWithFailover(Node primary) {
        try {
            Socket s = new Socket();
            s.setTcpNoDelay(tcpNoDelay);
            s.connect(new InetSocketAddress(primary.host, primary.port), 5000);
            return s;
        } catch (Throwable firstErr) {
            if (!autoFailover) return null;
            List<Node> pool = verifiedPool;
            if (pool == null || pool.size() <= 1) return null;
            int maxTries = Math.min(whitelistMode ? 6 : 3, pool.size() - 1);
            for (int step = 1; step <= maxTries; step++) {
                int nextIdx = (poolIndex + step) % pool.size();
                Node alt = pool.get(nextIdx);
                try {
                    Socket s = new Socket();
                    s.setTcpNoDelay(tcpNoDelay);
                    s.connect(new InetSocketAddress(alt.host, alt.port), 5000);
                    poolIndex = nextIdx;
                    activeNode = alt;
                    statusText = "Активен • 127.0.0.1:" + localPort + " -> " + alt.host + " (" + alt.pingMs + " мс)";
                    appendLog("Auto-Failover: переключено на " + alt.host + ":" + alt.port);
                    if (appContextRef != null) {
                        AyuBridge.applyTelegramMtpProxy(appContextRef, "127.0.0.1", localPort, alt.secret);
                    }
                    return s;
                } catch (Throwable ignored) {
                }
            }
            return null;
        }
    }

    private List<Node> discoverAndProbeNodes() {
        List<Node> candidates = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (String[] seed : FALLBACK_SEEDS) {
            String key = seed[0] + ":" + seed[1];
            if (seen.add(key)) {
                candidates.add(new Node(seed[0], Integer.parseInt(seed[1]), seed[2], 9999));
            }
        }

        for (String feedUrl : FEEDS) {
            if (candidates.size() >= 68) break;
            try {
                URLConnection conn = new URL(feedUrl).openConnection();
                conn.setConnectTimeout(3500);
                conn.setReadTimeout(4500);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = br.readLine()) != null && sb.length() < 65536) {
                        sb.append(line).append('\n');
                    }
                }
                Matcher m = PROXY_RE.matcher(sb.toString());
                while (m.find() && candidates.size() < 95) {
                    String h = m.group(1).trim();
                    int p = Integer.parseInt(m.group(2));
                    String sec = m.group(3).trim();
                    if (!sec.toLowerCase(Locale.US).startsWith("ee") || hexToBytes(sec) == null) continue;
                    String key = h + ":" + p;
                    if (seen.add(key)) {
                        candidates.add(new Node(h, p, sec, 9999));
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        if (candidates.isEmpty()) return Collections.emptyList();

        int limit = Math.min(candidates.size(), 56);
        final List<Node> verified = Collections.synchronizedList(new ArrayList<>());
        ExecutorService probePool = Executors.newFixedThreadPool(18);
        CountDownLatch latch = new CountDownLatch(limit);
        for (int i = 0; i < limit; i++) {
            final Node cand = candidates.get(i);
            final int keyIdx = i;
            probePool.execute(() -> {
                try {
                    if (verified.size() >= 12) return;
                    long t0 = System.nanoTime();
                    boolean ok;
                    if (strictHmac) {
                        ok = verifyFakeTlsRelay(cand.host, cand.port, cand.secret, keyIdx);
                    } else {
                        try (Socket s = new Socket()) {
                            s.connect(new InetSocketAddress(cand.host, cand.port), 1800);
                            ok = true;
                        } catch (Throwable ignored) {
                            ok = false;
                        }
                    }
                    if (ok) {
                        int ms = (int) Math.max(1, (System.nanoTime() - t0) / 1_000_000L);
                        verified.add(new Node(cand.host, cand.port, cand.secret, ms));
                    }
                } catch (Throwable ignored) {
                } finally {
                    latch.countDown();
                }
            });
        }
        try {
            latch.await(4500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {
        }
        probePool.shutdownNow();

        List<Node> sorted = new ArrayList<>(verified);
        final boolean pref443 = this.prefer443 || this.whitelistMode;
        final boolean wlMode = this.whitelistMode;
        final String prefSni = this.whitelistSni != null ? this.whitelistSni.toLowerCase(Locale.US) : "auto";
        Collections.sort(sorted, (a, b) -> {
            int sa = scoreNode(a, pref443, wlMode, prefSni);
            int sb = scoreNode(b, pref443, wlMode, prefSni);
            return Integer.compare(sa, sb);
        });
        return sorted;
    }

    private static int scoreNode(Node n, boolean pref443, boolean wlMode, String prefSni) {
        int score = n.pingMs;
        if (pref443 && n.port != 443) score += (wlMode ? 220 : 90);
        if (wlMode && n.domain != null) {
            String dom = n.domain.toLowerCase(Locale.US);
            if (!"auto".equals(prefSni) && dom.contains(prefSni)) {
                score -= 450;
            } else if (isWhitelistedDomain(dom)) {
                score -= (n.port == 443 ? 320 : 160);
            } else if (dom.endsWith(".ru")) {
                score -= 220;
            }
        }
        return score;
    }

    private static boolean isWhitelistedDomain(String dom) {
        if (dom == null || dom.isEmpty()) return false;
        for (String w : WHITELIST_DOMAINS) {
            if (dom.equals(w) || dom.endsWith("." + w)) return true;
        }
        return false;
    }

    private static String extractDomain(String secretHex) {
        byte[] raw = hexToBytes(secretHex);
        if (raw == null || raw.length < 18 || (raw[0] & 0xFF) != 0xEE) return "direct";
        String dom = new String(raw, 17, raw.length - 17, StandardCharsets.US_ASCII).trim();
        return dom.isEmpty() ? "tls" : dom;
    }

    private static boolean verifyFakeTlsRelay(String host, int port, String secretHex, int keyIdx) {
        byte[] raw = hexToBytes(secretHex);
        if (raw == null || raw.length < 18 || (raw[0] & 0xFF) != 0xEE) return false;
        byte[] sec16 = new byte[16];
        System.arraycopy(raw, 1, sec16, 0, 16);
        String domain = new String(raw, 17, raw.length - 17, StandardCharsets.US_ASCII).trim();
        if (domain.isEmpty() || !domain.contains(".")) return false;

        try (Socket s = new Socket()) {
            s.setTcpNoDelay(true);
            s.connect(new InetSocketAddress(host, port), 2000);
            s.setSoTimeout(2500);

            byte[] clientRandom = new byte[32];
            byte[] hello = buildFakeTlsClientHello(sec16, domain, X25519_PUBS[Math.abs(keyIdx) % X25519_PUBS.length], clientRandom);
            OutputStream out = s.getOutputStream();
            out.write(hello);
            out.flush();

            InputStream in = s.getInputStream();
            ByteArrayOutputStream recs = new ByteArrayOutputStream(2048);
            int[] expectedTypes = {0x16, 0x14, 0x17};
            for (int exp : expectedTypes) {
                byte[] hdr = readExact(in, 5);
                int rtype = hdr[0] & 0xFF;
                int rlen = ((hdr[3] & 0xFF) << 8) | (hdr[4] & 0xFF);
                if (rtype != exp || rlen > 32768) return false;
                byte[] body = readExact(in, rlen);
                recs.write(hdr);
                recs.write(body);
            }
            byte[] all = recs.toByteArray();
            if (all.length < 43) return false;
            byte[] serverRand = new byte[32];
            System.arraycopy(all, 11, serverRand, 0, 32);
            for (int i = 11; i < 43; i++) all[i] = 0;

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(sec16, "HmacSHA256"));
            mac.update(clientRandom);
            mac.update(all);
            byte[] expected = mac.doFinal();
            return MessageDigest.isEqual(serverRand, expected);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static byte[] buildFakeTlsClientHello(byte[] sec16, String domain, String x25519Hex, byte[] outClientRandom) throws Exception {
        byte[] sniBytes = domain.getBytes(StandardCharsets.US_ASCII);
        byte[] pub = hexToBytes(x25519Hex);

        ByteArrayOutputStream exts = new ByteArrayOutputStream(384);
        int sniEntryLen = 3 + sniBytes.length;
        int sniListLen = 2 + sniEntryLen;
        writeU16(exts, 0x0000); writeU16(exts, sniListLen); writeU16(exts, sniEntryLen);
        exts.write(0x00); writeU16(exts, sniBytes.length); exts.write(sniBytes);
        writeU16(exts, 0x0017); writeU16(exts, 0);
        writeU16(exts, 0xFF01); writeU16(exts, 1); exts.write(0);
        writeU16(exts, 0x000A); writeU16(exts, 6); writeU16(exts, 4); writeU16(exts, 0x001D); writeU16(exts, 0x0017);
        writeU16(exts, 0x000B); writeU16(exts, 2); exts.write(1); exts.write(0);
        byte[] alpn = new byte[]{2, 'h', '2', 8, 'h', 't', 't', 'p', '/', '1', '.', '1'};
        writeU16(exts, 0x0010); writeU16(exts, alpn.length + 2); writeU16(exts, alpn.length); exts.write(alpn);
        int[] sigs = {0x0403, 0x0804, 0x0401, 0x0503, 0x0805, 0x0501};
        writeU16(exts, 0x000D); writeU16(exts, sigs.length * 2 + 2); writeU16(exts, sigs.length * 2);
        for (int sg : sigs) writeU16(exts, sg);
        writeU16(exts, 0x002D); writeU16(exts, 2); exts.write(1); exts.write(1);
        writeU16(exts, 0x002B); writeU16(exts, 5); exts.write(4); writeU16(exts, 0x0304); writeU16(exts, 0x0303);
        writeU16(exts, 0x0033); writeU16(exts, pub.length + 6); writeU16(exts, pub.length + 4);
        writeU16(exts, 0x001D); writeU16(exts, pub.length); exts.write(pub);

        byte[] extsCore = exts.toByteArray();

        ByteArrayOutputStream prefix = new ByteArrayOutputStream(128);
        prefix.write(0x03); prefix.write(0x03);
        prefix.write(new byte[32]);
        byte[] sid = new byte[32];
        RNG.nextBytes(sid);
        prefix.write(32); prefix.write(sid);
        int[] ciphers = {0x1301, 0x1302, 0x1303, 0xC02B, 0xC02F, 0xCCA9, 0xCCA8, 0xC013, 0xC014};
        writeU16(prefix, ciphers.length * 2);
        for (int cp : ciphers) writeU16(prefix, cp);
        prefix.write(1); prefix.write(0);
        byte[] prefixBytes = prefix.toByteArray();

        int used = 4 + prefixBytes.length + 2 + extsCore.length;
        int padLen = Math.max(0, 512 - used - 4);
        ByteArrayOutputStream extsAll = new ByteArrayOutputStream(extsCore.length + padLen + 4);
        extsAll.write(extsCore);
        writeU16(extsAll, 0x0015);
        writeU16(extsAll, padLen);
        extsAll.write(new byte[padLen]);
        byte[] extFinal = extsAll.toByteArray();

        int hsPayloadLen = prefixBytes.length + 2 + extFinal.length;
        int hsTotalLen = 4 + hsPayloadLen;
        ByteArrayOutputStream pkt = new ByteArrayOutputStream(5 + hsTotalLen);
        pkt.write(0x16); pkt.write(0x03); pkt.write(0x01); writeU16(pkt, hsTotalLen);
        pkt.write(0x01);
        pkt.write((hsPayloadLen >> 16) & 0xFF);
        pkt.write((hsPayloadLen >> 8) & 0xFF);
        pkt.write(hsPayloadLen & 0xFF);
        pkt.write(prefixBytes);
        writeU16(pkt, extFinal.length);
        pkt.write(extFinal);

        byte[] packet = pkt.toByteArray();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(sec16, "HmacSHA256"));
        byte[] digest = mac.doFinal(packet);
        long ts = System.currentTimeMillis() / 1000L;
        digest[28] ^= (byte) (ts & 0xFF);
        digest[29] ^= (byte) ((ts >> 8) & 0xFF);
        digest[30] ^= (byte) ((ts >> 16) & 0xFF);
        digest[31] ^= (byte) ((ts >> 24) & 0xFF);
        System.arraycopy(digest, 0, packet, 11, 32);
        System.arraycopy(digest, 0, outClientRandom, 0, 32);
        return packet;
    }

    private static void writeU16(ByteArrayOutputStream out, int v) {
        out.write((v >> 8) & 0xFF);
        out.write(v & 0xFF);
    }

    private static byte[] readExact(InputStream in, int n) throws Exception {
        byte[] buf = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r < 0) throw new EOFException("closed");
            off += r;
        }
        return buf;
    }

    private static byte[] hexToBytes(String hex) {
        if (hex == null || (hex.length() & 1) != 0) return null;
        int len = hex.length() / 2;
        byte[] out = new byte[len];
        for (int i = 0; i < len; i++) {
            int hi = Character.digit(hex.charAt(i * 2), 16);
            int lo = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) return null;
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    private void postCb(Callback cb, boolean ok, String msg) {
        if (cb != null) {
            mainHandler.post(() -> cb.onStateChanged(ok, msg));
        }
    }

    private static void closeQuiet(Socket s) {
        if (s != null) {
            try { s.close(); } catch (Throwable ignored) {}
        }
    }
}
