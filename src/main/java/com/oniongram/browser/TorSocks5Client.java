package com.oniongram.browser;

import android.net.Uri;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * RFC 1928 SOCKS5 HTTP/HTTPS tunnel exclusively for Tor .onion hidden services.
 * Always uses ATYP = 0x03 (remote domain name resolution inside Tor) so .onion
 * hostnames never touch the device's clearnet DNS resolver.
 */
public final class TorSocks5Client {

    private static final int PROXY_CONNECT_TIMEOUT_MS = 5000;
    private static final int TOR_CIRCUIT_READ_TIMEOUT_MS = 45000;
    private static final int MAX_BODY_BYTES = 16 * 1024 * 1024; // 16 MB cap
    private static final int MAX_REDIRECTS = 5;
    private static final String TOR_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0";

    private static volatile SSLSocketFactory onionSslFactory;

    private TorSocks5Client() {}

    public static final class ProxyUnavailableException extends IOException {
        public ProxyUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class TorSocksException extends IOException {
        public final int socksReplyCode;

        public TorSocksException(int code, String message) {
            super(message);
            this.socksReplyCode = code;
        }
    }

    public static final class TorResponse {
        public final int statusCode;
        public final String reasonPhrase;
        public final String mimeType;
        public final String encoding;
        public final Map<String, String> headers;
        public final byte[] body;
        public final int activeProxyPort;

        public TorResponse(
                int statusCode,
                String reasonPhrase,
                String mimeType,
                String encoding,
                Map<String, String> headers,
                byte[] body,
                int activeProxyPort
        ) {
            this.statusCode = statusCode;
            this.reasonPhrase = (reasonPhrase == null || reasonPhrase.isEmpty()) ? "OK" : reasonPhrase;
            this.mimeType = (mimeType == null || mimeType.isEmpty()) ? "text/html" : mimeType;
            this.encoding = encoding;
            this.headers = headers != null ? headers : Collections.<String, String>emptyMap();
            this.body = body != null ? body : new byte[0];
            this.activeProxyPort = activeProxyPort;
        }
    }

    /**
     * Probes whether a local/remote Tor SOCKS5 daemon is listening and speaks SOCKS5.
     * Returns the active port (configured port, or 9150 fallback on localhost if 9050 is closed),
     * or -1 if unreachable.
     */
    public static int probeProxy(String proxyHost, int proxyPort) {
        if (trySocksGreeting(proxyHost, proxyPort)) {
            return proxyPort;
        }
        if (isLocalhost(proxyHost) && proxyPort == 9050 && trySocksGreeting(proxyHost, 9150)) {
            return 9150;
        }
        return -1;
    }

