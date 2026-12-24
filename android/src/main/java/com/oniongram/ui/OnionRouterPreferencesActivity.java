package com.oniongram.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.exteragram.messenger.preferences.BasePreferencesActivity;
import com.oniongram.AyuBridge;
import com.oniongram.OnionConfig;
import com.oniongram.browser.OnionBrowserActivity;
import com.oniongram.browser.TorSocks5Client;
import com.oniongram.net.OnionMtpEngine;

import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Native BasePreferencesActivity for onionRouter (Fake-TLS local MTProto proxy, real ping,
 * verified node pool, DPI fragmentation, Tor SOCKS5 gateway, and live logs).
 */
public class OnionRouterPreferencesActivity extends BasePreferencesActivity {

    private static final int ID_HERO_DASHBOARD = 100;
    private static final int ID_NODE_BASE = 1000;

    private static final int ID_PROFILE = 201;
    private static final int ID_DPI_MODE = 202;
    private static final int ID_WHITELIST_MODE = 203;
    private static final int ID_WHITELIST_SNI = 204;
    private static final int ID_NET_AUTO_SWITCH = 205;

    private static final int ID_AUTO_START = 301;
    private static final int ID_DPI_BYPASS = 302;
    private static final int ID_STRICT_HMAC = 303;
    private static final int ID_AUTO_FAILOVER = 304;
    private static final int ID_TCP_NODELAY = 305;
    private static final int ID_PREFER_443 = 306;
    private static final int ID_AUTO_ROTATE = 307;
    private static final int ID_MTPROTO_FALLBACK = 308;
    private static final int ID_TOR_ROUTING = 309;
    private static final int ID_TOR_STEALTH = 310;

    private static final int ID_LOCAL_PORT = 401;
    private static final int ID_IMPORT_PROXY = 402;
    private static final int ID_COPY_PROXY = 403;
    private static final int ID_TOR_CONFIG = 404;
    private static final int ID_TOR_TEST = 405;
    private static final int ID_TOR_BROWSER = 406;
    private static final int ID_VIEW_LOGS = 407;
    private static final int ID_COPY_DIAG = 408;

    private LinearLayout heroContainer;
    private LinearLayout spinnerBox;
    private ProgressBar spinnerBar;
    private TextView spinnerText;
    private String lastPingSummary = "";
    private boolean lastPingOk = true;
    private boolean spinnerBusy = false;

    @Override
    public String getTitle() {
        return "onionRouter";
    }

    @Override
    public View createView(Context context) {
        OnionMtpEngine.getInstance().syncConfig(context);
        heroContainer = new LinearLayout(context);
        heroContainer.setOrientation(LinearLayout.VERTICAL);
        heroContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rebuildHero(context);

        View v = super.createView(context);
        this.fragmentView = v;
        return v;
    }

    @Override
    public void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        Context ctx = getParentActivity();
        if (ctx == null) ctx = getContext();
        if (ctx == null) return;
        OnionConfig cfg = OnionConfig.getInstance(ctx);
        OnionMtpEngine mtp = OnionMtpEngine.getInstance();

        items.add(UItem.asHeader("Состояние и управление"));
        if (heroContainer != null) {
            items.add(UItem.asCustom(ID_HERO_DASHBOARD, heroContainer));
        }
        items.add(UItem.asShadow());

        // Verified node pool
        List<OnionMtpEngine.Node> pool = mtp.getVerifiedPoolSnapshot();
        items.add(UItem.asHeader("Пул проверенных узлов (" + pool.size() + ")"));
        if (pool.isEmpty()) {
            items.add(UItem.asButton(ID_NODE_BASE, "Нажмите «Вкл» или «Обновить пул» для поиска узлов"));
        } else {
            int maxShow = Math.min(pool.size(), 8);
            int curIdx = mtp.getPoolIndex();
            boolean running = mtp.isRunning();
            for (int i = 0; i < maxShow; i++) {
                OnionMtpEngine.Node n = pool.get(i);
                boolean isSel = running && i == curIdx;
                String title = n.host + ":" + n.port + (isSel ? " • активен" : "");
                String right = n.pingMs + " мс";
                items.add(UItem.asButton(ID_NODE_BASE + i, title, right));
            }
        }
        items.add(UItem.asShadow());

