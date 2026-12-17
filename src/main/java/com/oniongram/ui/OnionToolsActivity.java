package com.oniongram.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.oniongram.OnionConfig;
import com.oniongram.browser.TorSocks5Client;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Security & Privacy Toolkit in OnionGram HTML-styled UI:
 * 1. Real IP / Tor Exit & Telelog API Latency Check
 * 2. Photo EXIF Metadata Inspector & Clean Copy Saver
 * 3. PIN-Protected Local Stealth Notes Vault
 * 4. Cryptographic Password & Anonymous Alias Generator
 */
public class OnionToolsActivity extends Activity {

    private static final int REQ_PICK_IMAGE = 9102;

    private OnionConfig config;
    private OnionTheme theme;
    private FrameLayout rootOverlay;

    private TextView netStatusView;
    private TextView exifResultView;
    private TextView exifSaveBtn;
    private Uri selectedImageUri;

    private EditText vaultPinInput;
    private EditText vaultNoteInput;
    private TextView vaultListView;
    private String unlockedPin = null;

    private TextView genOutputView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = OnionConfig.getInstance(this);
        theme = OnionTheme.from(this);

        rootOverlay = new FrameLayout(this);
        rootOverlay.setBackgroundColor(theme.bg);
        theme.attachVisualBackdrop(rootOverlay);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(theme.headerBg);
        header.setPadding(theme.dp(16), theme.dp(10), theme.dp(16), theme.dp(10));

        header.addView(theme.createCircleBackButton(this, this::finish));

