package com.oniongram.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.oniongram.AyuBridge;
import com.oniongram.OnionConfig;
import com.oniongram.emergency.OnionreshClient;
import com.oniongram.host.OnionHostEngine;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * onionHost — Bot Hosting & Local Proxy screen with Liquid Glass cards & floating glass header.
 */
public class OnionHostActivity extends Activity implements OnionHostEngine.Listener {

    private static final int REQ_PICK_CODE_FILE = 9201;

    private static final String DEFAULT_PY_CODE =
            "from aiogram import Bot, Dispatcher, types\n"
                    + "import asyncio\n\n"
                    + "# Токен подставляется автоматически из onionHost\n"
                    + "# Также можно писать правила: /info = onionHost работает!\n"
                    + "async def on_start(msg: types.Message):\n"
                    + "    await msg.answer(\"Привет! Бот работает на onionHost.\")\n";

    private OnionConfig config;
    private OnionTheme theme;
    private OnionHostEngine engine;
    private FrameLayout rootOverlay;

    private boolean serverMode = false;
    private String selectedRuntime = "python";
    private TextView rtPyBtn;
    private TextView rtJsBtn;
    private LinearLayout localSection;
    private LinearLayout serverSection;
    private TextView tabLocalBtn;
    private TextView tabServerBtn;

    private EditText tokenInput;
    private EditText codeEditor;
    private TextView startStopBotBtn;
    private TextView botStatusBadge;

    private EditText sshHostInput;
    private EditText sshUserInput;
    private EditText sshPassInput;

    private EditText proxyPortInput;
    private OnionTheme.TgSwitch proxySwitch;
    private TextView consoleLogView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = OnionConfig.getInstance(this);
        theme = OnionTheme.from(this);
        engine = OnionHostEngine.getInstance();

