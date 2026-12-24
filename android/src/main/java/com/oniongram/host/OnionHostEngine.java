package com.oniongram.host;

import android.os.Handler;
import android.os.Looper;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Real background engine for OnionHost:
 * 1. Live Telegram Bot API long-polling runner (getMe / getUpdates / sendMessage)
 * 2. Local SOCKS5 proxy relay on 127.0.0.1:<port>
 * 3. Live SSH TCP banner probe for user's own VPS
 */
public final class OnionHostEngine {

    public interface Listener {
        void onStateChanged();
    }

    private static volatile OnionHostEngine instance;

    private final List<String> logs = new ArrayList<>();
    private final List<Listener> listeners = new ArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private volatile boolean botRunning = false;
    private volatile boolean remoteBotMode = false;
    private volatile String activeServerUrl = "";
    private volatile String activeBotId = "onionbot";
    private volatile String activeBotUsername = "";
    private Thread botThread;

    private volatile boolean proxyRunning = false;
    private volatile int activeProxyPort = 10809;
    private ServerSocket proxyServerSocket;
    private Thread proxyThread;

    private OnionHostEngine() {
        log("OnionHost готов к работе.");
    }

    public static OnionHostEngine getInstance() {
        if (instance == null) {
            synchronized (OnionHostEngine.class) {
                if (instance == null) {
                    instance = new OnionHostEngine();
                }
            }
        }
        return instance;
    }

    public boolean isBotRunning() {
        return botRunning;
    }

    public boolean isProxyRunning() {
        return proxyRunning;
    }

    public boolean isAnyActive() {
        return botRunning || proxyRunning;
    }

    public String getActiveBotUsername() {
        return activeBotUsername;
    }

    public int getActiveProxyPort() {
        return activeProxyPort;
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
                try {
                    l.onStateChanged();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public synchronized void log(String msg) {
        String line = "[" + timeFmt.format(new Date()) + "] " + msg;
        logs.add(line);
        while (logs.size() > 120) {
            logs.remove(0);
        }
        notifyListeners();
    }

    public synchronized String getLogsText() {
        StringBuilder sb = new StringBuilder();
        for (String l : logs) {
            sb.append(l).append("\n");
        }
        return sb.toString().trim();
    }

    public synchronized void clearLogs() {
        logs.clear();
        log("Консоль очищена.");
    }

    /** Validates BotFather token via Telegram Bot API /getMe */
    public void verifyToken(final String token) {
        if (token == null || token.trim().isEmpty()) {
            log("Ошибка: введите токен бота от @BotFather.");
            return;
        }
        final String clean = token.trim();
        log("Проверка токена через api.telegram.org/getMe...");
        new Thread(() -> {
            try {
                JSONObject res = httpGetJson("https://api.telegram.org/bot" + clean + "/getMe");
                if (res.optBoolean("ok", false)) {
                    JSONObject bot = res.getJSONObject("result");
                    String uname = bot.optString("username", "unknown");
                    String fname = bot.optString("first_name", "");
                    activeBotUsername = "@" + uname;
                    log("Успешно! Бот авторизован: " + fname + " (@" + uname + ")");
                } else {
                    log("Ошибка токена: " + res.optString("description", "неверный токен"));
                }
            } catch (Throwable t) {
                log("Ошибка сети getMe: " + t.getMessage());
            }
        }).start();
    }

    /**
     * Starts a REAL Python/Node.js Telegram bot via OnionHost backend (/api/host/start),
     * streaming real stdout/stderr logs (/api/host/logs). If the backend server is unreachable,
     * seamlessly falls back to on-device Telegram Bot API long-polling.
     */
    public synchronized void startBotWithServer(
            final String serverUrl,
            final String token,
            final String runtime,
            final String codeOrRules
    ) {
        if (botRunning) {
            log("Бот уже запущен (" + activeBotUsername + ").");
            return;
        }
        if (token == null || token.trim().isEmpty()) {
            log("Ошибка: укажите токен от @BotFather перед запуском.");
            return;
        }
        final String cleanToken = token.trim();
        final String cleanRuntime = ("nodejs".equalsIgnoreCase(runtime)) ? "nodejs" : "python";
        final String base = (serverUrl == null) ? "" : serverUrl.trim().replaceAll("/+$", "");

        if (base.isEmpty()) {
            startBot(cleanToken, codeOrRules);
            return;
        }

        botRunning = true;
        remoteBotMode = true;
        activeServerUrl = base;
        activeBotId = "bot_" + Math.abs(cleanToken.hashCode() % 100000);
        activeBotUsername = cleanRuntime + "@server";
        notifyListeners();
        log("Запуск реального " + cleanRuntime.toUpperCase(Locale.US) + "-бота на узле " + base + "...");

        botThread = new Thread(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("bot_id", activeBotId);
                req.put("token", cleanToken);
                req.put("runtime", cleanRuntime);
                req.put("code", codeOrRules != null ? codeOrRules : "");

                JSONObject startRes = httpPostJson(base + "/api/host/start", req);
                if (!startRes.optBoolean("ok", false)) {
                    throw new Exception(startRes.optString("detail", "сервер отклонил запуск"));
                }
                int pid = startRes.optInt("pid", 0);
                String node = startRes.optString("node", "RU-SPB");
                activeBotUsername = cleanRuntime + " PID=" + pid;
                log("Бот реально запущен на узле " + node + " (PID=" + pid + ", " + cleanRuntime + ")!");
                notifyListeners();

                int printedCount = 0;
                while (botRunning && remoteBotMode) {
                    try {
                        JSONObject lg = httpGetJson(base + "/api/host/logs?bot_id=" + activeBotId);
                        JSONArray arr = lg.optJSONArray("logs");
                        if (arr != null && arr.length() > printedCount) {
                            for (int i = printedCount; i < arr.length(); i++) {
                                log("[SRV] " + arr.optString(i, ""));
                            }
                            printedCount = arr.length();
                        }
                        if (!lg.optBoolean("running", true)) {
                            log("Процесс бота завершился (exit_code=" + lg.opt("exit_code") + ").");
                            break;
                        }
                    } catch (Throwable pollErr) {
                        log("Ожидание логов сервера: " + pollErr.getMessage());
                    }
                    try { Thread.sleep(2500); } catch (InterruptedException ignored) { break; }
                }
            } catch (Throwable srvErr) {
                log("Узел " + base + " недоступен (" + srvErr.getMessage() + "). Переключение на локальный раннер в телефоне...");
                remoteBotMode = false;
                botRunning = false;
                notifyListeners();
                startBot(cleanToken, codeOrRules);
                return;
            }
            botRunning = false;
            remoteBotMode = false;
            notifyListeners();
        }, "OnionHost-RemoteBot");
        botThread.start();
    }

