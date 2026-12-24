package com.oniongram.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.oniongram.emergency.EmergencyDb;
import com.oniongram.emergency.OnionCrypto;
import com.oniongram.emergency.OnionreshClient;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Onionresh Emergency Mode — identical Telegram Chats workspace design,
 * completely isolated database (onionresh_emergency.db), E2EE chats,
 * search bar, folder tabs, floating '+' FAB, and bottom Telegram nav bar.
 */
public class OnionEmergencyActivity extends Activity implements OnionreshClient.Listener {

    private OnionTheme theme;
    private OnionreshClient client;
    private FrameLayout rootOverlay;

    private LinearLayout topBar;
    private View statusDot;
    private TextView statusSubText;
    private EditText searchInput;
    private LinearLayout chatsList;
    private TextView emptyLabel;
    private TextView tabAll;
    private TextView tabSaved;

    private String searchQuery = "";
    private boolean savedFilterOnly = false;
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = OnionTheme.from(this);
        client = OnionreshClient.getInstance(this);

        // Ensure self "Избранное (E2EE)" chat exists so the list feels alive immediately like Telegram
        OnionCrypto.Identity me = client.getIdentity();
        if (me != null && client.getDb().getContact(me.onionId) == null) {
            client.getDb().upsertContact(me.onionId, "Избранное (E2EE)", me.pubKeyB64);
        }

        rootOverlay = new FrameLayout(this);
        rootOverlay.setBackgroundColor(theme.spark ? 0xFF000000 : theme.bg);
        theme.attachVisualBackdrop(rootOverlay);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        // 1. Telegram-style Top ActionBar ("Onionresh" + live status + quick "В Telegram")
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(theme.spark ? theme.headerBg : theme.cardBg);
        topBar.setPadding(theme.dp(16), theme.dp(10), theme.dp(14), theme.dp(10));

        statusDot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(0xFF10B981);
        statusDot.setBackground(dotBg);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(theme.dp(10), theme.dp(10));
        dLp.rightMargin = theme.dp(10);
        topBar.addView(statusDot, dLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleTv = new TextView(this);
        titleTv.setText("Onionresh");
        titleTv.setTextColor(theme.accent);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(titleTv);

        statusSubText = new TextView(this);
        statusSubText.setTextColor(theme.textSecondary);
        statusSubText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        titleCol.addView(statusSubText);
        topBar.addView(titleCol);

        TextView nodeBtn = new TextView(this);
        nodeBtn.setText("Узел");
        nodeBtn.setTextColor(theme.textPrimary);
        nodeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        nodeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        nodeBtn.setBackground(theme.inputDrawable());
        nodeBtn.setPadding(theme.dp(10), theme.dp(6), theme.dp(10), theme.dp(6));
        nodeBtn.setOnClickListener(v -> showNodeDialog());
        LinearLayout.LayoutParams nbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nbLp.rightMargin = theme.dp(6);
        topBar.addView(nodeBtn, nbLp);

        TextView exitTgBtn = new TextView(this);
        exitTgBtn.setText("В Telegram");
        exitTgBtn.setTextColor(0xFFFFFFFF);
        exitTgBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        exitTgBtn.setTypeface(Typeface.DEFAULT_BOLD);
        exitTgBtn.setBackground(theme.pillDrawable(theme.accent, 14));
        exitTgBtn.setPadding(theme.dp(12), theme.dp(6), theme.dp(12), theme.dp(6));
        exitTgBtn.setOnClickListener(v -> finish());
        topBar.addView(exitTgBtn);
        outer.addView(topBar);

        // 2. Telegram-style Search Bar + Folder Tabs
        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.VERTICAL);
        searchWrap.setBackgroundColor(theme.spark ? 0x00000000 : theme.cardBg);
        searchWrap.setPadding(theme.dp(14), theme.dp(4), theme.dp(14), theme.dp(8));

