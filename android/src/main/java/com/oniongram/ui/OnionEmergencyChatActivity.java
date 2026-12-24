package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.oniongram.emergency.EmergencyDb;
import com.oniongram.emergency.OnionreshClient;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Onionresh Ultra-Low-Data E2EE Chat Screen:
 * - Isolated from Telegram UI & cache4.db
 * - 1-tap SOS templates + compact GPS coordinates (no map tiles)
 * - Ultra-compressed 8 kbps AMR-NB voice messages (~1 KB/sec, EDGE-friendly)
 * - Offline-first outbox queue with delivery status
 */
public class OnionEmergencyChatActivity extends Activity implements OnionreshClient.Listener {

    private OnionTheme theme;
    private OnionreshClient client;
    private FrameLayout rootOverlay;

    private String peerOnionId;
    private String peerName;

    private LinearLayout statusBanner;
    private TextView statusBannerText;
    private ScrollView msgScroll;
    private LinearLayout msgList;
    private EditText msgInput;
    private TextView voiceBtn;

    private MediaRecorder recorder;
    private File currentVoiceFile;
    private boolean recording = false;
    private MediaPlayer activePlayer;

    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = OnionTheme.from(this);
        client = OnionreshClient.getInstance(this);

        peerOnionId = getIntent().getStringExtra("peer_onion_id");
        peerName = getIntent().getStringExtra("peer_name");
        if (peerOnionId == null || peerOnionId.isEmpty()) {
            finish();
            return;
        }
        if (peerName == null || peerName.isEmpty()) peerName = peerOnionId;

        rootOverlay = new FrameLayout(this);
        rootOverlay.setBackgroundColor(theme.spark ? 0xFF000000 : theme.bg);
        theme.attachVisualBackdrop(rootOverlay);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        // Top Emergency Status + Header
        statusBanner = new LinearLayout(this);
        statusBanner.setOrientation(LinearLayout.VERTICAL);
        statusBanner.setBackgroundColor(0xFF15803D);
        statusBanner.setPadding(theme.dp(14), theme.dp(8), theme.dp(14), theme.dp(8));

        statusBannerText = new TextView(this);
        statusBannerText.setTextColor(0xFFFFFFFF);
        statusBannerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statusBannerText.setTypeface(Typeface.DEFAULT_BOLD);
        statusBanner.addView(statusBannerText);

        LinearLayout peerHeader = new LinearLayout(this);
        peerHeader.setOrientation(LinearLayout.HORIZONTAL);
        peerHeader.setGravity(Gravity.CENTER_VERTICAL);
        peerHeader.setPadding(0, theme.dp(6), 0, 0);

        TextView backBtn = new TextView(this);
        backBtn.setText("Назад");
        backBtn.setTextColor(0xFFFFFFFF);
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        backBtn.setTypeface(Typeface.DEFAULT_BOLD);
        backBtn.setPadding(0, theme.dp(4), theme.dp(12), theme.dp(4));
        backBtn.setOnClickListener(v -> finish());
        peerHeader.addView(backBtn);

        TextView titleTv = new TextView(this);
        titleTv.setText(peerName + " • E2EE");
        titleTv.setTextColor(0xFFFFFFFF);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        peerHeader.addView(titleTv);
        statusBanner.addView(peerHeader);
        outer.addView(statusBanner);

        // 1-Tap SOS Quick Bar
        LinearLayout sosBar = new LinearLayout(this);
        sosBar.setOrientation(LinearLayout.HORIZONTAL);
        sosBar.setPadding(theme.dp(10), theme.dp(8), theme.dp(10), theme.dp(6));
        sosBar.setBackgroundColor(theme.cardBg);

        addSosChip(sosBar, "Я в порядке", () -> sendPayload("sos", "Я в порядке (SOS-статус Onionresh)"));
        sosBar.addView(hSpace(6));
        addSosChip(sosBar, "Слабая связь", () -> sendPayload("sos", "Слабая связь, пишу через экстренный режим Onionresh"));
        sosBar.addView(hSpace(6));
        addSosChip(sosBar, "Координаты", this::sendCompactLocation);
        outer.addView(sosBar);