        // Profiles & Whitelist Bypass
        items.add(UItem.asHeader("Белые списки (Whitelist Bypass) и сеть"));
        items.add(UItem.asCheck(ID_WHITELIST_MODE, "Режим белых списков (Whitelist Bypass)",
                "Усиленный 6-сегментный обход DPI + приоритет порта 443 и RU/CDN SNI", true)
                .setChecked(cfg.isRouterWhitelistMode()));
        items.add(UItem.asButton(ID_WHITELIST_SNI, "Приоритет маскировки SNI",
                "auto".equals(cfg.getRouterWhitelistSni()) ? "Авто (RU Whitelist)" : cfg.getRouterWhitelistSni()));
        items.add(UItem.asCheck(ID_NET_AUTO_SWITCH, "Автопереключение Wi-Fi ↔ 4G/LTE",
                "Мгновенный реконнект и подбор лучшего узла при смене или потере сети", true)
                .setChecked(cfg.isRouterNetAutoSwitch()));
        items.add(UItem.asButton(ID_PROFILE, "Профиль маршрутизации", profileLabel(cfg.getRouterProfile())));
        items.add(UItem.asButton(ID_DPI_MODE, "Фрагментация DPI (ClientHello)", dpiLabel(cfg.getRouterDpiMode())));
        items.add(UItem.asShadow());

        // Fine tuning switches
        items.add(UItem.asHeader("Тонкая настройка маршрутизатора"));
        items.add(UItem.asCheck(ID_AUTO_START, "Автозапуск onionRouter",
                "Поднимать 127.0.0.1:" + cfg.getMtpLocalPort() + " при старте", false).setChecked(cfg.isMtpAutoStart()));
        items.add(UItem.asCheck(ID_DPI_BYPASS, "Фрагментация TLS ClientHello",
                "Разбивает первый пакет на сегменты для обхода DPI", false).setChecked(cfg.isDpiBypassEnabled()));
        items.add(UItem.asCheck(ID_STRICT_HMAC, "Криптопроверка HMAC-SHA256",
                "Отсеивает невалидные релеи по Fake-TLS ServerHello", false).setChecked(cfg.isRouterStrictHmac()));
        items.add(UItem.asCheck(ID_AUTO_FAILOVER, "Умный авто-откат (Auto-Failover)",
                "Мгновенное переключение на резерв при обрыве", false).setChecked(cfg.isRouterAutoFailover()));
        items.add(UItem.asCheck(ID_TCP_NODELAY, "Ускорение TCP_NODELAY",
                "Отключает алгоритм Нейгла для минимальной задержки", false).setChecked(cfg.isRouterTcpNoDelay()));
        items.add(UItem.asCheck(ID_PREFER_443, "Приоритет порта 443 (HTTPS)",
                "Предпочитать релеи на порту 443 для строгих сетей", false).setChecked(cfg.isRouterPrefer443()));
        items.add(UItem.asCheck(ID_AUTO_ROTATE, "Авто-ротация узла каждые 30 мин",
                "Регулярная смена выходного релея для приватности", false).setChecked(cfg.isRouterAutoRotate()));
        items.add(UItem.asCheck(ID_MTPROTO_FALLBACK, "Резервный MTProto-прокси",
                "Подбирать альтернативный узел при недоступности", false).setChecked(cfg.isMtprotoFallbackEnabled()));
        items.add(UItem.asCheck(ID_TOR_ROUTING, "Перехват .onion через Tor SOCKS5",
                "Направлять .onion через локальный Tor", false).setChecked(cfg.isTorRoutingEnabled()));
        items.add(UItem.asCheck(ID_TOR_STEALTH, "Стелс-режим Tor-браузера",
                "Отключать JS, cookies и трекеры на .onion-сайтах", false).setChecked(cfg.isTorStealthBrowser()));
        items.add(UItem.asShadow());

