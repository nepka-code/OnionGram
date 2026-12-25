package com.oniongram.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import com.oniongram.AppThemeBridge;
import com.oniongram.AyuBridge;
import com.oniongram.OnionConfig;
import com.oniongram.browser.OnionBrowserActivity;
import com.oniongram.browser.TorSocks5Client;
import com.oniongram.host.OnionHostEngine;
import com.oniongram.net.OnionMtpEngine;
import java.util.List;
import org.json.JSONObject;

/**
 * OnionGram Settings screen matching the Telegram/OnionGram HTML design & AyuGram/exteraGram layout:
 * - Full edge-to-edge WindowInsets support (never overlaps status bar or gesture bar)
 * - Centered OnionGram squircle hero (5-tap dark mode toggle)
 * - App-wide customization synced to Telegram Theme, SharedConfig, ExteraConfig, and AyuConfig
 * - Categories: Tor Routing, Customization (20+ features), Funstat OSINT, Anti-Block,
 *   Privacy, OnionHost, and Security Toolkit
 * - Links section with live @onion_gramm channel (https://t.me/onion_gramm)
 */
public class OnionGramPreferencesActivity extends Activity {

    private static final String ROUTE_MAIN = "main";
    private static final String ROUTE_ROUTER = "router";
    private static final String ROUTE_TOR = "tor";
    private static final String ROUTE_CUSTOMIZATION = "customization";
    private static final String ROUTE_FUNSTAT = "funstat";
    private static final String ROUTE_ANTIBLOCK = "antiblock";
    private static final String ROUTE_PRIVACY = "privacy";

    private OnionConfig config;
    private OnionTheme theme;
    private FrameLayout rootOverlay;
    private LinearLayout rootColumn;
    private LinearLayout headerBar;
    private TextView headerTitle;
    private ScrollView mainScroll;
    private LinearLayout mainContent;
    private ScrollView subScroll;
    private LinearLayout subContainer;

    private String currentRoute = ROUTE_MAIN;
    private int logoClickCount = 0;

    // Tor subscreen references
    private EditText torHostInput;
    private EditText torPortInput;
    private TextView torStatusBox;

    // Funstat subscreen references
    private EditText funstatTokenInput;

    // Customization live preview references
    private View previewAvatar;
    private TextView previewMsgText;
    private LinearLayout previewCardBox;
    private TextView radiusLabel;
    private TextView fontLabel;
    private EditText customHexInput;
    private OnionLiquidGlass.LiquidGlassSandboxView lgSandboxView;

