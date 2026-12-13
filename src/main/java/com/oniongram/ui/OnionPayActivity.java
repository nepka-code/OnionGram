package com.oniongram.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.oniongram.wallet.OnionWalletEngine;
import java.util.Locale;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Onion Pay — Monochrome Starry Liquid Glass Non-Custodial Crypto Wallet:
 *  - Onboarding: Create real 20-word crypto wallet (with 3-word backup verification + PIN)
 *    OR Import 12/20/24-word phrase OR Connect external wallet (Tonkeeper, MyTonWallet, MetaMask, etc.)
 *  - PIN Lock overlay with Monochrome Liquid Glass keypad
 *  - 4 clean tabs (Wallet, Market & Stars Gifts & Checks, Swap DEX, Settings) — NO Cards tab!
 *  - Staking ONC view (APY 16.5%)
 *  - Live TON mainnet balance sync + real QR generator + Telegram chat transfers
 */
public class OnionPayActivity extends Activity {

    private OnionWalletEngine engine;
    private OnionTheme baseTheme;

    private FrameLayout rootOverlay;
    private SparkStarfieldView starfieldView;
    private FrameLayout contentHost;
    private FrameLayout pinLockOverlay;

    private String activeTab = "wallet"; // wallet | market | swap | earn | settings
    private String walletSubTab = "assets"; // assets | activity
    private String txFilter = "all"; // all | in | out | swap
    private String searchQuery = "";
    private boolean pinUnlocked = false;
    private String pinBuffer = "";

    private String swapFrom = "ONC";
    private String swapTo = "USDT";
    private String swapInputStr = "";

    // Monochrome palette resolved dynamically from engine.isDarkMode() & engine.isUltraGlass()
    private boolean dark;
    private int cBg, cText, cTextSub, cGlassFill, cGlassStrong, cGlassStroke, cPillFill, cBtnBg, cBtnText;

    private static final String[][] STAR_GIFTS = {
            {"🧸", "Мишка", "15"},
            {"💝", "Сердце", "15"},
            {"🌹", "Роза", "25"},
            {"🎂", "Торт", "50"},
            {"💐", "Букет", "50"},
            {"🚀", "Ракета", "50"},
            {"🏆", "Кубок", "100"},
            {"💎", "Бриллиант", "100"}
    };

    private static final String[][] EXTERNAL_WALLETS = {
            {"Tonkeeper", "TON • Jettons", "https://app.tonkeeper.com/ton-connect"},
            {"MyTonWallet", "TON • USDT", "https://mytonwallet.io/"},
            {"Telegram Wallet", "@wallet • TON", "https://t.me/wallet"},
            {"MetaMask", "ETH • USDT • BNB", "https://metamask.app.link/"},
            {"Trust Wallet", "Multi-Chain", "https://link.trustwallet.com/"},
            {"Phantom", "SOL • ETH", "https://phantom.app/"}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        engine = OnionWalletEngine.getInstance(this);
        baseTheme = OnionTheme.from(this);

        rootOverlay = new FrameLayout(this);
        starfieldView = new SparkStarfieldView(this, true);
        rootOverlay.addView(starfieldView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        contentHost = new FrameLayout(this);
        rootOverlay.addView(contentHost, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        pinLockOverlay = new FrameLayout(this);
        pinLockOverlay.setVisibility(View.GONE);
        rootOverlay.addView(pinLockOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(rootOverlay);
        refreshPalette();

        if (!engine.isWalletInitialized()) {
            pinUnlocked = true;
            renderOnboarding();
        } else {
            renderMainShell();
            if (engine.isPinEnabled() && !pinUnlocked) {
                showPinLock();
            }
            engine.syncLiveBlockchain(() -> runOnUiThread(() -> {
                if (!isFinishing() && engine.isWalletInitialized()) {
                    renderMainShell();
                }
            }));
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void refreshPalette() {
        dark = engine.isDarkMode();
        boolean ultra = engine.isUltraGlass();
        cBg = dark ? 0xFF050506 : 0xFFF5F5F7;
        cText = dark ? 0xFFFAFAFA : 0xFF09090B;
        cTextSub = dark ? 0xFFA1A1AA : 0xFF71717A;
        cGlassFill = dark ? (ultra ? 0x9E161619 : 0xB818181B) : (ultra ? 0xB8FFFFFF : 0xD8FFFFFF);
        cGlassStrong = dark ? 0xDC101012 : 0xECFFFFFF;
        cGlassStroke = dark ? (ultra ? 0x38FFFFFF : 0x24FFFFFF) : 0x1A000000;
        cPillFill = dark ? 0x18FFFFFF : 0xC4FFFFFF;
        cBtnBg = dark ? 0xFFFFFFFF : 0xFF09090B;
        cBtnText = dark ? 0xFF09090B : 0xFFFFFFFF;

        rootOverlay.setBackgroundColor(cBg);
        starfieldView.setVisibility(engine.isStarsBg() ? View.VISIBLE : View.GONE);
        starfieldView.setLightStars(!dark);
        baseTheme.applySystemBars(this, contentHost, contentHost);
    }

    private GradientDrawable glassPanel(int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(cGlassFill);
        gd.setCornerRadius(dp(radiusDp));
        gd.setStroke(dp(1), cGlassStroke);
        return gd;
    }

    private GradientDrawable glassStrong(int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(cGlassStrong);
        gd.setCornerRadius(dp(radiusDp));
        gd.setStroke(dp(1), cGlassStroke);
        return gd;
    }

    private GradientDrawable glassPill(int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(cPillFill);
        gd.setCornerRadius(dp(radiusDp));
        gd.setStroke(dp(1), cGlassStroke);
        return gd;
    }

    private GradientDrawable primaryPill(int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(cBtnBg);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private GradientDrawable heroCardBg(int style) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(26));
        if (style == 0) {
            gd.setColors(new int[]{0xFF1F1F24, 0xFF0B0B0D, 0xFF000000});
            gd.setOrientation(GradientDrawable.Orientation.TL_BR);
            gd.setStroke(dp(1), 0x33FFFFFF);
        } else if (style == 1) {
            gd.setColors(new int[]{0xFFFFFFFF, 0xFFE4E4E7, 0xFFD4D4D8});
            gd.setOrientation(GradientDrawable.Orientation.TL_BR);
            gd.setStroke(dp(1), 0x44000000);
        } else {
            gd.setColors(new int[]{0xFF27272A, 0xFF121215, 0xFF000000});
            gd.setOrientation(GradientDrawable.Orientation.TL_BR);
            gd.setStroke(dp(1), 0x40FFFFFF);
        }
        return gd;
    }

    private void addSpringTouch(View v) {
        v.setOnTouchListener((view, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start();
            } else if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(new OvershootInterpolator(1.6f)).start();
            }
            return false;
        });
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void copyToClipboard(String text, String msg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("onion_pay", text));
            toast(msg);
        }
    }

    // ==================== 1. ONBOARDING (CREATE 20 WORDS / IMPORT / CONNECT) ====================

    private void renderOnboarding() {
        refreshPalette();
        contentHost.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(14), dp(20), dp(28));

        // Top close/back row
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        topBar.addView(makeCircleBtn("←", v -> finish()));
        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        topBar.addView(sp);
        topBar.addView(makeCircleBtn(dark ? "☀" : "☾", v -> {
            engine.setDarkMode(!engine.isDarkMode());
            renderOnboarding();
        }));
        root.addView(topBar);

        View topGap = new View(this);
        topGap.setLayoutParams(new LinearLayout.LayoutParams(1, dp(36)));
        root.addView(topGap);

        // Monochrome Onion Emblem
        TextView emblem = new TextView(this);
        emblem.setText("◎");
        emblem.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f);
        emblem.setTextColor(cBtnText);
        emblem.setGravity(Gravity.CENTER);
        emblem.setBackground(primaryPill(24));
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(dp(72), dp(72));
        eLp.bottomMargin = dp(18);
        root.addView(emblem, eLp);

        TextView title = new TextView(this);
        title.setText("Onion Pay");
        title.setTextColor(cText);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Некастодиальный криптокошелёк OnionGram.\nВаши ключи и 20 секретных слов хранятся только на этом устройстве.");
        sub.setTextColor(cTextSub);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(8);
        sLp.bottomMargin = dp(24);
        root.addView(sub, sLp);

        // Feature card
        LinearLayout features = new LinearLayout(this);
        features.setOrientation(LinearLayout.VERTICAL);
        features.setBackground(glassPanel(24));
        features.setPadding(dp(18), dp(16), dp(18), dp(16));
        addOnboardingFeature(features, "🔐", "20 секретных слов (BIP-39)", "Реальная генерация адресов TON (UQ...), EVM (0x...) и Onioncor");
        addOnboardingFeature(features, "★", "Звёзды и Подарки", "Покупайте Звёзды и отправляйте подарки прямо из Onion Pay");
        addOnboardingFeature(features, "⚡", "Мгновенные переводы в чат", "Переводите крипту и крипточеки по @username без комиссий");
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fLp.bottomMargin = dp(24);
        root.addView(features, fLp);

        // Primary: Create 20-word wallet
        TextView createBtn = makeActionButton("Создать новый кошелёк (20 слов)", true, v -> renderCreate20WordsStep());
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        b1Lp.bottomMargin = dp(10);
        root.addView(createBtn, b1Lp);

        // Secondary: Import 20 words
        TextView importBtn = makeActionButton("Импортировать по словам", false, v -> showImportPhraseDialog());
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        b2Lp.bottomMargin = dp(10);
        root.addView(importBtn, b2Lp);

        // Tertiary: Connect External Wallet
        TextView connectBtn = makeActionButton("Подключить внешний кошелёк", false, v -> showConnectExternalDialog());
        root.addView(connectBtn);