    private static boolean trySocksGreeting(String host, int port) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 2000);
            s.setSoTimeout(2000);
            OutputStream out = s.getOutputStream();
            InputStream in = s.getInputStream();
            out.write(new byte[]{0x05, 0x01, 0x00});
            out.flush();
            int ver = in.read();
            int method = in.read();
            return ver == 0x05 && method == 0x00;
        } catch (Throwable ignored) {
            return false;
        } finally {
            closeQuietly(s);
        }
    }

    private static boolean isLocalhost(String host) {
        return "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host);
    }

    public static TorResponse execute(
            String rawUrl,
            String method,
            Map<String, String> requestHeaders,
            String proxyHost,
            int proxyPort,
            boolean stealthMode
    ) throws IOException {
        String currentUrl = OnionLinkHandler.normalizeOnionUrl(rawUrl);
        String currentMethod = (method == null || method.isEmpty()) ? "GET" : method.toUpperCase(Locale.ROOT);

        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            Uri uri = Uri.parse(currentUrl);
            String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "http";
            boolean isHttps = "https".equals(scheme);
            String host = uri.getHost();
            if (host == null || host.isEmpty()) {
                throw new IOException("Некорректный адрес .onion: " + currentUrl);
            }
            int port = uri.getPort();
            if (port <= 0) {
                port = isHttps ? 443 : 80;
            }

            String encodedPath = uri.getEncodedPath();
            if (encodedPath == null || encodedPath.isEmpty()) {
                encodedPath = "/";
            }
            String encodedQuery = uri.getEncodedQuery();
            String requestTarget = (encodedQuery != null && !encodedQuery.isEmpty())
                    ? (encodedPath + "?" + encodedQuery)
                    : encodedPath;

            ConnectedTunnel tunnel = openSocks5Tunnel(proxyHost, proxyPort, host, port);
            Socket socket = tunnel.socket;
            try {
                if (isHttps) {
                    SSLSocket sslSocket = (SSLSocket) getOnionSslFactory()
                            .createSocket(socket, host, port, true);
                    sslSocket.setSoTimeout(TOR_CIRCUIT_READ_TIMEOUT_MS);
                    try {
                        SSLParameters params = sslSocket.getSSLParameters();
                        if (params != null) {
                            sslSocket.setSSLParameters(params);
                        }
                    } catch (Throwable ignored) {
                    }
                    sslSocket.startHandshake();
                    socket = sslSocket;
                }

                OutputStream out = socket.getOutputStream();
                InputStream in = socket.getInputStream();

                StringBuilder req = new StringBuilder(512);
                req.append(currentMethod).append(' ').append(requestTarget).append(" HTTP/1.1\r\n");
                boolean defaultPort = (!isHttps && port == 80) || (isHttps && port == 443);
                req.append("Host: ").append(defaultPort ? host : (host + ":" + port)).append("\r\n");
                req.append("User-Agent: ").append(TOR_USER_AGENT).append("\r\n");

                String accept = getHeaderIgnoreCase(requestHeaders, "Accept");
                req.append("Accept: ").append(accept != null ? accept : "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8").append("\r\n");
                req.append("Accept-Language: en-US,en;q=0.5\r\n");
                req.append("Accept-Encoding: gzip\r\n");

                if (!stealthMode && requestHeaders != null) {
                    String cookie = getHeaderIgnoreCase(requestHeaders, "Cookie");
                    if (cookie != null && !cookie.isEmpty()) {
                        req.append("Cookie: ").append(cookie).append("\r\n");
                    }
                }
                String range = getHeaderIgnoreCase(requestHeaders, "Range");
                if (range != null && !range.isEmpty()) {
                    req.append("Range: ").append(range).append("\r\n");
                }

                req.append("Connection: close\r\n\r\n");
                out.write(req.toString().getBytes(StandardCharsets.ISO_8859_1));
                out.flush();

                String statusLine = readAsciiLine(in);
                if (statusLine == null || statusLine.isEmpty()) {
                    throw new EOFException("Пустой ответ от скрытого сервиса .onion");
                }

                int statusCode = 200;
                String reasonPhrase = "OK";
                int firstSpace = statusLine.indexOf(' ');
                if (firstSpace > 0) {
                    String rest = statusLine.substring(firstSpace + 1).trim();
                    int secondSpace = rest.indexOf(' ');
                    try {
                        if (secondSpace > 0) {
                            statusCode = Integer.parseInt(rest.substring(0, secondSpace));
                            reasonPhrase = rest.substring(secondSpace + 1).trim();
                        } else {
                            statusCode = Integer.parseInt(rest);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }

                Map<String, String> respHeaders = new LinkedHashMap<>();
                String line;
                while ((line = readAsciiLine(in)) != null && !line.isEmpty()) {
                    int colon = line.indexOf(':');
                    if (colon > 0) {
                        String k = line.substring(0, colon).trim();
                        String v = line.substring(colon + 1).trim();
                        if (stealthMode && "set-cookie".equalsIgnoreCase(k)) {
                            continue;
                        }
                        respHeaders.put(k, v);
                    }
                }

                // Handle HTTP redirects securely without leaking to clearnet
                if (isRedirect(statusCode)) {
                    String location = getHeaderIgnoreCase(respHeaders, "Location");
                    if (location != null && !location.isEmpty()) {
                        String resolved = resolveRedirectUrl(uri, location);
                        if (!OnionLinkHandler.isTorLink(resolved)) {
                            String blockedHtml = "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                                    + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                                    + "<style>body{background:#0F0F12;color:#EAEAEA;font-family:sans-serif;padding:24px;}"
                                    + ".card{background:#18181F;border:1px solid #2E2E3A;border-radius:12px;padding:18px;}"
                                    + "h3{color:#CF6679;margin-top:0;}code{color:#03DAC6;word-break:break-all;}</style></head>"
                                    + "<body><div class='card'><h3>Редирект в клирнет заблокирован</h3>"
                                    + "<p>Скрытый сервис .onion попытался перенаправить браузер на внешний адрес вне сети Tor:</p>"
                                    + "<p><code>" + escapeHtml(resolved) + "</code></p>"
                                    + "<p>OnionGram заблокировал переход для защиты вашего реального IP-адреса.</p>"
                                    + "</div></body></html>";
                            return new TorResponse(
                                    200,
                                    "Blocked Clearnet Redirect",
                                    "text/html",
                                    "utf-8",
                                    Collections.<String, String>emptyMap(),
                                    blockedHtml.getBytes(StandardCharsets.UTF_8),
                                    tunnel.activePort
                            );
                        }
                        currentUrl = OnionLinkHandler.normalizeOnionUrl(resolved);
                        if (statusCode == 303 || ((statusCode == 301 || statusCode == 302) && "POST".equals(currentMethod))) {
                            currentMethod = "GET";
                        }
                        continue;
                    }
                }

                byte[] rawBody;
                if ("HEAD".equals(currentMethod) || statusCode == 204 || statusCode == 304) {
                    rawBody = new byte[0];
                } else {
                    String transferEnc = getHeaderIgnoreCase(respHeaders, "Transfer-Encoding");
                    if (transferEnc != null && transferEnc.toLowerCase(Locale.ROOT).contains("chunked")) {
                        rawBody = readChunkedBody(in);
                    } else {
                        int contentLen = -1;
                        String clHeader = getHeaderIgnoreCase(respHeaders, "Content-Length");
                        if (clHeader != null) {
                            try {
                                contentLen = Integer.parseInt(clHeader.trim());
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        rawBody = readStreamBytes(in, contentLen);
                    }
                }

                String contentEnc = getHeaderIgnoreCase(respHeaders, "Content-Encoding");
                if (contentEnc != null && contentEnc.toLowerCase(Locale.ROOT).contains("gzip") && rawBody.length > 0) {
                    rawBody = gunzip(rawBody);
                }

                // Remove framing/encoding headers already decoded for WebResourceResponse
                Map<String, String> cleanHeaders = new HashMap<>();
                for (Map.Entry<String, String> e : respHeaders.entrySet()) {
                    String lk = e.getKey().toLowerCase(Locale.ROOT);
                    if ("transfer-encoding".equals(lk) || "content-encoding".equals(lk) || "content-length".equals(lk)) {
                        continue;
                    }
                    cleanHeaders.put(e.getKey(), e.getValue());
                }

                String contentType = getHeaderIgnoreCase(respHeaders, "Content-Type");
                String mimeType = "text/html";
                String charset = null;
                if (contentType != null && !contentType.isEmpty()) {
                    String[] parts = contentType.split(";");
                    if (parts.length > 0 && !parts[0].trim().isEmpty()) {
                        mimeType = parts[0].trim();
                    }
                    for (int i = 1; i < parts.length; i++) {
                        String p = parts[i].trim();
                        if (p.toLowerCase(Locale.ROOT).startsWith("charset=")) {
                            charset = p.substring("charset=".length()).replace("\"", "").trim();
                        }
                    }
                }
                if (charset == null && mimeType.startsWith("text/")) {
                    charset = "utf-8";
                }

                return new TorResponse(
                        statusCode,
                        reasonPhrase,
                        mimeType,
                        charset,
                        cleanHeaders,
                        rawBody,
                        tunnel.activePort
                );
            } finally {
                closeQuietly(socket);
            }
        }

        throw new IOException("Превышен лимит перенаправлений (.onion)");
    }

    private static final class ConnectedTunnel {
        final Socket socket;
        final int activePort;

        ConnectedTunnel(Socket socket, int activePort) {
            this.socket = socket;
            this.activePort = activePort;
        }
    }

    private static ConnectedTunnel openSocks5Tunnel(
            String proxyHost,
            int proxyPort,
            String targetHost,
            int targetPort
    ) throws IOException {
        Socket sock = new Socket();
        int usedPort = proxyPort;
        try {
            sock.connect(new InetSocketAddress(proxyHost, proxyPort), PROXY_CONNECT_TIMEOUT_MS);
        } catch (ConnectException ce) {
            closeQuietly(sock);
            if (isLocalhost(proxyHost) && proxyPort == 9050) {
                Socket fallback = new Socket();
                try {
                    fallback.connect(new InetSocketAddress(proxyHost, 9150), PROXY_CONNECT_TIMEOUT_MS);
                    sock = fallback;
                    usedPort = 9150;
                } catch (IOException ignored) {
                    closeQuietly(fallback);
                    throw new ProxyUnavailableException(
                            "Локальный прокси Tor SOCKS5 недоступен на " + proxyHost + ":" + proxyPort + " (и 9150)",
                            ce
                    );
                }
            } else {
                throw new ProxyUnavailableException(
                        "Прокси Tor SOCKS5 недоступен на " + proxyHost + ":" + proxyPort,
                        ce
                );
            }
        } catch (IOException ioe) {
            closeQuietly(sock);
            throw new ProxyUnavailableException(
                    "Не удалось подключиться к прокси Tor SOCKS5 (" + proxyHost + ":" + proxyPort + ")",
                    ioe
            );
        }

        try {
            sock.setSoTimeout(TOR_CIRCUIT_READ_TIMEOUT_MS);
            OutputStream out = sock.getOutputStream();
            InputStream in = sock.getInputStream();

            // 1. SOCKS5 method negotiation: NO AUTH (0x00)
            out.write(new byte[]{0x05, 0x01, 0x00});
            out.flush();

            int ver = in.read();
            int method = in.read();
            if (ver != 0x05 || method != 0x00) {
                throw new TorSocksException(
                        method,
                        "SOCKS5 прокси отклонил подключение без авторизации (код: " + method + ")"
                );
            }

            // 2. SOCKS5 CONNECT with ATYP = 0x03 (DOMAINNAME -> resolved inside Tor)
            byte[] hostBytes = targetHost.getBytes(StandardCharsets.US_ASCII);
            if (hostBytes.length > 255) {
                throw new IOException("Слишком длинное доменное имя .onion");
            }
            ByteArrayOutputStream req = new ByteArrayOutputStream(7 + hostBytes.length);
            req.write(0x05); // VER
            req.write(0x01); // CMD = CONNECT
            req.write(0x00); // RSV
            req.write(0x03); // ATYP = DOMAINNAME
            req.write(hostBytes.length);
            req.write(hostBytes);
            req.write((targetPort >> 8) & 0xFF);
            req.write(targetPort & 0xFF);
            out.write(req.toByteArray());
            out.flush();

            byte[] hdr = readExact(in, 4);
            if (hdr[0] != 0x05) {
                throw new TorSocksException(hdr[0], "Некорректный ответ SOCKS5 прокси");
            }
            int rep = hdr[1] & 0xFF;
            int atyp = hdr[3] & 0xFF;
            if (atyp == 0x01) {
                readExact(in, 4 + 2);
            } else if (atyp == 0x03) {
                int len = in.read();
                if (len < 0) throw new EOFException();
                readExact(in, len + 2);
            } else if (atyp == 0x04) {
                readExact(in, 16 + 2);
            }

            if (rep != 0x00) {
                throw new TorSocksException(rep, describeSocksError(rep, targetHost));
            }

            return new ConnectedTunnel(sock, usedPort);
        } catch (IOException e) {
            closeQuietly(sock);
            throw e;
        }
    }

    private static String describeSocksError(int rep, String host) {
        switch (rep) {
            case 0x01:
                return "Общая ошибка SOCKS5-сервера Tor";
            case 0x02:
                return "Подключение запрещено правилами прокси Tor";
            case 0x03:
                return "Сеть Tor недоступна";
            case 0x04:
                return "Скрытый сервис недоступен или оффлайн (" + host + ")";
            case 0x05:
                return "Удаленный узел .onion отклонил соединение";
            case 0x06:
                return "Таймаут построения цепи Tor к скрытому сервису";
            default:
                return "Ошибка SOCKS5 при открытии .onion (код 0x" + Integer.toHexString(rep) + ")";
        }
    }

    private static SSLSocketFactory getOnionSslFactory() throws IOException {
        if (onionSslFactory == null) {
            synchronized (TorSocks5Client.class) {
                if (onionSslFactory == null) {
                    try {
                        TrustManager[] trustOnion = new TrustManager[]{
                                new X509TrustManager() {
                                    @Override
                                    public void checkClientTrusted(X509Certificate[] chain, String authType) {}

                                    @Override
                                    public void checkServerTrusted(X509Certificate[] chain, String authType) {}

                                    @Override
                                    public X509Certificate[] getAcceptedIssuers() {
                                        return new X509Certificate[0];
                                    }
                                }
                        };
                        SSLContext sc = SSLContext.getInstance("TLS");
                        sc.init(null, trustOnion, new SecureRandom());
                        onionSslFactory = sc.getSocketFactory();
                    } catch (Exception e) {
                        throw new IOException("Ошибка инициализации TLS для .onion", e);
                    }
                }
            }
        }
        return onionSslFactory;
    }

    private static boolean isRedirect(int code) {
        return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    private static String resolveRedirectUrl(Uri base, String location) {
        String loc = location.trim();
        String lower = loc.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("onion://") || lower.startsWith("tor://")) {
            return loc;
        }
        String scheme = base.getScheme() != null ? base.getScheme() : "http";
        if (loc.startsWith("//")) {
            return scheme + ":" + loc;
        }
        String authority = base.getEncodedAuthority();
        if (loc.startsWith("/")) {
            return scheme + "://" + authority + loc;
        }
        String path = base.getEncodedPath();
        if (path == null || path.isEmpty()) {
            path = "/";
        } else {
            int slash = path.lastIndexOf('/');
            path = (slash >= 0) ? path.substring(0, slash + 1) : "/";
        }
        return scheme + "://" + authority + path + loc;
    }

    private static String getHeaderIgnoreCase(Map<String, String> headers, String key) {
        if (headers == null || key == null) return null;
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (key.equalsIgnoreCase(e.getKey())) {
                return e.getValue();
            }
        }
        return null;
    }

    private static String readAsciiLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(128);
        int b;
        boolean readAny = false;
        while ((b = in.read()) != -1) {
            readAny = true;
            if (b == '\n') {
                break;
            }
            if (b != '\r') {
                buf.write(b);
            }
        }
        if (!readAny && buf.size() == 0) {
            return null;
        }
        return new String(buf.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static byte[] readExact(InputStream in, int len) throws IOException {
        byte[] out = new byte[len];
        int off = 0;
        while (off < len) {
            int n = in.read(out, off, len - off);
            if (n < 0) {
                throw new EOFException("Неожиданный разрыв SOCKS5 потока");
            }
            off += n;
        }
        return out;
    }

    private static byte[] readChunkedBody(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        while (true) {
            String sizeLine = readAsciiLine(in);
            if (sizeLine == null) break;
            int semi = sizeLine.indexOf(';');
            if (semi >= 0) {
                sizeLine = sizeLine.substring(0, semi);
            }
            sizeLine = sizeLine.trim();
            if (sizeLine.isEmpty()) continue;
            int chunkSize;
            try {
                chunkSize = Integer.parseInt(sizeLine, 16);
            } catch (NumberFormatException e) {
                break;
            }
            if (chunkSize <= 0) {
                readAsciiLine(in); // trailing CRLF / trailers
                break;
            }
            if (out.size() + chunkSize > MAX_BODY_BYTES) {
                throw new IOException("Ответ .onion превышает безопасный лимит памяти (16 МБ)");
            }
            byte[] chunk = readExact(in, chunkSize);
            out.write(chunk);
            readAsciiLine(in); // consume CRLF after chunk
        }
        return out.toByteArray();
    }

    private static byte[] readStreamBytes(InputStream in, int expectedLength) throws IOException {
        if (expectedLength == 0) {
            return new byte[0];
        }
        if (expectedLength > MAX_BODY_BYTES) {
            throw new IOException("Ответ .onion превышает безопасный лимит памяти (16 МБ)");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(expectedLength > 0 ? Math.min(expectedLength, 65536) : 8192);
        byte[] buf = new byte[8192];
        int remaining = expectedLength;
        while (remaining != 0) {
            int toRead = (remaining > 0) ? Math.min(buf.length, remaining) : buf.length;
            int n = in.read(buf, 0, toRead);
            if (n < 0) break;
            if (out.size() + n > MAX_BODY_BYTES) {
                throw new IOException("Ответ .onion превышает безопасный лимит памяти (16 МБ)");
            }
            out.write(buf, 0, n);
            if (remaining > 0) {
                remaining -= n;
            }
        }
        return out.toByteArray();
    }

    private static byte[] gunzip(byte[] compressed) throws IOException {
        try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            return readStreamBytes(gis, -1);
        }
    }

    public static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static void closeQuietly(Socket s) {
        if (s != null) {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