        searchInput = new EditText(this);
        searchInput.setHint("Поиск чатов или введите OnionID...");
        searchInput.setTextColor(theme.textPrimary);
        searchInput.setHintTextColor(theme.textSecondary);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        searchInput.setSingleLine(true);
        GradientDrawable sBg = new GradientDrawable();
        sBg.setColor(theme.inputBg);
        sBg.setCornerRadius(theme.dp(22));
        searchInput.setBackground(sBg);
        searchInput.setPadding(theme.dp(16), theme.dp(9), theme.dp(16), theme.dp(9));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim() : "";
                refreshUi();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchWrap.addView(searchInput);

        // Folder tabs ("Все чаты" | "Избранное")
        LinearLayout tabsRow = new LinearLayout(this);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = theme.dp(8);
        tabsRow.setLayoutParams(tLp);

        tabAll = makeFolderTab("Все чаты", true);
        tabAll.setOnClickListener(v -> {
            savedFilterOnly = false;
            styleFolderTab(tabAll, true);
            styleFolderTab(tabSaved, false);
            refreshUi();
        });
        tabSaved = makeFolderTab("Избранное E2EE", false);
        tabSaved.setOnClickListener(v -> {
            savedFilterOnly = true;
            styleFolderTab(tabAll, false);
            styleFolderTab(tabSaved, true);
            refreshUi();
        });
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tsLp.leftMargin = theme.dp(8);
        tabsRow.addView(tabAll);
        tabsRow.addView(tabSaved, tsLp);
        searchWrap.addView(tabsRow);
        outer.addView(searchWrap);

        // 3. Full-height Telegram Dialogs List
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(0, theme.dp(2), 0, theme.dp(88));

        chatsList = new LinearLayout(this);
        chatsList.setOrientation(LinearLayout.VERTICAL);
        listContainer.addView(chatsList);

        emptyLabel = new TextView(this);
        emptyLabel.setText("Чатов не найдено.\nНажмите «+» чтобы добавить собеседника по OnionID.");
        emptyLabel.setTextColor(theme.textSecondary);
        emptyLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        emptyLabel.setGravity(Gravity.CENTER);
        emptyLabel.setPadding(theme.dp(24), theme.dp(48), theme.dp(24), theme.dp(24));
        listContainer.addView(emptyLabel);

        scroll.addView(listContainer);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // 4. Floating Telegram-style Bottom Pill Navigation Bar
        LinearLayout navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable navBg = new GradientDrawable();
        navBg.setColor(theme.cardBg);
        navBg.setCornerRadius(theme.dp(28));
        navBg.setStroke(theme.dp(1), theme.cardStroke);
        navBar.setBackground(navBg);
        navBar.setElevation(theme.dp(6));
        navBar.setPadding(theme.dp(8), theme.dp(6), theme.dp(8), theme.dp(6));

        navBar.addView(makeNavItem("Чаты", true, () -> {
            savedFilterOnly = false;
            refreshUi();
        }));
        navBar.addView(makeNavItem("Мой ID", false, this::showMyIdDialog));
        navBar.addView(makeNavItem("Узел", false, this::showNodeDialog));
        navBar.addView(makeNavItem("Telegram", false, this::finish));

        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        navLp.setMargins(theme.dp(18), 0, theme.dp(18), theme.dp(16));

        // 5. Floating Action Button "+" (add contact by OnionID)
        TextView fab = new TextView(this);
        fab.setText("+");
        fab.setTextColor(0xFFFFFFFF);
        fab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        fab.setTypeface(Typeface.DEFAULT_BOLD);
        fab.setGravity(Gravity.CENTER);
        GradientDrawable fabBg = new GradientDrawable();
        fabBg.setShape(GradientDrawable.OVAL);
        fabBg.setColor(theme.accent);
        fab.setBackground(fabBg);
        fab.setElevation(theme.dp(8));
        fab.setOnClickListener(v -> showAddContactDialog());
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(theme.dp(56), theme.dp(56), Gravity.BOTTOM | Gravity.END);
        fabLp.setMargins(0, 0, theme.dp(18), theme.dp(82));

        rootOverlay.addView(outer);
        rootOverlay.addView(navBar, navLp);
        rootOverlay.addView(fab, fabLp);
        setContentView(rootOverlay);
        theme.applySystemBars(this, rootOverlay, topBar, listContainer);

        refreshUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        client.addListener(this);
        client.startSyncLoop();
        client.triggerImmediateSync();
        refreshUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        client.removeListener(this);
    }

    @Override
    public void onEmergencyUpdate() {
        if (!isFinishing()) {
            refreshUi();
        }
    }

    private void showMyIdDialog() {
        OnionCrypto.Identity me = client.getIdentity();
        final String myId = me != null ? me.onionId : "ON-UNKNOWN";
        new AlertDialog.Builder(this)
                .setTitle("Ваш Onionresh ID")
                .setMessage(myId + "\n\nПередайте этот ID собеседнику, чтобы общаться с E2EE-шифрованием без серверов Telegram.")
                .setPositiveButton("Копировать ID", (d, w) -> copyText(myId, "OnionID " + myId + " скопирован"))
                .setNeutralButton("Поделиться", (d, w) -> {
                    Intent si = new Intent(Intent.ACTION_SEND);
                    si.setType("text/plain");
                    si.putExtra(Intent.EXTRA_TEXT, "Мой Onionresh ID в OnionGram: " + myId);
                    startActivity(Intent.createChooser(si, "Поделиться OnionID"));
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showAddContactDialog() {
        EditText input = new EditText(this);
        input.setHint("Например: ON-95BB2A00");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        input.setPadding(theme.dp(16), theme.dp(12), theme.dp(16), theme.dp(12));

        new AlertDialog.Builder(this)
                .setTitle("Новый E2EE-чат Onionresh")
                .setMessage("Введите OnionID собеседника:")
                .setView(input)
                .setPositiveButton("Открыть чат", (d, w) -> {
                    final String q = input.getText().toString().trim().toUpperCase(Locale.US);
                    if (q.isEmpty()) return;
                    OnionTheme.showTelegramToast(rootOverlay, theme, "Поиск ключа " + q + "...");
                    new Thread(() -> {
                        EmergencyDb.Contact found = client.lookupContactBlocking(q);
                        runOnUiThread(() -> {
                            if (isFinishing()) return;
                            if (found != null) {
                                refreshUi();
                                openChat(found.onionId, found.displayName);
                            } else {
                                OnionTheme.showTelegramToast(rootOverlay, theme, "Пользователь " + q + " не найден");
                            }
                        });
                    }).start();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showNodeDialog() {
        EditText input = new EditText(this);
        input.setText(client.getServerUrl());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setPadding(theme.dp(16), theme.dp(12), theme.dp(16), theme.dp(12));

        new AlertDialog.Builder(this)
                .setTitle("Узел связи Onionresh")
                .setMessage("Введите HTTPS-адрес из OnionHub.exe или выберите пресет:")
                .setView(input)
                .setPositiveButton("Сохранить", (d, w) -> {
                    String u = input.getText().toString().trim();
                    if (!u.isEmpty()) {
                        client.setServerUrl(u);
                        OnionTheme.showTelegramToast(rootOverlay, theme, "Узел обновлён");
                    }
                })
                .setNeutralButton("ПК LAN", (d, w) -> {
                    client.setServerUrl(OnionreshClient.DEFAULT_LAN_URL);
                    OnionTheme.showTelegramToast(rootOverlay, theme, "Выбран локальный LAN");
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void openChat(String peerOnionId, String peerName) {
        Intent i = new Intent(this, OnionEmergencyChatActivity.class);
        i.putExtra("peer_onion_id", peerOnionId);
        i.putExtra("peer_name", peerName);
        startActivity(i);
    }

    private void refreshUi() {
        boolean online = client.isServerOnline();
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(online ? 0xFF10B981 : 0xFFF59E0B);
        statusDot.setBackground(dotBg);
        statusSubText.setText(client.getStatusBannerText());

        OnionCrypto.Identity me = client.getIdentity();
        String myId = me != null ? me.onionId : "";

        List<EmergencyDb.Contact> contacts = client.getDb().listContacts();
        chatsList.removeAllViews();
        int shown = 0;

        for (final EmergencyDb.Contact c : contacts) {
            if (savedFilterOnly && !c.onionId.equalsIgnoreCase(myId)) continue;
            if (!searchQuery.isEmpty()) {
                String q = searchQuery.toLowerCase(Locale.ROOT);
                if (!c.displayName.toLowerCase(Locale.ROOT).contains(q)
                        && !c.onionId.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(theme.spark ? 0x00000000 : theme.cardBg);
            row.setPadding(theme.dp(14), theme.dp(11), theme.dp(14), theme.dp(11));
            row.setOnClickListener(v -> openChat(c.onionId, c.displayName));

            // Telegram-style circular avatar
            TextView av = new TextView(this);
            boolean isSelf = c.onionId.equalsIgnoreCase(myId);
            String initials = isSelf ? "★" : (c.displayName.length() >= 2
                    ? c.displayName.substring(0, 2).toUpperCase(Locale.US) : "ON");
            av.setText(initials);
            av.setTextColor(0xFFFFFFFF);
            av.setTextSize(TypedValue.COMPLEX_UNIT_SP, isSelf ? 20f : 16f);
            av.setTypeface(Typeface.DEFAULT_BOLD);
            av.setGravity(Gravity.CENTER);
            GradientDrawable avBg = new GradientDrawable();
            avBg.setShape(GradientDrawable.OVAL);
            avBg.setColor(isSelf ? theme.accent : (0xFF3B82F6 ^ (c.onionId.hashCode() & 0x003F3F3F)));
            av.setBackground(avBg);
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(theme.dp(50), theme.dp(50));
            avLp.rightMargin = theme.dp(13);
            row.addView(av, avLp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameTv = new TextView(this);
            nameTv.setText(c.displayName);
            nameTv.setTextColor(theme.textPrimary);
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            col.addView(nameTv);

            TextView subTv = new TextView(this);
            subTv.setText((c.lastMsg != null && !c.lastMsg.isEmpty())
                    ? c.lastMsg : (c.onionId + " • Защищённый E2EE чат"));
            subTv.setTextColor(theme.textSecondary);
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            subTv.setMaxLines(1);
            subTv.setPadding(0, theme.dp(2), 0, 0);
            col.addView(subTv);
            row.addView(col);

            LinearLayout rightCol = new LinearLayout(this);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            rightCol.setGravity(Gravity.END);
            if (c.lastTs > 0) {
                TextView tsTv = new TextView(this);
                tsTv.setText(timeFmt.format(new Date(c.lastTs)));
                tsTv.setTextColor(theme.textSecondary);
                tsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                rightCol.addView(tsTv);
            }
            if (c.unread > 0) {
                TextView badge = new TextView(this);
                badge.setText(String.valueOf(c.unread));
                badge.setTextColor(0xFFFFFFFF);
                badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                badge.setBackground(theme.pillDrawable(theme.accent, 12));
                badge.setPadding(theme.dp(7), theme.dp(2), theme.dp(7), theme.dp(2));
                rightCol.addView(badge);
            }
            row.addView(rightCol);

            chatsList.addView(row);
            chatsList.addView(theme.createRowDivider(this, 77));
            shown++;
        }

        emptyLabel.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
    }

    private TextView makeFolderTab(String label, boolean active) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(theme.dp(14), theme.dp(6), theme.dp(14), theme.dp(6));
        styleFolderTab(tv, active);
        return tv;
    }

    private void styleFolderTab(TextView tv, boolean active) {
        if (active) {
            tv.setTextColor(theme.accent);
            GradientDrawable g = new GradientDrawable();
            g.setColor((theme.accent & 0x00FFFFFF) | 0x22000000);
            g.setCornerRadius(theme.dp(16));
            tv.setBackground(g);
        } else {
            tv.setTextColor(theme.textSecondary);
            tv.setBackground(null);
        }
    }

    private TextView makeNavItem(String label, boolean active, Runnable action) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(active ? theme.accent : theme.textSecondary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(theme.dp(6), theme.dp(8), theme.dp(6), theme.dp(8));
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tv.setOnClickListener(v -> action.run());
        return tv;
    }

    private void copyText(String text, String msg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Onionresh", text));
            OnionTheme.showTelegramToast(rootOverlay, theme, msg);
        }
    }
}