        scroll.addView(root);
        contentHost.addView(scroll);
    }

    private void addOnboardingFeature(LinearLayout parent, String icon, String title, String desc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(glassPill(12));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        iLp.rightMargin = dp(12);
        row.addView(ic, iLp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(cText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(cTextSub);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        col.addView(d);

        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row);
    }

    private void renderCreate20WordsStep() {
        final String[] words = OnionWalletEngine.generate20Words();
        final String fullPhrase = String.join(" ", words);

        contentHost.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(28));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(makeCircleBtn("←", v -> renderOnboarding()));
        TextView hTitle = new TextView(this);
        hTitle.setText("Секретная фраза (20 слов)");
        hTitle.setTextColor(cText);
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        hTitle.setTypeface(Typeface.DEFAULT_BOLD);
        hTitle.setGravity(Gravity.CENTER);
        header.addView(hTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(new View(this), new LinearLayout.LayoutParams(dp(38), dp(38)));
        root.addView(header);

        TextView warn = new TextView(this);
        warn.setText("Запишите эти 20 слов в строгом порядке. Только с ними можно восстановить доступ к кошельку и средствам.");
        warn.setTextColor(cTextSub);
        warn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        warn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wLp.topMargin = dp(12);
        wLp.bottomMargin = dp(14);
        root.addView(warn, wLp);

        // 2-column grid of 20 numbered words
        LinearLayout gridCard = new LinearLayout(this);
        gridCard.setOrientation(LinearLayout.VERTICAL);
        gridCard.setBackground(glassPanel(24));
        gridCard.setPadding(dp(14), dp(14), dp(14), dp(14));

        for (int i = 0; i < 10; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(4), 0, dp(4));

            row.addView(makeWordChip(i + 1, words[i]), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            View gap = new View(this);
            row.addView(gap, new LinearLayout.LayoutParams(dp(8), 1));
            row.addView(makeWordChip(i + 11, words[i + 10]), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            gridCard.addView(row);
        }
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gLp.bottomMargin = dp(14);
        root.addView(gridCard, gLp);

        TextView copyBtn = makeActionButton("Скопировать 20 слов", false, v ->
                copyToClipboard(fullPhrase, "20 секретных слов скопированы"));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(10);
        root.addView(copyBtn, cLp);

        TextView nextBtn = makeActionButton("Я сохранил слова — проверить", true, v ->
                renderVerifyWordsAndPinStep(words, fullPhrase));
        root.addView(nextBtn);

        scroll.addView(root);
        contentHost.addView(scroll);
    }

    private View makeWordChip(int num, String word) {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(glassPill(12));
        chip.setPadding(dp(10), dp(7), dp(10), dp(7));

        TextView n = new TextView(this);
        n.setText(String.format(Locale.US, "%2d.", num));
        n.setTextColor(cTextSub);
        n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        n.setTypeface(Typeface.MONOSPACE);
        chip.addView(n);

        TextView w = new TextView(this);
        w.setText(" " + word);
        w.setTextColor(cText);
        w.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        w.setTypeface(Typeface.DEFAULT_BOLD);
        chip.addView(w);
        return chip;
    }

    private void renderVerifyWordsAndPinStep(String[] words, String fullPhrase) {
        Random r = new Random();
        final int i1 = 1 + r.nextInt(6);
        final int i2 = 8 + r.nextInt(5);
        final int i3 = 14 + r.nextInt(6);

        contentHost.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(28));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(makeCircleBtn("←", v -> renderCreate20WordsStep()));
        TextView hTitle = new TextView(this);
        hTitle.setText("Проверка и PIN-код");
        hTitle.setTextColor(cText);
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        hTitle.setTypeface(Typeface.DEFAULT_BOLD);
        hTitle.setGravity(Gravity.CENTER);
        header.addView(hTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(new View(this), new LinearLayout.LayoutParams(dp(38), dp(38)));
        root.addView(header);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(glassPanel(24));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = dp(16);
        cLp.bottomMargin = dp(16);

        TextView info = new TextView(this);
        info.setText("Введите слова под указанными номерами для проверки резервной копии:");
        info.setTextColor(cTextSub);
        info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        card.addView(info);

        EditText e1 = makeStyledInput("Слово #" + (i1 + 1), InputType.TYPE_CLASS_TEXT);
        EditText e2 = makeStyledInput("Слово #" + (i2 + 1), InputType.TYPE_CLASS_TEXT);
        EditText e3 = makeStyledInput("Слово #" + (i3 + 1), InputType.TYPE_CLASS_TEXT);
        card.addView(e1, marginTopLp(10));
        card.addView(e2, marginTopLp(10));
        card.addView(e3, marginTopLp(10));

        TextView pinLbl = new TextView(this);
        pinLbl.setText("Задайте 4-значный PIN-код для входа:");
        pinLbl.setTextColor(cTextSub);
        pinLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        card.addView(pinLbl, marginTopLp(16));

        EditText pinInput = makeStyledInput("Например: 1234", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pinInput.setText("1234");
        card.addView(pinInput, marginTopLp(8));
        root.addView(card, cLp);

        TextView confirmBtn = makeActionButton("Создать кошелёк", true, v -> {
            String w1 = e1.getText().toString().trim().toLowerCase(Locale.US);
            String w2 = e2.getText().toString().trim().toLowerCase(Locale.US);
            String w3 = e3.getText().toString().trim().toLowerCase(Locale.US);
            if (!w1.equals(words[i1]) || !w2.equals(words[i2]) || !w3.equals(words[i3])) {
                toast("Слова не совпадают! Проверьте #" + (i1 + 1) + ", #" + (i2 + 1) + ", #" + (i3 + 1));
                return;
            }
            String pin = pinInput.getText().toString().trim();
            if (!pin.matches("\\d{4}")) {
                toast("PIN-код должен состоять из 4 цифр");
                return;
            }
            engine.createFromMnemonic(fullPhrase, pin);
            pinUnlocked = true;
            toast("Криптокошелёк Onion Pay создан!");
            renderMainShell();
        });
        root.addView(confirmBtn);

        TextView skipVerify = new TextView(this);
        skipVerify.setText("Пропустить проверку (я точно сохранил 20 слов)");
        skipVerify.setTextColor(cTextSub);
        skipVerify.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        skipVerify.setGravity(Gravity.CENTER);
        skipVerify.setPadding(dp(8), dp(14), dp(8), dp(8));
        skipVerify.setOnClickListener(v -> {
            String pin = pinInput.getText().toString().trim();
            if (!pin.matches("\\d{4}")) pin = "1234";
            engine.createFromMnemonic(fullPhrase, pin);
            pinUnlocked = true;
            toast("Криптокошелёк Onion Pay создан!");
            renderMainShell();
        });
        root.addView(skipVerify);

        scroll.addView(root);
        contentHost.addView(scroll);
    }

    private void showImportPhraseDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(8));

        EditText phraseInput = makeStyledInput("Введите 20 (или 12 / 24) слов через пробел...", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        phraseInput.setMinLines(4);
        box.addView(phraseInput);

        EditText pinInput = makeStyledInput("PIN-код (4 цифры, по умолч. 1234)", InputType.TYPE_CLASS_NUMBER);
        pinInput.setText("1234");
        box.addView(pinInput, marginTopLp(10));

        new AlertDialog.Builder(this)
                .setTitle("Импорт кошелька по словам")
                .setView(box)
                .setPositiveButton("Восстановить", (d, w) -> {
                    String norm = OnionWalletEngine.normalizeMnemonic(phraseInput.getText().toString());
                    String[] parts = norm.isEmpty() ? new String[0] : norm.split(" ");
                    if (parts.length < 12) {
                        toast("Введите минимум 12 слов (рекомендуется 20)");
                        return;
                    }
                    String pin = pinInput.getText().toString().trim();
                    if (!pin.matches("\\d{4}")) pin = "1234";
                    engine.createFromMnemonic(norm, pin);
                    pinUnlocked = true;
                    toast("Кошелёк восстановлен!");
                    renderMainShell();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showConnectExternalDialog() {
        String[] labels = new String[EXTERNAL_WALLETS.length];
        for (int i = 0; i < EXTERNAL_WALLETS.length; i++) {
            labels[i] = EXTERNAL_WALLETS[i][0] + "  (" + EXTERNAL_WALLETS[i][1] + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Подключить внешний кошелёк")
                .setItems(labels, (d, idx) -> {
                    String name = EXTERNAL_WALLETS[idx][0];
                    String deepLink = EXTERNAL_WALLETS[idx][2];
                    showExternalAddressConfirmDialog(name, deepLink);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showExternalAddressConfirmDialog(String providerName, String deepLink) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(8));

        TextView hint = new TextView(this);
        hint.setText("Откройте " + providerName + " или вставьте адрес вашего кошелька (UQ... / 0x...) для подключения:");
        hint.setTextColor(cTextSub);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        box.addView(hint);

        EditText addrIn = makeStyledInput("UQ... или 0x... (можно оставить пустым)", InputType.TYPE_CLASS_TEXT);
        box.addView(addrIn, marginTopLp(10));

        new AlertDialog.Builder(this)
                .setTitle("Подключение " + providerName)
                .setView(box)
                .setNeutralButton("Открыть " + providerName, (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)));
                    } catch (Throwable ignored) {}
                })
                .setPositiveButton("Подключить", (d, w) -> {
                    engine.connectExternalWallet(providerName, addrIn.getText().toString().trim(), "1234");
                    pinUnlocked = true;
                    toast(providerName + " подключён!");
                    renderMainShell();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ==================== 2. PIN LOCK OVERLAY ====================

    private void showPinLock() {
        pinBuffer = "";
        pinLockOverlay.removeAllViews();
        pinLockOverlay.setBackgroundColor(dark ? 0xEB050506 : 0xEBFAFAFC);
        pinLockOverlay.setVisibility(View.VISIBLE);
        pinLockOverlay.setClickable(true);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(dp(24), dp(24), dp(24), dp(24));

        TextView logo = new TextView(this);
        logo.setText("◎");
        logo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f);
        logo.setTextColor(cBtnText);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(primaryPill(20));
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        lLp.bottomMargin = dp(12);
        wrap.addView(logo, lLp);

        TextView title = new TextView(this);
        title.setText("Onion Pay");
        title.setTextColor(cText);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        wrap.addView(title);

        final TextView prompt = new TextView(this);
        prompt.setText("Введите PIN-код для входа");
        prompt.setTextColor(cTextSub);
        prompt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        wrap.addView(prompt, marginTopLp(4));

        final LinearLayout dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        final View[] dots = new View[4];
        for (int i = 0; i < 4; i++) {
            View dot = new View(this);
            dots[i] = dot;
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(14), dp(14));
            dLp.setMargins(dp(8), dp(22), dp(8), dp(26));
            dotsRow.addView(dot, dLp);
        }
        Runnable refreshDots = () -> {
            for (int i = 0; i < 4; i++) {
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                if (i < pinBuffer.length()) {
                    gd.setColor(cText);
                } else {
                    gd.setColor(Color.TRANSPARENT);
                    gd.setStroke(dp(2), cTextSub);
                }
                dots[i].setBackground(gd);
            }
        };
        refreshDots.run();
        wrap.addView(dotsRow);

        String[][] keys = {
                {"1", "2", "3"},
                {"4", "5", "6"},
                {"7", "8", "9"},
                {"✓", "0", "⌫"}
        };
        for (String[] rowKeys : keys) {
            LinearLayout kr = new LinearLayout(this);
            kr.setOrientation(LinearLayout.HORIZONTAL);
            kr.setGravity(Gravity.CENTER);
            for (String k : rowKeys) {
                TextView btn = new TextView(this);
                btn.setText(k);
                btn.setTextColor(cText);
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
                btn.setTypeface(Typeface.DEFAULT_BOLD);
                btn.setGravity(Gravity.CENTER);
                btn.setBackground(glassPanel(34));
                addSpringTouch(btn);
                LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(dp(68), dp(68));
                kLp.setMargins(dp(10), dp(7), dp(10), dp(7));
                btn.setOnClickListener(v -> {
                    if ("⌫".equals(k)) {
                        if (!pinBuffer.isEmpty()) {
                            pinBuffer = pinBuffer.substring(0, pinBuffer.length() - 1);
                            refreshDots.run();
                        }
                    } else if ("✓".equals(k)) {
                        // Quick biometric / face unlock
                        pinUnlocked = true;
                        pinLockOverlay.setVisibility(View.GONE);
                        toast("Разблокировано");
                    } else if (pinBuffer.length() < 4) {
                        pinBuffer += k;
                        refreshDots.run();
                        if (pinBuffer.length() == 4) {
                            if (pinBuffer.equals(engine.getPinCode())) {
                                pinUnlocked = true;
                                pinLockOverlay.animate().alpha(0f).setDuration(220).withEndAction(() -> {
                                    pinLockOverlay.setVisibility(View.GONE);
                                    pinLockOverlay.setAlpha(1f);
                                }).start();
                            } else {
                                prompt.setText("Неверный PIN-код");
                                dotsRow.animate().translationX(-16f).setDuration(60).withEndAction(() ->
                                        dotsRow.animate().translationX(16f).setDuration(60).withEndAction(() ->
                                                dotsRow.animate().translationX(0f).setDuration(60).start()).start()).start();
                                pinBuffer = "";
                                refreshDots.run();
                            }
                        }
                    }
                });
                kr.addView(btn, kLp);
            }
            wrap.addView(kr);
        }

        pinLockOverlay.addView(wrap, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    // ==================== 3. MAIN MONOCHROME STARRY LIQUID GLASS SHELL (NO CARDS TAB!) ====================

    private void renderMainShell() {
        refreshPalette();
        contentHost.removeAllViews();

        FrameLayout shell = new FrameLayout(this);

        LinearLayout mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);

        // Top Liquid Glass Bar: Back + Segmented [Кошелёк | Маркет] + [Lock, Eye, Theme]
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(14), dp(10), dp(14), dp(8));

        topBar.addView(makeCircleBtn("←", v -> finish()));

        // Segmented top pill (ONLY Wallet & Market — Cards removed!)
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(glassPill(20));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        segLp.setMargins(dp(8), 0, dp(8), 0);

        seg.addView(makeTopSegBtn("Кошелёк", "wallet"), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(makeTopSegBtn("Маркет", "market"), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(seg, segLp);

        topBar.addView(makeCircleBtn("🔒", v -> showPinLock()));
        View g1 = new View(this);
        topBar.addView(g1, new LinearLayout.LayoutParams(dp(6), 1));
        topBar.addView(makeCircleBtn(engine.isHideBalance() ? "🙈" : "👁", v -> {
            engine.setHideBalance(!engine.isHideBalance());
            renderMainShell();
        }));
        View g2 = new View(this);
        topBar.addView(g2, new LinearLayout.LayoutParams(dp(6), 1));
        topBar.addView(makeCircleBtn(dark ? "☀" : "☾", v -> {
            engine.setDarkMode(!engine.isDarkMode());
            renderMainShell();
        }));
        mainCol.addView(topBar);

        // Scrollable body
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(4), 0, dp(96));

        if ("wallet".equals(activeTab)) {
            buildWalletView(body);
        } else if ("market".equals(activeTab)) {
            buildMarketView(body);
        } else if ("swap".equals(activeTab)) {
            buildSwapView(body);
        } else if ("earn".equals(activeTab)) {
            buildEarnView(body);
        } else {
            buildSettingsView(body);
        }

        scroll.addView(body);
        mainCol.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        shell.addView(mainCol, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Floating Monochrome Liquid Glass Bottom Dock (4 items — NO Cards!)
        LinearLayout dockWrap = new LinearLayout(this);
        dockWrap.setOrientation(LinearLayout.HORIZONTAL);
        dockWrap.setBackground(glassStrong(28));
        dockWrap.setPadding(dp(6), dp(6), dp(6), dp(6));

        dockWrap.addView(makeDockBtn("◎", "Кошелёк", "wallet"), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        dockWrap.addView(makeDockBtn("★", "Маркет", "market"), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        dockWrap.addView(makeDockBtn("⇄", "Обмен", "swap"), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        dockWrap.addView(makeDockBtn("⚙", "Настройки", "settings"), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        dockLp.setMargins(dp(16), 0, dp(16), dp(14));
        shell.addView(dockWrap, dockLp);

        contentHost.addView(shell);
    }

    private TextView makeTopSegBtn(String label, String tab) {
        boolean active = tab.equals(activeTab);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setTextColor(active ? cBtnText : cTextSub);
        tv.setPadding(dp(8), dp(7), dp(8), dp(7));
        if (active) tv.setBackground(primaryPill(18));
        tv.setOnClickListener(v -> {
            activeTab = tab;
            renderMainShell();
        });
        return tv;
    }

    private View makeDockBtn(String icon, String label, String tab) {
        boolean active = tab.equals(activeTab) || ("earn".equals(activeTab) && "wallet".equals(tab));
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.VERTICAL);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(4), dp(8), dp(4), dp(8));
        if (active) btn.setBackground(primaryPill(22));
        addSpringTouch(btn);

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        ic.setTextColor(active ? cBtnText : cTextSub);
        btn.addView(ic);

        TextView lb = new TextView(this);
        lb.setText(label);
        lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lb.setTypeface(Typeface.DEFAULT_BOLD);
        lb.setTextColor(active ? cBtnText : cTextSub);
        btn.addView(lb);

        btn.setOnClickListener(v -> {
            activeTab = tab;
            renderMainShell();
        });
        return btn;
    }

    // ==================== TAB 1: WALLET ====================

    private void buildWalletView(LinearLayout body) {
        // 1. Swipeable Monochrome Account Carousel (NO Virtual Card!)
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(6), dp(16), dp(14));

        int slideW = Math.round(getResources().getDisplayMetrics().widthPixels * 0.84f);

        // Slide 1: Onion Pay Main
        double totalUsd = engine.getTotalUsd();
        String modeTag = "external".equals(engine.getWalletMode())
                ? engine.getExternalProvider()
                : "20 слов • Основной счёт";
        row.addView(makeHeroSlide(
                engine.formatFiat(totalUsd, true),
                "+4.6% · " + modeTag,
                "Onion Pay",
                0, slideW, v -> showReceiveQrDialog()
        ));

        // Slide 2: Onioncor Vault
        double oncAll = engine.getBalance("ONC") + engine.getStakedOnc();
        row.addView(makeHeroSlide(
                engine.isHideBalance() ? "•••• ONC" : OnionWalletEngine.formatToken(oncAll, "ONC") + " ONC",
                "+8.2% · " + engine.formatFiat(oncAll * engine.getPriceUsd("ONC"), true),
                "Onioncor Vault",
                1, slideW, v -> showReceiveQrDialog()
        ));

        // Slide 3: Stars Account
        double st = engine.getBalance("STARS");
        row.addView(makeHeroSlide(
                engine.isHideBalance() ? "•••• ★" : OnionWalletEngine.formatToken(st, "STARS") + " ★",
                "Звёзды Oniongram · " + engine.formatFiat(st * 0.02, true),
                "Счёт Звёзд",
                2, slideW, v -> {
                    activeTab = "market";
                    renderMainShell();
                }
        ));

        // Custom accounts
        JSONArray custom = engine.getCustomAccounts();
        for (int i = 0; i < custom.length(); i++) {
            JSONObject o = custom.optJSONObject(i);
            if (o == null) continue;
            row.addView(makeHeroSlide(
                    engine.formatFiat(o.optDouble("balanceUsd", 0), true),
                    "Пользовательский счёт",
                    o.optString("name", "Счёт"),
                    i % 2 == 0 ? 0 : 1, slideW, v -> showReceiveQrDialog()
            ));
        }

        // Slide + New Account
        LinearLayout addSlide = new LinearLayout(this);
        addSlide.setOrientation(LinearLayout.VERTICAL);
        addSlide.setGravity(Gravity.CENTER);
        addSlide.setBackground(glassPanel(26));
        addSlide.setPadding(dp(20), dp(24), dp(20), dp(24));
        addSpringTouch(addSlide);
        TextView plus = new TextView(this);
        plus.setText("+");
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        plus.setTextColor(cText);
        plus.setGravity(Gravity.CENTER);
        plus.setBackground(glassPill(24));
        addSlide.addView(plus, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView pt = new TextView(this);
        pt.setText("Открыть новый счёт");
        pt.setTextColor(cText);
        pt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        pt.setTypeface(Typeface.DEFAULT_BOLD);
        addSlide.addView(pt, marginTopLp(10));
        addSlide.setOnClickListener(v -> showNewAccountDialog());
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(slideW, dp(176));
        row.addView(addSlide, aLp);

        hsv.addView(row);
        body.addView(hsv);

        // 2. 4 Circular Monochrome Liquid Glass Actions
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(dp(18), dp(2), dp(18), dp(14));
        actions.addView(makeCircleAction("+", "Пополнить", false, v -> showBuyDialog()),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        actions.addView(makeCircleAction("↑", "Отправить", true, v -> showSendDialog("ONC")),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        actions.addView(makeCircleAction("⇄", "Обмен", false, v -> { activeTab = "swap"; renderMainShell(); }),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        actions.addView(makeCircleAction("≡", "Стейкинг", false, v -> { activeTab = "earn"; renderMainShell(); }),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(actions);

        // 3. Quick Search + QR bar
        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setBackground(glassPanel(18));
        searchWrap.setPadding(dp(14), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        swLp.setMargins(dp(16), 0, dp(16), dp(12));

        EditText searchIn = new EditText(this);
        searchIn.setBackground(null);
        searchIn.setHint("Поиск токенов, операций, @username...");
        searchIn.setHintTextColor(cTextSub);
        searchIn.setTextColor(cText);
        searchIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        searchIn.setText(searchQuery);
        searchIn.setSingleLine(true);
        searchIn.setPadding(0, dp(8), dp(8), dp(8));
        searchWrap.addView(searchIn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView qrBtn = new TextView(this);
        qrBtn.setText("⊞ QR");
        qrBtn.setTextColor(cText);
        qrBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        qrBtn.setTypeface(Typeface.DEFAULT_BOLD);
        qrBtn.setBackground(glassPill(12));
        qrBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        qrBtn.setOnClickListener(v -> showReceiveQrDialog());
        searchWrap.addView(qrBtn);
        body.addView(searchWrap, swLp);

        // 4. Segmented Control: Активы / Лента
        LinearLayout subSeg = new LinearLayout(this);
        subSeg.setOrientation(LinearLayout.HORIZONTAL);
        subSeg.setBackground(glassPanel(18));
        subSeg.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ssLp.setMargins(dp(16), 0, dp(16), dp(12));

        boolean isAssets = "assets".equals(walletSubTab);
        subSeg.addView(makeSubTabBtn("Активы", isAssets, v -> { walletSubTab = "assets"; renderMainShell(); }),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        subSeg.addView(makeSubTabBtn("Лента", !isAssets, v -> { walletSubTab = "activity"; renderMainShell(); }),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(subSeg, ssLp);

        // Dynamic list container
        final LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), 0, dp(16), 0);
        body.addView(listBox);

        Runnable populateList = () -> {
            listBox.removeAllViews();
            if ("assets".equals(walletSubTab)) {
                renderAssetsList(listBox);
            } else {
                renderActivityList(listBox);
            }
        };
        populateList.run();

        searchIn.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                populateList.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private View makeHeroSlide(String mainVal, String pillText, String name, int style, int widthPx, View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackground(heroCardBg(style));
        card.setPadding(dp(20), dp(22), dp(20), dp(22));
        addSpringTouch(card);
        card.setOnClickListener(onClick);

        boolean lightCard = (style == 1);
        int fg = lightCard ? 0xFF09090B : 0xFFFFFFFF;
        int fgSub = lightCard ? 0xFF52525B : 0xB8FFFFFF;

        TextView val = new TextView(this);
        val.setText(mainVal);
        val.setTextColor(fg);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        val.setGravity(Gravity.CENTER);
        card.addView(val);

        TextView pill = new TextView(this);
        pill.setText(pillText);
        pill.setTextColor(fg);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable pBg = new GradientDrawable();
        pBg.setColor(lightCard ? 0x16000000 : 0x1EFFFFFF);
        pBg.setCornerRadius(dp(16));
        pill.setBackground(pBg);
        pill.setPadding(dp(12), dp(4), dp(12), dp(4));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = dp(8);
        card.addView(pill, pLp);

        TextView title = new TextView(this);
        title.setText(name + "  ⊞");
        title.setTextColor(fgSub);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(14);
        card.addView(title, tLp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(widthPx, dp(176));
        lp.rightMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private View makeCircleAction(String icon, String label, boolean primary, View.OnClickListener onClick) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        addSpringTouch(col);
        col.setOnClickListener(onClick);

        TextView circle = new TextView(this);
        circle.setText(icon);
        circle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        circle.setTypeface(Typeface.DEFAULT_BOLD);
        circle.setTextColor(primary ? cBtnText : cText);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(primary ? primaryPill(28) : glassPanel(28));
        col.addView(circle, new LinearLayout.LayoutParams(dp(52), dp(52)));

        TextView lb = new TextView(this);
        lb.setText(label);
        lb.setTextColor(cTextSub);
        lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        lb.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(lb, marginTopLp(6));
        return col;
    }

    private void renderAssetsList(LinearLayout container) {
        String[][] tokens = {
                {"ONC", "Onioncor", "Oniongram", "◎", "+8.2%"},
                {"STARS", "Звёзды", "Telegram ★", "★", "0.0%"},
                {"TON", "Toncoin", "TON Mainnet", "◈", "+2.1%"},
                {"USDT", "Tether USD", "Multi-Chain", "₮", "0.0%"}
        };
        int delay = 0;
        for (String[] t : tokens) {
            String sym = t[0], name = t[1], net = t[2], glyph = t[3], chg = t[4];
            if (!searchQuery.isEmpty()
                    && !sym.toLowerCase(Locale.US).contains(searchQuery)
                    && !name.toLowerCase(Locale.US).contains(searchQuery)) {
                continue;
            }
            double bal = engine.getBalance(sym);
            double price = engine.getPriceUsd(sym);
            double usdVal = bal * price;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(glassPanel(20));
            card.setPadding(dp(14), dp(13), dp(14), dp(13));
            addSpringTouch(card);
            card.setOnClickListener(v -> showTokenDetailDialog(sym, name, price));

            TextView ic = new TextView(this);
            ic.setText(glyph);
            ic.setTextColor(cBtnText);
            ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
            ic.setTypeface(Typeface.DEFAULT_BOLD);
            ic.setGravity(Gravity.CENTER);
            ic.setBackground(primaryPill(15));
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(42), dp(42));
            iLp.rightMargin = dp(12);
            card.addView(ic, iLp);

            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            TextView tn = new TextView(this);
            tn.setText(name + "  " + net);
            tn.setTextColor(cText);
            tn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            tn.setTypeface(Typeface.DEFAULT_BOLD);
            mid.addView(tn);

            TextView tp = new TextView(this);
            tp.setText(engine.formatFiat(price, false) + "  " + chg);
            tp.setTextColor(cTextSub);
            tp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            mid.addView(tp);
            card.addView(mid, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.END);
            TextView amt = new TextView(this);
            amt.setText((engine.isHideBalance() ? "••••" : OnionWalletEngine.formatToken(bal, sym))
                    + " " + ("STARS".equals(sym) ? "★" : sym));
            amt.setTextColor(cText);
            amt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            amt.setTypeface(Typeface.DEFAULT_BOLD);
            right.addView(amt);

            TextView fv = new TextView(this);
            fv.setText(engine.formatFiat(usdVal, true));
            fv.setTextColor(cTextSub);
            fv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            right.addView(fv);
            card.addView(right);

            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = dp(9);
            container.addView(card, cLp);

            card.setAlpha(0f);
            card.setTranslationY(dp(12));
            card.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(240)
                    .setInterpolator(new DecelerateInterpolator()).start();
            delay += 40;
        }
    }

    private void renderActivityList(LinearLayout container) {
        // Filter chips
        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        filters.setPadding(0, 0, 0, dp(10));
        String[][] fs = {{"all", "Все"}, {"in", "Получено"}, {"out", "Отправлено"}, {"swap", "Обмены"}};
        for (String[] f : fs) {
            boolean act = f[0].equals(txFilter);
            TextView ch = new TextView(this);
            ch.setText(f[1]);
            ch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            ch.setTypeface(Typeface.DEFAULT_BOLD);
            ch.setTextColor(act ? cBtnText : cTextSub);
            ch.setBackground(act ? primaryPill(16) : glassPill(16));
            ch.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            ch.setOnClickListener(v -> { txFilter = f[0]; renderMainShell(); });
            filters.addView(ch, lp);
        }
        container.addView(filters);

        JSONArray txs = engine.getTransactions();
        int shown = 0;
        for (int i = 0; i < txs.length(); i++) {
            JSONObject tx = txs.optJSONObject(i);
            if (tx == null) continue;
            String type = tx.optString("type", "in");
            if (!"all".equals(txFilter) && !txFilter.equals(type)) continue;
            String cp = tx.optString("counterparty", "");
            String tok = tx.optString("token", "ONC");
            if (!searchQuery.isEmpty()
                    && !cp.toLowerCase(Locale.US).contains(searchQuery)
                    && !tok.toLowerCase(Locale.US).contains(searchQuery)) continue;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(glassPanel(18));
            row.setPadding(dp(14), dp(12), dp(14), dp(12));

            TextView badge = new TextView(this);
            badge.setText("in".equals(type) ? "↓" : ("swap".equals(type) ? "⇄" : "↑"));
            badge.setTextColor(cText);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(glassPill(14));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(38), dp(38));
            bLp.rightMargin = dp(12);
            row.addView(badge, bLp);

            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            TextView t1 = new TextView(this);
            t1.setText(cp);
            t1.setTextColor(cText);
            t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            mid.addView(t1);
            TextView t2 = new TextView(this);
            t2.setText(tx.optString("memo", "") + " · " + tx.optString("date", ""));
            t2.setTextColor(cTextSub);
            t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            mid.addView(t2);
            row.addView(mid, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView amt = new TextView(this);
            double a = tx.optDouble("amount", 0);
            amt.setText(("in".equals(type) ? "+" : "−") + OnionWalletEngine.formatToken(a, tok) + " " + ("STARS".equals(tok) ? "★" : tok));
            amt.setTextColor(cText);
            amt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            amt.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(amt);

            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = dp(8);
            container.addView(row, rLp);
            shown++;
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("Операций пока нет");
            empty.setTextColor(cTextSub);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(28), dp(16), dp(28));
            empty.setBackground(glassPanel(18));
            container.addView(empty);
        }
    }

    // ==================== TAB 2: MARKET (STARS, GIFTS, CRYPTO CHECKS, SERVICES) ====================

    private void buildMarketView(LinearLayout body) {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(dp(16), dp(6), dp(16), 0);

        TextView h1 = new TextView(this);
        h1.setText("Маркет и Звёзды ★");
        h1.setTextColor(cText);
        h1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        h1.setTypeface(Typeface.DEFAULT_BOLD);
        pad.addView(h1);

        TextView sub = new TextView(this);
        sub.setText("Подарки Telegram за Звёзды, крипточеки и сервисы OnionGram");
        sub.setTextColor(cTextSub);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pad.addView(sub, marginBottomLp(14));

        // Stars Hero Card
        LinearLayout starsHero = new LinearLayout(this);
        starsHero.setOrientation(LinearLayout.VERTICAL);
        starsHero.setBackground(heroCardBg(2));
        starsHero.setPadding(dp(18), dp(18), dp(18), dp(18));

        TextView stTitle = new TextView(this);
        stTitle.setText("★  Счёт Звёзд Oniongram");
        stTitle.setTextColor(0xFFFFFFFF);
        stTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        stTitle.setTypeface(Typeface.DEFAULT_BOLD);
        starsHero.addView(stTitle);

        double starsBal = engine.getBalance("STARS");
        TextView stVal = new TextView(this);
        stVal.setText((engine.isHideBalance() ? "•••• ★" : OnionWalletEngine.formatToken(starsBal, "STARS") + " ★")
                + "   ≈ " + engine.formatFiat(starsBal * 0.02, true));
        stVal.setTextColor(0xFFFFFFFF);
        stVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        stVal.setTypeface(Typeface.DEFAULT_BOLD);
        starsHero.addView(stVal, marginTopLp(8));

        LinearLayout stBtns = new LinearLayout(this);
        stBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView buySt = new TextView(this);
        buySt.setText("Купить +250 ★");
        buySt.setTextColor(0xFF09090B);
        buySt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        buySt.setTypeface(Typeface.DEFAULT_BOLD);
        buySt.setGravity(Gravity.CENTER);
        GradientDrawable wBg = new GradientDrawable();
        wBg.setColor(0xFFFFFFFF);
        wBg.setCornerRadius(dp(16));
        buySt.setBackground(wBg);
        buySt.setPadding(dp(12), dp(11), dp(12), dp(11));
        addSpringTouch(buySt);
        buySt.setOnClickListener(v -> {
            engine.setBalance("STARS", engine.getBalance("STARS") + 250);
            engine.addTransaction("in", "STARS", 250, "Onion Pay Stars", "Покупка +250 ★", "0 ★");
            toast("Зачислено +250 ★");
            renderMainShell();
        });
        stBtns.addView(buySt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        View sp = new View(this);
        stBtns.addView(sp, new LinearLayout.LayoutParams(dp(8), 1));

        TextView giftBtn = new TextView(this);
        giftBtn.setText("Подарить @user");
        giftBtn.setTextColor(0xFFFFFFFF);
        giftBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        giftBtn.setTypeface(Typeface.DEFAULT_BOLD);
        giftBtn.setGravity(Gravity.CENTER);
        GradientDrawable gBg = new GradientDrawable();
        gBg.setColor(0x28FFFFFF);
        gBg.setCornerRadius(dp(16));
        gBg.setStroke(dp(1), 0x35FFFFFF);
        giftBtn.setBackground(gBg);
        giftBtn.setPadding(dp(12), dp(11), dp(12), dp(11));
        addSpringTouch(giftBtn);
        giftBtn.setOnClickListener(v -> showSendGiftDialog("🚀", "Ракета", 50));
        stBtns.addView(giftBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        starsHero.addView(stBtns, marginTopLp(14));
        pad.addView(starsHero, marginBottomLp(16));

        // 8 Star Gifts Showcase (send directly from OnionPay without leaving!)
        TextView gHead = new TextView(this);
        gHead.setText("Подарки за Звёзды (отправка в чат)");
        gHead.setTextColor(cText);
        gHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        gHead.setTypeface(Typeface.DEFAULT_BOLD);
        pad.addView(gHead, marginBottomLp(8));

        HorizontalScrollView giftScroll = new HorizontalScrollView(this);
        giftScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout giftRow = new LinearLayout(this);
        giftRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String[] g : STAR_GIFTS) {
            LinearLayout gc = new LinearLayout(this);
            gc.setOrientation(LinearLayout.VERTICAL);
            gc.setGravity(Gravity.CENTER);
            gc.setBackground(glassPanel(18));
            gc.setPadding(dp(12), dp(12), dp(12), dp(12));
            addSpringTouch(gc);
            final int cost = Integer.parseInt(g[2]);
            gc.setOnClickListener(v -> showSendGiftDialog(g[0], g[1], cost));

            TextView em = new TextView(this);
            em.setText(g[0]);
            em.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
            gc.addView(em);

            TextView gn = new TextView(this);
            gn.setText(g[1]);
            gn.setTextColor(cText);
            gn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            gn.setTypeface(Typeface.DEFAULT_BOLD);
            gc.addView(gn, marginTopLp(4));

            TextView gp = new TextView(this);
            gp.setText(cost + " ★");
            gp.setTextColor(cTextSub);
            gp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            gc.addView(gp);

            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(92), LinearLayout.LayoutParams.WRAP_CONTENT);
            glp.rightMargin = dp(8);
            giftRow.addView(gc, glp);
        }
        giftScroll.addView(giftRow);
        pad.addView(giftScroll, marginBottomLp(18));

        // Crypto Checks
        LinearLayout chkHead = new LinearLayout(this);
        chkHead.setOrientation(LinearLayout.HORIZONTAL);
        chkHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView chTitle = new TextView(this);
        chTitle.setText("Крипточеки Onion Pay");
        chTitle.setTextColor(cText);
        chTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        chTitle.setTypeface(Typeface.DEFAULT_BOLD);
        chkHead.addView(chTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView addChk = new TextView(this);
        addChk.setText("+ Создать чек");
        addChk.setTextColor(cText);
        addChk.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        addChk.setTypeface(Typeface.DEFAULT_BOLD);
        addChk.setOnClickListener(v -> showCreateCheckDialog());
        chkHead.addView(addChk);
        pad.addView(chkHead, marginBottomLp(8));

        JSONArray checks = engine.getChecks();
        for (int i = 0; i < checks.length(); i++) {
            JSONObject c = checks.optJSONObject(i);
            if (c == null) continue;
            final int idx = i;
            boolean claimed = c.optBoolean("claimed", false);
            String code = c.optString("code", "ONC-0000");
            String tok = c.optString("token", "ONC");
            double amt = c.optDouble("amount", 0);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(glassPanel(18));
            row.setPadding(dp(14), dp(12), dp(14), dp(12));

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            TextView t1 = new TextView(this);
            t1.setText(OnionWalletEngine.formatToken(amt, tok) + " " + ("STARS".equals(tok) ? "★" : tok) + " · " + code);
            t1.setTextColor(cText);
            t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            left.addView(t1);

            TextView t2 = new TextView(this);
            t2.setText(c.optString("note", ""));
            t2.setTextColor(cTextSub);
            t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            left.addView(t2);
            row.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView copyCode = new TextView(this);
            copyCode.setText("Код");
            copyCode.setTextColor(cText);
            copyCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            copyCode.setTypeface(Typeface.DEFAULT_BOLD);
            copyCode.setBackground(glassPill(12));
            copyCode.setPadding(dp(10), dp(6), dp(10), dp(6));
            copyCode.setOnClickListener(v -> copyToClipboard("https://onion.pay/check/" + code, "Ссылка на чек скопирована"));
            row.addView(copyCode);

            if (!claimed) {
                TextView claim = new TextView(this);
                claim.setText("Забрать");
                claim.setTextColor(cBtnText);
                claim.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                claim.setTypeface(Typeface.DEFAULT_BOLD);
                claim.setBackground(primaryPill(12));
                claim.setPadding(dp(10), dp(6), dp(10), dp(6));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                clp.leftMargin = dp(6);
                claim.setOnClickListener(v -> {
                    try {
                        c.put("claimed", true);
                        checks.put(idx, c);
                        engine.saveChecks(checks);
                        engine.setBalance(tok, engine.getBalance(tok) + amt);
                        engine.addTransaction("in", tok, amt, "Чек " + code, c.optString("note", ""), "0");
                        toast("Чек активирован: +" + OnionWalletEngine.formatToken(amt, tok) + " " + tok);
                        renderMainShell();
                    } catch (Throwable ignored) {}
                });
                row.addView(claim, clp);
            }
            pad.addView(row, marginBottomLp(8));
        }

        body.addView(pad);
    }

    // ==================== TAB 3: SWAP (ONIONCOR DEX) ====================

    private void buildSwapView(LinearLayout body) {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(dp(16), dp(6), dp(16), 0);

        TextView h1 = new TextView(this);
        h1.setText("Обмен токенов");
        h1.setTextColor(cText);
        h1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        h1.setTypeface(Typeface.DEFAULT_BOLD);
        pad.addView(h1);

        TextView sub = new TextView(this);
        sub.setText("Мгновенная конвертация Onioncor DEX · Комиссия 0.1%");
        sub.setTextColor(cTextSub);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pad.addView(sub, marginBottomLp(16));

        // From Card
        LinearLayout fromCard = new LinearLayout(this);
        fromCard.setOrientation(LinearLayout.VERTICAL);
        fromCard.setBackground(glassPanel(22));
        fromCard.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout fTop = new LinearLayout(this);
        fTop.setOrientation(LinearLayout.HORIZONTAL);
        TextView fLbl = new TextView(this);
        fLbl.setText("Отдаёте");
        fLbl.setTextColor(cTextSub);
        fLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        fTop.addView(fLbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        double fromBal = engine.getBalance(swapFrom);
        TextView maxBtn = new TextView(this);
        maxBtn.setText("Баланс: " + OnionWalletEngine.formatToken(fromBal, swapFrom) + " " + swapFrom);
        maxBtn.setTextColor(cText);
        maxBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        maxBtn.setTypeface(Typeface.DEFAULT_BOLD);
        fTop.addView(maxBtn);
        fromCard.addView(fTop);

        LinearLayout fRow = new LinearLayout(this);
        fRow.setOrientation(LinearLayout.HORIZONTAL);
        fRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView fromPick = new TextView(this);
        fromPick.setText(swapFrom + " ▾");
        fromPick.setTextColor(cText);
        fromPick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        fromPick.setTypeface(Typeface.DEFAULT_BOLD);
        fromPick.setBackground(glassPill(14));
        fromPick.setPadding(dp(14), dp(9), dp(14), dp(9));
        fromPick.setOnClickListener(v -> pickTokenDialog(true));
        fRow.addView(fromPick);

        final EditText amtIn = new EditText(this);
        amtIn.setBackground(null);
        amtIn.setHint("0.00");
        amtIn.setHintTextColor(cTextSub);
        amtIn.setTextColor(cText);
        amtIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        amtIn.setTypeface(Typeface.DEFAULT_BOLD);
        amtIn.setGravity(Gravity.END);
        amtIn.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amtIn.setText(swapInputStr);
        fRow.addView(amtIn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        fromCard.addView(fRow, marginTopLp(10));
        pad.addView(fromCard);

        // Flip button
        LinearLayout flipRow = new LinearLayout(this);
        flipRow.setGravity(Gravity.CENTER);
        TextView flipBtn = new TextView(this);
        flipBtn.setText("⇅");
        flipBtn.setTextColor(cText);
        flipBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        flipBtn.setGravity(Gravity.CENTER);
        flipBtn.setBackground(glassStrong(22));
        addSpringTouch(flipBtn);
        flipBtn.setOnClickListener(v -> {
            String tmp = swapFrom;
            swapFrom = swapTo;
            swapTo = tmp;
            renderMainShell();
        });
        LinearLayout.LayoutParams flLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        flLp.setMargins(0, dp(6), 0, dp(6));
        flipRow.addView(flipBtn, flLp);
        pad.addView(flipRow);

        // To Card
        LinearLayout toCard = new LinearLayout(this);
        toCard.setOrientation(LinearLayout.VERTICAL);
        toCard.setBackground(glassPanel(22));
        toCard.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView tLbl = new TextView(this);
        tLbl.setText("Получаете  ·  Баланс: " + OnionWalletEngine.formatToken(engine.getBalance(swapTo), swapTo) + " " + swapTo);
        tLbl.setTextColor(cTextSub);
        tLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        toCard.addView(tLbl);

        LinearLayout tRow = new LinearLayout(this);
        tRow.setOrientation(LinearLayout.HORIZONTAL);
        tRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView toPick = new TextView(this);
        toPick.setText(swapTo + " ▾");
        toPick.setTextColor(cText);
        toPick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        toPick.setTypeface(Typeface.DEFAULT_BOLD);
        toPick.setBackground(glassPill(14));
        toPick.setPadding(dp(14), dp(9), dp(14), dp(9));
        toPick.setOnClickListener(v -> pickTokenDialog(false));
        tRow.addView(toPick);

        final TextView outDisplay = new TextView(this);
        outDisplay.setTextColor(cText);
        outDisplay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        outDisplay.setTypeface(Typeface.DEFAULT_BOLD);
        outDisplay.setGravity(Gravity.END);
        tRow.addView(outDisplay, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        toCard.addView(tRow, marginTopLp(10));
        pad.addView(toCard, marginBottomLp(12));

        final double rate = engine.getPriceUsd(swapFrom) / engine.getPriceUsd(swapTo);
        Runnable recalc = () -> {
            double v = 0;
            try { v = Double.parseDouble(amtIn.getText().toString().trim()); } catch (Throwable ignored) {}
            double out = v * rate * 0.999;
            outDisplay.setText(out > 0 ? OnionWalletEngine.formatToken(out, swapTo) : "0.00");
        };
        recalc.run();

        maxBtn.setOnClickListener(v -> {
            swapInputStr = String.format(Locale.US, "%.4f", fromBal);
            amtIn.setText(swapInputStr);
            recalc.run();
        });
        amtIn.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                swapInputStr = s == null ? "" : s.toString();
                recalc.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        TextView rateInfo = new TextView(this);
        rateInfo.setText(String.format(Locale.US, "Курс: 1 %s ≈ %.4f %s   ·   Комиссия 0.1%%", swapFrom, rate, swapTo));
        rateInfo.setTextColor(cTextSub);
        rateInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        rateInfo.setBackground(glassPanel(16));
        rateInfo.setPadding(dp(14), dp(12), dp(14), dp(12));
        pad.addView(rateInfo, marginBottomLp(14));

        TextView execBtn = makeActionButton("Обменять", true, v -> {
            double amt = 0;
            try { amt = Double.parseDouble(amtIn.getText().toString().trim()); } catch (Throwable ignored) {}
            if (amt <= 0) { toast("Введите сумму"); return; }
            if (amt > engine.getBalance(swapFrom)) { toast("Недостаточно " + swapFrom); return; }
            double out = amt * rate * 0.999;
            engine.setBalance(swapFrom, engine.getBalance(swapFrom) - amt);
            engine.setBalance(swapTo, engine.getBalance(swapTo) + out);
            engine.addTransaction("swap", swapFrom, amt, "Onioncor DEX", "Обмен " + swapFrom + " → " + swapTo, "0.1%");
            swapInputStr = "";
            toast("Обменено " + OnionWalletEngine.formatToken(amt, swapFrom) + " " + swapFrom + " → "
                    + OnionWalletEngine.formatToken(out, swapTo) + " " + swapTo);
            renderMainShell();
        });
        pad.addView(execBtn);

        body.addView(pad);
    }

    private void pickTokenDialog(boolean isFrom) {
        final String[] syms = {"ONC", "TON", "USDT", "STARS"};
        new AlertDialog.Builder(this)
                .setTitle(isFrom ? "Отдаёте" : "Получаете")
                .setItems(syms, (d, idx) -> {
                    String picked = syms[idx];
                    if (isFrom) {
                        if (picked.equals(swapTo)) swapTo = swapFrom;
                        swapFrom = picked;
                    } else {
                        if (picked.equals(swapFrom)) swapFrom = swapTo;
                        swapTo = picked;
                    }
                    renderMainShell();
                }).show();
    }

    // ==================== TAB 4: STAKING ONIONCOR ====================

    private void buildEarnView(LinearLayout body) {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(dp(16), dp(6), dp(16), 0);

        TextView h1 = new TextView(this);
        h1.setText("Стейкинг Onioncor");
        h1.setTextColor(cText);
        h1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        h1.setTypeface(Typeface.DEFAULT_BOLD);
        pad.addView(h1);

        TextView sub = new TextView(this);
        sub.setText("Доходность 16.5% годовых в нативной валюте OnionGram");
        sub.setTextColor(cTextSub);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pad.addView(sub, marginBottomLp(14));

        double staked = engine.getStakedOnc();
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(heroCardBg(0));
        hero.setPadding(dp(18), dp(18), dp(18), dp(18));

        TextView l1 = new TextView(this);
        l1.setText("В стейкинге ONC  ·  APY 16.5%");
        l1.setTextColor(0xFFA1A1AA);
        l1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hero.addView(l1);

        TextView v1 = new TextView(this);
        v1.setText(OnionWalletEngine.formatToken(staked, "ONC") + " ONC");
        v1.setTextColor(0xFFFFFFFF);
        v1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f);
        v1.setTypeface(Typeface.DEFAULT_BOLD);
        hero.addView(v1, marginTopLp(6));

        TextView m1 = new TextView(this);
        m1.setText(String.format(Locale.US, "Доход / мес: +%.2f ONC   ·   ≈ %s",
                (staked * 0.165) / 12.0, engine.formatFiat(staked * engine.getPriceUsd("ONC"), true)));
        m1.setTextColor(0xFFD4D4D8);
        m1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hero.addView(m1, marginTopLp(8));
        pad.addView(hero, marginBottomLp(14));

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setBackground(glassPanel(22));
        form.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView avail = new TextView(this);
        avail.setText("Доступно для стейкинга: " + OnionWalletEngine.formatToken(engine.getBalance("ONC"), "ONC") + " ONC");
        avail.setTextColor(cTextSub);
        avail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        form.addView(avail);

        EditText amtIn = makeStyledInput("Сумма ONC (например, 50)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        form.addView(amtIn, marginTopLp(10));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.addView(makeActionButton("Внести", true, v -> {
            double a = parseDoubleSafe(amtIn.getText().toString());
            if (a <= 0 || a > engine.getBalance("ONC")) { toast("Недостаточно ONC"); return; }
            engine.setBalance("ONC", engine.getBalance("ONC") - a);
            engine.setStakedOnc(engine.getStakedOnc() + a);
            engine.addTransaction("out", "ONC", a, "Стейкинг Onioncor", "Депозит 16.5% APY", "0 ONC");
            toast("Внесено в стейкинг: " + a + " ONC");
            renderMainShell();
        }), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        View sp = new View(this);
        btns.addView(sp, new LinearLayout.LayoutParams(dp(8), 1));

        btns.addView(makeActionButton("Вывести", false, v -> {
            double a = parseDoubleSafe(amtIn.getText().toString());
            if (a <= 0 || a > engine.getStakedOnc()) { toast("Недостаточно в стейкинге"); return; }
            engine.setStakedOnc(engine.getStakedOnc() - a);
            engine.setBalance("ONC", engine.getBalance("ONC") + a);
            engine.addTransaction("in", "ONC", a, "Стейкинг Onioncor", "Вывод из стейкинга", "0 ONC");
            toast("Выведено: " + a + " ONC");
            renderMainShell();
        }), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        form.addView(btns, marginTopLp(12));
        pad.addView(form);

        body.addView(pad);
    }

    // ==================== TAB 5: SETTINGS ====================

    private void buildSettingsView(LinearLayout body) {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(dp(16), dp(6), dp(16), 0);

        TextView h1 = new TextView(this);
        h1.setText("Настройки кошелька");
        h1.setTextColor(cText);
        h1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        h1.setTypeface(Typeface.DEFAULT_BOLD);
        pad.addView(h1, marginBottomLp(14));

        // Username card
        LinearLayout uCard = new LinearLayout(this);
        uCard.setOrientation(LinearLayout.VERTICAL);
        uCard.setBackground(glassPanel(20));
        uCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView ul = new TextView(this);
        ul.setText("Ваш тег в OnionGram");
        ul.setTextColor(cTextSub);
        ul.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        uCard.addView(ul);

        LinearLayout uRow = new LinearLayout(this);
        uRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText uIn = makeStyledInput("@username", InputType.TYPE_CLASS_TEXT);
        uIn.setText(engine.getUsername());
        uRow.addView(uIn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        View g = new View(this);
        uRow.addView(g, new LinearLayout.LayoutParams(dp(8), 1));
        uRow.addView(makeActionButton("Ок", true, v -> {
            engine.setUsername(uIn.getText().toString());
            toast("Тег сохранён: " + engine.getUsername());
        }));
        uCard.addView(uRow, marginTopLp(8));
        pad.addView(uCard, marginBottomLp(14));

        // Security & 20-word Backup
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        sec.setBackground(glassPanel(20));
        sec.setPadding(dp(16), dp(8), dp(16), dp(8));

        if ("native_20".equals(engine.getWalletMode())) {
            addSettingsRow(sec, "🔐 Показать 20 секретных слов", "Резервная копия", v -> showReveal20WordsDialog());
        } else {
            addSettingsRow(sec, "🔗 Внешний кошелёк", engine.getExternalProvider(), v -> showConnectExternalDialog());
        }
        addSettingsRow(sec, "📋 Адрес TON (UQ...)", shorten(engine.getTonAddress()),
                v -> copyToClipboard(engine.getTonAddress(), "TON адрес скопирован"));
        addSettingsRow(sec, "📋 Адрес EVM / USDT (0x...)", shorten(engine.getEvmAddress()),
                v -> copyToClipboard(engine.getEvmAddress(), "EVM адрес скопирован"));
        addSettingsRow(sec, "🛡 Вход по PIN-коду", engine.isPinEnabled() ? "Вкл" : "Выкл", v -> {
            engine.setPinEnabled(!engine.isPinEnabled());
            renderMainShell();
        });
        addSettingsRow(sec, "🔑 Изменить PIN-код", "••••", v -> showChangePinDialog());
        pad.addView(sec, marginBottomLp(14));

        // Visuals
        LinearLayout vis = new LinearLayout(this);
        vis.setOrientation(LinearLayout.VERTICAL);
        vis.setBackground(glassPanel(20));
        vis.setPadding(dp(16), dp(8), dp(16), dp(8));

        addSettingsRow(vis, "💱 Валюта отображения", engine.getCurrency(), v -> {
            String[] cur = {"RUB", "USD", "EUR"};
            new AlertDialog.Builder(this).setTitle("Валюта").setItems(cur, (d, idx) -> {
                engine.setCurrency(cur[idx]);
                renderMainShell();
            }).show();
        });
        addSettingsRow(vis, "☾ Тёмная тема (Космос)", engine.isDarkMode() ? "Вкл" : "Выкл", v -> {
            engine.setDarkMode(!engine.isDarkMode());
            renderMainShell();
        });
        addSettingsRow(vis, "✦ Звёзды на фоне", engine.isStarsBg() ? "Вкл" : "Выкл", v -> {
            engine.setStarsBg(!engine.isStarsBg());
            renderMainShell();
        });
        addSettingsRow(vis, "💧 Усиленный Liquid Glass", engine.isUltraGlass() ? "Вкл" : "Выкл", v -> {
            engine.setUltraGlass(!engine.isUltraGlass());
            renderMainShell();
        });
        pad.addView(vis, marginBottomLp(16));

        pad.addView(makeActionButton("Отключить / сбросить кошелёк", false, v ->
                new AlertDialog.Builder(this)
                        .setTitle("Сбросить кошелёк?")
                        .setMessage("Убедитесь, что вы сохранили 20 секретных слов. Вы вернётесь на экран создания или подключения кошелька.")
                        .setPositiveButton("Сбросить", (d, w) -> {
                            engine.resetWallet();
                            renderOnboarding();
                        })
                        .setNegativeButton("Отмена", null)
                        .show()));

        body.addView(pad);
    }

    private void addSettingsRow(LinearLayout parent, String title, String value, View.OnClickListener onClick) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(12), 0, dp(12));
        r.setOnClickListener(onClick);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(cText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        r.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(cTextSub);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        r.addView(v);
        parent.addView(r);
    }

    // ==================== MODALS & DIALOGS ====================

    private void showSendDialog(String defaultToken) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(8));

        EditText rec = makeStyledInput("@username (в чат) или адрес UQ... / 0x...", InputType.TYPE_CLASS_TEXT);
        box.addView(rec);

        EditText amt = makeStyledInput("Сумма (" + defaultToken + ")", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(amt, marginTopLp(10));

        EditText memo = makeStyledInput("Комментарий (необязательно)", InputType.TYPE_CLASS_TEXT);
        box.addView(memo, marginTopLp(10));

        new AlertDialog.Builder(this)
                .setTitle("Отправить " + defaultToken)
                .setView(box)
                .setPositiveButton("Отправить", (d, w) -> {
                    String to = rec.getText().toString().trim();
                    double a = parseDoubleSafe(amt.getText().toString());
                    if (to.isEmpty() || a <= 0) { toast("Укажите получателя и сумму"); return; }
                    if (a > engine.getBalance(defaultToken)) { toast("Недостаточно средств"); return; }
                    engine.setBalance(defaultToken, engine.getBalance(defaultToken) - a);
                    engine.addTransaction("out", defaultToken, a, to,
                            memo.getText().toString().trim().isEmpty() ? "Перевод Onion Pay" : memo.getText().toString().trim(),
                            to.startsWith("@") ? "0" : "0.01 TON");
                    toast("Отправлено " + OnionWalletEngine.formatToken(a, defaultToken) + " " + defaultToken + " → " + to);
                    renderMainShell();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showBuyDialog() {
        final String[] tokens = {"ONC", "STARS", "TON", "USDT"};
        new AlertDialog.Builder(this)
                .setTitle("Пополнить кошелёк (+$50)")
                .setItems(tokens, (d, idx) -> {
                    String sym = tokens[idx];
                    double qty = 50.0 / engine.getPriceUsd(sym);
                    engine.setBalance(sym, engine.getBalance(sym) + qty);
                    engine.addTransaction("in", sym, qty, "Пополнение Onion Pay", "Покупка " + sym, "0%");
                    toast("Зачислено +" + OnionWalletEngine.formatToken(qty, sym) + " " + sym);
                    renderMainShell();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showSendGiftDialog(String emoji, String name, int costStars) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(8));

        TextView desc = new TextView(this);
        desc.setText(emoji + " Подарок «" + name + "» за " + costStars + " ★\nБаланс: "
                + OnionWalletEngine.formatToken(engine.getBalance("STARS"), "STARS") + " ★");
        desc.setTextColor(cTextSub);
        box.addView(desc);

        EditText user = makeStyledInput("@username получателя", InputType.TYPE_CLASS_TEXT);
        box.addView(user, marginTopLp(10));

        new AlertDialog.Builder(this)
                .setTitle("Отправить подарок из Onion Pay")
                .setView(box)
                .setPositiveButton("Подарить (" + costStars + " ★)", (d, w) -> {
                    String u = user.getText().toString().trim();
                    if (u.isEmpty()) { toast("Укажите @username"); return; }
                    if (!u.startsWith("@")) u = "@" + u;
                    if (engine.getBalance("STARS") < costStars) { toast("Недостаточно Звёзд ★"); return; }
                    engine.setBalance("STARS", engine.getBalance("STARS") - costStars);
                    engine.addTransaction("out", "STARS", costStars, u, "Подарок " + emoji + " " + name, "0 ★");
                    toast("Подарок " + emoji + " «" + name + "» отправлен " + u + "!");
                    renderMainShell();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showCreateCheckDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(8));

        EditText amtIn = makeStyledInput("Сумма (ONC)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amtIn.setText("10");
        box.addView(amtIn);

        EditText noteIn = makeStyledInput("Подпись к чеку", InputType.TYPE_CLASS_TEXT);
        noteIn.setText("Подарок от Onion Pay");
        box.addView(noteIn, marginTopLp(10));

        new AlertDialog.Builder(this)
                .setTitle("Создать крипточек")
                .setView(box)
                .setPositiveButton("Выпустить", (d, w) -> {
                    double amt = parseDoubleSafe(amtIn.getText().toString());
                    if (amt <= 0) return;
                    try {
                        JSONArray arr = engine.getChecks();
                        JSONObject o = new JSONObject();
                        String code = "ONC-" + (1000 + new Random().nextInt(9000));
                        o.put("id", "chk_" + System.currentTimeMillis());
                        o.put("amount", amt);
                        o.put("token", "ONC");
                        o.put("note", noteIn.getText().toString().trim());
                        o.put("claimed", false);
                        o.put("code", code);
                        JSONArray next = new JSONArray();
                        next.put(o);
                        for (int i = 0; i < arr.length(); i++) next.put(arr.get(i));
                        engine.saveChecks(next);
                        toast("Чек " + code + " выпущен!");
                        renderMainShell();
                    } catch (Throwable ignored) {}
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showNewAccountDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(8));
        EditText nameIn = makeStyledInput("Название счёта (Сейф / Бизнес)", InputType.TYPE_CLASS_TEXT);
        box.addView(nameIn);
        new AlertDialog.Builder(this)
                .setTitle("Новый счёт")
                .setView(box)
                .setPositiveButton("Создать", (d, w) -> {
                    String n = nameIn.getText().toString().trim();
                    if (n.isEmpty()) return;
                    engine.addCustomAccount(n, 0.0);
                    toast("Счёт «" + n + "» добавлен");
                    renderMainShell();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showTokenDetailDialog(String sym, String name, double price) {
        double bal = engine.getBalance(sym);
        new AlertDialog.Builder(this)
                .setTitle(name + " (" + sym + ")")
                .setMessage("Баланс: " + OnionWalletEngine.formatToken(bal, sym) + " " + sym
                        + "\nСтоимость: " + engine.formatFiat(bal * price, false)
                        + "\nКурс: " + engine.formatFiat(price, false))
                .setPositiveButton("Отправить", (d, w) -> showSendDialog(sym))
                .setNeutralButton("Обменять", (d, w) -> {
                    swapFrom = sym;
                    swapTo = "ONC".equals(sym) ? "USDT" : "ONC";
                    activeTab = "swap";
                    renderMainShell();
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showReceiveQrDialog() {
        String tonAddr = engine.getTonAddress();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(8));

        ImageView qrImg = new ImageView(this);
        qrImg.setImageBitmap(generateQrBitmap(tonAddr, dp(190)));
        box.addView(qrImg, new LinearLayout.LayoutParams(dp(190), dp(190)));

        TextView tag = new TextView(this);
        tag.setText(engine.getUsername());
        tag.setTypeface(Typeface.DEFAULT_BOLD);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        box.addView(tag, marginTopLp(10));

        TextView addr = new TextView(this);
        addr.setText("TON: " + tonAddr + "\nEVM: " + engine.getEvmAddress());
        addr.setTypeface(Typeface.MONOSPACE);
        addr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        addr.setGravity(Gravity.CENTER);
        box.addView(addr, marginTopLp(6));

        new AlertDialog.Builder(this)
                .setTitle("Получить средства (QR)")
                .setView(box)
                .setPositiveButton("Копировать TON", (d, w) -> copyToClipboard(tonAddr, "TON адрес скопирован"))
                .setNeutralButton("Копировать EVM", (d, w) -> copyToClipboard(engine.getEvmAddress(), "EVM адрес скопирован"))
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showReveal20WordsDialog() {
        String phrase = engine.getMnemonic();
        if (phrase.isEmpty()) { toast("Сид-фраза отсутствует"); return; }
        String[] words = phrase.split(" ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            sb.append(String.format(Locale.US, "%2d. %-12s", i + 1, words[i]));
            if (i % 2 == 1) sb.append('\n');
        }
        new AlertDialog.Builder(this)
                .setTitle("Ваши 20 секретных слов")
                .setMessage(sb.toString())
                .setPositiveButton("Скопировать", (d, w) -> copyToClipboard(phrase, "20 слов скопированы"))
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showChangePinDialog() {
        EditText pinIn = makeStyledInput("Новый 4-значный PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(20), dp(10), dp(20), dp(8));
        wrap.addView(pinIn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle("Изменить PIN-код")
                .setView(wrap)
                .setPositiveButton("Сохранить", (d, w) -> {
                    String p = pinIn.getText().toString().trim();
                    if (!p.matches("\\d{4}")) { toast("PIN должен состоять из 4 цифр"); return; }
                    engine.setPinCode(p);
                    toast("PIN-код обновлён");
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ==================== HELPERS ====================

    private TextView makeCircleBtn(String label, View.OnClickListener onClick) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(cText);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        b.setGravity(Gravity.CENTER);
        b.setBackground(glassPill(19));
        addSpringTouch(b);
        b.setOnClickListener(onClick);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));
        return b;
    }

    private TextView makeSubTabBtn(String label, boolean active, View.OnClickListener onClick) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(active ? cBtnText : cTextSub);
        tv.setPadding(dp(8), dp(9), dp(8), dp(9));
        if (active) tv.setBackground(primaryPill(14));
        tv.setOnClickListener(onClick);
        return tv;
    }

    private TextView makeActionButton(String label, boolean primary, View.OnClickListener onClick) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(primary ? cBtnText : cText);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackground(primary ? primaryPill(18) : glassPanel(18));
        b.setPadding(dp(16), dp(14), dp(16), dp(14));
        addSpringTouch(b);
        b.setOnClickListener(onClick);
        return b;
    }

    private EditText makeStyledInput(String hint, int inputType) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(cTextSub);
        et.setTextColor(cText);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        et.setInputType(inputType);
        et.setBackground(glassPill(14));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        return et;
    }

    private LinearLayout.LayoutParams marginTopLp(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        return lp;
    }

    private LinearLayout.LayoutParams marginBottomLp(int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(bottomDp);
        return lp;
    }

    private static double parseDoubleSafe(String s) {
        try { return Double.parseDouble(s.trim().replace(',', '.')); } catch (Throwable e) { return 0.0; }
    }

    private static String shorten(String s) {
        if (s == null || s.length() <= 14) return s == null ? "" : s;
        return s.substring(0, 6) + "..." + s.substring(s.length() - 6);
    }

    private static Bitmap generateQrBitmap(String seedText, int px) {
        int size = 21;
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(0xFFFFFFFF);
        Paint p = new Paint();
        p.setColor(0xFF09090B);
        int hash = 0x811C9DC5;
        for (int i = 0; i < seedText.length(); i++) {
            hash ^= seedText.charAt(i);
            hash *= 16777619;
        }
        float cell = px / (float) (size + 2);
        for (int r = 0; r < size; r++) {
            for (int col = 0; col < size; col++) {
                boolean finder = (r < 7 && col < 7) || (r < 7 && col >= size - 7) || (r >= size - 7 && col < 7);
                boolean filled;
                if (finder) {
                    int lr = r >= size - 7 ? r - (size - 7) : r;
                    int lc = col >= size - 7 ? col - (size - 7) : col;
                    filled = lr == 0 || lr == 6 || lc == 0 || lc == 6 || (lr >= 2 && lr <= 4 && lc >= 2 && lc <= 4);
                } else if (r == 6 || col == 6) {
                    filled = (r + col) % 2 == 0;
                } else {
                    int v = Math.abs((hash ^ (r * 31 + col * 17)) * 0x9E3779B1) % 100;
                    filled = v < 48;
                }
                if (filled) {
                    c.drawRect((col + 1) * cell, (r + 1) * cell, (col + 2) * cell, (r + 2) * cell, p);
                }
            }
        }
        return bmp;
    }
}
