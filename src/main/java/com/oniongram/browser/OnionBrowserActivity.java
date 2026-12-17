package com.oniongram.browser;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import com.oniongram.OnionConfig;
import com.oniongram.ui.OnionGramPreferencesActivity;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

/**
 * Isolated in-app Tor .onion browser.
 * Routes all .onion traffic exclusively over the configured Tor SOCKS5 proxy (ATYP=0x03)
 * while blocking clearnet subresource IP-leaks on .onion pages.
 */
public class OnionBrowserActivity extends Activity {

    public static final String EXTRA_URL = "extra_url";

    private WebView webView;
    private EditText urlInput;
    private TextView statusBadge;
    private ProgressBar progressBar;
    private OnionConfig config;
    private volatile String currentTopUrl = "";

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    @SuppressLint("SetJavaScriptEnabled")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = OnionConfig.getInstance(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0D0D10"));

        // Top Navigation Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#17171D"));
        topBar.setPadding(dp(8), dp(8), dp(8), dp(8));

        TextView backBtn = makeNavButton("<");
        backBtn.setOnClickListener(v -> {
            if (webView != null && webView.canGoBack()) {
                webView.goBack();
            } else {
                finish();
            }
        });
        topBar.addView(backBtn);

        TextView reloadBtn = makeNavButton("R");
        reloadBtn.setOnClickListener(v -> {
            if (webView != null) {
                String typed = urlInput.getText().toString().trim();
                if (!typed.isEmpty()) {
                    navigateTo(typed);
                } else {
                    webView.reload();
                }
            }
        });
        topBar.addView(reloadBtn);

        urlInput = new EditText(this);
        urlInput.setTextColor(Color.parseColor("#F0F0F5"));
        urlInput.setHintTextColor(Color.parseColor("#757585"));
        urlInput.setHint("Введите адрес .onion...");
        urlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        urlInput.setSingleLine(true);
        urlInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.parseColor("#23232C"));
        inputBg.setCornerRadius(dp(8));
        inputBg.setStroke(dp(1), Color.parseColor("#323240"));
        urlInput.setBackground(inputBg);
        urlInput.setPadding(dp(10), dp(7), dp(10), dp(7));
        LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        urlLp.setMargins(dp(6), 0, dp(6), 0);
        urlInput.setLayoutParams(urlLp);
        urlInput.setOnEditorActionListener((TextView v, int actionId, KeyEvent event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN)) {
                navigateTo(urlInput.getText().toString());
                return true;
            }
            return false;
        });
        topBar.addView(urlInput);

        TextView cfgBtn = makeNavButton("Tor");
        cfgBtn.setTextColor(Color.parseColor("#BB86FC"));
        cfgBtn.setOnClickListener(v -> startActivity(new Intent(this, OnionGramPreferencesActivity.class)));
        topBar.addView(cfgBtn);

        TextView closeBtn = makeNavButton("X");
        closeBtn.setOnClickListener(v -> finish());
        topBar.addView(closeBtn);

        root.addView(topBar);

        // Status Badge
        statusBadge = new TextView(this);
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statusBadge.setBackgroundColor(Color.parseColor("#121217"));
        statusBadge.setTextColor(Color.parseColor("#03DAC6"));
        statusBadge.setPadding(dp(12), dp(5), dp(12), dp(5));
        statusBadge.setText("Изолированный режим .onion | Прокси SOCKS5: "
                + config.getTorProxyHost() + ":" + config.getTorProxyPort());
        root.addView(statusBadge);

        // Thin Progress Bar
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(2)));
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar);

        // WebView
        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0D0D10"));
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));
        configureWebView();
        root.addView(webView);

        setContentView(root);
        com.oniongram.ui.OnionTheme.from(this).applySystemBars(this, root, topBar);

        // Resolve initial URL from Intent extras or Intent data URI
        String targetUrl = getIntent() != null ? getIntent().getStringExtra(EXTRA_URL) : null;
        if ((targetUrl == null || targetUrl.trim().isEmpty()) && getIntent() != null && getIntent().getData() != null) {
            targetUrl = getIntent().getDataString();
        }

        probeProxyBannerAsync();

        if (targetUrl != null && !targetUrl.trim().isEmpty()) {
            navigateTo(targetUrl);
        } else {
            showStartPage();
        }
    }

    private TextView makeNavButton(String label) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextColor(Color.parseColor("#E0E0EA"));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#23232C"));
        bg.setCornerRadius(dp(6));
        btn.setBackground(bg);
        btn.setPadding(dp(10), dp(7), dp(10), dp(7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(2), 0, dp(2), 0);
        btn.setLayoutParams(lp);
        return btn;
    }

    private void probeProxyBannerAsync() {
        final String host = config.getTorProxyHost();
        final int port = config.getTorProxyPort();
        new Thread(() -> {
            final int activePort = TorSocks5Client.probeProxy(host, port);
            runOnUiThread(() -> {
                if (isFinishing() || statusBadge == null) return;
                if (activePort > 0) {
                    statusBadge.setTextColor(Color.parseColor("#03DAC6"));
                    statusBadge.setText("Tor SOCKS5 активен (" + host + ":" + activePort
                            + ") | Стелс: " + (config.isTorStealthBrowser() ? "ВКЛ" : "ВЫКЛ"));
                } else {
                    statusBadge.setTextColor(Color.parseColor("#CF6679"));
                    statusBadge.setText("Tor SOCKS5 оффлайн (" + host + ":" + port
                            + ") — запустите Orbot / Tor демон");
                }
            });
        }).start();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView() {
        WebSettings ws = webView.getSettings();
        boolean stealth = config.isTorStealthBrowser();

        ws.setJavaScriptEnabled(!stealth);
        ws.setDomStorageEnabled(!stealth);
        ws.setDatabaseEnabled(!stealth);
        ws.setSaveFormData(false);
        ws.setGeolocationEnabled(false);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setMediaPlaybackRequiresUserGesture(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        ws.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0");

        try {
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(!stealth);
            cm.setAcceptThirdPartyCookies(webView, false);
            if (stealth) {
                cm.removeAllCookies(null);
            }
        } catch (Throwable ignored) {
        }

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (progressBar == null) return;
                if (newProgress < 100) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return false;
                String raw = uri.toString();
                String lower = raw.toLowerCase();
                if (lower.startsWith("onion://") || lower.startsWith("tor://")) {
                    navigateTo(OnionLinkHandler.normalizeOnionUrl(raw));
                    return true;
                }
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                if (url != null && !url.startsWith("data:") && !url.startsWith("about:")) {
                    currentTopUrl = url;
                    urlInput.setText(url);
                }
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri reqUri = request.getUrl();
                if (reqUri == null) return null;
                String reqUrl = reqUri.toString();

                // Exclusively route .onion / Tor requests over SOCKS5
                if (OnionLinkHandler.isTorLink(reqUrl)) {
                    if (!config.isTorRoutingEnabled()) {
                        return buildHtmlResponse(
                                200,
                                "Blocked",
                                renderDiagnosticPage(
                                        reqUrl,
                                        "Маршрутизация .onion отключена",
                                        "Включите маршрутизацию Tor .onion в настройках onionGram. "
                                                + "Прямой выход .onion в клирнет заблокирован для предотвращения утечки DNS."
                                )
                        );
                    }

                    String proxyHost = config.getTorProxyHost();
                    int proxyPort = config.getTorProxyPort();
                    boolean stealthMode = config.isTorStealthBrowser();
                    Map<String, String> headers = request.getRequestHeaders();

                    try {
                        TorSocks5Client.TorResponse resp = TorSocks5Client.execute(
                                reqUrl,
                                request.getMethod(),
                                headers,
                                proxyHost,
                                proxyPort,
                                stealthMode
                        );
                        final int activePort = resp.activeProxyPort;
                        runOnUiThread(() -> {
                            if (!isFinishing() && statusBadge != null) {
                                statusBadge.setTextColor(Color.parseColor("#03DAC6"));
                                statusBadge.setText("Tor SOCKS5 туннель: " + proxyHost + ":" + activePort
                                        + " | ATYP=0x03 (.onion DNS изолирован)");
                            }
                        });
                        WebResourceResponse wr = new WebResourceResponse(
                                resp.mimeType,
                                resp.encoding,
                                new ByteArrayInputStream(resp.body)
                        );
                        int safeCode = (resp.statusCode >= 100 && resp.statusCode <= 599) ? resp.statusCode : 200;
                        wr.setStatusCodeAndReasonPhrase(safeCode, resp.reasonPhrase);
                        wr.setResponseHeaders(resp.headers);
                        return wr;
                    } catch (TorSocks5Client.ProxyUnavailableException pue) {
                        runOnUiThread(() -> {
                            if (!isFinishing() && statusBadge != null) {
                                statusBadge.setTextColor(Color.parseColor("#CF6679"));
                                statusBadge.setText("Tor SOCKS5 оффлайн: " + proxyHost + ":" + proxyPort);
                            }
                        });
                        if (request.isForMainFrame()) {
                            return buildHtmlResponse(
                                    200,
                                    "Tor Proxy Offline",
                                    renderDiagnosticPage(
                                            reqUrl,
                                            "Демон Tor SOCKS5 не запущен",
                                            pue.getMessage()
                                                    + ". Запустите Orbot или локальный демон Tor на "
                                                    + proxyHost + ":" + proxyPort
                                                    + " (или измените адрес прокси по кнопке Tor сверху) и нажмите Обновить."
                                    )
                            );
                        }
                        return buildEmptyResponse(503, "Tor Proxy Offline");
                    } catch (Exception ex) {
                        if (request.isForMainFrame()) {
                            return buildHtmlResponse(
                                    200,
                                    "Onion Error",
                                    renderDiagnosticPage(
                                            reqUrl,
                                            "Не удалось открыть скрытый сервис .onion",
                                            ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName()
                                    )
                            );
                        }
                        return buildEmptyResponse(502, "Bad Gateway");
                    }
                }

                // Prevent clearnet subresource IP leaks embedded inside a .onion document
                if (!request.isForMainFrame() && OnionLinkHandler.isTorLink(currentTopUrl)) {
                    String scheme = reqUri.getScheme() != null ? reqUri.getScheme().toLowerCase() : "";
                    if ("http".equals(scheme) || "https".equals(scheme)) {
                        return buildEmptyResponse(204, "Blocked Clearnet Subresource");
                    }
                }

                // Regular clearnet main-frame navigation loads directly without Tor
                return null;
            }
        });
    }

    private void navigateTo(String input) {
        if (input == null) return;
        String trimmed = input.trim();
        if (trimmed.isEmpty()) return;

        String urlToLoad;
        if (OnionLinkHandler.isTorLink(trimmed)) {
            urlToLoad = OnionLinkHandler.normalizeOnionUrl(trimmed);
        } else if (!trimmed.contains("://")) {
            urlToLoad = "https://" + trimmed;
        } else {
            urlToLoad = trimmed;
        }

        currentTopUrl = urlToLoad;
        urlInput.setText(urlToLoad);
        webView.loadUrl(urlToLoad);
    }

    private void showStartPage() {
        String proxy = config.getTorProxyHost() + ":" + config.getTorProxyPort();
        String html = "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>"
                + "body{background:#0D0D10;color:#E6E6F0;font-family:sans-serif;margin:0;padding:22px;}"
                + ".card{background:#17171E;border:1px solid #2A2A36;border-radius:12px;padding:18px;margin-bottom:14px;}"
                + "h2{color:#BB86FC;font-size:18px;margin:0 0 8px 0;}"
                + "p{color:#A8A8B8;font-size:13.5px;line-height:1.5;margin:6px 0;}"
                + ".tag{display:inline-block;background:#22222E;color:#03DAC6;padding:4px 9px;border-radius:6px;font-size:12px;margin-top:6px;}"
                + "a{color:#03DAC6;text-decoration:none;display:block;padding:8px 0;font-size:13.5px;border-bottom:1px solid #242430;}"
                + "</style></head><body>"
                + "<div class='card'><h2>Изолированный браузер onionGram (.onion)</h2>"
                + "<p>Весь трафик доменов <b>.onion</b> туннелируется напрямую через SOCKS5 с удаленным разрешением имен (ATYP 0x03). "
                + "Обычный трафик мессенджера и клирнет-ссылки работают напрямую без замедления.</p>"
                + "<span class='tag'>SOCKS5: " + TorSocks5Client.escapeHtml(proxy) + "</span></div>"
                + "<div class='card'><h2>Быстрые .onion каталоги (требуется запущенный Tor/Orbot)</h2>"
                + "<a href='http://duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion/'>DuckDuckGo Onion Search (v3)</a>"
                + "<a href='http://juhanurmihxlp77nkq76byazcldy2hlmovfu2epvl5ankdibsot4csyd.onion/'>Ahmia Onion Search Engine (v3)</a>"
                + "</div></body></html>";
        webView.loadDataWithBaseURL("about:blank", html, "text/html", "utf-8", null);
    }

    private String renderDiagnosticPage(String targetUrl, String title, String details) {
        String safeUrl = TorSocks5Client.escapeHtml(targetUrl);
        String safeTitle = TorSocks5Client.escapeHtml(title);
        String safeDetails = TorSocks5Client.escapeHtml(details);
        return "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>"
                + "body{background:#0D0D10;color:#EAEAF2;font-family:sans-serif;margin:0;padding:22px;}"
                + ".card{background:#181820;border:1px solid #33293A;border-radius:12px;padding:18px;}"
                + "h3{color:#CF6679;margin:0 0 10px 0;font-size:17px;}"
                + "p{color:#B5B5C5;font-size:13.5px;line-height:1.5;}"
                + "code{display:block;background:#111116;color:#03DAC6;padding:10px;border-radius:8px;word-break:break-all;font-size:12px;margin:10px 0;}"
                + "a.btn{display:inline-block;background:#BB86FC;color:#101014;font-weight:bold;text-decoration:none;padding:9px 16px;border-radius:8px;margin-top:10px;font-size:13px;}"
                + "</style></head><body><div class='card'>"
                + "<h3>" + safeTitle + "</h3>"
                + "<code>" + safeUrl + "</code>"
                + "<p>" + safeDetails + "</p>"
                + "<a class='btn' href='" + safeUrl + "'>Повторить подключение</a>"
                + "</div></body></html>";
    }

    private static WebResourceResponse buildHtmlResponse(int code, String reason, String html) {
        WebResourceResponse wr = new WebResourceResponse(
                "text/html",
                "utf-8",
                new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8))
        );
        wr.setStatusCodeAndReasonPhrase(code, reason);
        wr.setResponseHeaders(Collections.<String, String>emptyMap());
        return wr;
    }

    private static WebResourceResponse buildEmptyResponse(int code, String reason) {
        WebResourceResponse wr = new WebResourceResponse(
                "text/plain",
                "utf-8",
                new ByteArrayInputStream(new byte[0])
        );
        wr.setStatusCodeAndReasonPhrase(code, reason);
        wr.setResponseHeaders(Collections.<String, String>emptyMap());
        return wr;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            try {
                webView.stopLoading();
                if (config != null && config.isTorStealthBrowser()) {
                    webView.clearCache(true);
                    webView.clearHistory();
                    webView.clearFormData();
                    WebStorage.getInstance().deleteAllData();
                    CookieManager.getInstance().removeAllCookies(null);
                }
                webView.destroy();
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }
}