    /** Starts real Telegram Bot API long-polling runner using rules extracted from editor code */
    public synchronized void startBot(final String token, final String codeOrRules) {
        if (botRunning) {
            log("Бот уже запущен (" + activeBotUsername + ").");
            return;
        }
        if (token == null || token.trim().isEmpty()) {
            log("Ошибка: укажите токен от @BotFather перед запуском.");
            return;
        }
        final String cleanToken = token.trim();
        final Map<String, String> cmdMap = parseCommandsFromCode(codeOrRules);

        botRunning = true;
        notifyListeners();
        log("Запуск локальной песочницы OnionHost (команд: " + cmdMap.size() + ")...");

        botThread = new Thread(() -> {
            long offset = 0;
            try {
                JSONObject me = httpGetJson("https://api.telegram.org/bot" + cleanToken + "/getMe");
                if (!me.optBoolean("ok", false)) {
                    log("Отклонено Telegram API: " + me.optString("description", "Invalid token"));
                    botRunning = false;
                    notifyListeners();
                    return;
                }
                JSONObject bot = me.getJSONObject("result");
                activeBotUsername = "@" + bot.optString("username", "bot");
                log("Бот " + activeBotUsername + " запущен в режиме long-polling!");

                while (botRunning) {
                    try {
                        String url = "https://api.telegram.org/bot" + cleanToken
                                + "/getUpdates?timeout=15&offset=" + offset;
                        JSONObject upd = httpGetJson(url);
                        if (upd.optBoolean("ok", false)) {
                            JSONArray arr = upd.optJSONArray("result");
                            if (arr != null) {
                                for (int i = 0; i < arr.length(); i++) {
                                    JSONObject item = arr.getJSONObject(i);
                                    long uid = item.optLong("update_id", 0);
                                    if (uid >= offset) offset = uid + 1;
                                    JSONObject msg = item.optJSONObject("message");
                                    if (msg != null) {
                                        handleIncomingMessage(cleanToken, msg, cmdMap);
                                    }
                                }
                            }
                        }
                    } catch (Throwable pollErr) {
                        if (botRunning) {
                            log("Сбой polling: " + pollErr.getMessage());
                            try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
                        }
                    }
                }
            } catch (Throwable fatal) {
                log("Ошибка запуска бота: " + fatal.getMessage());
            } finally {
                botRunning = false;
                log("Бот " + activeBotUsername + " остановлен.");
                notifyListeners();
            }
        }, "OnionHost-Bot");
        botThread.start();
    }