        rootOverlay = new FrameLayout(this);
        rootOverlay.setBackgroundColor(theme.spark ? 0xFF000000 : theme.bg);
        theme.attachVisualBackdrop(rootOverlay);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            if (theme != null) theme.invalidateGlassCards();
        });
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(theme.dp(16), theme.dp(72), theme.dp(16), theme.dp(32));

        // Floating edge-to-edge Liquid Glass header drawn over scrolling cards & stars
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(Color.TRANSPARENT);
        header.setPadding(theme.dp(16), theme.dp(8), theme.dp(16), theme.dp(8));

        header.addView(theme.createCircleBackButton(this, () -> {
            saveFields();
            finish();
        }));

        FrameLayout titleHolder = new FrameLayout(this);
        titleHolder.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = new TextView(this);
        title.setText("onionHost");
        title.setTextColor(theme.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(theme.dp(20), theme.dp(9), theme.dp(20), theme.dp(9));
        title.setBackground(theme.glassSurfaceFor(this, title, 21));
        title.setElevation(theme.dp(4));
        titleHolder.addView(title, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        header.addView(titleHolder);

        botStatusBadge = new TextView(this);
        botStatusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        botStatusBadge.setTypeface(Typeface.DEFAULT_BOLD);
        botStatusBadge.setGravity(Gravity.CENTER);
        botStatusBadge.setMinWidth(theme.dp(64));
        botStatusBadge.setPadding(theme.dp(14), theme.dp(9), theme.dp(14), theme.dp(9));
        botStatusBadge.setBackground(theme.glassSurfaceFor(this, botStatusBadge, 21));
        botStatusBadge.setElevation(theme.dp(4));
        header.addView(botStatusBadge);

        // 1. Mode Switcher (Local Sandbox vs Own SSH Server)
        body.addView(theme.createSectionLabel(this, "Режим хостинга ботов"));
        LinearLayout modeCard = theme.createCard(this);
        modeCard.setPadding(theme.dp(6), theme.dp(6), theme.dp(6), theme.dp(6));
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);

        tabLocalBtn = makeTab("Локально (в клиенте)", true);
        tabLocalBtn.setOnClickListener(v -> setMode(false));
        tabServerBtn = makeTab("Свой сервер (SSH)", false);
        tabServerBtn.setOnClickListener(v -> setMode(true));

        tabs.addView(tabLocalBtn);
        tabs.addView(hSpace(6));
        tabs.addView(tabServerBtn);
        modeCard.addView(tabs);
        body.addView(modeCard);

        // 2. LOCAL BOT HOSTING SECTION
        localSection = new LinearLayout(this);
        localSection.setOrientation(LinearLayout.VERTICAL);

        localSection.addView(theme.createSectionLabel(this, "Управление ботом (@BotFather)"));
        LinearLayout botCard = theme.createCard(this);
        botCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        tokenInput = addLabeledInput(
                botCard,
                "Токен бота от @BotFather",
                config.getString(OnionConfig.KEY_HOST_TOKEN, ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        );

        LinearLayout tokRow = new LinearLayout(this);
        tokRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.topMargin = theme.dp(8);
        tokRow.setLayoutParams(trLp);

        TextView verifyBtn = makeBtn("Проверить токен", false);
        verifyBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        verifyBtn.setOnClickListener(v -> {
            saveFields();
            engine.verifyToken(tokenInput.getText().toString().trim());
        });

        TextView pickFileBtn = makeBtn("Загрузить .py / .js", false);
        pickFileBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pickFileBtn.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("*/*");
            startActivityForResult(Intent.createChooser(i, "Выберите файл бота"), REQ_PICK_CODE_FILE);
        });

        tokRow.addView(verifyBtn);
        tokRow.addView(hSpace(8));
        tokRow.addView(pickFileBtn);
        botCard.addView(tokRow);

        // Runtime selector (Python / Node.js real execution on OnionHost server)
        LinearLayout rtRow = new LinearLayout(this);
        rtRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = theme.dp(8);
        rtRow.setLayoutParams(rlp);
        rtPyBtn = makeTab("Python (aiogram / Bot API)", true);
        rtPyBtn.setOnClickListener(v -> {
            selectedRuntime = "python";
            styleTab(rtPyBtn, true);
            styleTab(rtJsBtn, false);
        });
        rtJsBtn = makeTab("Node.js", false);
        rtJsBtn.setOnClickListener(v -> {
            selectedRuntime = "nodejs";
            styleTab(rtPyBtn, false);
            styleTab(rtJsBtn, true);
        });
        rtRow.addView(rtPyBtn);
        rtRow.addView(hSpace(6));
        rtRow.addView(rtJsBtn);
        botCard.addView(rtRow);

        TextView edLbl = new TextView(this);
        edLbl.setText("Редактор кода / правил автоответа (/cmd = Ответ)");
        edLbl.setTextColor(theme.textSecondary);
        edLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        edLbl.setPadding(0, theme.dp(12), 0, theme.dp(4));
        botCard.addView(edLbl);

        codeEditor = new EditText(this);
        codeEditor.setText(config.getString(OnionConfig.KEY_HOST_RULES, DEFAULT_PY_CODE));
        codeEditor.setTextColor(theme.textPrimary);
        codeEditor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        codeEditor.setTypeface(Typeface.MONOSPACE);
        codeEditor.setGravity(Gravity.TOP | Gravity.START);
        codeEditor.setMinLines(6);
        codeEditor.setMaxLines(12);
        codeEditor.setBackground(theme.inputDrawable());
        codeEditor.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        botCard.addView(codeEditor);

        startStopBotBtn = makeBtn("Запустить бота", true);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = theme.dp(12);
        startStopBotBtn.setLayoutParams(sbLp);
        startStopBotBtn.setOnClickListener(v -> {
            saveFields();
            if (engine.isBotRunning()) {
                engine.stopBot();
            } else {
                String relayUrl = OnionreshClient.getActiveRelayUrl(this);
                engine.startBotWithServer(
                        relayUrl,
                        tokenInput.getText().toString().trim(),
                        selectedRuntime,
                        codeEditor.getText().toString()
                );
            }
        });
        botCard.addView(startStopBotBtn);
        localSection.addView(botCard);
        body.addView(localSection);

        // 3. OWN SSH SERVER SECTION
        serverSection = new LinearLayout(this);
        serverSection.setOrientation(LinearLayout.VERTICAL);
        serverSection.setVisibility(View.GONE);

        serverSection.addView(theme.createSectionLabel(this, "Подключение VPS / SSH"));
        LinearLayout sshCard = theme.createCard(this);
        sshCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        sshHostInput = addLabeledInput(sshCard, "IP или домен сервера (host[:22])",
                config.getString("host_srv_host", ""), InputType.TYPE_CLASS_TEXT);
        sshUserInput = addLabeledInput(sshCard, "Логин SSH",
                config.getString("host_srv_user", "root"), InputType.TYPE_CLASS_TEXT);
        sshPassInput = addLabeledInput(sshCard, "Пароль / Ключ",
                config.getString("host_srv_pass", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        LinearLayout sshRow = new LinearLayout(this);
        sshRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = theme.dp(12);
        sshRow.setLayoutParams(srLp);

        TextView testSshBtn = makeBtn("Проверить SSH", true);
        testSshBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        testSshBtn.setOnClickListener(v -> {
            saveFields();
            engine.testSshServer(sshHostInput.getText().toString(), sshUserInput.getText().toString());
        });

        TextView deployCmdBtn = makeBtn("Команда деплоя", false);
        deployCmdBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        deployCmdBtn.setOnClickListener(v -> {
            String host = sshHostInput.getText().toString().trim();
            String user = sshUserInput.getText().toString().trim();
            if (user.isEmpty()) user = "root";
            String cmd = "ssh " + user + "@" + (host.isEmpty() ? "YOUR_SERVER_IP" : host)
                    + " \"pip install aiogram && BOT_TOKEN='" + tokenInput.getText().toString().trim() + "' python3 bot.py\"";
            copyText(cmd, "Команда деплоя скопирована");
        });

        sshRow.addView(testSshBtn);
        sshRow.addView(hSpace(8));
        sshRow.addView(deployCmdBtn);
        sshCard.addView(sshRow);
        serverSection.addView(sshCard);
        body.addView(serverSection);

        // 4. LOCAL PROXY TUNNEL
        body.addView(theme.createSectionLabel(this, "Локальный прокси (127.0.0.1)"));
        LinearLayout proxyCard = theme.createCard(this);
        proxyCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        LinearLayout pRow = new LinearLayout(this);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        pRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout pTxt = new LinearLayout(this);
        pTxt.setOrientation(LinearLayout.VERTICAL);
        pTxt.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView pTitle = new TextView(this);
        pTitle.setText("Локальный SOCKS5-туннель");
        pTitle.setTextColor(theme.textPrimary);
        pTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        pTxt.addView(pTitle);
        TextView pSub = new TextView(this);
        pSub.setText("Поднимает локальный прокси-сервер прямо внутри onionGram");
        pSub.setTextColor(theme.textSecondary);
        pSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pTxt.addView(pSub);

        proxySwitch = new OnionTheme.TgSwitch(this, engine.isProxyRunning(), theme.accent, theme.switchOff);
        pRow.setClipChildren(false);
        proxyCard.setClipChildren(false);
        pRow.addView(pTxt);
        pRow.addView(proxySwitch);
        Runnable toggleProxy = () -> {
            if (engine.isProxyRunning()) {
                engine.stopLocalProxy();
            } else {
                int port = parsePort();
                config.setInt(OnionConfig.KEY_HOST_PROXY_PORT, port);
                engine.startLocalProxy(port);
            }
        };
        proxySwitch.setOnUserToggle(toggleProxy);
        pRow.setOnClickListener(v -> toggleProxy.run());
        proxyCard.addView(pRow);

        proxyPortInput = addLabeledInput(
                proxyCard,
                "Локальный порт прокси (1024–65535)",
                String.valueOf(config.getInt(OnionConfig.KEY_HOST_PROXY_PORT, 8443)),
                InputType.TYPE_CLASS_NUMBER
        );

        LinearLayout pBtns = new LinearLayout(this);
        pBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = theme.dp(10);
        pBtns.setLayoutParams(pbLp);

        TextView copyTgBtn = makeBtn("Копировать ссылку", false);
        copyTgBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        copyTgBtn.setOnClickListener(v -> {
            String link = "tg://socks?server=127.0.0.1&port=" + parsePort();
            copyText(link, "Ссылка " + link + " скопирована");
        });

        TextView applyTgBtn = makeBtn("Применить прокси", true);
        applyTgBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        applyTgBtn.setOnClickListener(v -> {
            int port = parsePort();
            if (!engine.isProxyRunning()) engine.startLocalProxy(port);
            AyuBridge.openTelegramUrl(this, "tg://socks?server=127.0.0.1&port=" + port);
        });

        pBtns.addView(copyTgBtn);
        pBtns.addView(hSpace(8));
        pBtns.addView(applyTgBtn);
        proxyCard.addView(pBtns);
        body.addView(proxyCard);

        // 5. LIVE CONSOLE LOGS
        body.addView(theme.createSectionLabel(this, "Консоль логов onionHost"));
        LinearLayout logCard = theme.createCard(this);
        logCard.setPadding(theme.dp(14), theme.dp(14), theme.dp(14), theme.dp(14));

        consoleLogView = new TextView(this);
        consoleLogView.setTextColor(theme.textPrimary);
        consoleLogView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        consoleLogView.setTypeface(Typeface.MONOSPACE);
        consoleLogView.setTextIsSelectable(true);
        consoleLogView.setBackground(theme.inputDrawable());
        consoleLogView.setPadding(theme.dp(10), theme.dp(10), theme.dp(10), theme.dp(10));
        consoleLogView.setMinLines(5);
        logCard.addView(consoleLogView);

        TextView clearBtn = makeBtn("Очистить консоль", false);
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clLp.topMargin = theme.dp(8);
        clearBtn.setLayoutParams(clLp);
        clearBtn.setOnClickListener(v -> engine.clearLogs());
        logCard.addView(clearBtn);
        body.addView(logCard);

        scroll.addView(body);
        rootOverlay.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        rootOverlay.addView(header, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        setContentView(rootOverlay);
        theme.applySystemBars(this, rootOverlay, header, body);
        try {
            Window w = getWindow();
            if (w != null) {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
            }
        } catch (Throwable ignored) {}
        final int baseHeaderTop = theme.dp(8);
        final int baseBodyTop = theme.dp(72);
        final int baseBodyBottom = theme.dp(32);
        int fallbackTop = theme.dp(28);
        try {
            int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resId > 0) fallbackTop = getResources().getDimensionPixelSize(resId);
        } catch (Throwable ignored) {}
        header.setPadding(theme.dp(16), baseHeaderTop + fallbackTop, theme.dp(16), theme.dp(8));
        body.setPadding(theme.dp(16), baseBodyTop + fallbackTop, theme.dp(16), baseBodyBottom);
        rootOverlay.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = 0;
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sb = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = sb.top;
                bottom = sb.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            header.setPadding(theme.dp(16), baseHeaderTop + top, theme.dp(16), theme.dp(8));
            body.setPadding(theme.dp(16), baseBodyTop + top, theme.dp(16), baseBodyBottom + bottom);
            return insets;
        });
        rootOverlay.requestApplyInsets();

        refreshUiState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        engine.addListener(this);
        refreshUiState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        engine.removeListener(this);
        saveFields();
    }

    @Override
    public void onStateChanged() {
        if (!isFinishing()) {
            refreshUiState();
        }
    }

    private void refreshUiState() {
        if (consoleLogView != null) {
            consoleLogView.setText(engine.getLogsText());
        }
        if (proxySwitch != null) {
            proxySwitch.setChecked(engine.isProxyRunning());
        }
        if (startStopBotBtn != null) {
            if (engine.isBotRunning()) {
                startStopBotBtn.setText("Остановить бота (" + engine.getActiveBotUsername() + ")");
                startStopBotBtn.setTextColor(0xFFFFFFFF);
                startStopBotBtn.setBackground(theme.pillDrawable(0xFFEF4444, 14));
            } else {
                startStopBotBtn.setText("Запустить бота");
                startStopBotBtn.setTextColor(theme.contrastTextFor(theme.accent));
                startStopBotBtn.setBackground(theme.pillDrawable(theme.accent, 14));
            }
        }
        if (botStatusBadge != null) {
            if (engine.isAnyActive()) {
                botStatusBadge.setText("Активен");
                botStatusBadge.setTextColor(0xFF10B981);
            } else {
                botStatusBadge.setText("Стоп");
                botStatusBadge.setTextColor(theme.textSecondary);
            }
        }
    }

    private void setMode(boolean isServer) {
        serverMode = isServer;
        localSection.setVisibility(isServer ? View.GONE : View.VISIBLE);
        serverSection.setVisibility(isServer ? View.VISIBLE : View.GONE);
        styleTab(tabLocalBtn, !isServer);
        styleTab(tabServerBtn, isServer);
    }

    private TextView makeTab(String label, boolean selected) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(theme.dp(10), theme.dp(10), theme.dp(10), theme.dp(10));
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        styleTab(tv, selected);
        return tv;
    }

    private void styleTab(TextView tv, boolean selected) {
        if (selected) {
            tv.setTextColor(theme.contrastTextFor(theme.accent));
            tv.setBackground(theme.pillDrawable(theme.accent, 14));
        } else {
            tv.setTextColor(theme.textSecondary);
            tv.setBackground(null);
        }
    }

    private int parsePort() {
        try {
            int p = Integer.parseInt(proxyPortInput.getText().toString().trim());
            return (p >= 1024 && p <= 65535) ? p : 8443;
        } catch (Throwable ignored) {
            return 8443;
        }
    }

    private void saveFields() {
        if (tokenInput != null) config.setString(OnionConfig.KEY_HOST_TOKEN, tokenInput.getText().toString().trim());
        if (codeEditor != null) config.setString(OnionConfig.KEY_HOST_RULES, codeEditor.getText().toString());
        if (sshHostInput != null) config.setString("host_srv_host", sshHostInput.getText().toString().trim());
        if (sshUserInput != null) config.setString("host_srv_user", sshUserInput.getText().toString().trim());
        if (sshPassInput != null) config.setString("host_srv_pass", sshPassInput.getText().toString());
        if (proxyPortInput != null) config.setInt(OnionConfig.KEY_HOST_PROXY_PORT, parsePort());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_CODE_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try (InputStream is = getContentResolver().openInputStream(uri);
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                int lines = 0;
                while ((line = br.readLine()) != null && lines < 300) {
                    sb.append(line).append("\n");
                    lines++;
                }
                codeEditor.setText(sb.toString());
                engine.log("Загружен файл кода (" + lines + " строк).");
                OnionTheme.showTelegramToast(rootOverlay, theme, "Файл загружен в редактор");
            } catch (Throwable t) {
                OnionTheme.showTelegramToast(rootOverlay, theme, "Ошибка чтения файла");
            }
        }
    }

    private EditText addLabeledInput(LinearLayout parent, String label, String val, int inputType) {
        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(theme.textSecondary);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        lbl.setPadding(0, theme.dp(8), 0, theme.dp(4));
        parent.addView(lbl);

        EditText et = new EditText(this);
        et.setText(val);
        et.setTextColor(theme.textPrimary);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        et.setSingleLine(true);
        et.setInputType(inputType);
        et.setBackground(theme.glassSurfaceFor(this, et, 14));
        et.setPadding(theme.dp(14), theme.dp(12), theme.dp(14), theme.dp(12));
        parent.addView(et);
        return et;
    }

    private TextView makeBtn(String label, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(label);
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

    private View hSpace(int dpVal) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(dpVal), 1));
        return v;
    }

    private void copyText(String text, String msg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("onionHost", text));
            OnionTheme.showTelegramToast(rootOverlay, theme, msg);
        }
    }
}