        // Bridge, Custom proxy, Tor & Logs
        items.add(UItem.asHeader("Мост, Tor и диагностика"));
        items.add(UItem.asButton(ID_LOCAL_PORT, "Локальный порт onionRouter", String.valueOf(cfg.getMtpLocalPort())));
        items.add(UItem.asButton(ID_IMPORT_PROXY, "Импорт своего прокси (tg://proxy)"));
        items.add(UItem.asButton(ID_COPY_PROXY, "Скопировать ссылку tg://proxy"));
        items.add(UItem.asButton(ID_TOR_CONFIG, "Адрес Tor SOCKS5",
                cfg.getTorProxyHost() + ":" + cfg.getTorProxyPort()));
        items.add(UItem.asButton(ID_TOR_TEST, "Проверить соединение Tor SOCKS5"));
        items.add(UItem.asButton(ID_TOR_BROWSER, "Открыть встроенный Tor-браузер"));
        items.add(UItem.asButton(ID_VIEW_LOGS, "Журнал событий onionRouter"));
        items.add(UItem.asButton(ID_COPY_DIAG, "Скопировать отчёт диагностики"));
        items.add(UItem.asShadow());
    }

    @Override
    public void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        final Activity act = getParentActivity();
        if (act == null) return;
        final OnionConfig cfg = OnionConfig.getInstance(act);
        final OnionMtpEngine mtp = OnionMtpEngine.getInstance();

        if (item.id >= ID_NODE_BASE && item.id < ID_NODE_BASE + 50) {
            int idx = item.id - ID_NODE_BASE;
            List<OnionMtpEngine.Node> pool = mtp.getVerifiedPoolSnapshot();
            if (idx >= 0 && idx < pool.size()) {
                setSpinner(act, "Переключение на узел " + pool.get(idx).host + "...");
                mtp.selectNodeAsync(act, idx, (ok, msg) -> {
                    finishSpinner(act, msg, ok);
                    toast(act, msg);
                });
            }
            return;
        }

        switch (item.id) {
            case ID_WHITELIST_MODE:
                cfg.setRouterWhitelistMode(!cfg.isRouterWhitelistMode());
                mtp.syncConfig(act);
                refreshAll(act);
                toast(act, cfg.isRouterWhitelistMode() ? "Режим белых списков включён" : "Режим белых списков выключен");
                break;
            case ID_WHITELIST_SNI:
                showWhitelistSniPicker(act, cfg, mtp);
                break;
            case ID_NET_AUTO_SWITCH:
                cfg.setRouterNetAutoSwitch(!cfg.isRouterNetAutoSwitch());
                mtp.syncConfig(act);
                refreshAll(act);
                break;
            case ID_PROFILE:
                showProfilePicker(act, cfg, mtp);
                break;
            case ID_DPI_MODE:
                showDpiPicker(act, cfg, mtp);
                break;
            case ID_AUTO_START:
                cfg.setMtpAutoStart(!cfg.isMtpAutoStart());
                mtp.syncConfig(act);
                refreshAll(act);
                break;
            case ID_DPI_BYPASS:
                cfg.setDpiBypassEnabled(!cfg.isDpiBypassEnabled());
                mtp.syncConfig(act);
                refreshAll(act);
                break;
            case ID_STRICT_HMAC:
                cfg.setRouterStrictHmac(!cfg.isRouterStrictHmac());
                mtp.syncConfig(act);
                refreshAll(act);
                break;
            case ID_AUTO_FAILOVER:
                cfg.setRouterAutoFailover(!cfg.isRouterAutoFailover());
                mtp.syncConfig(act);
                refreshAll(act);
                break;
            case ID_TCP_NODELAY:
                cfg.setRouterTcpNoDelay(!cfg.isRouterTcpNoDelay());
                mtp.syncConfig(act);
                refreshAll(act);
                break;
            case ID_PREFER_443:
                cfg.setRouterPrefer443(!cfg.isRouterPrefer443());
                mtp.syncConfig(act);
                refreshAll(act);
                break;
            case ID_AUTO_ROTATE:
                cfg.setRouterAutoRotate(!cfg.isRouterAutoRotate());
                mtp.syncConfig(act);
                refreshAll(act);
                break;
            case ID_MTPROTO_FALLBACK:
                cfg.setMtprotoFallbackEnabled(!cfg.isMtprotoFallbackEnabled());
                refreshAll(act);
                break;
            case ID_TOR_ROUTING:
                cfg.setTorRoutingEnabled(!cfg.isTorRoutingEnabled());
                refreshAll(act);
                break;
            case ID_TOR_STEALTH:
                cfg.setTorStealthBrowser(!cfg.isTorStealthBrowser());
                refreshAll(act);
                break;
            case ID_LOCAL_PORT:
                showPortDialog(act, cfg);
                break;
            case ID_IMPORT_PROXY:
                showImportProxyDialog(act, cfg, mtp);
                break;
            case ID_COPY_PROXY: {
                String link = mtp.getTgProxyLink();
                if (link == null || link.isEmpty()) {
                    toast(act, "Сначала запустите onionRouter");
                } else {
                    copyClip(act, link, "Ссылка onionRouter скопирована");
                }
                break;
            }
            case ID_TOR_CONFIG:
                showTorConfigDialog(act, cfg);
                break;
            case ID_TOR_TEST:
                testTorAsync(act, cfg);
                break;
            case ID_TOR_BROWSER:
                act.startActivity(new Intent(act, OnionBrowserActivity.class));
                break;
            case ID_VIEW_LOGS:
                showLogsDialog(act, mtp);
                break;
            case ID_COPY_DIAG:
                copyClip(act, mtp.getDiagnosticsReport(), "Диагностика onionRouter скопирована");
                break;
            default:
                break;
        }
    }

    private void rebuildHero(final Context ctx) {
        heroContainer.removeAllViews();
        final OnionConfig cfg = OnionConfig.getInstance(ctx);
        final OnionTheme theme = OnionTheme.from(ctx);
        final OnionMtpEngine mtp = OnionMtpEngine.getInstance();
        final boolean running = mtp.isRunning();
        final OnionMtpEngine.Node active = mtp.getActiveNode();

        int p = theme.dp(16);
        heroContainer.setPadding(p, theme.dp(10), p, theme.dp(14));

        TextView title = new TextView(ctx);
        String netTag = mtp.getActiveNetworkType();
        String wlTag = cfg.isRouterWhitelistMode() ? " • Whitelist" : "";
        title.setText(running ? ("onionRouter активен (" + netTag + wlTag + ")") : "onionRouter готов к запуску");
        title.setTextColor(theme.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heroContainer.addView(title);

        TextView sub = new TextView(ctx);
        sub.setTextColor(running ? 0xFF10B981 : theme.textSecondary);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sub.setPadding(0, theme.dp(3), 0, theme.dp(10));
        if (running && active != null) {
            sub.setText("127.0.0.1:" + mtp.getLocalPort() + " -> " + active.host + ":" + active.port
                    + "\nSNI: " + active.domain);
        } else {
            sub.setText("Локальный Fake-TLS мост 127.0.0.1:" + cfg.getMtpLocalPort()
                    + " • HMAC-SHA256 и обход DPI");
        }
        heroContainer.addView(sub);

        // 4 telemetry tiles
        LinearLayout metrics = new LinearLayout(ctx);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mLp.bottomMargin = theme.dp(10);
        metrics.setLayoutParams(mLp);

        String pingStr = (running && active != null) ? (active.pingMs + " мс") : "—";
        String poolStr = String.valueOf(mtp.getPoolSize());
        String connStr = String.valueOf(mtp.getActiveConnections());
        String kbStr = String.format(Locale.US, "%.1f КБ", mtp.getTotalBytes() / 1024.0);

        addWeighted(metrics, makeTile(ctx, theme, pingStr, "Пинг", running), 1f, 0, theme);
        addWeighted(metrics, makeTile(ctx, theme, poolStr, "Узлы", false), 1f, 6, theme);
        addWeighted(metrics, makeTile(ctx, theme, connStr, "Потоки", false), 1f, 6, theme);
        addWeighted(metrics, makeTile(ctx, theme, kbStr, "Трафик", false), 1f, 6, theme);
        heroContainer.addView(metrics);

        // Row 1: Вкл / Выкл / Перезапуск
        LinearLayout r1 = new LinearLayout(ctx);
        r1.setOrientation(LinearLayout.HORIZONTAL);

        TextView onBtn = makeBtn(ctx, theme, running ? "Активен" : "Вкл", !running);
        if (running) onBtn.setTextColor(0xFF10B981);
        onBtn.setOnClickListener(v -> {
            if (mtp.isRunning()) return;
            setSpinner(ctx, "Запуск onionRouter и проверка узлов...");
            mtp.startAsync(ctx, (ok, msg) -> {
                finishSpinner(ctx, msg, ok);
                toast(ctx, msg);
            });
        });

        TextView offBtn = makeBtn(ctx, theme, "Выкл", false);
        offBtn.setAlpha(running ? 1f : 0.5f);
        offBtn.setOnClickListener(v -> {
            if (!mtp.isRunning()) return;
            mtp.stop(ctx);
            refreshAll(ctx);
            toast(ctx, "onionRouter выключен");
        });

        TextView restartBtn = makeBtn(ctx, theme, "Перезапуск", false);
        restartBtn.setOnClickListener(v -> {
            setSpinner(ctx, "Перезапуск onionRouter...");
            mtp.restartAsync(ctx, (ok, msg) -> {
                finishSpinner(ctx, msg, ok);
                toast(ctx, msg);
            });
        });

        addWeighted(r1, onBtn, 1f, 0, theme);
        addWeighted(r1, offBtn, 0.85f, 6, theme);
        addWeighted(r1, restartBtn, 1.15f, 6, theme);
        heroContainer.addView(r1);

        // Row 2: Проверить пинг / Сменить узел
        LinearLayout r2 = new LinearLayout(ctx);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = theme.dp(8);
        r2.setLayoutParams(r2Lp);

        TextView pingBtn = makeBtn(ctx, theme, "Проверить пинг", true);
        pingBtn.setOnClickListener(v -> {
            setSpinner(ctx, "Реальная проверка пинга (3x TCP + Fake-TLS HMAC)...");
            mtp.realPingCheckAsync(ctx, res -> {
                lastPingSummary = res.summary;
                lastPingOk = res.ok;
                finishSpinner(ctx, res.summary, res.ok);
                toast(ctx, res.ok ? ("Пинг: " + res.tlsMs + " мс (" + res.verdict + ")") : res.verdict);
            });
        });

        TextView switchBtn = makeBtn(ctx, theme, "Сменить узел", false);
        switchBtn.setOnClickListener(v -> {
            setSpinner(ctx, "Переключение на следующий узел...");
            mtp.switchNodeAsync(ctx, (ok, msg) -> {
                finishSpinner(ctx, msg, ok);
                toast(ctx, msg);
            });
        });

        addWeighted(r2, pingBtn, 1.2f, 0, theme);
        addWeighted(r2, switchBtn, 1f, 6, theme);
        heroContainer.addView(r2);

        // Row 3: Обновить пул / Тест узлов / В Telegram
        LinearLayout r3 = new LinearLayout(ctx);
        r3.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r3Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r3Lp.topMargin = theme.dp(8);
        r3.setLayoutParams(r3Lp);

        TextView rescanBtn = makeBtn(ctx, theme, "Обновить пул", false);
        rescanBtn.setOnClickListener(v -> {
            setSpinner(ctx, "Сканирование CDN-зеркал и HMAC-проверка...");
            mtp.rescanPoolAsync(ctx, (ok, msg) -> {
                finishSpinner(ctx, msg, ok);
                toast(ctx, msg);
            });
        });

        TextView benchBtn = makeBtn(ctx, theme, "Тест узлов", false);
        benchBtn.setOnClickListener(v -> {
            setSpinner(ctx, "Измерение задержки всех узлов...");
            mtp.benchmarkPoolAsync(ctx, (ok, msg) -> {
                finishSpinner(ctx, msg, ok);
                toast(ctx, msg);
            });
        });

        TextView applyTg = makeBtn(ctx, theme, "В Telegram", false);
        applyTg.setOnClickListener(v -> {
            OnionMtpEngine.Node n = mtp.getActiveNode();
            if (!mtp.isRunning() || n == null) {
                toast(ctx, "Сначала запустите onionRouter");
            } else {
                AyuBridge.applyTelegramMtpProxy(ctx, "127.0.0.1", mtp.getLocalPort(), n.secret);
                toast(ctx, "Прокси 127.0.0.1:" + mtp.getLocalPort() + " применён");
            }
        });

        addWeighted(r3, rescanBtn, 1f, 0, theme);
        addWeighted(r3, benchBtn, 1f, 6, theme);
        addWeighted(r3, applyTg, 1f, 6, theme);
        heroContainer.addView(r3);

        // Live spinner / ping status box
        spinnerBox = new LinearLayout(ctx);
        spinnerBox.setOrientation(LinearLayout.HORIZONTAL);
        spinnerBox.setGravity(Gravity.CENTER_VERTICAL);
        spinnerBox.setBackground(theme.inputDrawable());
        spinnerBox.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = theme.dp(10);
        spinnerBox.setLayoutParams(sbLp);

        spinnerBar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleSmall);
        spinnerBar.setIndeterminate(true);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(theme.dp(18), theme.dp(18));
        barLp.rightMargin = theme.dp(10);
        spinnerBar.setLayoutParams(barLp);
        spinnerBar.setVisibility(spinnerBusy ? View.VISIBLE : View.GONE);
        spinnerBox.addView(spinnerBar);

        spinnerText = new TextView(ctx);
        spinnerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        spinnerText.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (spinnerBusy || !lastPingSummary.isEmpty()) {
            spinnerText.setText(lastPingSummary);
            spinnerText.setTextColor(spinnerBusy ? theme.textPrimary : (lastPingOk ? 0xFF10B981 : 0xFFEF4444));
            spinnerBox.setVisibility(View.VISIBLE);
        } else {
            spinnerBox.setVisibility(View.GONE);
        }
        spinnerBox.addView(spinnerText);
        heroContainer.addView(spinnerBox);
    }

    private void setSpinner(Context ctx, String msg) {
        spinnerBusy = true;
        lastPingSummary = msg;
        if (spinnerBox != null) spinnerBox.setVisibility(View.VISIBLE);
        if (spinnerBar != null) spinnerBar.setVisibility(View.VISIBLE);
        if (spinnerText != null) {
            spinnerText.setText(msg);
            spinnerText.setTextColor(OnionTheme.from(ctx).textPrimary);
        }
    }

    private void finishSpinner(Context ctx, String msg, boolean ok) {
        spinnerBusy = false;
        if (msg != null && !msg.isEmpty()) {
            lastPingSummary = msg;
            lastPingOk = ok;
        }
        refreshAll(ctx);
    }

    private void refreshAll(Context ctx) {
        if (heroContainer != null && ctx != null) {
            rebuildHero(ctx);
        }
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void showWhitelistSniPicker(Activity act, OnionConfig cfg, OnionMtpEngine mtp) {
        final String[] keys = {"auto", "gosuslugi.ru", "yandex.ru", "vk.com", "ozon.ru", "sberbank.ru", "max.ru", "cloudflare.com"};
        final String[] labels = {
                "Авто (RU Whitelist + порт 443)",
                "gosuslugi.ru",
                "yandex.ru",
                "vk.com",
                "ozon.ru",
                "sberbank.ru",
                "max.ru",
                "cloudflare.com"
        };
        int sel = 0;
        String cur = cfg.getRouterWhitelistSni();
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equalsIgnoreCase(cur)) sel = i;
        }
        new AlertDialog.Builder(act)
                .setTitle("Приоритет SNI (белый список)")
                .setSingleChoiceItems(labels, sel, (dlg, which) -> {
                    cfg.setRouterWhitelistSni(keys[which]);
                    mtp.syncConfig(act);
                    dlg.dismiss();
                    refreshAll(act);
                    toast(act, "SNI приоритет: " + labels[which]);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showProfilePicker(Activity act, OnionConfig cfg, OnionMtpEngine mtp) {
        final String[] keys = {"auto", "faketls", "tor", "direct"};
        final String[] labels = {"Авто", "Fake-TLS", "Tor", "Прямой"};
        int sel = 0;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(cfg.getRouterProfile())) sel = i;
        }
        new AlertDialog.Builder(act)
                .setTitle("Профиль маршрутизации")
                .setSingleChoiceItems(labels, sel, (dlg, which) -> {
                    String key = keys[which];
                    cfg.setRouterProfile(key);
                    if ("faketls".equals(key)) {
                        cfg.setMtpAutoStart(true);
                        if (!mtp.isRunning()) mtp.startAsync(act, (ok, msg) -> refreshAll(act));
                    } else if ("direct".equals(key) && mtp.isRunning()) {
                        mtp.stop(act);
                    }
                    dlg.dismiss();
                    refreshAll(act);
                    toast(act, "Профиль: " + labels[which]);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showDpiPicker(Activity act, OnionConfig cfg, OnionMtpEngine mtp) {
        final String[] keys = {"standard", "aggressive", "off"};
        final String[] labels = {"Стандарт (5+11)", "Агрессивная (5+3+6)", "Выкл"};
        int sel = 0;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(cfg.getRouterDpiMode())) sel = i;
        }
        new AlertDialog.Builder(act)
                .setTitle("Фрагментация DPI (ClientHello)")
                .setSingleChoiceItems(labels, sel, (dlg, which) -> {
                    String key = keys[which];
                    cfg.setRouterDpiMode(key);
                    cfg.setDpiBypassEnabled(!"off".equals(key));
                    mtp.syncConfig(act);
                    dlg.dismiss();
                    refreshAll(act);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showPortDialog(Activity act, OnionConfig cfg) {
        final EditText et = new EditText(act);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(cfg.getMtpLocalPort()));
        new AlertDialog.Builder(act)
                .setTitle("Локальный порт onionRouter")
                .setView(et)
                .setPositiveButton("Сохранить", (d, w) -> {
                    try {
                        cfg.setMtpLocalPort(Integer.parseInt(et.getText().toString().trim()));
                        refreshAll(act);
                    } catch (Throwable ignored) {}
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showImportProxyDialog(Activity act, OnionConfig cfg, OnionMtpEngine mtp) {
        final EditText et = new EditText(act);
        et.setHint("tg://proxy?server=...&port=...&secret=...");
        et.setText(cfg.getRouterCustomLink());
        new AlertDialog.Builder(act)
                .setTitle("Импорт своего прокси")
                .setView(et)
                .setPositiveButton("Подключить", (d, w) -> {
                    String link = et.getText().toString().trim();
                    setSpinner(act, "Проверка пользовательского узла...");
                    mtp.importCustomProxyAsync(act, link, (ok, msg) -> {
                        finishSpinner(act, msg, ok);
                        toast(act, msg);
                    });
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showTorConfigDialog(Activity act, OnionConfig cfg) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18 * act.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);

        final EditText hostEt = new EditText(act);
        hostEt.setHint("Хост (127.0.0.1)");
        hostEt.setText(cfg.getTorProxyHost());
        box.addView(hostEt);

        final EditText portEt = new EditText(act);
        portEt.setInputType(InputType.TYPE_CLASS_NUMBER);
        portEt.setHint("Порт (9050 / 9150)");
        portEt.setText(String.valueOf(cfg.getTorProxyPort()));
        box.addView(portEt);

        new AlertDialog.Builder(act)
                .setTitle("Tor SOCKS5 прокси")
                .setView(box)
                .setPositiveButton("Сохранить", (d, w) -> {
                    cfg.setTorProxyHost(hostEt.getText().toString().trim());
                    try {
                        cfg.setTorProxyPort(Integer.parseInt(portEt.getText().toString().trim()));
                    } catch (Throwable ignored) {}
                    refreshAll(act);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void testTorAsync(Activity act, OnionConfig cfg) {
        final String host = cfg.getTorProxyHost();
        final int port = cfg.getTorProxyPort();
        setSpinner(act, "Проверка Tor SOCKS5 (" + host + ":" + port + ")...");
        new Thread(() -> {
            long t0 = System.currentTimeMillis();
            int activePort = TorSocks5Client.probeProxy(host, port);
            boolean ok = activePort > 0;
            long ms = System.currentTimeMillis() - t0;
            String msg = ok
                    ? ("Tor SOCKS5 доступен (" + host + ":" + activePort + ", " + ms + " мс)")
                    : ("Tor SOCKS5 недоступен на " + host + ":" + port);
            act.runOnUiThread(() -> {
                finishSpinner(act, msg, ok);
                toast(act, msg);
            });
        }).start();
    }

    private void showLogsDialog(Activity act, OnionMtpEngine mtp) {
        ScrollView sv = new ScrollView(act);
        TextView tv = new TextView(act);
        int pad = Math.round(16 * act.getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTextIsSelectable(true);
        tv.setText(mtp.getLogsText());
        sv.addView(tv);

        new AlertDialog.Builder(act)
                .setTitle("Журнал событий onionRouter")
                .setView(sv)
                .setPositiveButton("Скопировать", (d, w) ->
                        copyClip(act, mtp.getLogsText(), "Логи скопированы"))
                .setNeutralButton("Очистить", (d, w) -> {
                    mtp.clearLogs();
                    toast(act, "Журнал очищен");
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private static LinearLayout makeTile(Context ctx, OnionTheme theme, String val, String label, boolean accent) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(theme.dp(6), theme.dp(8), theme.dp(6), theme.dp(8));
        box.setBackground(theme.inputDrawable());

        TextView vTv = new TextView(ctx);
        vTv.setText(val);
        vTv.setTextColor(accent ? 0xFF10B981 : theme.textPrimary);
        vTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        vTv.setTypeface(Typeface.DEFAULT_BOLD);
        vTv.setGravity(Gravity.CENTER);
        box.addView(vTv);

        TextView lTv = new TextView(ctx);
        lTv.setText(label);
        lTv.setTextColor(theme.textSecondary);
        lTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        lTv.setGravity(Gravity.CENTER);
        box.addView(lTv);
        return box;
    }

    private static TextView makeBtn(Context ctx, OnionTheme theme, String text, boolean primary) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(theme.dp(8), theme.dp(9), theme.dp(8), theme.dp(9));
        if (primary) {
            tv.setTextColor(theme.contrastTextFor(theme.accent));
            tv.setBackground(theme.pillDrawable(theme.accent, 12));
        } else {
            tv.setTextColor(theme.textPrimary);
            tv.setBackground(theme.inputDrawable());
        }
        return tv;
    }

    private static void addWeighted(LinearLayout row, View child, float w, int leftDp, OnionTheme theme) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
        if (leftDp > 0) lp.leftMargin = theme.dp(leftDp);
        row.addView(child, lp);
    }

    private static String profileLabel(String k) {
        if ("faketls".equals(k)) return "Fake-TLS";
        if ("tor".equals(k)) return "Tor";
        if ("direct".equals(k)) return "Прямой";
        return "Авто";
    }

    private static String dpiLabel(String k) {
        if ("aggressive".equals(k)) return "Агрессив. (5+3+6)";
        if ("off".equals(k)) return "Выкл";
        return "Стандарт (5+11)";
    }

    private static void copyClip(Context ctx, String text, String msg) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("onionGram", text));
            toast(ctx, msg);
        }
    }

    private static void toast(Context ctx, String msg) {
        if (ctx != null && msg != null) {
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
        }
    }
}