    public synchronized void stopBot() {
        if (!botRunning) return;
        final boolean wasRemote = remoteBotMode;
        final String srv = activeServerUrl;
        final String bid = activeBotId;
        botRunning = false;
        remoteBotMode = false;
        if (botThread != null) {
            botThread.interrupt();
        }
        if (wasRemote && srv != null && !srv.isEmpty()) {
            new Thread(() -> {
                try {
                    JSONObject req = new JSONObject();
                    req.put("bot_id", bid);
                    httpPostJson(srv + "/api/host/stop", req);
                    log("Удалённый процесс бота остановлен на сервере.");
                } catch (Throwable ignored) {
                }
            }, "OnionHost-RemoteStop").start();
        }
        log("Остановка бота...");
        notifyListeners();
    }

    private void handleIncomingMessage(String token, JSONObject msg, Map<String, String> cmdMap) {
        JSONObject chat = msg.optJSONObject("chat");
        JSONObject from = msg.optJSONObject("from");
        if (chat == null) return;
        long chatId = chat.optLong("id", 0);
        String text = msg.optString("text", "").trim();
        String sender = from != null ? from.optString("username", from.optString("first_name", "user")) : "user";
        if (text.isEmpty()) return;

        log("<- @" + sender + ": " + text);

        String cmdKey = text.split("\\s+")[0].toLowerCase(Locale.ROOT);
        String reply = cmdMap.get(cmdKey);
        if (reply == null) {
            if ("/id".equals(cmdKey)) {
                reply = "Ваш Telegram ID: " + (from != null ? from.optLong("id", chatId) : chatId);
            } else if ("/ping".equals(cmdKey)) {
                reply = "Pong! OnionHost работает на устройстве.";
            } else if ("/help".equals(cmdKey)) {
                reply = "Доступные команды: /start, /ping, /id, /help";
            } else if (cmdMap.containsKey("*")) {
                reply = cmdMap.get("*");
            } else {
                reply = cmdMap.get("/start");
            }
        }
        if (reply != null && !reply.isEmpty()) {
            try {
                String enc = URLEncoder.encode(reply, "UTF-8");
                httpGetJson("https://api.telegram.org/bot" + token + "/sendMessage?chat_id=" + chatId + "&text=" + enc);
                log("-> Ответ отправлен в чат " + chatId);
            } catch (Throwable t) {
                log("Ошибка sendMessage: " + t.getMessage());
            }
        }
    }

    /** Extracts /start answer from Python/JS snippet or key=value lines */
    private static Map<String, String> parseCommandsFromCode(String code) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("/start", "Привет! Бот работает на OnionHost.");
        if (code == null || code.trim().isEmpty()) return map;