        // Messages ScrollView
        msgScroll = new ScrollView(this);
        msgScroll.setFillViewport(true);
        msgList = new LinearLayout(this);
        msgList.setOrientation(LinearLayout.VERTICAL);
        msgList.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(12));
        msgScroll.addView(msgList);
        outer.addView(msgScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom Composer Bar (Voice 8kbps + Text Input + Send)
        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setBackgroundColor(theme.cardBg);
        composer.setPadding(theme.dp(10), theme.dp(8), theme.dp(10), theme.dp(10));

        voiceBtn = new TextView(this);
        voiceBtn.setText("Голос");
        voiceBtn.setTextColor(theme.textPrimary);
        voiceBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        voiceBtn.setTypeface(Typeface.DEFAULT_BOLD);
        voiceBtn.setBackground(theme.inputDrawable());
        voiceBtn.setPadding(theme.dp(10), theme.dp(10), theme.dp(10), theme.dp(10));
        voiceBtn.setOnClickListener(v -> toggleVoiceRecord());
        composer.addView(voiceBtn);
        composer.addView(hSpace(6));

        msgInput = new EditText(this);
        msgInput.setHint("Сообщение E2EE...");
        msgInput.setTextColor(theme.textPrimary);
        msgInput.setHintTextColor(theme.textSecondary);
        msgInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        msgInput.setBackground(theme.inputDrawable());
        msgInput.setPadding(theme.dp(12), theme.dp(9), theme.dp(12), theme.dp(9));
        msgInput.setMaxLines(4);
        msgInput.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        composer.addView(msgInput);
        composer.addView(hSpace(6));

        TextView sendBtn = new TextView(this);
        sendBtn.setText("Отпр.");
        sendBtn.setTextColor(0xFFFFFFFF);
        sendBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        sendBtn.setTypeface(Typeface.DEFAULT_BOLD);
        sendBtn.setBackground(theme.pillDrawable(theme.accent, 12));
        sendBtn.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        sendBtn.setOnClickListener(v -> {
            String txt = msgInput.getText().toString().trim();
            if (!txt.isEmpty()) {
                msgInput.setText("");
                sendPayload("text", txt);
            }
        });
        composer.addView(sendBtn);
        outer.addView(composer);

        rootOverlay.addView(outer);
        setContentView(rootOverlay);
        theme.applySystemBars(this, rootOverlay, statusBanner, composer);

        client.getDb().clearUnread(peerOnionId);
        refreshUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        client.addListener(this);
        client.startSyncLoop();
        client.getDb().clearUnread(peerOnionId);
        refreshUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        client.removeListener(this);
        stopRecordingQuietly();
        stopPlayerQuietly();
    }

    @Override
    public void onEmergencyUpdate() {
        if (!isFinishing()) {
            client.getDb().clearUnread(peerOnionId);
            refreshUi();
        }
    }

    private void sendPayload(String kind, String body) {
        boolean ok = client.sendMessage(peerOnionId, kind, body);
        if (!ok) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Не удалось зашифровать сообщение (нет публичного ключа)");
        } else {
            refreshUi();
        }
    }

    /** Sends compact coordinates (lat, lng, accuracy) without loading any map tiles */
    private void sendCompactLocation() {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            Location best = null;
            if (lm != null) {
                for (String prov : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
                    try {
                        Location loc = lm.getLastKnownLocation(prov);
                        if (loc != null && (best == null || loc.getTime() > best.getTime())) {
                            best = loc;
                        }
                    } catch (SecurityException ignored) {
                    }
                }
            }
            if (best != null) {
                String geo = String.format(Locale.US, "GEO: %.5f, %.5f (±%.0f м)",
                        best.getLatitude(), best.getLongitude(), best.getAccuracy());
                sendPayload("geo", geo);
            } else {
                OnionTheme.showTelegramToast(rootOverlay, theme,
                        "Геолокация недоступна (разрешите GPS в настройках Android)");
            }
        } catch (Throwable t) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Ошибка получения координат");
        }
    }

    /** Toggles ultra-low-bitrate AMR-NB voice recording (7.95 kbps ~ 1 KB/s, EDGE-compatible) */
    private void toggleVoiceRecord() {
        if (!recording) {
            try {
                currentVoiceFile = new File(getCacheDir(), "onion_voice_" + System.currentTimeMillis() + ".3gp");
                recorder = new MediaRecorder();
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
                recorder.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP);
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);
                recorder.setAudioSamplingRate(8000);
                recorder.setAudioEncodingBitRate(7950);
                recorder.setOutputFile(currentVoiceFile.getAbsolutePath());
                recorder.prepare();
                recorder.start();
                recording = true;
                voiceBtn.setText("Стоп");
                voiceBtn.setTextColor(0xFFFFFFFF);
                voiceBtn.setBackground(theme.pillDrawable(0xFFEF4444, 12));
                OnionTheme.showTelegramToast(rootOverlay, theme, "Запись голоса 8 кбит/с (нажмите Стоп для отправки)");
            } catch (Throwable t) {
                stopRecordingQuietly();
                OnionTheme.showTelegramToast(rootOverlay, theme, "Нет доступа к микрофону: " + t.getMessage());
            }
        } else {
            try {
                recorder.stop();
            } catch (Throwable ignored) {
            }
            stopRecordingQuietly();
            if (currentVoiceFile != null && currentVoiceFile.exists() && currentVoiceFile.length() > 100) {
                try {
                    byte[] bytes = readFileBytes(currentVoiceFile);
                    if (bytes.length > 96 * 1024) {
                        OnionTheme.showTelegramToast(rootOverlay, theme, "Голосовое слишком длинное (лимит 96 КБ)");
                    } else {
                        String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                        sendPayload("voice", b64);
                        OnionTheme.showTelegramToast(rootOverlay, theme,
                                "Голосовое отправлено (" + (bytes.length / 1024 + 1) + " КБ)");
                    }
                } catch (Throwable t) {
                    OnionTheme.showTelegramToast(rootOverlay, theme, "Ошибка кодирования голоса");
                } finally {
                    currentVoiceFile.delete();
                }
            }
        }
    }

    private void stopRecordingQuietly() {
        recording = false;
        if (recorder != null) {
            try { recorder.release(); } catch (Throwable ignored) {}
            recorder = null;
        }
        if (voiceBtn != null) {
            voiceBtn.setText("Голос");
            voiceBtn.setTextColor(theme.textPrimary);
            voiceBtn.setBackground(theme.inputDrawable());
        }
    }

    private void playVoiceBase64(String b64) {
        stopPlayerQuietly();
        try {
            byte[] raw = Base64.decode(b64, Base64.DEFAULT);
            File tmp = new File(getCacheDir(), "onion_play.3gp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(raw);
            }
            activePlayer = new MediaPlayer();
            activePlayer.setDataSource(tmp.getAbsolutePath());
            activePlayer.prepare();
            activePlayer.start();
            OnionTheme.showTelegramToast(rootOverlay, theme, "Воспроизведение голосового (" + (raw.length / 1024 + 1) + " КБ)");
        } catch (Throwable t) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Не удалось воспроизвести голосовое");
        }
    }

    private void stopPlayerQuietly() {
        if (activePlayer != null) {
            try { activePlayer.stop(); } catch (Throwable ignored) {}
            try { activePlayer.release(); } catch (Throwable ignored) {}
            activePlayer = null;
        }
    }

    private void refreshUi() {
        boolean online = client.isServerOnline();
        statusBanner.setBackgroundColor(online ? 0xFF15803D : 0xFFB45309);
        statusBannerText.setText(client.getStatusBannerText());

        List<EmergencyDb.Message> msgs = client.getDb().listMessages(peerOnionId);
        msgList.removeAllViews();
        if (msgs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Сообщения шифруются сквозным E2EE (ECDH P-256 + AES-256-GCM).\n"
                    + "Сервер RU-SPB не видит текст и удаляет пакет сразу после доставки.");
            empty.setTextColor(theme.textSecondary);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(theme.dp(16), theme.dp(32), theme.dp(16), theme.dp(16));
            msgList.addView(empty);
            return;
        }

        for (final EmergencyDb.Message m : msgs) {
            LinearLayout wrapper = new LinearLayout(this);
            wrapper.setOrientation(LinearLayout.HORIZONTAL);
            wrapper.setGravity(m.incoming ? Gravity.START : Gravity.END);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            wlp.bottomMargin = theme.dp(8);
            wrapper.setLayoutParams(wlp);

            LinearLayout bubble = new LinearLayout(this);
            bubble.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(theme.dp(16));
            if ("sos".equals(m.kind)) {
                bg.setColor(m.incoming ? 0xFF991B1B : 0xFFB91C1C);
            } else {
                bg.setColor(m.incoming ? theme.cardBg : theme.accent);
            }
            bubble.setBackground(bg);
            bubble.setPadding(theme.dp(12), theme.dp(9), theme.dp(12), theme.dp(8));

            TextView bodyTv = new TextView(this);
            int txtColor = (m.incoming && !"sos".equals(m.kind)) ? theme.textPrimary : 0xFFFFFFFF;
            bodyTv.setTextColor(txtColor);
            bodyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);

            if ("voice".equals(m.kind)) {
                int kb = Math.max(1, (m.body.length() * 3 / 4) / 1024);
                bodyTv.setText("Голосовое 8 кбит/с (" + kb + " КБ) — нажмите для прослушивания");
                bodyTv.setTypeface(Typeface.DEFAULT_BOLD);
                bubble.setOnClickListener(v -> playVoiceBase64(m.body));
            } else {
                bodyTv.setText(m.body);
            }
            bubble.addView(bodyTv);

            TextView metaTv = new TextView(this);
            String stLabel = m.incoming ? ""
                    : ("queued".equals(m.status) ? " • в очереди"
                    : ("sent".equals(m.status) ? " • отправлено" : " • доставлено"));
            metaTv.setText(timeFmt.format(new Date(m.createdAt)) + stLabel);
            metaTv.setTextColor((m.incoming && !"sos".equals(m.kind)) ? theme.textSecondary : 0xCCFFFFFF);
            metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            metaTv.setGravity(Gravity.END);
            metaTv.setPadding(0, theme.dp(3), 0, 0);
            bubble.addView(metaTv);

            wrapper.addView(bubble);
            msgList.addView(wrapper);
        }

        msgScroll.post(() -> msgScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void addSosChip(LinearLayout parent, String label, Runnable action) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(theme.accent);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(theme.inputDrawable());
        tv.setPadding(theme.dp(8), theme.dp(7), theme.dp(8), theme.dp(7));
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tv.setOnClickListener(v -> action.run());
        parent.addView(tv);
    }

    private View hSpace(int dpVal) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(dpVal), 1));
        return v;
    }

    private static byte[] readFileBytes(File f) throws Exception {
        byte[] buf = new byte[(int) f.length()];
        try (FileInputStream fis = new FileInputStream(f)) {
            int off = 0;
            while (off < buf.length) {
                int n = fis.read(buf, off, buf.length - off);
                if (n < 0) break;
                off += n;
            }
        }
        return buf;
    }
}
