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
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import com.oniongram.AppThemeBridge;
import com.oniongram.AyuBridge;
import com.oniongram.OnionConfig;
import com.oniongram.browser.OnionBrowserActivity;
import com.oniongram.browser.TorSocks5Client;
import com.oniongram.host.OnionHostEngine;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = OnionConfig.getInstance(this);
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
        }
    }

    private void buildWholeUi() {
        theme = OnionTheme.from(this);

        rootOverlay = new FrameLayout(this);
        rootOverlay.setBackgroundColor(theme.spark ? 0xFF000000 : theme.bg);
        theme.attachVisualBackdrop(rootOverlay);

        rootColumn = new LinearLayout(this);
        rootColumn.setOrientation(LinearLayout.VERTICAL);

        // Sticky Top Header (gets exact statusBar + displayCutout top padding via applySystemBars)
        headerBar = new LinearLayout(this);
        headerBar.setOrientation(LinearLayout.HORIZONTAL);
        headerBar.setGravity(Gravity.CENTER_VERTICAL);
        headerBar.setBackgroundColor(theme.spark ? theme.headerBg : theme.bg);
        headerBar.setPadding(theme.dp(16), theme.dp(8), theme.dp(16), theme.dp(8));

        headerBar.addView(theme.createCircleBackButton(this, this::handleBack));

        headerTitle = new TextView(this);
        headerTitle.setText("");
        headerTitle.setTextColor(theme.textPrimary);
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        headerTitle.setTypeface(Typeface.DEFAULT_BOLD);
        headerTitle.setGravity(Gravity.CENTER);
        headerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        headerBar.addView(headerTitle);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(42), theme.dp(42)));
        headerBar.addView(spacer);
        rootColumn.addView(headerBar);

        // Main Screen Scroll
        mainScroll = new ScrollView(this);
        mainScroll.setFillViewport(true);
        mainContent = buildMainScreen();
        mainScroll.addView(mainContent);
        rootColumn.addView(mainScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Subscreen Scroll
        subScroll = new ScrollView(this);
        subScroll.setFillViewport(true);
        subScroll.setVisibility(View.GONE);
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

        // Centered Animated Logo (same 60/120fps OnionIntroView with new textured squircle!)
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        hero.setPadding(0, 0, 0, theme.dp(18));

        OnionIntroView logo = new OnionIntroView(this);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(theme.dp(190), theme.dp(156));
        logoLp.bottomMargin = theme.dp(4);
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
            }
        });
        hero.addView(logo);

        TextView appName = new TextView(this);
        appName.setText("OnionGram");
        appName.setTextColor(theme.textPrimary);
        appName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f);
        appName.setTypeface(Typeface.DEFAULT_BOLD);
        appName.setGravity(Gravity.CENTER);
        hero.addView(appName);

        TextView ver = new TextView(this);
        ver.setText(OnionConfig.VERSION_LABEL);
        ver.setTextColor(theme.textSecondary);
        ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, theme.dp(2), 0, 0);
        hero.addView(ver);
        main.addView(hero);

        // SECTION: Категории (компактные блоки в стиле exteraGram)
        main.addView(theme.createSectionLabel(this, "Категории"));
        LinearLayout catCard = theme.createCard(this);

        addCategoryRow(catCard, OnionTheme.ICON_PALETTE, "Кастомизация",
                config.isWinterTheme() ? "Winter" : (config.isSparkTheme() ? "Spark" : null), false,
                () -> openRoute(ROUTE_CUSTOMIZATION, true));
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
        main.addView(theme.createSectionLabel(this, "Ссылки OnionGram"));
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
        row.setPadding(theme.dp(15), theme.dp(12), theme.dp(15), theme.dp(12));
        row.setOnClickListener(v -> {
            v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(70)
                    .withEndAction(() -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                        onClick.run();
                    }).start();
        });

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new OnionTheme.CategoryIconDrawable(iconType, theme.textSecondary, theme.density));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(theme.dp(21), theme.dp(21));
        ilp.rightMargin = theme.dp(16);
        row.addView(icon, ilp);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(theme.textPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tv);

        if (rightBadge != null && !rightBadge.isEmpty()) {
            TextView badge = new TextView(this);
            badge.setText(rightBadge);
            badge.setTextColor("Активен".equals(rightBadge) ? 0xFF10B981 : theme.textSecondary);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            row.addView(badge);
        }

        card.addView(row);
        if (!isLast) {
            card.addView(theme.createRowDivider(this, 52));
        }
    }

    private void openRoute(String route, boolean animate) {
        currentRoute = route;
        subContainer.removeAllViews();

        switch (route) {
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
            subScroll.setTranslationX(theme.dp(24));
            subScroll.animate().alpha(1f).translationX(0f).setDuration(220).start();
            animateChildrenCascade(subContainer);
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
        sender.setText("OnionGram Channel");
        sender.setTextColor(theme.accent);
        sender.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        sender.setTypeface(Typeface.DEFAULT_BOLD);
        msgBubble.addView(sender);

        previewMsgText = new TextView(this);
        previewMsgText.setText("Тема, акцент, шрифт и скругление применяются ко всем чатам и меню OnionGram.");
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
                previewCardBox.setBackground(theme.cardDrawable());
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
                "Убрать иконку премиум-статуса возле названия OnionGram",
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
                "Заголовок OnionGram по центру в стиле iOS",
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
        subContainer.addView(theme.createSectionLabel(this, "Профиль настроек OnionGram"));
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
            copyToClipboard(j.toString(2), "Конфигурация OnionGram скопирована (JSON)");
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

    private void renderAntiblockSubscreen() {
        subContainer.addView(theme.createSectionLabel(this, "Обход ограничений"));
        LinearLayout card = theme.createCard(this);
        addToggleRow(card, "Скачивание из защищённых каналов",
                "Показывать кнопки сохранения для запрещённого к пересылке контента",
                config.isForceDownloadEnabled(), false, val -> config.setForceDownloadEnabled(val));
        addToggleRow(card, "Убрать рекламу в каналах",
                "Скрывать рекламные посты Telegram (Sponsored Messages)",
                config.isDisableAdsEnabled(), false, val -> config.setDisableAdsEnabled(val));
        addToggleRow(card, "Обход DPI-фильтрации",
                "Фрагментация TLS-пакетов при нестабильном соединении",
                config.isDpiBypassEnabled(), false, val -> config.setDpiBypassEnabled(val));
        addToggleRow(card, "Резервный MTProto-прокси",
                "Автоматически переключаться на резервный узел при обрыве",
                config.isMtprotoFallbackEnabled(), true, val -> config.setMtprotoFallbackEnabled(val));
        subContainer.addView(card);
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
        row.setPadding(theme.dp(16), theme.dp(13), theme.dp(16), theme.dp(13));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        textCol.setPadding(0, 0, theme.dp(12), 0);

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
            t2.setPadding(0, theme.dp(2), 0, 0);
            textCol.addView(t2);
        }

        OnionTheme.TgSwitch sw = new OnionTheme.TgSwitch(this, initialValue, theme.accent, theme.switchOff);
        row.addView(textCol);
        row.addView(sw);

        row.setOnClickListener(v -> {
            boolean next = !sw.isChecked();
            sw.setChecked(next);
            listener.onChanged(next);
        });

        card.addView(row);
        if (!isLast) {
            card.addView(theme.createRowDivider(this, 16));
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
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        et.setSingleLine(true);
        et.setInputType(inputType);
        et.setBackground(theme.inputDrawable());
        et.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        parent.addView(et);
        return et;
    }

    private TextView makePillBtn(String text, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(theme.dp(12), theme.dp(11), theme.dp(12), theme.dp(11));
        if (primary) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setBackground(theme.pillDrawable(theme.accent, 12));
        } else {
            tv.setTextColor(theme.textPrimary);
            tv.setBackground(theme.inputDrawable());
        }
        return tv;
    }

    private void copyToClipboard(String text, String toastMsg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("OnionGram", text));
            OnionTheme.showTelegramToast(rootOverlay, theme, toastMsg);
        }
    }

    private void handleBack() {
        if (!ROUTE_MAIN.equals(currentRoute)) {
            if (ROUTE_TOR.equals(currentRoute)) saveTorFields();
            if (ROUTE_FUNSTAT.equals(currentRoute) && funstatTokenInput != null) {
                config.setFunstatToken(funstatTokenInput.getText().toString().trim());
            }
            currentRoute = ROUTE_MAIN;
            headerTitle.setText("");
            subScroll.setVisibility(View.GONE);
            mainScroll.setVisibility(View.VISIBLE);
            mainScroll.setAlpha(0f);
            mainScroll.setTranslationX(-theme.dp(24));
            mainScroll.animate().alpha(1f).translationX(0f).setDuration(200).start();
        } else {
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }
}