        TextView title = new TextView(this);
        title.setText("Инструменты защиты");
        title.setTextColor(theme.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(title);

        View sym = new View(this);
        sym.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(42), theme.dp(42)));
        header.addView(sym);
        outer.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            if (theme != null) theme.invalidateGlassCards();
        });
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(theme.dp(14), theme.dp(8), theme.dp(14), theme.dp(36));

        // 1. IP / Tor / Telelog Network Analyzer
        body.addView(theme.createSectionLabel(this, "Анализатор сети и утечек"));
        LinearLayout netCard = theme.createCard(this);
        netCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        netStatusView = new TextView(this);
        netStatusView.setTextColor(theme.textSecondary);
        netStatusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        netStatusView.setLineSpacing(theme.dp(3), 1f);
        netStatusView.setText("Проверяет ваш внешний IP-адрес, доступность локального Tor SOCKS5 ("
                + config.getTorProxyHost() + ":" + config.getTorProxyPort() + ") и пинг к Telelog OSINT API.");
        netCard.addView(netStatusView);

        TextView runNetBtn = makeActionBtn("Запустить тест сети и Tor", true);
        LinearLayout.LayoutParams nbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nbLp.topMargin = theme.dp(12);
        runNetBtn.setLayoutParams(nbLp);
        runNetBtn.setOnClickListener(v -> runNetworkCheck());
        netCard.addView(runNetBtn);
        body.addView(netCard);

        // 2. EXIF Inspector & Cleaner
        body.addView(theme.createSectionLabel(this, "Очиститель EXIF-метаданных"));
        LinearLayout exifCard = theme.createCard(this);
        exifCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        exifResultView = new TextView(this);
        exifResultView.setTextColor(theme.textSecondary);
        exifResultView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        exifResultView.setLineSpacing(theme.dp(3), 1f);
        exifResultView.setText("Выберите фото, чтобы проверить скрытые GPS-координаты, модель камеры и дату съёмки, и сохранить чистую копию.");
        exifCard.addView(exifResultView);

        LinearLayout exifRow = new LinearLayout(this);
        exifRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams erLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        erLp.topMargin = theme.dp(12);
        exifRow.setLayoutParams(erLp);

        TextView pickBtn = makeActionBtn("Выбрать фото", true);
        pickBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pickBtn.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(Intent.createChooser(i, "Выберите изображение"), REQ_PICK_IMAGE);
        });

        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        exifSaveBtn = makeActionBtn("Удалить EXIF", false);
        exifSaveBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        exifSaveBtn.setVisibility(View.GONE);
        exifSaveBtn.setOnClickListener(v -> saveCleanExifImage());

        exifRow.addView(pickBtn);
        exifRow.addView(sp);
        exifRow.addView(exifSaveBtn);
        exifCard.addView(exifRow);
        body.addView(exifCard);

        // 3. Encrypted Stealth Notes Vault
        body.addView(theme.createSectionLabel(this, "Стелс-сейф заметок (PIN)"));
        LinearLayout vaultCard = theme.createCard(this);
        vaultCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        vaultPinInput = makeInput("PIN-код (задайте новый при первом входе)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        vaultCard.addView(vaultPinInput);

        LinearLayout pinBtns = new LinearLayout(this);
        pinBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = theme.dp(8);
        pinBtns.setLayoutParams(pbLp);

        TextView unlockBtn = makeActionBtn("Открыть / Задать PIN", true);
        unlockBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        unlockBtn.setOnClickListener(v -> handleVaultUnlock());

        View sp2 = new View(this);
        sp2.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        TextView wipeBtn = makeActionBtn("Уничтожить сейф", false);
        wipeBtn.setTextColor(0xFFEF4444);
        wipeBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        wipeBtn.setOnClickListener(v -> wipeVault());

        pinBtns.addView(unlockBtn);
        pinBtns.addView(sp2);
        pinBtns.addView(wipeBtn);
        vaultCard.addView(pinBtns);

        vaultNoteInput = makeInput("Новая секретная заметка...", InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams vnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vnLp.topMargin = theme.dp(10);
        vaultNoteInput.setLayoutParams(vnLp);
        vaultNoteInput.setVisibility(View.GONE);
        vaultCard.addView(vaultNoteInput);

        TextView addNoteBtn = makeActionBtn("Сохранить в сейф", true);
        LinearLayout.LayoutParams anLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        anLp.topMargin = theme.dp(8);
        addNoteBtn.setLayoutParams(anLp);
        addNoteBtn.setTag("vault_add_btn");
        addNoteBtn.setVisibility(View.GONE);
        addNoteBtn.setOnClickListener(v -> addVaultNote());
        vaultCard.addView(addNoteBtn);

        vaultListView = new TextView(this);
        vaultListView.setTextColor(theme.textSecondary);
        vaultListView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        vaultListView.setPadding(0, theme.dp(10), 0, 0);
        vaultListView.setText("Сейф заблокирован.");
        vaultCard.addView(vaultListView);
        body.addView(vaultCard);

        // 4. Password & Alias Generator
        body.addView(theme.createSectionLabel(this, "Генератор паролей и ников"));
        LinearLayout genCard = theme.createCard(this);
        genCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        genOutputView = new TextView(this);
        genOutputView.setTextColor(theme.textPrimary);
        genOutputView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        genOutputView.setTypeface(Typeface.MONOSPACE);
        genOutputView.setTextIsSelectable(true);
        genOutputView.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        genOutputView.setBackground(theme.inputDrawable());
        genOutputView.setText("Нажмите кнопку ниже для генерации");
        genCard.addView(genOutputView);

        LinearLayout genRow = new LinearLayout(this);
        genRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams grLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        grLp.topMargin = theme.dp(10);
        genRow.setLayoutParams(grLp);

        TextView genPassBtn = makeActionBtn("Пароль (20 симв.)", true);
        genPassBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        genPassBtn.setOnClickListener(v -> {
            String pwd = generatePassword(20);
            genOutputView.setText(pwd);
            copyText(pwd, "Пароль скопирован");
        });

        View sp3 = new View(this);
        sp3.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(8), 1));

        TextView genAliasBtn = makeActionBtn("Никнейм", false);
        genAliasBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        genAliasBtn.setOnClickListener(v -> {
            String alias = generateAlias();
            genOutputView.setText(alias);
            copyText(alias, "Никнейм скопирован");
        });

        genRow.addView(genPassBtn);
        genRow.addView(sp3);
        genRow.addView(genAliasBtn);
        genCard.addView(genRow);
        body.addView(genCard);

        scroll.addView(body);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        rootOverlay.addView(outer);
        setContentView(rootOverlay);
        theme.applySystemBars(this, rootOverlay, header, body);
    }

    private void runNetworkCheck() {
        netStatusView.setText("Выполняется диагностика IP, Tor SOCKS5 и Telelog API...");
        final String host = config.getTorProxyHost();
        final int port = config.getTorProxyPort();

        new Thread(() -> {
            String clearnetIp = fetchSimpleIp("https://api.ipify.org");
            int activeTorPort = TorSocks5Client.probeProxy(host, port);
            String telelogPing = pingTelelogApi();

            StringBuilder sb = new StringBuilder();
            sb.append("Внешний IP (Clearnet): ").append(clearnetIp).append("\n");
            if (activeTorPort > 0) {
                sb.append("Tor SOCKS5 (").append(host).append(":").append(activeTorPort).append("): АКТИВЕН\n");
            } else {
                sb.append("Tor SOCKS5 (").append(host).append(":").append(port).append("): ОФФЛАЙН (запустите Orbot)\n");
            }
            sb.append("Telelog OSINT API: ").append(telelogPing);

            final String res = sb.toString();
            runOnUiThread(() -> {
                if (!isFinishing()) {
                    netStatusView.setText(res);
                    OnionTheme.showTelegramToast(rootOverlay, theme, "Диагностика завершена");
                }
            });
        }).start();
    }

    private String fetchSimpleIp(String urlStr) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(6000);
            try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
                String line = br.readLine();
                return line != null ? line.trim() : "Неизвестно";
            } finally {
                c.disconnect();
            }
        } catch (Throwable t) {
            return "Недоступно (" + t.getClass().getSimpleName() + ")";
        }
    }

    private String pingTelelogApi() {
        long t0 = System.currentTimeMillis();
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("https://telelog.org/api/v1/users/8753562945/stats_min").openConnection();
            c.setRequestProperty("Authorization", "Bearer " + config.getFunstatToken());
            c.setConnectTimeout(7000);
            c.setReadTimeout(7000);
            int code = c.getResponseCode();
            c.disconnect();
            long dt = System.currentTimeMillis() - t0;
            return "HTTP " + code + " (" + dt + " мс)";
        } catch (Throwable t) {
            return "Ошибка (" + t.getClass().getSimpleName() + ")";
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_IMAGE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            selectedImageUri = data.getData();
            inspectExif(selectedImageUri);
        }
    }

    private void inspectExif(Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return;
            ExifInterface exif = Build.VERSION.SDK_INT >= 24
                    ? new ExifInterface(is)
                    : new ExifInterface(uri.getPath());
            StringBuilder sb = new StringBuilder();
            String make = exif.getAttribute(ExifInterface.TAG_MAKE);
            String model = exif.getAttribute(ExifInterface.TAG_MODEL);
            String date = exif.getAttribute(ExifInterface.TAG_DATETIME);
            String lat = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE);
            String lon = exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE);
            String soft = exif.getAttribute(ExifInterface.TAG_SOFTWARE);

            sb.append("Камера: ").append(nonEmpty(make + " " + model, "не найдено")).append("\n");
            sb.append("Дата съёмки: ").append(nonEmpty(date, "не найдено")).append("\n");
            sb.append("ПО: ").append(nonEmpty(soft, "не найдено")).append("\n");
            sb.append("GPS-координаты: ").append((lat != null && lon != null) ? (lat + ", " + lon) : "отсутствуют");

            exifResultView.setText(sb.toString());
            exifSaveBtn.setVisibility(View.VISIBLE);
        } catch (Throwable t) {
            exifResultView.setText("Не удалось прочитать EXIF (" + t.getMessage() + "), но можно пересохранить чистое фото.");
            exifSaveBtn.setVisibility(View.VISIBLE);
        }
    }

    private void saveCleanExifImage() {
        if (selectedImageUri == null) return;
        try {
            Bitmap bmp;
            try (InputStream is = getContentResolver().openInputStream(selectedImageUri)) {
                bmp = BitmapFactory.decodeStream(is);
            }
            if (bmp == null) {
                OnionTheme.showTelegramToast(rootOverlay, theme, "Не удалось декодировать фото");
                return;
            }
            String filename = "onionGram_Clean_" + System.currentTimeMillis() + ".jpg";
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/onionGram");
                Uri outUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (outUri != null) {
                    try (OutputStream os = getContentResolver().openOutputStream(outUri)) {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 95, os);
                    }
                }
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "onionGram");
                dir.mkdirs();
                File out = new File(dir, filename);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 95, fos);
                }
            }
            bmp.recycle();
            OnionTheme.showTelegramToast(rootOverlay, theme, "Сохранено без EXIF: Pictures/onionGram/" + filename);
        } catch (Throwable t) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Ошибка сохранения: " + t.getMessage());
        }
    }

    private void handleVaultUnlock() {
        String pin = vaultPinInput.getText().toString().trim();
        if (pin.length() < 4) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "PIN должен быть от 4 цифр");
            return;
        }
        String hash = sha256(pin);
        String storedHash = config.getPrefs().getString(OnionConfig.KEY_VAULT_PIN_HASH, "");
        if (storedHash.isEmpty()) {
            config.getPrefs().edit().putString(OnionConfig.KEY_VAULT_PIN_HASH, hash).apply();
            unlockedPin = pin;
            showUnlockedVault();
            OnionTheme.showTelegramToast(rootOverlay, theme, "PIN-код установлен, сейф открыт");
        } else if (storedHash.equals(hash)) {
            unlockedPin = pin;
            showUnlockedVault();
            OnionTheme.showTelegramToast(rootOverlay, theme, "Сейф разблокирован");
        } else {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Неверный PIN-код");
        }
    }

    private void showUnlockedVault() {
        vaultNoteInput.setVisibility(View.VISIBLE);
        View btn = rootOverlay.findViewWithTag("vault_add_btn");
        if (btn != null) btn.setVisibility(View.VISIBLE);
        renderVaultNotes();
    }

    private void addVaultNote() {
        if (unlockedPin == null) return;
        String text = vaultNoteInput.getText().toString().trim();
        if (text.isEmpty()) return;
        try {
            JSONArray arr = loadVaultArray();
            arr.put(xorObscure(text, unlockedPin));
            config.getPrefs().edit().putString(OnionConfig.KEY_VAULT_DATA, arr.toString()).apply();
            vaultNoteInput.setText("");
            renderVaultNotes();
            OnionTheme.showTelegramToast(rootOverlay, theme, "Заметка зашифрована и сохранена");
        } catch (Throwable ignored) {
        }
    }

    private void renderVaultNotes() {
        if (unlockedPin == null) return;
        JSONArray arr = loadVaultArray();
        if (arr.length() == 0) {
            vaultListView.setText("Заметок пока нет.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            String dec = xorReveal(arr.optString(i, ""), unlockedPin);
            sb.append(i + 1).append(". ").append(dec).append("\n");
        }
        vaultListView.setText(sb.toString().trim());
    }

    private void wipeVault() {
        unlockedPin = null;
        config.getPrefs().edit()
                .remove(OnionConfig.KEY_VAULT_PIN_HASH)
                .remove(OnionConfig.KEY_VAULT_DATA)
                .apply();
        vaultPinInput.setText("");
        vaultNoteInput.setVisibility(View.GONE);
        View btn = rootOverlay.findViewWithTag("vault_add_btn");
        if (btn != null) btn.setVisibility(View.GONE);
        vaultListView.setText("Сейф полностью очищен.");
        OnionTheme.showTelegramToast(rootOverlay, theme, "Все секретные заметки уничтожены");
    }

    private JSONArray loadVaultArray() {
        try {
            String raw = config.getPrefs().getString(OnionConfig.KEY_VAULT_DATA, "[]");
            return new JSONArray(raw);
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    private static String xorObscure(String text, String key) {
        byte[] tb = text.getBytes(StandardCharsets.UTF_8);
        byte[] kb = sha256Bytes(key);
        byte[] out = new byte[tb.length];
        for (int i = 0; i < tb.length; i++) {
            out[i] = (byte) (tb[i] ^ kb[i % kb.length]);
        }
        return Base64.encodeToString(out, Base64.NO_WRAP);
    }

    private static String xorReveal(String b64, String key) {
        try {
            byte[] enc = Base64.decode(b64, Base64.NO_WRAP);
            byte[] kb = sha256Bytes(key);
            byte[] out = new byte[enc.length];
            for (int i = 0; i < enc.length; i++) {
                out[i] = (byte) (enc[i] ^ kb[i % kb.length]);
            }
            return new String(out, StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "<ошибка расшифровки>";
        }
    }

    private static byte[] sha256Bytes(String s) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            return s.getBytes(StandardCharsets.UTF_8);
        }
    }

    private static String sha256(String s) {
        byte[] d = sha256Bytes(s);
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b & 0xFF));
        return sb.toString();
    }

    private static String generatePassword(int len) {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*_-";
        SecureRandom rng = new SecureRandom();
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(chars.charAt(rng.nextInt(chars.length())));
        }
        return sb.toString();
    }

    private static String generateAlias() {
        String[] p1 = {"shadow", "cipher", "tor", "ghost", "silent", "onion", "crypto", "dark", "frost", "void"};
        String[] p2 = {"node", "fox", "falcon", "relay", "vortex", "byte", "owl", "lynx", "pulse", "proxy"};
        SecureRandom rng = new SecureRandom();
        return p1[rng.nextInt(p1.length)] + "_" + p2[rng.nextInt(p2.length)] + (100 + rng.nextInt(899));
    }

    private void copyText(String txt, String msg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("onionGram", txt));
            OnionTheme.showTelegramToast(rootOverlay, theme, msg);
        }
    }

    private EditText makeInput(String hint, int inputType) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(theme.textSecondary);
        et.setTextColor(theme.textPrimary);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        et.setInputType(inputType);
        et.setSingleLine(true);
        et.setBackground(theme.glassSurfaceFor(this, et, 14));
        et.setPadding(theme.dp(14), theme.dp(12), theme.dp(14), theme.dp(12));
        return et;
    }

    private TextView makeActionBtn(String label, boolean primary) {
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

    private static String nonEmpty(String s, String def) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? def : t;
    }
}