    // onionRouter subscreen references
    private TextView mtpStatusView;
    private TextView mtpToggleBtn;
    private TextView mtpSwitchNodeBtn;
    private EditText mtpPortInput;
    private EditText routerCustomLinkInput;
    private TextView routerLogBox;
    private LinearLayout routerPingBox;
    private ProgressBar routerPingSpinner;
    private TextView routerPingText;
    private String lastPingSummary = "";
    private boolean lastPingOk = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        config = OnionConfig.getInstance(this);
        String extraRoute = getIntent() != null ? getIntent().getStringExtra("route") : null;
        if (extraRoute != null && !extraRoute.isEmpty()) {
            currentRoute = extraRoute;
        }
        buildWholeUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ROUTE_MAIN.equals(currentRoute) && mainScroll != null) {
            // Refresh OnionHost / Tor badges on return
            mainScroll.removeAllViews();
            mainContent = buildMainScreen();
            mainScroll.addView(mainContent);
            theme.applySystemBars(this, rootOverlay, headerBar, mainContent, subContainer);
        } else if (ROUTE_CUSTOMIZATION.equals(currentRoute)) {
            buildWholeUi();
        }
    }

    private void buildWholeUi() {
        theme = OnionTheme.from(this);

        rootOverlay = new FrameLayout(this);
        rootOverlay.setBackgroundColor(theme.bg);
        theme.attachVisualBackdrop(rootOverlay);

        rootColumn = new LinearLayout(this);
        rootColumn.setOrientation(LinearLayout.VERTICAL);

        // Native Telegram ActionBar header (exact 1:1 visual match with SettingsActivity / PrivacySettingsActivity)
        headerBar = new LinearLayout(this);
        headerBar.setOrientation(LinearLayout.HORIZONTAL);
        headerBar.setGravity(Gravity.CENTER_VERTICAL);
        headerBar.setBackgroundColor(theme.headerBg);
        headerBar.setPadding(theme.dp(8), theme.dp(8), theme.dp(16), theme.dp(8));

        headerBar.addView(theme.createCircleBackButton(this, this::handleBack));

        headerTitle = new TextView(this);
        headerTitle.setText("Настройки onionGram");
        headerTitle.setTextColor(theme.textPrimary);
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        headerTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        headerTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        headerTitle.setPadding(theme.dp(14), 0, 0, 0);
        headerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        headerBar.addView(headerTitle);
        rootColumn.addView(headerBar);

        // Main Screen Scroll
        mainScroll = new ScrollView(this);
        mainScroll.setFillViewport(true);
        mainScroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            if (theme != null) theme.invalidateGlassCards();
        });
        mainContent = buildMainScreen();
        mainScroll.addView(mainContent);
        rootColumn.addView(mainScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Subscreen Scroll
        subScroll = new ScrollView(this);
        subScroll.setFillViewport(true);
        subScroll.setVisibility(View.GONE);
        subScroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            if (theme != null) theme.invalidateGlassCards();
        });
        subContainer = new LinearLayout(this);
        subContainer.setOrientation(LinearLayout.VERTICAL);
        subContainer.setPadding(theme.dp(16), theme.dp(8), theme.dp(16), theme.dp(36));
        subScroll.addView(subContainer);
        rootColumn.addView(subScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        rootOverlay.addView(rootColumn);
        setContentView(rootOverlay);

        // Apply safe edge-to-edge WindowInsets & status bar icon contrast
        theme.applySystemBars(this, rootOverlay, headerBar, mainContent, subContainer);

        if (!ROUTE_MAIN.equals(currentRoute)) {
            openRoute(currentRoute, false);
        }
    }

    private LinearLayout buildMainScreen() {
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(theme.dp(16), theme.dp(4), theme.dp(16), theme.dp(36));

        // Clean exteraGram Hero Header with REAL textured OnionGram app icon (84dp squircle)
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        hero.setPadding(0, theme.dp(2), 0, theme.dp(24));

        FrameLayout logo = theme.createAppIconView(this, 84);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(theme.dp(84), theme.dp(84));
        logoLp.bottomMargin = theme.dp(14);
        logo.setLayoutParams(logoLp);
        logo.setOnClickListener(v -> {
            v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
            logoClickCount++;
            if (logoClickCount >= 5) {
                logoClickCount = 0;
                boolean next = !config.isDarkMode();
                config.setDarkMode(next);
                config.setThemeAppliedAppWide(true);
                AppThemeBridge.applyBaseTheme(next, config.isAmoledMode());
                buildWholeUi();
                OnionTheme.showTelegramToast(rootOverlay, theme,
                        next ? "Тёмная тема применена ко всему приложению" : "Светлая тема применена ко всему приложению");
            } else if (logoClickCount == 1) {
                OnionTheme.showTelegramToast(rootOverlay, theme, "onionGram " + OnionConfig.VERSION_LABEL);
            }
        });
        hero.addView(logo);

        TextView appName = new TextView(this);
        appName.setText("onionGram");
        appName.setTextColor(theme.textPrimary);
        appName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        appName.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        appName.setGravity(Gravity.CENTER);
        hero.addView(appName);

        TextView ver = new TextView(this);
        ver.setText(OnionConfig.VERSION_LABEL);
        ver.setTextColor(theme.textSecondary);
        ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, theme.dp(4), 0, 0);
        hero.addView(ver);
        main.addView(hero);

        // SECTION: Категории (компактные блоки в стиле exteraGram)
        main.addView(theme.createSectionLabel(this, "Категории"));
        LinearLayout catCard = theme.createCard(this);

        OnionMtpEngine rEng = OnionMtpEngine.getInstance();
        String routerBadge = null;
        if (rEng.isRunning()) {
            OnionMtpEngine.Node act = rEng.getActiveNode();
            routerBadge = act != null ? (act.pingMs + " мс") : "Активен";
        }

        addCategoryRow(catCard, OnionTheme.ICON_PALETTE, "Кастомизация",
                config.isWinterTheme() ? "Winter" : (config.isSparkTheme() ? "Spark" : null), false,
                () -> openRoute(ROUTE_CUSTOMIZATION, true));
        addCategoryRow(catCard, OnionTheme.ICON_ROUTER, "onionRouter",
                routerBadge, false,
                () -> openRoute(ROUTE_ROUTER, true));
        addCategoryRow(catCard, OnionTheme.ICON_FUNSTAT, "Анализ Funstat",
                null, false,
                () -> openRoute(ROUTE_FUNSTAT, true));
        addCategoryRow(catCard, OnionTheme.ICON_ANTIBLOCK, "Анти-блок",
                null, false,
                () -> openRoute(ROUTE_ANTIBLOCK, true));
        addCategoryRow(catCard, OnionTheme.ICON_PRIVACY, "Приватность",
                null, false,
                () -> openRoute(ROUTE_PRIVACY, true));
        addCategoryRow(catCard, OnionTheme.ICON_HOST, "OnionHost",
                OnionHostEngine.getInstance().isAnyActive() ? "Активен" : null, false,
                () -> startActivity(new Intent(this, OnionHostActivity.class)));
        addCategoryRow(catCard, OnionTheme.ICON_TOOLS, "Инструменты защиты",
                null, true,
                () -> startActivity(new Intent(this, OnionToolsActivity.class)));

        main.addView(catCard);

        // SECTION: Ссылки (2 красивых блока: Официальный канал + Чат канала)
        main.addView(theme.createSectionLabel(this, "Ссылки onionGram"));
        LinearLayout linksRow = new LinearLayout(this);
        linksRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        linksRow.setLayoutParams(lrLp);

        LinearLayout chanBox = buildLinkBlock(
                OnionTheme.ICON_CHANNEL,
                "Официальный канал",
                OnionConfig.CHANNEL_USERNAME,
                "Новости и релизы",
                () -> {
                    copyToClipboard(OnionConfig.CHANNEL_URL, "Открытие канала @onion_gramm...");
                    AyuBridge.openTelegramUrl(this, OnionConfig.CHANNEL_URL);
                });
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cbLp.rightMargin = theme.dp(8);
        chanBox.setLayoutParams(cbLp);

        LinearLayout chatBox = buildLinkBlock(
                OnionTheme.ICON_GLOBE,
                "Чат канала",
                OnionConfig.CHAT_USERNAME,
                "Общение и помощь",
                () -> {
                    copyToClipboard(OnionConfig.CHAT_URL, "Открытие чата @oniongramchat...");
                    AyuBridge.openTelegramUrl(this, OnionConfig.CHAT_URL);
                });
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        chLp.leftMargin = theme.dp(4);
        chatBox.setLayoutParams(chLp);

        linksRow.addView(chanBox);
        linksRow.addView(chatBox);
        main.addView(linksRow);
        animateChildrenCascade(main);
        return main;
    }

    private LinearLayout buildLinkBlock(int iconType, String title, String handle, String sub, Runnable onClick) {
        LinearLayout card = theme.createCard(this);
        card.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));
        card.setOnClickListener(v -> {
            v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70)
                    .withEndAction(() -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                        onClick.run();
                    }).start();
        });

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new OnionTheme.CategoryIconDrawable(iconType, theme.accent, theme.density));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(theme.dp(26), theme.dp(26));
        ilp.bottomMargin = theme.dp(8);
        card.addView(icon, ilp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(t);

        TextView h = new TextView(this);
        h.setText(handle);
        h.setTextColor(theme.accent);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setPadding(0, theme.dp(2), 0, theme.dp(2));
        card.addView(h);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(theme.textSecondary);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        card.addView(s);
        return card;
    }

    private void animateChildrenCascade(LinearLayout container) {
        if (container == null) return;
        int n = container.getChildCount();
        for (int i = 0; i < n; i++) {
            View child = container.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(theme.dp(16));
            child.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(i * 45L)
                    .setDuration(280L)
                    .start();
        }
    }

    private void addCategoryRow(
            LinearLayout card,
            int iconType,
            String title,
            String rightBadge,
            boolean isLast,
            Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(theme.dp(18), theme.dp(15), theme.dp(18), theme.dp(15));
        row.setOnClickListener(v -> {
            v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(70)
                    .withEndAction(() -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                        onClick.run();
                    }).start();
        });

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new OnionTheme.CategoryIconDrawable(iconType, theme.textSecondary, theme.density));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(theme.dp(22), theme.dp(22));
        ilp.rightMargin = theme.dp(20);
        row.addView(icon, ilp);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(theme.textPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tv);

        if (rightBadge != null && !rightBadge.isEmpty()) {
            TextView badge = new TextView(this);
            badge.setText(rightBadge);
            boolean isGreen = "Активен".equals(rightBadge) || rightBadge.endsWith(" мс");
            badge.setTextColor(isGreen ? 0xFF10B981 : theme.textSecondary);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            row.addView(badge);
        }

        card.addView(row);
        if (!isLast) {
            card.addView(theme.createRowDivider(this, 62, 0));
        }
    }

    private void openRoute(String route, boolean animate) {
        currentRoute = route;
        subContainer.removeAllViews();

        switch (route) {
            case ROUTE_ROUTER:
                headerTitle.setText("onionRouter");
                renderOnionRouterSubscreen();
                break;
            case ROUTE_TOR:
                headerTitle.setText("Маршрутизация Tor");
                renderTorSubscreen();
                break;
            case ROUTE_CUSTOMIZATION:
                headerTitle.setText("Кастомизация");
                renderCustomizationSubscreen();
                break;
            case ROUTE_FUNSTAT:
                headerTitle.setText("Анализ Funstat");
                renderFunstatSubscreen();
                break;
            case ROUTE_ANTIBLOCK:
                headerTitle.setText("Анти-блок");
                renderAntiblockSubscreen();
                break;
            case ROUTE_PRIVACY:
                headerTitle.setText("Приватность");
                renderPrivacySubscreen();
                break;
        }

        mainScroll.setVisibility(View.GONE);
        subScroll.setVisibility(View.VISIBLE);
        subScroll.scrollTo(0, 0);
        if (animate) {
            subScroll.setAlpha(0f);
            subScroll.setTranslationX(theme.dp(36));
            subScroll.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(200)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f))
                    .start();
        }
    }

    private void renderTorSubscreen() {
        subContainer.addView(theme.createSectionLabel(this, "Трафик и изоляция"));
        LinearLayout swCard = theme.createCard(this);
        addToggleRow(swCard,
                "Перехват и маршрутизация .onion",
                "Только домены .onion идут через Tor SOCKS5, обычный трафик идёт напрямую",
                config.isTorRoutingEnabled(), false,
                val -> config.setTorRoutingEnabled(val));
        addToggleRow(swCard,
                "Стелс-режим браузера",
                "Отключает JavaScript, cookies и блокирует клирнет-трекеры внутри .onion страниц",
                config.isTorStealthBrowser(), true,
                val -> config.setTorStealthBrowser(val));
        subContainer.addView(swCard);

        subContainer.addView(theme.createSectionLabel(this, "Подключение SOCKS5"));
        LinearLayout proxyCard = theme.createCard(this);
        proxyCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        torHostInput = addLabeledInput(proxyCard, "SOCKS5 Прокси хост", config.getTorProxyHost(), InputType.TYPE_CLASS_TEXT);
        torPortInput = addLabeledInput(proxyCard, "SOCKS5 Прокси порт (9050 / 9150)", String.valueOf(config.getTorProxyPort()), InputType.TYPE_CLASS_NUMBER);

        torStatusBox = new TextView(this);
        torStatusBox.setTextColor(theme.textSecondary);
        torStatusBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        torStatusBox.setBackground(theme.inputDrawable());
        torStatusBox.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        torStatusBox.setText("Ожидание проверки соединения...");
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = theme.dp(10);
        sLp.bottomMargin = theme.dp(12);
        torStatusBox.setLayoutParams(sLp);
        proxyCard.addView(torStatusBox);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView checkBtn = makePillBtn("Проверить соединение", true);
        checkBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        checkBtn.setOnClickListener(v -> checkTorConnection());

        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        TextView openBtn = makePillBtn("Открыть Tor-браузер", false);
        openBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        openBtn.setOnClickListener(v -> {
            saveTorFields();
            startActivity(new Intent(this, OnionBrowserActivity.class));
        });

        btnRow.addView(checkBtn);
        btnRow.addView(sp);
        btnRow.addView(openBtn);
        proxyCard.addView(btnRow);
        subContainer.addView(proxyCard);
    }

    private void checkTorConnection() {
        if (!saveTorFields()) return;
        final String host = config.getTorProxyHost();
        final int port = config.getTorProxyPort();
        torStatusBox.setTextColor(theme.textSecondary);
        torStatusBox.setText("Проверка рукопожатия SOCKS5 на " + host + ":" + port + "...");
        new Thread(() -> {
            int active = TorSocks5Client.probeProxy(host, port);
            runOnUiThread(() -> {
                if (isFinishing() || torStatusBox == null) return;
                if (active > 0) {
                    torStatusBox.setTextColor(0xFF10B981);
                    torStatusBox.setText("Подключено: Tor SOCKS5 активен (" + host + ":" + active + ")");
                    OnionTheme.showTelegramToast(rootOverlay, theme, "Tor SOCKS5 работает");
                } else {
                    torStatusBox.setTextColor(0xFFEF4444);
                    torStatusBox.setText("Оффлайн: порт " + host + ":" + port + " не отвечает. Запустите Orbot / Tor.");
                }
            });
        }).start();
    }

    private boolean saveTorFields() {
        if (torHostInput == null || torPortInput == null) return true;
        String host = torHostInput.getText().toString().trim();
        config.setTorProxyHost(host.isEmpty() ? "127.0.0.1" : host);
        try {
            int port = Integer.parseInt(torPortInput.getText().toString().trim());
            if (port <= 0 || port > 65535) {
                OnionTheme.showTelegramToast(rootOverlay, theme, "Порт должен быть от 1 до 65535");
                return false;
            }
            config.setTorProxyPort(port);
            return true;
        } catch (NumberFormatException e) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Проверьте адрес и порт SOCKS5");
            return false;
        }
    }

    private void renderCustomizationSubscreen() {
        // -2. 3D Models (60/120fps lag-free) + 3D Model Color Picker
        subContainer.addView(theme.createSectionLabel(this, "3D-модели значков и их цвет"));
        LinearLayout model3dCard = theme.createCard(this);
        model3dCard.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));

        TextView m3dTitle = new TextView(this);
        m3dTitle.setText("Цвет 3D-моделей: " + config.getBadge3dColorLabel());
        m3dTitle.setTextColor(theme.textPrimary);
        m3dTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        m3dTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        model3dCard.addView(m3dTitle);

        final int[] modelPalette = new int[]{
                0, 0xFFFFD700, 0xFFFF3B5C, 0xFF22D3EE, 0xFFA855F7,
                0xFF10B981, 0xFFF472B6, 0xFF3B82F6, 0xFFE2E8F0
        };
        LinearLayout m3dSwatches = new LinearLayout(this);
        m3dSwatches.setOrientation(LinearLayout.HORIZONTAL);
        m3dSwatches.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams m3dSwLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        m3dSwLp.topMargin = theme.dp(10);
        m3dSwLp.bottomMargin = theme.dp(12);
        m3dSwatches.setLayoutParams(m3dSwLp);
        for (final int col : modelPalette) {
            View dot = new View(this);
            int sz = theme.dp(28);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(sz, sz);
            dlp.rightMargin = theme.dp(7);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(col == 0 ? 0xFF2D2E36 : col);
            boolean sel = (config.getBadge3dColor() == col);
            bg.setStroke(theme.dp(sel ? 2 : 1), sel ? Color.WHITE : 0x55FFFFFF);
            dot.setBackground(bg);
            dot.setOnClickListener(v -> {
                config.setBadge3dColor(col);
                buildWholeUi();
                OnionTheme.showTelegramToast(rootOverlay, theme, "Цвет 3D-модели: " + config.getBadge3dColorLabel());
            });
            m3dSwatches.addView(dot, dlp);
        }
        model3dCard.addView(m3dSwatches);

        LinearLayout m3dBtns = new LinearLayout(this);
        m3dBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView open3dBtn = makePillBtn("3D-витрина 360°", true);
        open3dBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        open3dBtn.setOnClickListener(v -> show3dShowcasePicker());

        View m3dGap = new View(this);
        m3dGap.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        TextView hex3dBtn = makePillBtn("Свой HEX", false);
        hex3dBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hex3dBtn.setOnClickListener(v -> showHexColorDialog("Цвет 3D-модели (#RRGGBB)", config.getBadge3dColor(), c -> {
            config.setBadge3dColor(c);
            buildWholeUi();
        }));
        m3dBtns.addView(open3dBtn);
        m3dBtns.addView(m3dGap);
        m3dBtns.addView(hex3dBtn);
        model3dCard.addView(m3dBtns);
        subContainer.addView(model3dCard);

        // -1. Profile Background: Custom Color + Upload Photo from Gallery + Animated Particles
        subContainer.addView(theme.createSectionLabel(this, "Фон профиля (цвет и своё фото)"));
        LinearLayout profBgCard = theme.createCard(this);
        profBgCard.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));

        TextView pbTitle = new TextView(this);
        boolean hasPhoto = !config.getProfileBgPhotoPath().isEmpty();
        pbTitle.setText("Цвет фона: " + config.getProfileBgColorLabel() + (hasPhoto ? " • Фото установлено" : ""));
        pbTitle.setTextColor(theme.textPrimary);
        pbTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        pbTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        profBgCard.addView(pbTitle);

        final int[] bgPalette = new int[]{
                0, 0xFF0F172A, 0xFF3B0764, 0xFF4C0519, 0xFF064E3B,
                0xFF7C2D12, 0xFF172554, 0xFF701A75, 0xFF1E293B
        };
        LinearLayout bgSwatches = new LinearLayout(this);
        bgSwatches.setOrientation(LinearLayout.HORIZONTAL);
        bgSwatches.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bgSwLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bgSwLp.topMargin = theme.dp(10);
        bgSwLp.bottomMargin = theme.dp(12);
        bgSwatches.setLayoutParams(bgSwLp);
        for (final int col : bgPalette) {
            View dot = new View(this);
            int sz = theme.dp(28);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(sz, sz);
            dlp.rightMargin = theme.dp(7);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(col == 0 ? 0xFF2D2E36 : col);
            boolean sel = (config.getProfileBgColor() == col);
            bg.setStroke(theme.dp(sel ? 2 : 1), sel ? Color.WHITE : 0x55FFFFFF);
            dot.setBackground(bg);
            dot.setOnClickListener(v -> {
                config.setProfileBgColor(col);
                OnionProfileBackdrop.invalidateCache();
                buildWholeUi();
                OnionTheme.showTelegramToast(rootOverlay, theme, "Цвет фона профиля обновлён");
            });
            bgSwatches.addView(dot, dlp);
        }
        profBgCard.addView(bgSwatches);

        LinearLayout photoBtnRow = new LinearLayout(this);
        photoBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pbrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbrLp.bottomMargin = theme.dp(8);
        photoBtnRow.setLayoutParams(pbrLp);

        TextView pickPhotoBtn = makePillBtn("Загрузить фото из галереи", true);
        pickPhotoBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f));
        pickPhotoBtn.setOnClickListener(v -> OnionProfilePhotoPickerActivity.launch(this));

        View pGap = new View(this);
        pGap.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        TextView clearPhotoBtn = makePillBtn(hasPhoto ? "Удалить фото" : "Свой HEX", false);
        clearPhotoBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f));
        clearPhotoBtn.setOnClickListener(v -> {
            if (!config.getProfileBgPhotoPath().isEmpty()) {
                OnionProfileBackdrop.clearProfilePhoto(this);
                buildWholeUi();
                OnionTheme.showTelegramToast(rootOverlay, theme, "Фото фона профиля удалено");
            } else {
                showHexColorDialog("Цвет фона профиля (#RRGGBB)", config.getProfileBgColor(), c -> {
                    config.setProfileBgColor(c);
                    OnionProfileBackdrop.invalidateCache();
                    buildWholeUi();
                });
            }
        });
        photoBtnRow.addView(pickPhotoBtn);
        photoBtnRow.addView(pGap);
        photoBtnRow.addView(clearPhotoBtn);
        profBgCard.addView(photoBtnRow);

        addLgSlider(profBgCard, "Затемнение фото профиля", Math.round(config.getProfileBgPhotoDim() * 100), 80,
                p -> p + "%",
                p -> {
                    config.setProfileBgPhotoDim(p / 100f);
                    OnionProfileBackdrop.invalidateCache();
                });

        // Animated profile effect selector
        final String[][] animStyles = {
                {"spark", "Spark"}, {"winter", "Winter"}, {"aurora", "Aurora"},
                {"nebula", "Nebula"}, {"matrix", "Matrix"}, {"none", "Выкл"}
        };
        LinearLayout animRow = new LinearLayout(this);
        animRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        arLp.topMargin = theme.dp(6);
        animRow.setLayoutParams(arLp);
        String curStyle = config.getProfileBackdropStyle();
        for (final String[] st : animStyles) {
            TextView chip = new TextView(this);
            chip.setText(st[1]);
            boolean active = st[0].equals(curStyle);
            chip.setTextColor(active ? Color.WHITE : theme.textSecondary);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(theme.dp(4), theme.dp(7), theme.dp(4), theme.dp(7));
            GradientDrawable cbg = new GradientDrawable();
            cbg.setCornerRadius(theme.dp(10));
            cbg.setColor(active ? theme.accent : 0x22FFFFFF);
            chip.setBackground(cbg);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = theme.dp(4);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                config.setProfileBackdropStyle(st[0]);
                OnionProfileBackdrop.invalidateCache();
                buildWholeUi();
            });
            animRow.addView(chip);
        }
        profBgCard.addView(animRow);
        subContainer.addView(profBgCard);

        // 0. Real Liquid Glass (ybouane/liquidglass AGSL GPU Shaders + Interactive Draggable Lens)
        subContainer.addView(theme.createSectionLabel(this, "Реальный Liquid Glass (ybouane/liquidglass)"));
        LinearLayout lgToggleCard = theme.createCard(this);
        String lgSub = OnionLiquidGlass.isAgslSupported()
                ? "GPU AGSL преломление, RGB-дисперсия, фаска, Френель, блики и стекло в Telegram"
                : "Стеклянный эффект с преломлением, гранями и встроенным размытием Telegram";
        addToggleRow(lgToggleCard, "Включить реальный Liquid Glass", lgSub,
                config.isLiquidGlass(), true, val -> {
                    config.setLiquidGlass(val);
                    AyuBridge.applyTelegramLiquidGlass(this, val);
                    buildWholeUi();
                    OnionTheme.showTelegramToast(rootOverlay, theme,
                            val ? "Реальный Liquid Glass включён" : "Liquid Glass отключён");
                });
        subContainer.addView(lgToggleCard);

        LinearLayout lgLabCard = theme.createCard(this);
        lgLabCard.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));

        lgSandboxView = new OnionLiquidGlass.LiquidGlassSandboxView(this);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, theme.dp(188));
        sbLp.bottomMargin = theme.dp(10);
        lgSandboxView.setLayoutParams(sbLp);
        lgLabCard.addView(lgSandboxView);

        // 3 quick glass presets
        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        prLp.bottomMargin = theme.dp(10);
        presetRow.setLayoutParams(prLp);

        TextView pCrystal = makePillBtn("Кристалл", false);
        pCrystal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        pCrystal.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pCrystal.setOnClickListener(v -> applyLgPreset(0.85f, 0.22f, 0.10f, 0.30f, 0.35f, 1.15f, 26, 0, "Кристалл"));

        View g1 = new View(this);
        g1.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(6), 1));

        TextView pFrosted = makePillBtn("Матовое", false);
        pFrosted.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        pFrosted.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pFrosted.setOnClickListener(v -> applyLgPreset(0.55f, 0.52f, 0.05f, 0.22f, 0.20f, 0.90f, 20, 0, "Матовое стекло"));

        View g2 = new View(this);
        g2.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(6), 1));

        TextView pDome = makePillBtn("Линза Купол", false);
        pDome.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        pDome.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pDome.setOnClickListener(v -> applyLgPreset(1.15f, 0.12f, 0.14f, 0.28f, 0.42f, 1.30f, 36, 1, "Линза Купол"));

        presetRow.addView(pCrystal);
        presetRow.addView(g1);
        presetRow.addView(pFrosted);
        presetRow.addView(g2);
        presetRow.addView(pDome);
        lgLabCard.addView(presetRow);

        // Live shader sliders
        addLgSlider(lgLabCard, "Преломление (Refraction)", Math.round(config.getLgRefraction() * 50), 80,
                p -> String.format(java.util.Locale.US, "%.2f", p / 50f),
                p -> config.setLgRefraction(p / 50f));
        addLgSlider(lgLabCard, "Размытие стекла (Blur)", Math.round(config.getLgBlur() * 100), 100,
                p -> p + "%",
                p -> config.setLgBlur(p / 100f));
        addLgSlider(lgLabCard, "Дисперсия RGB (Chroma)", Math.round(config.getLgChroma() * 200), 60,
                p -> String.format(java.util.Locale.US, "%.3f", p / 200f),
                p -> config.setLgChroma(p / 200f));
        addLgSlider(lgLabCard, "Подсветка граней (Edge)", Math.round(config.getLgEdgeHighlight() * 100), 100,
                p -> String.format(java.util.Locale.US, "%.2f", p / 100f),
                p -> config.setLgEdgeHighlight(p / 100f));
        addLgSlider(lgLabCard, "Блики (Specular)", Math.round(config.getLgSpecular() * 100), 100,
                p -> String.format(java.util.Locale.US, "%.2f", p / 100f),
                p -> config.setLgSpecular(p / 100f));
        addLgSlider(lgLabCard, "Эффект Френеля (Fresnel)", Math.round(config.getLgFresnel() * 50), 100,
                p -> String.format(java.util.Locale.US, "%.2f", p / 50f),
                p -> config.setLgFresnel(p / 50f));
        addLgSlider(lgLabCard, "Глубина фаски (zRadius)", Math.max(0, config.getLgZRadius() - 6), 50,
                p -> (p + 6) + " dp",
                p -> config.setLgZRadius(p + 6));

        // Bevel Mode switcher (Pill vs Dome)
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mrLp.topMargin = theme.dp(10);
        modeRow.setLayoutParams(mrLp);

        boolean isDome = config.getLgBevelMode() == 1;
        TextView mPill = makePillBtn("Двояковыпуклая (Pill)", !isDome);
        mPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mPill.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mPill.setOnClickListener(v -> {
            config.setLgBevelMode(0);
            openRoute(ROUTE_CUSTOMIZATION, false);
            OnionTheme.showTelegramToast(rootOverlay, theme, "Форма линзы: Двояковыпуклая (Pill)");
        });

        View mg = new View(this);
        mg.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        TextView mDome = makePillBtn("Купол-лупа (Dome)", isDome);
        mDome.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mDome.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mDome.setOnClickListener(v -> {
            config.setLgBevelMode(1);
            openRoute(ROUTE_CUSTOMIZATION, false);
            OnionTheme.showTelegramToast(rootOverlay, theme, "Форма линзы: Купол (Dome)");
        });

        modeRow.addView(mPill);
        modeRow.addView(mg);
        modeRow.addView(mDome);
        lgLabCard.addView(modeRow);
        subContainer.addView(lgLabCard);

        // 1. Live Chat Preview
        subContainer.addView(theme.createSectionLabel(this, "Предпросмотр чата (применяется ко всему приложению)"));
        previewCardBox = theme.createCard(this);
        previewCardBox.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        previewAvatar = new View(this);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setColor(theme.accent);
        avBg.setCornerRadius(theme.dp(config.isSquareAvatars() ? 11 : 22));
        previewAvatar.setBackground(avBg);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(theme.dp(44), theme.dp(44));
        avLp.rightMargin = theme.dp(12);
        row.addView(previewAvatar, avLp);

        LinearLayout msgBubble = new LinearLayout(this);
        msgBubble.setOrientation(LinearLayout.VERTICAL);
        msgBubble.setBackground(theme.inputDrawable());
        msgBubble.setPadding(theme.dp(12), theme.dp(9), theme.dp(12), theme.dp(9));
        msgBubble.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView sender = new TextView(this);
        sender.setText("onionGram Channel");
        sender.setTextColor(theme.accent);
        sender.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        sender.setTypeface(Typeface.DEFAULT_BOLD);
        msgBubble.addView(sender);

        previewMsgText = new TextView(this);
        previewMsgText.setText("Тема, акцент, шрифт и скругление применяются ко всем чатам и меню onionGram.");
        previewMsgText.setTextColor(theme.textPrimary);
        previewMsgText.setTextSize(TypedValue.COMPLEX_UNIT_SP, config.getFontSizeSp());
        msgBubble.addView(previewMsgText);

        row.addView(msgBubble);
        previewCardBox.addView(row);
        subContainer.addView(previewCardBox);

        // 2. Темы OnionGram (Spark / Winter) — без эмодзи, без отдельной темы Liquid Glass
        subContainer.addView(theme.createSectionLabel(this, "Темы"));
        LinearLayout themeCard = theme.createCard(this);
        addToggleRow(themeCard, "Тема Spark", "Чёрный фон с движущимися звёздами",
                config.isSparkTheme(), false, val -> {
                    config.setSparkTheme(val);
                    if (val) {
                        config.setThemeAppliedAppWide(true);
                        config.setAccentColorHex("#D4D4D8");
                        config.setAccentAppliedAppWide(true);
                        AppThemeBridge.applyBaseTheme(true, true);
                        AppThemeBridge.applyAccent("#D4D4D8");
                    }
                    SparkStarfieldView.syncWithTelegram(this);
                    buildWholeUi();
                    OnionTheme.showTelegramToast(rootOverlay, theme,
                            val ? "Тема Spark активирована" : "Тема Spark отключена");
                });
        addToggleRow(themeCard, "Тема Winter", "Тёмный фон с падающим снегом",
                config.isWinterTheme(), false, val -> {
                    config.setWinterTheme(val);
                    if (val) {
                        config.setThemeAppliedAppWide(true);
                        config.setAccentColorHex("#D4D4D8");
                        config.setAccentAppliedAppWide(true);
                        AppThemeBridge.applyBaseTheme(true, true);
                        AppThemeBridge.applyAccent("#D4D4D8");
                    }
                    SparkStarfieldView.syncWithTelegram(this);
                    buildWholeUi();
                    OnionTheme.showTelegramToast(rootOverlay, theme,
                            val ? "Тема Winter активирована" : "Тема Winter отключена");
                });
        addToggleRow(themeCard, "Тёмная тема", "Ночной режим во всём приложении",
                config.isDarkMode(), true, val -> {
                    config.setDarkMode(val);
                    if (!val) {
                        config.setSparkTheme(false);
                        config.setWinterTheme(false);
                    }
                    config.setThemeAppliedAppWide(true);
                    AppThemeBridge.applyBaseTheme(val, config.isAmoledMode());
                    SparkStarfieldView.syncWithTelegram(this);
                    buildWholeUi();
                    OnionTheme.showTelegramToast(rootOverlay, theme, val ? "Тёмная тема применена" : "Светлая тема применена");
                });
        subContainer.addView(themeCard);

        // 3. Global Accent Color Swatches + Custom HEX
        subContainer.addView(theme.createSectionLabel(this, "Основной цвет"));
        LinearLayout accentCard = theme.createCard(this);
        accentCard.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));

        String activeHex = config.getAccentColorHex();
        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout swatchRow = new LinearLayout(this);
            swatchRow.setOrientation(LinearLayout.HORIZONTAL);
            swatchRow.setGravity(Gravity.CENTER);
            if (rowIdx > 0) {
                LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                srLp.topMargin = theme.dp(10);
                swatchRow.setLayoutParams(srLp);
            }
            int start = rowIdx * 5;
            int end = Math.min(OnionTheme.ACCENT_HEXES.length, start + 5);
            for (int i = start; i < end; i++) {
                final String hex = OnionTheme.ACCENT_HEXES[i];
                final String name = OnionTheme.ACCENT_NAMES[i];
                LinearLayout item = new LinearLayout(this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER_HORIZONTAL);
                item.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                View dot = new View(this);
                GradientDrawable d = new GradientDrawable();
                d.setShape(GradientDrawable.OVAL);
                d.setColor(Color.parseColor(hex));
                if (hex.equalsIgnoreCase(activeHex)) {
                    d.setStroke(theme.dp(3), theme.textPrimary);
                } else {
                    d.setStroke(theme.dp(1), 0x44888888);
                }
                dot.setBackground(d);
                dot.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(34), theme.dp(34)));
                item.addView(dot);

                TextView lbl = new TextView(this);
                lbl.setText(name);
                lbl.setTextColor(theme.textSecondary);
                lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                lbl.setGravity(Gravity.CENTER);
                lbl.setPadding(0, theme.dp(3), 0, 0);
                item.addView(lbl);

                item.setOnClickListener(v -> {
                    if ("Liquid Glass".equals(name)) {
                        config.setLiquidGlass(true);
                    } else if ("Spark".equals(name)) {
                        config.setSparkTheme(true);
                        config.setDarkMode(true);
                        config.setAmoledMode(true);
                        AppThemeBridge.applyBaseTheme(true, true);
                        SparkStarfieldView.syncWithTelegram(this);
                    }
                    applyGlobalAccent(hex, "Цвет «" + name + "» применён ко всему приложению");
                });
                swatchRow.addView(item);
            }
            accentCard.addView(swatchRow);
        }

        // Custom HEX picker row
        LinearLayout hexRow = new LinearLayout(this);
        hexRow.setOrientation(LinearLayout.HORIZONTAL);
        hexRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = theme.dp(12);
        hexRow.setLayoutParams(hlp);

        customHexInput = new EditText(this);
        customHexInput.setText(activeHex);
        customHexInput.setHint("#8B5CF6");
        customHexInput.setTextColor(theme.textPrimary);
        customHexInput.setHintTextColor(theme.textSecondary);
        customHexInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        customHexInput.setSingleLine(true);
        customHexInput.setBackground(theme.inputDrawable());
        customHexInput.setPadding(theme.dp(12), theme.dp(9), theme.dp(12), theme.dp(9));
        LinearLayout.LayoutParams hiLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hiLp.rightMargin = theme.dp(8);
        customHexInput.setLayoutParams(hiLp);

        TextView applyHexBtn = makePillBtn("Применить HEX", true);
        applyHexBtn.setOnClickListener(v -> {
            String raw = customHexInput.getText().toString().trim();
            if (!raw.startsWith("#")) raw = "#" + raw;
            try {
                Color.parseColor(raw);
                applyGlobalAccent(raw, "Свой цвет " + raw + " применён ко всему приложению");
            } catch (Throwable t) {
                OnionTheme.showTelegramToast(rootOverlay, theme, "Неверный HEX (пример: #8B5CF6)");
            }
        });
        hexRow.addView(customHexInput);
        hexRow.addView(applyHexBtn);
        accentCard.addView(hexRow);
        subContainer.addView(accentCard);

        // 4. Sliders (Bubble/Card Radius & Chat Font Size -> applied to SharedConfig!)
        subContainer.addView(theme.createSectionLabel(this, "Геометрия пузырей и шрифт чатов"));
        LinearLayout sliderCard = theme.createCard(this);
        sliderCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        radiusLabel = new TextView(this);
        radiusLabel.setTextColor(theme.textPrimary);
        radiusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        radiusLabel.setText("Скругление пузырей и карточек: " + config.getCardRadiusDp() + " dp");
        sliderCard.addView(radiusLabel);

        SeekBar radiusSeek = new SeekBar(this);
        radiusSeek.setMax(20); // 8..28
        radiusSeek.setProgress(config.getCardRadiusDp() - 8);
        radiusSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int v = p + 8;
                config.setCardRadiusDp(v);
                radiusLabel.setText("Скругление пузырей и карточек: " + v + " dp");
                theme = OnionTheme.from(OnionGramPreferencesActivity.this);
                previewCardBox.setBackground(theme.cardDrawableFor(OnionGramPreferencesActivity.this, previewCardBox));
                // Map 8..28 -> Telegram bubbleRadius 2..17
                AyuBridge.setTelegramBubbleRadius(OnionGramPreferencesActivity.this, Math.min(17, Math.max(2, v - 8)));
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        sliderCard.addView(radiusSeek);

        fontLabel = new TextView(this);
        fontLabel.setTextColor(theme.textPrimary);
        fontLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        fontLabel.setPadding(0, theme.dp(12), 0, 0);
        fontLabel.setText("Размер шрифта сообщений: " + config.getFontSizeSp() + " sp");
        sliderCard.addView(fontLabel);

        SeekBar fontSeek = new SeekBar(this);
        fontSeek.setMax(8); // 12..20
        fontSeek.setProgress(config.getFontSizeSp() - 12);
        fontSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int v = p + 12;
                config.setFontSizeSp(v);
                fontLabel.setText("Размер шрифта сообщений: " + v + " sp");
                previewMsgText.setTextSize(TypedValue.COMPLEX_UNIT_SP, v);
                AyuBridge.setTelegramFontSize(OnionGramPreferencesActivity.this, v);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        sliderCard.addView(fontSeek);
        subContainer.addView(sliderCard);

        // 5. App Icon Switcher
        subContainer.addView(theme.createSectionLabel(this, "Иконка приложения на рабочем столе"));
        LinearLayout iconCard = theme.createCard(this);
        iconCard.setPadding(theme.dp(12), theme.dp(12), theme.dp(12), theme.dp(12));
        LinearLayout iRow = new LinearLayout(this);
        iRow.setOrientation(LinearLayout.HORIZONTAL);
        String[][] icons = {
                {"Onion", "org.telegram.ui.LaunchActivity"},
                {"Amethyst", "com.exteragram.messenger.AmethystIcon"},
                {"Cyber", "com.exteragram.messenger.CyberpunkIcon"},
                {"Aurora", "com.exteragram.messenger.AuroraIcon"},
        };
        for (int i = 0; i < icons.length; i++) {
            final String label = icons[i][0];
            final String alias = icons[i][1];
            TextView b = makePillBtn(label, i == 0);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = theme.dp(6);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                AyuBridge.switchLauncherIcon(this, alias);
                OnionTheme.showTelegramToast(rootOverlay, theme, "Иконка «" + label + "» установлена");
            });
            iRow.addView(b);
        }
        iconCard.addView(iRow);
        subContainer.addView(iconCard);

        // 6. Extended App-Wide Interface Tweaks (15+ real ExteraConfig & AyuConfig switches!)
        subContainer.addView(theme.createSectionLabel(this, "Интерфейс чатов и списка диалогов"));
        LinearLayout uiCard = theme.createCard(this);
        addToggleRow(uiCard, "Квадратные аватары (Squircle)",
                "Скруглённые квадраты вместо кругов во всех чатах и профилях",
                config.isSquareAvatars(), false, val -> {
                    config.setSquareAvatars(val);
                    if (previewAvatar != null) {
                        GradientDrawable d = new GradientDrawable();
                        d.setColor(theme.accent);
                        d.setCornerRadius(theme.dp(val ? 11 : 22));
                        previewAvatar.setBackground(d);
                    }
                });
        addToggleRow(uiCard, "Скрыть номер телефона",
                "Убрать отображение номера в боковом меню и настройках",
                config.isHidePhoneNumber(), false, val -> config.setHidePhoneNumber(val));
        addToggleRow(uiCard, "Скрыть панель историй",
                "Полностью убрать кружки Stories вверху списка чатов",
                config.isHideStories(), false, val -> config.setHideStories(val));
        addToggleRow(uiCard, "Локальный Telegram Premium",
                "Клиентские бонусы Premium без подписки",
                config.isLocalPremiumEnabled(), false, val -> config.setLocalPremiumEnabled(val));
        addToggleRow(uiCard, "Скрыть кнопку камеры в чатах",
                "Убрать плитку камеры из меню вложений",
                exteraBool("getHideCameraTile", false), false,
                val -> AyuBridge.setExteraBoolean("setHideCameraTile", val));
        addToggleRow(uiCard, "Скрыть поиск в списке чатов",
                "Минималистичная шапка без строки поиска",
                exteraBool("getHideDialogsSearchBar", false), false,
                val -> AyuBridge.setExteraBoolean("setHideDialogsSearchBar", val));
        addToggleRow(uiCard, "Скрыть плавающую кнопку (FAB)",
                "Убрать синюю круглую кнопку нового чата внизу справа",
                exteraBool("getHideFloatingButton", false), false,
                val -> AyuBridge.setExteraBoolean("setHideFloatingButton", val));
        addToggleRow(uiCard, "Скрывать клавиатуру при прокрутке",
                "Автоматически прятать клавиатуру при скролле сообщений",
                exteraBool("getHideKeyboardOnScroll", true), false,
                val -> AyuBridge.setExteraBoolean("setHideKeyboardOnScroll", val));
        addToggleRow(uiCard, "Скрыть подписи нижней панели",
                "Компактная нижняя навигация только с иконками",
                exteraBool("getHideNavigationBarLabels", false), false,
                val -> AyuBridge.setExteraBoolean("setHideNavigationBarLabels", val));
        addToggleRow(uiCard, "Скрыть реакции в каналах",
                "Чистая лента каналов без панели реакций",
                exteraBool("getHideReactionsInChannels", false), false,
                val -> AyuBridge.setExteraBoolean("setHideReactionsInChannels", val));
        addToggleRow(uiCard, "Скрыть кнопку «Поделиться»",
                "Убрать боковую стрелку пересылки возле постов в каналах",
                exteraBool("getHideShareButton", false), false,
                val -> AyuBridge.setExteraBoolean("setHideShareButton", val));
        addToggleRow(uiCard, "Скрыть папку «Архив»",
                "Убрать закреплённый архив вверху списка чатов",
                exteraBool("getHideArchiveFolder", false), false,
                val -> AyuBridge.setExteraBoolean("setHideArchiveFolder", val));
        addToggleRow(uiCard, "Мини-аватары отправителей",
                "Показывать миниатюрные аватары в списке диалогов",
                exteraBool("getSenderMiniAvatars", true), false,
                val -> AyuBridge.setExteraBoolean("setSenderMiniAvatars", val));
        addToggleRow(uiCard, "Иконка вместо слова «изменено»",
                "Компактный карандаш вместо текста «изменено» в сообщениях",
                exteraBool("getReplaceEditedWithIcon", false), false,
                val -> AyuBridge.setExteraBoolean("setReplaceEditedWithIcon", val));
        addToggleRow(uiCard, "Полупрозрачные удалённые сообщения",
                "Визуально выделять сохранённые удалённые сообщения",
                ayuBool("getSemiTransparentDeletedMessages", true), false,
                val -> AyuBridge.setAyuBoolean("setSemiTransparentDeletedMessages", val));
        addToggleRow(uiCard, "Скрыть статус эмодзи в шапке",
                "Убрать иконку премиум-статуса возле названия onionGram",
                exteraBool("getHideActionBarStatus", false), false,
                val -> AyuBridge.setExteraBoolean("setHideActionBarStatus", val));
        addToggleRow(uiCard, "Отключить переход на следующий канал",
                "Убрать свайп вверх к следующему непрочитанному каналу",
                exteraBool("getDisableJumpToNextChannel", false), false,
                val -> AyuBridge.setExteraBoolean("setDisableJumpToNextChannel", val));
        addToggleRow(uiCard, "Подтверждать звонки",
                "Спрашивать подтверждение перед случайным нажатием на звонок",
                exteraBool("getAskBeforeCall", true), false,
                val -> AyuBridge.setExteraBoolean("setAskBeforeCall", val));
        addToggleRow(uiCard, "Отключить вибрацию в чатах",
                "Полностью убрать тактильный отклик при свайпах и реакциях",
                exteraBool("getDisableVibration", false), false,
                val -> AyuBridge.setExteraBoolean("setDisableVibration", val));
        addToggleRow(uiCard, "Центрировать заголовок шапки",
                "Заголовок onionGram по центру в стиле iOS",
                exteraBool("getCenterTitle", false), false,
                val -> AyuBridge.setExteraBoolean("setCenterTitle", val));
        addToggleRow(uiCard, "Скрыть кнопку подарков в чате",
                "Убрать иконку подарка из поля ввода сообщения",
                exteraBool("getHideSendAsButton", false), false,
                val -> AyuBridge.setExteraBoolean("setHideSendAsButton", val));
        addToggleRow(uiCard, "Отключить авто-воспроизведение кружков",
                "Не запускать видеосообщения без нажатия",
                exteraBool("getDisableVideoMessagesAutoplay", false), false,
                val -> AyuBridge.setExteraBoolean("setDisableVideoMessagesAutoplay", val));
        addToggleRow(uiCard, "Убрать разделители между чатами",
                "Чистый минималистичный список диалогов без линий",
                exteraBool("getDisableDividers", false), false,
                val -> AyuBridge.setExteraBoolean("setDisableDividers", val));
        addToggleRow(uiCard, "Быстрая прокрутка без рывков",
                "Плавный скролл 120 Гц в длинных переписках",
                exteraBool("getUnlimitedRecentStickers", true), true,
                val -> AyuBridge.setExteraBoolean("setUnlimitedRecentStickers", val));
        subContainer.addView(uiCard);

        // 7. Backup & Reset Config
        subContainer.addView(theme.createSectionLabel(this, "Профиль настроек onionGram"));
        LinearLayout bakCard = theme.createCard(this);
        bakCard.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));
        LinearLayout bRow = new LinearLayout(this);
        bRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView expBtn = makePillBtn("Экспорт JSON", false);
        expBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        expBtn.setOnClickListener(v -> exportConfigJson());

        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        TextView resetBtn = makePillBtn("Сбросить акцент", false);
        resetBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        resetBtn.setOnClickListener(v -> {
            config.setAccentColorHex("#3A82C4");
            config.setAccentAppliedAppWide(false);
            AppThemeBridge.applyBaseTheme(config.isDarkMode(), config.isAmoledMode());
            buildWholeUi();
            OnionTheme.showTelegramToast(rootOverlay, theme, "Акцент сброшен на стандартный");
        });

        bRow.addView(expBtn);
        bRow.addView(sp);
        bRow.addView(resetBtn);
        bakCard.addView(bRow);
        subContainer.addView(bakCard);
    }

    private void applyGlobalAccent(String hex, String toastMsg) {
        config.setAccentColorHex(hex);
        config.setAccentAppliedAppWide(true);
        AppThemeBridge.installThemeObserver(this);
        AppThemeBridge.applyAccent(hex);
        buildWholeUi();
        OnionTheme.showTelegramToast(rootOverlay, theme, toastMsg);
    }

    private void exportConfigJson() {
        try {
            JSONObject j = new JSONObject();
            j.put("dark", config.isDarkMode());
            j.put("amoled", config.isAmoledMode());
            j.put("accent", config.getAccentColorHex());
            j.put("radius", config.getCardRadiusDp());
            j.put("font", config.getFontSizeSp());
            j.put("tor_host", config.getTorProxyHost());
            j.put("tor_port", config.getTorProxyPort());
            copyToClipboard(j.toString(2), "Конфигурация onionGram скопирована (JSON)");
        } catch (Throwable ignored) {
        }
    }

    private static boolean exteraBool(String getter, boolean def) {
        Boolean b = AyuBridge.getExteraBoolean(getter);
        return b != null ? b : def;
    }

    private static boolean ayuBool(String getter, boolean def) {
        Boolean b = AyuBridge.getAyuBoolean(getter);
        return b != null ? b : def;
    }

    private void renderFunstatSubscreen() {
        subContainer.addView(theme.createSectionLabel(this, "Аналитика профилей (Telelog / Funstat)"));
        LinearLayout card = theme.createCard(this);
        addToggleRow(card, "Кнопка Funstat в профиле",
                "Пункт «Анализ аккаунта» в меню любого профиля (три точки)",
                config.isFunstatEnabled(), false, val -> config.setFunstatEnabled(val));
        addToggleRow(card, "История имён и @username",
                "Отображать прошлые никнеймы и даты их смены в досье",
                config.isFunstatNameHistory(), false, val -> config.setFunstatNameHistory(val));
        addToggleRow(card, "Общие группы и активность",
                "Показывать публичные чаты и статистику сообщений",
                config.isFunstatCommonGroups(), false, val -> config.setFunstatCommonGroups(val));
        addToggleRow(card, "Подтверждать платные запросы API",
                "Спрашивать подтверждение перед открытием платных архивов",
                config.isConfirmPaidRequests(), true, val -> config.setConfirmPaidRequests(val));
        subContainer.addView(card);

        subContainer.addView(theme.createSectionLabel(this, "Токен и OSINT-поиск"));
        LinearLayout tokenCard = theme.createCard(this);
        tokenCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        funstatTokenInput = addLabeledInput(
                tokenCard,
                "Telelog / FunStat JWT Токен (оставьте пустым для встроенного)",
                config.getFunstatToken(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = theme.dp(12);
        row.setLayoutParams(rlp);

        TextView openSearchBtn = makePillBtn("Открыть OSINT-анализатор", true);
        openSearchBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        openSearchBtn.setOnClickListener(v -> {
            if (funstatTokenInput != null) {
                config.setFunstatToken(funstatTokenInput.getText().toString().trim());
            }
            startActivity(new Intent(this, OnionDossierActivity.class));
        });

        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        TextView resetBtn = makePillBtn("Сбросить токен", false);
        resetBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        resetBtn.setOnClickListener(v -> {
            config.setFunstatToken(OnionConfig.DEFAULT_FUNSTAT_TOKEN);
            funstatTokenInput.setText(OnionConfig.DEFAULT_FUNSTAT_TOKEN);
            OnionTheme.showTelegramToast(rootOverlay, theme, "Рабочий токен восстановлен");
        });

        row.addView(openSearchBtn);
        row.addView(sp);
        row.addView(resetBtn);
        tokenCard.addView(row);
        subContainer.addView(tokenCard);
    }

    private void renderOnionRouterSubscreen() {
        final OnionMtpEngine mtp = OnionMtpEngine.getInstance();
        mtp.syncConfig(this);
        final boolean running = mtp.isRunning();
        final OnionMtpEngine.Node active = mtp.getActiveNode();

        // 1. LIVE TELEMETRY & STATUS HERO CARD
        subContainer.addView(theme.createSectionLabel(this, "Состояние и телеметрия onionRouter"));
        LinearLayout heroCard = theme.createCard(this);
        heroCard.setPadding(theme.dp(16), theme.dp(16), theme.dp(16), theme.dp(16));

        TextView title = new TextView(this);
        title.setText(running ? "onionRouter активен • Работа без VPN" : "onionRouter готов к запуску");
        title.setTextColor(theme.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heroCard.addView(title);

        mtpStatusView = new TextView(this);
        mtpStatusView.setTextColor(running ? 0xFF10B981 : theme.textSecondary);
        mtpStatusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        mtpStatusView.setPadding(0, theme.dp(4), 0, theme.dp(12));
        if (running && active != null) {
            mtpStatusView.setText("127.0.0.1:" + mtp.getLocalPort() + " -> " + active.host + ":" + active.port
                    + "\nМаскировка SNI: " + active.domain);
        } else {
            mtpStatusView.setText("Локальный Fake-TLS мост 127.0.0.1:" + config.getMtpLocalPort()
                    + " • криптопроверка HMAC-SHA256 и обход DPI в 1 тап");
        }
        heroCard.addView(mtpStatusView);

        // 4 live telemetry metric tiles
        LinearLayout metricsRow = new LinearLayout(this);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mLp.bottomMargin = theme.dp(12);
        metricsRow.setLayoutParams(mLp);

        String pingStr = (running && active != null) ? (active.pingMs + " мс") : "—";
        String poolStr = String.valueOf(mtp.getPoolSize());
        String connStr = String.valueOf(mtp.getActiveConnections());
        String kbStr = String.format(java.util.Locale.US, "%.1f КБ", mtp.getTotalBytes() / 1024.0);

        metricsRow.addView(makeMetricTile(pingStr, "Пинг", true));
        metricsRow.addView(hGap(6));
        metricsRow.addView(makeMetricTile(poolStr, "Узлы", false));
        metricsRow.addView(hGap(6));
        metricsRow.addView(makeMetricTile(connStr, "Потоки", false));
        metricsRow.addView(hGap(6));
        metricsRow.addView(makeMetricTile(kbStr, "Трафик", false));
        heroCard.addView(metricsRow);

        // Primary On / Off / Restart control bar
        LinearLayout powerRow = new LinearLayout(this);
        powerRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView onBtn = makePillBtn(running ? "Вкл • Активен" : "Вкл", !running);
        if (running) {
            onBtn.setTextColor(0xFF34D399);
        }
        onBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        onBtn.setOnClickListener(v -> {
            if (mtp.isRunning()) return;
            if (mtpPortInput != null) {
                try { config.setMtpLocalPort(Integer.parseInt(mtpPortInput.getText().toString().trim())); } catch (Throwable ignored) {}
            }
            showRouterSpinner("Запуск onionRouter и HMAC-проверка узлов...");
            mtp.startAsync(this, (ok, msg) -> {
                if (isFinishing()) return;
                hideRouterSpinner(msg, ok);
                refreshMtpUiState();
                OnionTheme.showTelegramToast(rootOverlay, theme, msg);
            });
        });

        TextView offBtn = makePillBtn("Выкл", false);
        offBtn.setAlpha(running ? 1f : 0.5f);
        offBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f));
        offBtn.setOnClickListener(v -> {
            if (!mtp.isRunning()) return;
            mtp.stop(this);
            refreshMtpUiState();
            OnionTheme.showTelegramToast(rootOverlay, theme, "onionRouter выключен");
        });

        TextView restartBtn = makePillBtn("Перезапуск", false);
        restartBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f));
        restartBtn.setOnClickListener(v -> {
            if (mtpPortInput != null) {
                try { config.setMtpLocalPort(Integer.parseInt(mtpPortInput.getText().toString().trim())); } catch (Throwable ignored) {}
            }
            showRouterSpinner("Перезапуск onionRouter и обновление узлов...");
            mtp.restartAsync(this, (ok, msg) -> {
                if (isFinishing()) return;
                hideRouterSpinner(msg, ok);
                refreshMtpUiState();
                OnionTheme.showTelegramToast(rootOverlay, theme, msg);
            });
        });

        powerRow.addView(onBtn);
        powerRow.addView(hGap(6));
        powerRow.addView(offBtn);
        powerRow.addView(hGap(6));
        powerRow.addView(restartBtn);
        heroCard.addView(powerRow);

        // Real Ping Check + Switch Node row
        LinearLayout actRow = new LinearLayout(this);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ar1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ar1Lp.topMargin = theme.dp(8);
        actRow.setLayoutParams(ar1Lp);

        mtpToggleBtn = makePillBtn("Проверить пинг", true);
        mtpToggleBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.25f));
        mtpToggleBtn.setOnClickListener(v -> {
            showRouterSpinner("Реальная проверка пинга (3x TCP + Fake-TLS HMAC)...");
            mtp.realPingCheckAsync(this, res -> {
                if (isFinishing()) return;
                lastPingSummary = res.summary;
                lastPingOk = res.ok;
                hideRouterSpinner(res.summary, res.ok);
                refreshMtpUiState();
                OnionTheme.showTelegramToast(rootOverlay, theme,
                        res.ok ? ("Пинг: " + res.tlsMs + " мс (" + res.verdict + ")") : res.verdict);
            });
        });

        mtpSwitchNodeBtn = makePillBtn("Сменить узел", false);
        mtpSwitchNodeBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mtpSwitchNodeBtn.setOnClickListener(v -> {
            showRouterSpinner("Переключение на следующий проверенный узел...");
            mtp.switchNodeAsync(this, (ok, msg) -> {
                if (isFinishing()) return;
                hideRouterSpinner(msg, ok);
                refreshMtpUiState();
                OnionTheme.showTelegramToast(rootOverlay, theme, msg);
            });
        });

        actRow.addView(mtpToggleBtn);
        actRow.addView(hGap(8));
        actRow.addView(mtpSwitchNodeBtn);
        heroCard.addView(actRow);

        LinearLayout actRow2 = new LinearLayout(this);
        actRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ar2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ar2Lp.topMargin = theme.dp(8);
        actRow2.setLayoutParams(ar2Lp);

        TextView rescanBtn = makePillBtn("Обновить пул", false);
        rescanBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        rescanBtn.setOnClickListener(v -> {
            showRouterSpinner("Сканирование CDN-зеркал и HMAC-проверка...");
            mtp.rescanPoolAsync(this, (ok, msg) -> {
                if (isFinishing()) return;
                hideRouterSpinner(msg, ok);
                refreshMtpUiState();
                OnionTheme.showTelegramToast(rootOverlay, theme, msg);
            });
        });

        TextView benchBtn = makePillBtn("Тест узлов", false);
        benchBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        benchBtn.setOnClickListener(v -> {
            showRouterSpinner("Измерение задержки всех узлов пула...");
            mtp.benchmarkPoolAsync(this, (ok, msg) -> {
                if (isFinishing()) return;
                hideRouterSpinner(msg, ok);
                refreshMtpUiState();
                OnionTheme.showTelegramToast(rootOverlay, theme, msg);
            });
        });

        TextView applyTgBtn = makePillBtn("В Telegram", false);
        applyTgBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        applyTgBtn.setOnClickListener(v -> {
            OnionMtpEngine.Node n = mtp.getActiveNode();
            if (!mtp.isRunning() || n == null) {
                OnionTheme.showTelegramToast(rootOverlay, theme, "Сначала запустите onionRouter");
            } else {
                AyuBridge.applyTelegramMtpProxy(this, "127.0.0.1", mtp.getLocalPort(), n.secret);
                OnionTheme.showTelegramToast(rootOverlay, theme, "Прокси 127.0.0.1:" + mtp.getLocalPort() + " применён");
            }
        });

        actRow2.addView(rescanBtn);
        actRow2.addView(hGap(6));
        actRow2.addView(benchBtn);
        actRow2.addView(hGap(6));
        actRow2.addView(applyTgBtn);
        heroCard.addView(actRow2);

        // Live Real Ping & Spinner Feedback Box
        routerPingBox = new LinearLayout(this);
        routerPingBox.setOrientation(LinearLayout.HORIZONTAL);
        routerPingBox.setGravity(Gravity.CENTER_VERTICAL);
        routerPingBox.setBackground(theme.glassSurfaceFor(this, routerPingBox, 12));
        routerPingBox.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = theme.dp(10);
        routerPingBox.setLayoutParams(pbLp);

        routerPingSpinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        routerPingSpinner.setIndeterminate(true);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(theme.dp(18), theme.dp(18));
        spLp.rightMargin = theme.dp(10);
        routerPingSpinner.setLayoutParams(spLp);
        routerPingSpinner.setVisibility(View.GONE);
        routerPingBox.addView(routerPingSpinner);

        routerPingText = new TextView(this);
        routerPingText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        routerPingText.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (!lastPingSummary.isEmpty()) {
            routerPingText.setText(lastPingSummary);
            routerPingText.setTextColor(lastPingOk ? 0xFF34D399 : 0xFFF87171);
            routerPingBox.setVisibility(View.VISIBLE);
        } else {
            routerPingBox.setVisibility(View.GONE);
        }
        routerPingBox.addView(routerPingText);
        heroCard.addView(routerPingBox);

        subContainer.addView(heroCard);

        // 2. LIVE VERIFIED FAKE-TLS RELAY POOL PICKER
        List<OnionMtpEngine.Node> pool = mtp.getVerifiedPoolSnapshot();
        subContainer.addView(theme.createSectionLabel(this, "Пул проверенных узлов (" + pool.size() + ")"));
        LinearLayout poolCard = theme.createCard(this);
        if (pool.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText("Нажмите «Запустить onionRouter» или «Обновить пул узлов», чтобы загрузить и проверить живые Fake-TLS релеи.");
            emptyTv.setTextColor(theme.textSecondary);
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            emptyTv.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));
            poolCard.addView(emptyTv);
        } else {
            int maxShow = Math.min(pool.size(), 8);
            int curIdx = mtp.getPoolIndex();
            for (int i = 0; i < maxShow; i++) {
                final int idx = i;
                final OnionMtpEngine.Node n = pool.get(i);
                final boolean isSel = running && idx == curIdx;

                LinearLayout nr = new LinearLayout(this);
                nr.setOrientation(LinearLayout.HORIZONTAL);
                nr.setGravity(Gravity.CENTER_VERTICAL);
                nr.setPadding(theme.dp(16), theme.dp(12), theme.dp(16), theme.dp(12));
                nr.setOnClickListener(v -> {
                    mtp.selectNodeAsync(this, idx, (ok, msg) -> {
                        if (isFinishing()) return;
                        refreshMtpUiState();
                        OnionTheme.showTelegramToast(rootOverlay, theme, msg);
                    });
                });

                View dot = new View(this);
                GradientDrawable dBg = new GradientDrawable();
                dBg.setShape(GradientDrawable.OVAL);
                dBg.setColor(isSel ? 0xFF10B981 : (n.pingMs < 260 ? 0xFF3B82F6 : 0xFF8A8A8E));
                dot.setBackground(dBg);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(theme.dp(8), theme.dp(8));
                dlp.rightMargin = theme.dp(12);
                nr.addView(dot, dlp);

                LinearLayout nCol = new LinearLayout(this);
                nCol.setOrientation(LinearLayout.VERTICAL);
                nCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView nh = new TextView(this);
                nh.setText(n.host + ":" + n.port);
                nh.setTextColor(theme.textPrimary);
                nh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                nh.setTypeface(isSel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                nCol.addView(nh);

                TextView ns = new TextView(this);
                ns.setText("SNI: " + n.domain + (isSel ? " • активен" : ""));
                ns.setTextColor(isSel ? 0xFF10B981 : theme.textSecondary);
                ns.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                nCol.addView(ns);
                nr.addView(nCol);

                TextView np = new TextView(this);
                np.setText(n.pingMs + " мс");
                np.setTextColor(isSel ? 0xFF10B981 : theme.textSecondary);
                np.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                np.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                nr.addView(np);

                poolCard.addView(nr);
                if (i < maxShow - 1) {
                    poolCard.addView(theme.createRowDivider(this, 36, 16));
                }
            }
        }
        subContainer.addView(poolCard);

        // 3. ROUTING PROFILE & DPI FRAGMENTATION PROFILE
        subContainer.addView(theme.createSectionLabel(this, "Профиль маршрутизации"));
        LinearLayout profCard = theme.createCard(this);
        profCard.setPadding(theme.dp(10), theme.dp(10), theme.dp(10), theme.dp(10));
        LinearLayout profRow = new LinearLayout(this);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        String curProf = config.getRouterProfile();
        String[][] profs = {
                {"auto", "Авто"},
                {"faketls", "Fake-TLS"},
                {"tor", "Tor"},
                {"direct", "Прямой"},
        };
        for (int i = 0; i < profs.length; i++) {
            final String key = profs[i][0];
            final String lbl = profs[i][1];
            TextView b = makePillBtn(lbl, key.equals(curProf));
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = theme.dp(6);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                config.setRouterProfile(key);
                if ("faketls".equals(key)) {
                    config.setMtpAutoStart(true);
                    if (!mtp.isRunning()) mtp.startAsync(this, (ok, msg) -> { if (!isFinishing()) refreshMtpUiState(); });
                } else if ("direct".equals(key) && mtp.isRunning()) {
                    mtp.stop(this);
                }
                openRoute(ROUTE_ROUTER, false);
                OnionTheme.showTelegramToast(rootOverlay, theme, "Профиль onionRouter: " + lbl);
            });
            profRow.addView(b);
        }
        profCard.addView(profRow);
        subContainer.addView(profCard);

        subContainer.addView(theme.createSectionLabel(this, "Профиль фрагментации DPI (ClientHello)"));
        LinearLayout dpiCard = theme.createCard(this);
        dpiCard.setPadding(theme.dp(10), theme.dp(10), theme.dp(10), theme.dp(10));
        LinearLayout dpiRow = new LinearLayout(this);
        dpiRow.setOrientation(LinearLayout.HORIZONTAL);
        String curDpi = config.getRouterDpiMode();
        String[][] dpiModes = {
                {"standard", "Стандарт (5+11)"},
                {"aggressive", "Агрессив. (5+3+6)"},
                {"off", "Выкл"},
        };
        for (int i = 0; i < dpiModes.length; i++) {
            final String key = dpiModes[i][0];
            final String lbl = dpiModes[i][1];
            TextView b = makePillBtn(lbl, key.equals(curDpi));
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = theme.dp(6);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                config.setRouterDpiMode(key);
                config.setDpiBypassEnabled(!"off".equals(key));
                mtp.syncConfig(this);
                openRoute(ROUTE_ROUTER, false);
                OnionTheme.showTelegramToast(rootOverlay, theme, "DPI-фрагментация: " + lbl);
            });
            dpiRow.addView(b);
        }
        dpiCard.addView(dpiRow);
        subContainer.addView(dpiCard);

        // 4. ADVANCED ANTI-DPI, CRYPTO & ROUTER SWITCHES (10 real toggles!)
        subContainer.addView(theme.createSectionLabel(this, "Тонкая настройка маршрутизатора"));
        LinearLayout swCard = theme.createCard(this);
        addToggleRow(swCard, "Автозапуск onionRouter при старте",
                "Автоматически поднимать локальный 127.0.0.1:" + config.getMtpLocalPort() + " при запуске onionGram",
                config.isMtpAutoStart(), false, val -> {
                    config.setMtpAutoStart(val);
                    mtp.syncConfig(this);
                });
        addToggleRow(swCard, "Фрагментация TLS ClientHello",
                "Разбивает первый пакет на микросегменты для обхода ТСПУ DPI",
                config.isDpiBypassEnabled(), false, val -> {
                    config.setDpiBypassEnabled(val);
                    mtp.syncConfig(this);
                });
        addToggleRow(swCard, "Криптопроверка узлов HMAC-SHA256",
                "Отсеивает невалидные и поддельные релеи по Fake-TLS ServerHello",
                config.isRouterStrictHmac(), false, val -> {
                    config.setRouterStrictHmac(val);
                    mtp.syncConfig(this);
                });
        addToggleRow(swCard, "Умный авто-откат (Auto-Failover)",
                "Мгновенно переключает поток на резервный узел при обрыве связи",
                config.isRouterAutoFailover(), false, val -> {
                    config.setRouterAutoFailover(val);
                    mtp.syncConfig(this);
                });
        addToggleRow(swCard, "Ускорение TCP_NODELAY",
                "Отключает алгоритм Нейгла для минимальной задержки сообщений",
                config.isRouterTcpNoDelay(), false, val -> {
                    config.setRouterTcpNoDelay(val);
                    mtp.syncConfig(this);
                });
        addToggleRow(swCard, "Приоритет порта 443 (HTTPS)",
                "Предпочитать релеи на стандартном порту 443 для строгих сетей",
                config.isRouterPrefer443(), false, val -> {
                    config.setRouterPrefer443(val);
                    mtp.syncConfig(this);
                });
        addToggleRow(swCard, "Авто-ротация узла каждые 30 мин",
                "Регулярная смена выходного Fake-TLS релея для приватности",
                config.isRouterAutoRotate(), false, val -> {
                    config.setRouterAutoRotate(val);
                    mtp.syncConfig(this);
                });
        addToggleRow(swCard, "Резервный MTProto-прокси",
                "Автоматически подбирать альтернативный релей при недоступности",
                config.isMtprotoFallbackEnabled(), false, val -> config.setMtprotoFallbackEnabled(val));
        addToggleRow(swCard, "Перехват .onion через Tor SOCKS5",
                "Отправлять домены .onion через локальный Tor, а обычный трафик напрямую",
                config.isTorRoutingEnabled(), false, val -> config.setTorRoutingEnabled(val));
        addToggleRow(swCard, "Стелс-режим встроенного Tor-браузера",
                "Отключать JavaScript, cookies и трекеры внутри .onion-страниц",
                config.isTorStealthBrowser(), true, val -> config.setTorStealthBrowser(val));
        subContainer.addView(swCard);

        // 5. LOCAL PORT & CUSTOM tg://proxy IMPORTER
        subContainer.addView(theme.createSectionLabel(this, "Порт моста и свой узел (tg://proxy)"));
        LinearLayout portCard = theme.createCard(this);
        portCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(16));

        mtpPortInput = addLabeledInput(portCard, "Локальный порт onionRouter (127.0.0.1)",
                String.valueOf(config.getMtpLocalPort()), InputType.TYPE_CLASS_NUMBER);

        routerCustomLinkInput = addLabeledInput(portCard, "Импорт своего прокси (tg://proxy или https://t.me/proxy)",
                config.getRouterCustomLink(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);

        LinearLayout impRow = new LinearLayout(this);
        impRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams irLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        irLp.topMargin = theme.dp(12);
        impRow.setLayoutParams(irLp);

        TextView impBtn = makePillBtn("Добавить и подключить", true);
        impBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f));
        impBtn.setOnClickListener(v -> {
            String link = routerCustomLinkInput.getText().toString().trim();
            OnionTheme.showTelegramToast(rootOverlay, theme, "Проверка пользовательского узла...");
            mtp.importCustomProxyAsync(this, link, (ok, msg) -> {
                if (isFinishing()) return;
                refreshMtpUiState();
                OnionTheme.showTelegramToast(rootOverlay, theme, msg);
            });
        });

        TextView copyBtn = makePillBtn("Копия tg://proxy", false);
        copyBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f));
        copyBtn.setOnClickListener(v -> {
            String link = mtp.getTgProxyLink();
            if (link.isEmpty()) {
                OnionTheme.showTelegramToast(rootOverlay, theme, "Сначала запустите onionRouter");
            } else {
                copyToClipboard(link, "Ссылка onionRouter скопирована");
            }
        });

        impRow.addView(impBtn);
        impRow.addView(hGap(8));
        impRow.addView(copyBtn);
        portCard.addView(impRow);
        subContainer.addView(portCard);

        // 6. TOR SOCKS5 & ONION BROWSER
        subContainer.addView(theme.createSectionLabel(this, "Шлюз Tor SOCKS5 и .onion-браузер"));
        LinearLayout torCard = theme.createCard(this);
        torCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(16));

        torHostInput = addLabeledInput(torCard, "SOCKS5 Прокси хост", config.getTorProxyHost(), InputType.TYPE_CLASS_TEXT);
        torPortInput = addLabeledInput(torCard, "SOCKS5 Прокси порт (9050 / 9150)", String.valueOf(config.getTorProxyPort()), InputType.TYPE_CLASS_NUMBER);

        torStatusBox = new TextView(this);
        torStatusBox.setTextColor(theme.textSecondary);
        torStatusBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        torStatusBox.setBackground(theme.glassSurfaceFor(this, torStatusBox, 14));
        torStatusBox.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        torStatusBox.setText("Ожидание проверки Tor SOCKS5...");
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tsLp.topMargin = theme.dp(10);
        tsLp.bottomMargin = theme.dp(12);
        torStatusBox.setLayoutParams(tsLp);
        torCard.addView(torStatusBox);

        LinearLayout torBtns = new LinearLayout(this);
        torBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView tChk = makePillBtn("Проверить Tor", false);
        tChk.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tChk.setOnClickListener(v -> checkTorConnection());

        TextView tOpen = makePillBtn("Открыть Tor-браузер", false);
        tOpen.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tOpen.setOnClickListener(v -> {
            saveTorFields();
            startActivity(new Intent(this, OnionBrowserActivity.class));
        });
        torBtns.addView(tChk);
        torBtns.addView(hGap(8));
        torBtns.addView(tOpen);
        torCard.addView(torBtns);
        subContainer.addView(torCard);

        // 7. LIVE ROUTER EVENT CONSOLE
        subContainer.addView(theme.createSectionLabel(this, "Журнал событий onionRouter"));
        LinearLayout logCard = theme.createCard(this);
        logCard.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));

        routerLogBox = new TextView(this);
        routerLogBox.setText(mtp.getLogsText());
        routerLogBox.setTextColor(theme.textSecondary);
        routerLogBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        routerLogBox.setTypeface(Typeface.MONOSPACE);
        routerLogBox.setTextIsSelectable(true);
        routerLogBox.setBackground(theme.glassSurfaceFor(this, routerLogBox, 12));
        routerLogBox.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        routerLogBox.setMinLines(4);
        logCard.addView(routerLogBox);

        LinearLayout logBtns = new LinearLayout(this);
        logBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lbLp.topMargin = theme.dp(10);
        logBtns.setLayoutParams(lbLp);

        TextView refLog = makePillBtn("Обновить", false);
        refLog.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        refLog.setOnClickListener(v -> {
            if (routerLogBox != null) routerLogBox.setText(mtp.getLogsText());
            refreshMtpUiState();
        });

        TextView diagBtn = makePillBtn("Диагностика", false);
        diagBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f));
        diagBtn.setOnClickListener(v -> copyToClipboard(mtp.getDiagnosticsReport(), "Диагностика onionRouter скопирована"));

        TextView clrLog = makePillBtn("Очистить", false);
        clrLog.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        clrLog.setOnClickListener(v -> {
            mtp.clearLogs();
            if (routerLogBox != null) routerLogBox.setText(mtp.getLogsText());
        });

        logBtns.addView(refLog);
        logBtns.addView(hGap(6));
        logBtns.addView(diagBtn);
        logBtns.addView(hGap(6));
        logBtns.addView(clrLog);
        logCard.addView(logBtns);
        subContainer.addView(logCard);
    }

    private void showRouterSpinner(String msg) {
        if (routerPingBox != null) routerPingBox.setVisibility(View.VISIBLE);
        if (routerPingSpinner != null) routerPingSpinner.setVisibility(View.VISIBLE);
        if (routerPingText != null) {
            routerPingText.setText(msg);
            routerPingText.setTextColor(theme.textPrimary);
        }
    }

    private void hideRouterSpinner(String msg, boolean ok) {
        if (routerPingSpinner != null) routerPingSpinner.setVisibility(View.GONE);
        if (routerPingText != null && msg != null && !msg.isEmpty()) {
            routerPingText.setText(msg);
            routerPingText.setTextColor(ok ? 0xFF34D399 : 0xFFF87171);
            if (routerPingBox != null) routerPingBox.setVisibility(View.VISIBLE);
        }
    }

    private LinearLayout makeMetricTile(String val, String label, boolean accentColor) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(theme.dp(6), theme.dp(10), theme.dp(6), theme.dp(10));
        box.setBackground(theme.glassSurfaceFor(this, box, 14));
        box.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView vTv = new TextView(this);
        vTv.setText(val);
        vTv.setTextColor(accentColor ? 0xFF10B981 : theme.textPrimary);
        vTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        vTv.setTypeface(Typeface.DEFAULT_BOLD);
        vTv.setGravity(Gravity.CENTER);
        box.addView(vTv);

        TextView lTv = new TextView(this);
        lTv.setText(label);
        lTv.setTextColor(theme.textSecondary);
        lTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        lTv.setGravity(Gravity.CENTER);
        lTv.setPadding(0, theme.dp(2), 0, 0);
        box.addView(lTv);
        return box;
    }

    private View hGap(int dpVal) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(dpVal), 1));
        return v;
    }

    private void renderAntiblockSubscreen() {
        subContainer.addView(theme.createSectionLabel(this, "Обход ограничений контента"));
        LinearLayout card = theme.createCard(this);
        addToggleRow(card, "Скачивание из защищённых каналов",
                "Показывать кнопки сохранения для запрещённого к пересылке контента",
                config.isForceDownloadEnabled(), false, val -> config.setForceDownloadEnabled(val));
        addToggleRow(card, "Убрать рекламу в каналах",
                "Скрывать рекламные посты Telegram (Sponsored Messages)",
                config.isDisableAdsEnabled(), false, val -> config.setDisableAdsEnabled(val));
        addToggleRow(card, "Обход DPI-фильтрации",
                "Фрагментация TLS-пакетов в onionRouter при нестабильном соединении",
                config.isDpiBypassEnabled(), false, val -> config.setDpiBypassEnabled(val));
        addToggleRow(card, "Резервный MTProto-прокси",
                "Автоматическое переключение между живыми Fake-TLS узлами",
                config.isMtprotoFallbackEnabled(), true, val -> config.setMtprotoFallbackEnabled(val));
        subContainer.addView(card);

        LinearLayout goRouter = theme.createCard(this);
        goRouter.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));
        TextView hint = new TextView(this);
        hint.setText("Полное управление Fake-TLS узлами, DPI-профилями, Tor и своим прокси находится во вкладке onionRouter.");
        hint.setTextColor(theme.textSecondary);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        hint.setPadding(0, 0, 0, theme.dp(12));
        goRouter.addView(hint);

        TextView openBtn = makePillBtn("Открыть onionRouter", true);
        openBtn.setOnClickListener(v -> openRoute(ROUTE_ROUTER, true));
        goRouter.addView(openBtn);
        subContainer.addView(goRouter);
    }

    private void refreshMtpUiState() {
        if (ROUTE_MAIN.equals(currentRoute) && mainScroll != null) {
            mainScroll.removeAllViews();
            mainContent = buildMainScreen();
            mainScroll.addView(mainContent);
            theme.applySystemBars(this, rootOverlay, headerBar, mainContent, subContainer);
        } else if (ROUTE_ROUTER.equals(currentRoute)) {
            openRoute(ROUTE_ROUTER, false);
        } else if (ROUTE_ANTIBLOCK.equals(currentRoute)) {
            openRoute(ROUTE_ANTIBLOCK, false);
        }
    }

    private interface IntFmt { String fmt(int p); }
    private interface IntApply { void apply(int p); }

    private void addLgSlider(LinearLayout parent, String title, int initial, int max, IntFmt fmt, IntApply onApply) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setPadding(0, theme.dp(6), 0, 0);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(theme.textSecondary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView valTv = new TextView(this);
        valTv.setText(fmt.fmt(initial));
        valTv.setTextColor(theme.textPrimary);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        valTv.setTypeface(Typeface.DEFAULT_BOLD);

        head.addView(t);
        head.addView(valTv);
        parent.addView(head);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgress(Math.max(0, Math.min(max, initial)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                valTv.setText(fmt.fmt(p));
                onApply.apply(p);
                if (lgSandboxView != null) lgSandboxView.refreshNow();
                if (theme != null) theme.invalidateGlassCards();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        parent.addView(sb);
    }

    private void applyLgPreset(float refr, float blur, float chroma, float edge, float spec, float fresnel, int zR, int mode, String name) {
        config.setLiquidGlass(true);
        config.setLgRefraction(refr);
        config.setLgBlur(blur);
        config.setLgChroma(chroma);
        config.setLgEdgeHighlight(edge);
        config.setLgSpecular(spec);
        config.setLgFresnel(fresnel);
        config.setLgZRadius(zR);
        config.setLgBevelMode(mode);
        AyuBridge.applyTelegramLiquidGlass(this, true);
        buildWholeUi();
        OnionTheme.showTelegramToast(rootOverlay, theme, "Пресет Liquid Glass «" + name + "» применён");
    }

    private void renderPrivacySubscreen() {
        subContainer.addView(theme.createSectionLabel(this, "Анонимность и защита данных"));
        LinearLayout card = theme.createCard(this);
        addToggleRow(card, "Режим Призрака (Ghost Mode)",
                "Не отправлять статус прочтения сообщений, историй и «В сети»",
                config.isGhostModeEnabled(), false, val -> config.setGhostModeEnabled(val));
        addToggleRow(card, "Скрыть набор текста",
                "Отключить индикаторы «печатает...» и «записывает голос»",
                config.isHideTypingEnabled(), false, val -> config.setHideTypingEnabled(val));
        addToggleRow(card, "Сохранять удалённые сообщения",
                "Оставлять удалённые собеседником сообщения в локальной базе",
                config.isAntiDeleteEnabled(), false, val -> config.setAntiDeleteEnabled(val));
        addToggleRow(card, "Сохранять историю правок",
                "Записывать все предыдущие версии отредактированных сообщений",
                config.isAntiEditEnabled(), false, val -> config.setAntiEditEnabled(val));
        addToggleRow(card, "Сохранять View-Once медиа",
                "Предотвращать самоуничтожение одноразовых фото и видео",
                config.isSaveViewOnceEnabled(), false, val -> config.setSaveViewOnceEnabled(val));
        addToggleRow(card, "Скрыть уведомление о скриншоте",
                "Не отправлять собеседнику сигнал о снимке экрана в секретных чатах",
                config.isHideScreenshotEnabled(), false, val -> config.setHideScreenshotEnabled(val));
        addToggleRow(card, "Очищать EXIF-метаданные",
                "Встроенный очиститель EXIF доступен в разделе «Инструменты защиты»",
                config.isStripExifEnabled(), true, val -> config.setStripExifEnabled(val));
        subContainer.addView(card);
    }

    private void addToggleRow(
            LinearLayout card,
            String label,
            String desc,
            boolean initialValue,
            boolean isLast,
            OnToggleChanged listener
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(theme.dp(18), theme.dp(14), theme.dp(18), theme.dp(14));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        textCol.setPadding(0, 0, theme.dp(14), 0);

        TextView t1 = new TextView(this);
        t1.setText(label);
        t1.setTextColor(theme.textPrimary);
        t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        textCol.addView(t1);

        if (desc != null && !desc.isEmpty()) {
            TextView t2 = new TextView(this);
            t2.setText(desc);
            t2.setTextColor(theme.textSecondary);
            t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            t2.setPadding(0, theme.dp(3), 0, 0);
            textCol.addView(t2);
        }

        OnionTheme.TgSwitch sw = new OnionTheme.TgSwitch(this, initialValue, theme.accent, theme.switchOff);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        card.setClipChildren(false);
        row.addView(textCol);
        row.addView(sw);

        Runnable doToggle = () -> {
            boolean next = !sw.isChecked();
            sw.setChecked(next);
            listener.onChanged(next);
        };
        sw.setOnUserToggle(doToggle);
        row.setOnClickListener(v -> doToggle.run());

        card.addView(row);
        if (!isLast) {
            card.addView(theme.createRowDivider(this, 18, 18));
        }
    }

    private interface OnToggleChanged {
        void onChanged(boolean value);
    }

    private EditText addLabeledInput(LinearLayout parent, String label, String value, int inputType) {
        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(theme.textSecondary);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        lbl.setPadding(0, theme.dp(6), 0, theme.dp(4));
        parent.addView(lbl);

        EditText et = new EditText(this);
        et.setText(value);
        et.setTextColor(theme.textPrimary);
        et.setHintTextColor(theme.textSecondary);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        et.setSingleLine(true);
        et.setInputType(inputType);
        et.setBackground(theme.glassSurfaceFor(this, et, 14));
        et.setPadding(theme.dp(14), theme.dp(12), theme.dp(14), theme.dp(12));
        parent.addView(et);
        return et;
    }

    private TextView makePillBtn(String text, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(theme.dp(14), theme.dp(12), theme.dp(14), theme.dp(12));
        if (primary) {
            tv.setTextColor(theme.contrastTextFor(theme.accent));
            tv.setBackground(theme.pillDrawable(theme.accent, 14));
        } else {
            tv.setTextColor(theme.textPrimary);
            tv.setBackground(theme.glassSurfaceFor(this, tv, 14));
        }
        return tv;
    }

    private void copyToClipboard(String text, String toastMsg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("onionGram", text));
            OnionTheme.showTelegramToast(rootOverlay, theme, toastMsg);
        }
    }

    private void handleBack() {
        String launchedRoute = getIntent() != null ? getIntent().getStringExtra("route") : null;
        if (launchedRoute != null && !launchedRoute.isEmpty() && launchedRoute.equals(currentRoute)) {
            if (ROUTE_TOR.equals(currentRoute)) saveTorFields();
            if (ROUTE_FUNSTAT.equals(currentRoute) && funstatTokenInput != null) {
                config.setFunstatToken(funstatTokenInput.getText().toString().trim());
            }
            finish();
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            return;
        }
        if (!ROUTE_MAIN.equals(currentRoute)) {
            if (ROUTE_TOR.equals(currentRoute)) saveTorFields();
            if (ROUTE_FUNSTAT.equals(currentRoute) && funstatTokenInput != null) {
                config.setFunstatToken(funstatTokenInput.getText().toString().trim());
            }
            currentRoute = ROUTE_MAIN;
            headerTitle.setText("Настройки onionGram");
            subScroll.setVisibility(View.GONE);
            mainScroll.setVisibility(View.VISIBLE);
            mainScroll.setAlpha(0f);
            mainScroll.setTranslationX(-theme.dp(32));
            mainScroll.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(190)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f))
                    .start();
        } else {
            finish();
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }
    }

    private interface IntCallback {
        void onColor(int color);
    }

    private void show3dShowcasePicker() {
        final String[] names = new String[]{
                "Swifft (оригинальный аккаунт)",
                "Spark (проект Spark)",
                "Support (поддержка onionGram)",
                "Nova (премиум-поддержка)",
                "Снежинка (бесплатный)",
                "Звезда (бесплатный)",
                "Кристалл (бесплатный)",
                "Молния (бесплатный)",
                "Луна (бесплатный)",
                "Искра (бесплатный)"
        };
        final String[] types = new String[]{
                "swifft", "spark", "support", "nova",
                "free_snow", "free_star", "free_crystal", "free_bolt", "free_moon", "free_flame"
        };
        new android.app.AlertDialog.Builder(this)
                .setTitle("3D-витрина всех моделей (360°)")
                .setItems(names, (d, which) -> {
                    int num = which < 4 ? 1 : (1000 + which * 111);
                    com.oniongram.badges.OnionBadgeManager.showBadgeBottomSheet(this, types[which], names[which], num);
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showHexColorDialog(String title, int currentColor, final IntCallback cb) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("#FF3B5C");
        if (currentColor != 0) {
            input.setText(String.format(java.util.Locale.US, "#%06X", currentColor & 0xFFFFFF));
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Применить", (d, w) -> {
                    String raw = input.getText().toString().trim();
                    if (!raw.startsWith("#")) raw = "#" + raw;
                    try {
                        int parsed = Color.parseColor(raw);
                        if (cb != null) cb.onColor(parsed | 0xFF000000);
                    } catch (Throwable ignored) {
                        OnionTheme.showTelegramToast(rootOverlay, theme, "Неверный HEX-формат (пример: #FF3B5C)");
                    }
                })
                .setNeutralButton("Сбросить", (d, w) -> {
                    if (cb != null) cb.onColor(0);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }
}