        // 1. Parse simple rule lines: /cmd = Reply text
        for (String line : code.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("/") && trimmed.contains("=")) {
                int eq = trimmed.indexOf('=');
                String k = trimmed.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                String v = trimmed.substring(eq + 1).trim();
                if (!k.isEmpty() && !v.isEmpty()) map.put(k, v);
            }
        }

        // 2. Parse aiogram/telegraf .answer("...") / .reply("...") for /start
        Matcher m = Pattern.compile("(?:answer|reply|send_message)\\s*\\(\\s*[\"']([^\"']+)[\"']").matcher(code);
        if (m.find()) {
            map.put("/start", m.group(1));
        }
        return map;
    }

    /** Starts a real local SOCKS5 proxy server bound to 127.0.0.1:<port> */
    public synchronized void startLocalProxy(final int port) {
        if (proxyRunning) {
            stopLocalProxy();
        }
        final int safePort = (port >= 1024 && port <= 65535) ? port : 8443;
        activeProxyPort = safePort;
        proxyRunning = true;
        notifyListeners();

        proxyThread = new Thread(() -> {
            try {
                proxyServerSocket = new ServerSocket(safePort, 32, InetAddress.getByName("127.0.0.1"));
                log("Локальный SOCKS5-туннель запущен на 127.0.0.1:" + safePort);
                while (proxyRunning && proxyServerSocket != null && !proxyServerSocket.isClosed()) {
                    final Socket client = proxyServerSocket.accept();
                    new Thread(() -> handleSocks5Client(client), "OnionHost-SocksClient").start();
                }
            } catch (Throwable t) {
                if (proxyRunning) {
                    log("Ошибка прокси-сервера: " + t.getMessage());
                }
            } finally {
                proxyRunning = false;
                notifyListeners();
            }
        }, "OnionHost-Proxy");
        proxyThread.start();
    }

    public synchronized void stopLocalProxy() {
        proxyRunning = false;
        try {
            if (proxyServerSocket != null) {
                proxyServerSocket.close();
                proxyServerSocket = null;
            }
        } catch (Throwable ignored) {
        }
        log("Локальный прокси-туннель остановлен.");
        notifyListeners();
    }

    private void handleSocks5Client(Socket client) {
        Socket upstream = null;
        try {
            client.setSoTimeout(15000);
            InputStream cin = client.getInputStream();
            OutputStream cout = client.getOutputStream();

            int ver = cin.read();
            int nMethods = cin.read();
            if (ver != 0x05 || nMethods < 0) return;
            for (int i = 0; i < nMethods; i++) cin.read();
            cout.write(new byte[]{0x05, 0x00});
            cout.flush();

            int rVer = cin.read();
            int cmd = cin.read();
            cin.read(); // rsv
            int atyp = cin.read();
            if (rVer != 0x05 || cmd != 0x01) return;

            String host;
            if (atyp == 0x01) {
                byte[] ip = new byte[4];
                if (readFully(cin, ip) < 4) return;
                host = (ip[0] & 0xFF) + "." + (ip[1] & 0xFF) + "." + (ip[2] & 0xFF) + "." + (ip[3] & 0xFF);
            } else if (atyp == 0x03) {
                int len = cin.read();
                if (len <= 0) return;
                byte[] hb = new byte[len];
                if (readFully(cin, hb) < len) return;
                host = new String(hb, StandardCharsets.US_ASCII);
            } else {
                return;
            }
            int pHi = cin.read();
            int pLo = cin.read();
            int port = ((pHi & 0xFF) << 8) | (pLo & 0xFF);

            upstream = new Socket();
            upstream.connect(new InetSocketAddress(host, port), 10000);

            cout.write(new byte[]{0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0});
            cout.flush();

            final Socket upFinal = upstream;
            Thread t1 = new Thread(() -> pipeStreams(cin, upFinal), "OH-Up");
            t1.start();
            pipeStreams(upstream.getInputStream(), client);
        } catch (Throwable ignored) {
        } finally {
            closeQuietly(upstream);
            closeQuietly(client);
        }
    }

    private static int readFully(InputStream in, byte[] buf) throws Exception {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) break;
            off += n;
        }
        return off;
    }

    private static void pipeStreams(InputStream in, Socket dst) {
        try {
            OutputStream out = dst.getOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                out.flush();
            }
        } catch (Throwable ignored) {
        } finally {
            closeQuietly(dst);
        }
    }

    /** Real SSH TCP reachability & banner check */
    public void testSshServer(final String rawHost, final String user) {
        if (rawHost == null || rawHost.trim().isEmpty()) {
            log("Ошибка: введите IP или домен SSH-сервера.");
            return;
        }
        final String hostPort = rawHost.trim();
        new Thread(() -> {
            String host = hostPort;
            int port = 22;
            if (hostPort.contains(":")) {
                String[] parts = hostPort.split(":", 2);
                host = parts[0];
                try { port = Integer.parseInt(parts[1]); } catch (NumberFormatException ignored) {}
            }
            long t0 = System.currentTimeMillis();
            Socket s = new Socket();
            try {
                s.connect(new InetSocketAddress(host, port), 6000);
                s.setSoTimeout(4000);
                BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream()));
                String banner = br.readLine();
                long dt = System.currentTimeMillis() - t0;
                log("SSH доступен (" + user + "@" + host + ":" + port + ", " + dt + " мс): "
                        + (banner != null ? banner : "TCP OK"));
            } catch (Throwable t) {
                log("SSH недоступен (" + host + ":" + port + "): " + t.getMessage());
            } finally {
                closeQuietly(s);
            }
        }).start();
    }

    private static JSONObject httpPostJson(String urlStr, JSONObject body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(10000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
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

    private static JSONObject httpGetJson(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(22000);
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

    private static void closeQuietly(Socket s) {
        if (s != null) {
            try { s.close(); } catch (Throwable ignored) {}
        }
    }
}
