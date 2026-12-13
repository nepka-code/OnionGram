package com.oniongram.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.oniongram.AyuBridge;
import com.oniongram.OnionConfig;
import com.oniongram.funstat.FunstatClient;
import java.util.List;
import java.util.Locale;

/**
 * OSINT Dossier & Text Search screen styled to match the OnionGram HTML design:
 * supports Light / Dark / AMOLED themes, dynamic accent & card radius,
 * 2x2 metrics grid, username/name/group/mention history, and Telegram profile jump.
 */
public class OnionDossierActivity extends Activity {

    public static final String EXTRA_USER_ID = "extra_user_id";
    public static final String EXTRA_CHAT_ID = "extra_chat_id";
    public static final String EXTRA_USERNAME = "extra_username";
    public static final String EXTRA_DISPLAY_NAME = "extra_display_name";

    private OnionConfig config;
    private OnionTheme theme;
    private FunstatClient client;
    private FrameLayout rootOverlay;

    private EditText searchInput;
    private TextView profileNameTv;
    private TextView profileMetaTv;
    private LinearLayout metricsGrid;
    private TextView metricTotalVal, metricGroupsVal, metricChatsVal, metricAdminVal;
    private TextView summaryView;
    private TextView detailsView;
    private LinearLayout actionsLayout;
    private TextView openTgBtn;

    private long activeUserId = 0;
    private String activeUsername = "";
    private String activeDisplayName = "";
    private final StringBuilder fullReportBuffer = new StringBuilder();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = OnionConfig.getInstance(this);
        theme = OnionTheme.from(this);
        client = new FunstatClient(this);

        rootOverlay = new FrameLayout(this);
        rootOverlay.setBackgroundColor(theme.bg);
        theme.attachVisualBackdrop(rootOverlay);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        // Top Bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(theme.headerBg);
        header.setPadding(theme.dp(16), theme.dp(10), theme.dp(16), theme.dp(10));

        header.addView(theme.createCircleBackButton(this, this::finish));

        TextView headerTitle = new TextView(this);
        headerTitle.setText("Анализ Funstat");
        headerTitle.setTextColor(theme.textPrimary);
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        headerTitle.setTypeface(Typeface.DEFAULT_BOLD);
        headerTitle.setGravity(Gravity.CENTER);
        headerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(headerTitle);

        TextView copyTop = new TextView(this);
        copyTop.setText("Копия");
        copyTop.setTextColor(theme.accent);
        copyTop.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        copyTop.setTypeface(Typeface.DEFAULT_BOLD);
        copyTop.setGravity(Gravity.CENTER);
        copyTop.setPadding(theme.dp(8), theme.dp(8), theme.dp(4), theme.dp(8));
        copyTop.setOnClickListener(v -> copyDossier());
        header.addView(copyTop);

        outer.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(theme.dp(16), theme.dp(8), theme.dp(16), theme.dp(32));

        // 1. Search Card (ID / @username / Text Search)
        content.addView(theme.createSectionLabel(this, "Поиск по ID, @username или тексту"));
        LinearLayout searchCard = theme.createCard(this);
        searchCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);

        searchInput = new EditText(this);
        searchInput.setHint("ID, @username или фраза...");
        searchInput.setHintTextColor(theme.textSecondary);
        searchInput.setTextColor(theme.textPrimary);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setBackground(theme.inputDrawable());
        searchInput.setPadding(theme.dp(13), theme.dp(10), theme.dp(13), theme.dp(10));
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        inLp.rightMargin = theme.dp(8);
        searchInput.setLayoutParams(inLp);
        searchInput.setOnEditorActionListener((TextView v, int actionId, KeyEvent event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN)) {
                runManualSearch();
                return true;
            }
            return false;
        });
        searchRow.addView(searchInput);

        TextView goBtn = makeBtn("Найти", true);
        goBtn.setOnClickListener(v -> runManualSearch());
        searchRow.addView(goBtn);
        searchCard.addView(searchRow);

        // Secondary search by message text button
        TextView textSearchBtn = makeBtn("Поиск по тексту сообщений в чатах", false);
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tsLp.topMargin = theme.dp(8);
        textSearchBtn.setLayoutParams(tsLp);
        textSearchBtn.setOnClickListener(v -> runTextSearch());
        searchCard.addView(textSearchBtn);

        content.addView(searchCard);

        // 2. Profile Summary Card
        content.addView(theme.createSectionLabel(this, "Сводка профиля (Telelog / Funstat)"));
        LinearLayout summaryCard = theme.createCard(this);
        summaryCard.setPadding(theme.dp(16), theme.dp(16), theme.dp(16), theme.dp(16));

        profileNameTv = new TextView(this);
        profileNameTv.setTextColor(theme.textPrimary);
        profileNameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        profileNameTv.setTypeface(Typeface.DEFAULT_BOLD);
        profileNameTv.setText("Ожидание запроса");
        summaryCard.addView(profileNameTv);

        profileMetaTv = new TextView(this);
        profileMetaTv.setTextColor(theme.textSecondary);
        profileMetaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        profileMetaTv.setPadding(0, theme.dp(2), 0, theme.dp(10));
        profileMetaTv.setText("Введите ID или @username выше, либо откройте профиль в OnionGram");
        summaryCard.addView(profileMetaTv);

        // 2x2 Metrics Grid
        metricsGrid = new LinearLayout(this);
        metricsGrid.setOrientation(LinearLayout.VERTICAL);
        metricsGrid.setVisibility(View.GONE);

        LinearLayout mRow1 = new LinearLayout(this);
        mRow1.setOrientation(LinearLayout.HORIZONTAL);
        metricTotalVal = addMetricTile(mRow1, "Всего сообщений");
        mRow1.addView(hSpace(8));
        metricGroupsVal = addMetricTile(mRow1, "В группах");
        metricsGrid.addView(mRow1);

        LinearLayout mRow2 = new LinearLayout(this);
        mRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mr2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mr2.topMargin = theme.dp(8);
        mr2.bottomMargin = theme.dp(12);
        mRow2.setLayoutParams(mr2);
        metricChatsVal = addMetricTile(mRow2, "Всего групп");
        mRow2.addView(hSpace(8));
        metricAdminVal = addMetricTile(mRow2, "Админ в группах");
        metricsGrid.addView(mRow2);
        summaryCard.addView(metricsGrid);

        summaryView = new TextView(this);
        summaryView.setTextColor(theme.textPrimary);
        summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        summaryView.setLineSpacing(theme.dp(3), 1f);
        summaryView.setTextIsSelectable(true);
        summaryView.setText("Готово к работе.");
        summaryCard.addView(summaryView);

        openTgBtn = makeBtn("Открыть профиль в Telegram", false);
        LinearLayout.LayoutParams tgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tgLp.topMargin = theme.dp(12);
        openTgBtn.setLayoutParams(tgLp);
        openTgBtn.setVisibility(View.GONE);
        openTgBtn.setOnClickListener(v -> {
            if (!activeUsername.isEmpty()) {
                AyuBridge.openTelegramUrl(this, "https://t.me/" + activeUsername);
            } else if (activeUserId != 0) {
                AyuBridge.openTelegramUrl(this, "tg://openmessage?user_id=" + activeUserId);
            }
        });
        summaryCard.addView(openTgBtn);
        content.addView(summaryCard);

        // 3. Deep History Action Pills
        actionsLayout = new LinearLayout(this);
        actionsLayout.setOrientation(LinearLayout.VERTICAL);
        actionsLayout.setVisibility(View.GONE);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnUsernames = makeWideBtn("История @username");
        btnUsernames.setOnClickListener(v -> requestExtendedSection("История @username", false, 1));
        TextView btnNames = makeWideBtn("История имён");
        btnNames.setOnClickListener(v -> requestExtendedSection("История имён", true, 2));
        row1.addView(btnUsernames);
        row1.addView(hSpace(8));
        row1.addView(btnNames);
        actionsLayout.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = theme.dp(8);
        r2Lp.bottomMargin = theme.dp(16);
        row2.setLayoutParams(r2Lp);
        TextView btnGroups = makeWideBtn("Общие группы");
        btnGroups.setOnClickListener(v -> requestExtendedSection("Группы и чаты", true, 3));
        TextView btnMentions = makeWideBtn("Упоминания");
        btnMentions.setOnClickListener(v -> requestExtendedSection("Упоминания в чатах", true, 4));
        row2.addView(btnGroups);
        row2.addView(hSpace(8));
        row2.addView(btnMentions);
        actionsLayout.addView(row2);
        content.addView(actionsLayout);

        // 4. Extended Details Card
        content.addView(theme.createSectionLabel(this, "Детальный отчёт"));
        LinearLayout detailsCard = theme.createCard(this);
        detailsCard.setPadding(theme.dp(16), theme.dp(14), theme.dp(16), theme.dp(14));

        detailsView = new TextView(this);
        detailsView.setTextColor(theme.textSecondary);
        detailsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        detailsView.setLineSpacing(theme.dp(3), 1f);
        detailsView.setTextIsSelectable(true);
        detailsView.setText("Выберите нужный раздел выше после загрузки сводки профиля.");
        detailsCard.addView(detailsView);
        content.addView(detailsCard);

        scroll.addView(content);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        rootOverlay.addView(outer);
        setContentView(rootOverlay);
        theme.applySystemBars(this, rootOverlay, header, content);

        // Handle incoming profile extras
        if (getIntent() != null) {
            activeUserId = getIntent().getLongExtra(EXTRA_USER_ID, 0L);
            activeUsername = nonNull(getIntent().getStringExtra(EXTRA_USERNAME));
            activeDisplayName = nonNull(getIntent().getStringExtra(EXTRA_DISPLAY_NAME));
            long chatId = getIntent().getLongExtra(EXTRA_CHAT_ID, 0L);

            if (activeUserId != 0) {
                searchInput.setText(String.valueOf(activeUserId));
                loadStatsForUserId(activeUserId);
            } else if (!activeUsername.isEmpty()) {
                searchInput.setText("@" + activeUsername);
                resolveAndLoad(activeUsername);
            } else if (chatId != 0) {
                profileNameTv.setText("Профиль чата / канала");
                profileMetaTv.setText("ID: " + chatId);
                summaryView.setText("Для анализа участника откройте его личный профиль или введите ID / @username в поле поиска.");
            }
        }
    }

    private TextView addMetricTile(LinearLayout row, String caption) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.inputBg);
        bg.setCornerRadius(theme.dp(14));
        bg.setStroke(theme.dp(1), theme.divider);
        tile.setBackground(bg);
        tile.setPadding(theme.dp(12), theme.dp(10), theme.dp(12), theme.dp(10));
        tile.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView val = new TextView(this);
        val.setText("0");
        val.setTextColor(theme.accent);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        tile.addView(val);

        TextView cap = new TextView(this);
        cap.setText(caption);
        cap.setTextColor(theme.textSecondary);
        cap.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tile.addView(cap);

        row.addView(tile);
        return val;
    }

    private void runManualSearch() {
        String raw = searchInput.getText().toString().trim();
        if (raw.isEmpty()) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Введите числовой ID или @username");
            return;
        }
        String cleaned = raw.replace("https://t.me/", "")
                .replace("http://t.me/", "")
                .replace("t.me/", "")
                .replace("@", "")
                .trim();

        if (isNumericId(cleaned)) {
            try {
                activeUserId = Long.parseLong(cleaned);
                activeUsername = "";
                activeDisplayName = "";
                loadStatsForUserId(activeUserId);
                return;
            } catch (NumberFormatException ignored) {
            }
        }
        activeDisplayName = "";
        resolveAndLoad(cleaned);
    }

    private void runTextSearch() {
        String raw = searchInput.getText().toString().trim();
        if (raw.length() < 3) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Введите минимум 3 символа");
            return;
        }
        detailsView.setTextColor(theme.textPrimary);
        detailsView.setText("Поиск сообщений по фразе «" + raw + "»...");
        client.searchText(raw, new FunstatClient.Callback<List<FunstatClient.HistoryItem>>() {
            @Override
            public void onSuccess(List<FunstatClient.HistoryItem> result) {
                if (isFinishing()) return;
                StringBuilder sb = new StringBuilder("Результаты поиска по тексту:\n");
                if (result == null || result.isEmpty()) {
                    sb.append("Совпадений не найдено.");
                } else {
                    int i = 1;
                    for (FunstatClient.HistoryItem item : result) {
                        sb.append(i++).append(". ").append(item.formatLine()).append("\n");
                    }
                }
                detailsView.setText(sb.toString().trim());
                fullReportBuffer.append("\n").append(sb);
            }

            @Override
            public void onError(String error) {
                if (!isFinishing()) detailsView.setText(error);
            }
        });
    }

    private void resolveAndLoad(String username) {
        profileNameTv.setText("@" + username);
        profileMetaTv.setText("Разрешение @username в Telegram ID...");
        metricsGrid.setVisibility(View.GONE);
        summaryView.setText("Запрос к Telelog API...");
        actionsLayout.setVisibility(View.GONE);
        openTgBtn.setVisibility(View.GONE);

        client.resolveUsername(username, new FunstatClient.Callback<FunstatClient.UserStats>() {
            @Override
            public void onSuccess(FunstatClient.UserStats resolved) {
                if (isFinishing()) return;
                activeUserId = resolved.id;
                activeUsername = !resolved.username.isEmpty() ? resolved.username : username;
                String fullName = (resolved.firstName + " " + resolved.lastName).trim();
                if (!fullName.isEmpty()) activeDisplayName = fullName;
                loadStatsForUserId(activeUserId);
            }

            @Override
            public void onError(String error) {
                if (isFinishing()) return;
                profileMetaTv.setText("Не найдено при резолве");
                summaryView.setText(error + "\n\nСовет: откройте профиль человека в чате и нажмите «Анализ аккаунта» в меню (три точки).");
            }
        });
    }

    private void loadStatsForUserId(long userId) {
        profileNameTv.setText(!activeDisplayName.isEmpty() ? activeDisplayName : ("ID: " + userId));
        profileMetaTv.setText("Загрузка базовой аналитики...");
        summaryView.setText("Подключение к базе Telelog / FunStat...");
        actionsLayout.setVisibility(View.VISIBLE);
        openTgBtn.setVisibility(View.VISIBLE);

        client.getUserStatsMin(userId, new FunstatClient.Callback<FunstatClient.UserStats>() {
            @Override
            public void onSuccess(FunstatClient.UserStats stats) {
                if (isFinishing()) return;
                String apiName = (stats.firstName + " " + stats.lastName).trim();
                String shownName = !apiName.isEmpty() ? apiName : (!activeDisplayName.isEmpty() ? activeDisplayName : "Без имени");
                String shownUser = !stats.username.isEmpty() ? ("@" + stats.username)
                        : (!activeUsername.isEmpty() ? ("@" + activeUsername) : "нет @username");

                profileNameTv.setText(shownName);
                profileMetaTv.setText("ID: " + stats.id + "  •  " + shownUser
                        + "  •  " + (stats.isBot ? "Бот" : "Пользователь"));

                metricsGrid.setVisibility(View.VISIBLE);
                metricTotalVal.setText(String.valueOf(stats.totalMsgCount));
                metricGroupsVal.setText(String.valueOf(stats.msgInGroupsCount));
                metricChatsVal.setText(String.valueOf(stats.totalGroups));
                metricAdminVal.setText(String.valueOf(stats.admInGroups));

                StringBuilder sb = new StringBuilder();
                sb.append("Статус в БД: ").append(stats.isActive ? "Активен" : "Скрыт / Неактивен").append("\n");
                sb.append("Смен имени: ").append(stats.namesCount)
                        .append("  |  Смен @username: ").append(stats.usernamesCount).append("\n");
                if (!stats.firstMsgDate.isEmpty()) {
                    sb.append("Первая запись: ").append(stats.firstMsgDate).append("\n");
                }
                if (!stats.lastMsgDate.isEmpty()) {
                    sb.append("Последняя запись: ").append(stats.lastMsgDate).append("\n");
                }
                if (stats.currentBalance >= 0) {
                    sb.append("Баланс API токена: ").append(String.format(Locale.US, "%.2f", stats.currentBalance));
                }

                String text = sb.toString().trim();
                summaryView.setText(text);

                fullReportBuffer.setLength(0);
                fullReportBuffer.append("=== OnionGram OSINT Досье ===\n")
                        .append(shownName).append(" (").append(shownUser).append(", ID ").append(stats.id).append(")\n")
                        .append("Сообщений: ").append(stats.totalMsgCount)
                        .append(" | Групп: ").append(stats.totalGroups).append("\n")
                        .append(text).append("\n");
            }

            @Override
            public void onError(String error) {
                if (isFinishing()) return;
                metricsGrid.setVisibility(View.GONE);
                profileMetaTv.setText("ID: " + userId + (!activeUsername.isEmpty() ? "  •  @" + activeUsername : ""));
                summaryView.setText("Статус базы OSINT:\n" + error);
            }
        });
    }

    private void requestExtendedSection(String sectionTitle, boolean mayCostCredits, int mode) {
        if (activeUserId == 0) {
            OnionTheme.showTelegramToast(rootOverlay, theme, "Сначала выберите пользователя");
            return;
        }
        if (mayCostCredits && config.isConfirmPaidRequests()) {
            new AlertDialog.Builder(this, theme.dark ? AlertDialog.THEME_DEVICE_DEFAULT_DARK : AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                    .setTitle(sectionTitle)
                    .setMessage("Запрос раздела «" + sectionTitle + "» может использовать баланс API токена. Продолжить?")
                    .setPositiveButton("Запросить", (d, w) -> executeExtendedSection(sectionTitle, mode))
                    .setNegativeButton("Отмена", null)
                    .show();
        } else {
            executeExtendedSection(sectionTitle, mode);
        }
    }

    private void executeExtendedSection(String sectionTitle, int mode) {
        detailsView.setTextColor(theme.textPrimary);
        detailsView.setText("Загрузка раздела «" + sectionTitle + "»...");
        FunstatClient.Callback<List<FunstatClient.HistoryItem>> cb =
                new FunstatClient.Callback<List<FunstatClient.HistoryItem>>() {
                    @Override
                    public void onSuccess(List<FunstatClient.HistoryItem> result) {
                        if (isFinishing()) return;
                        StringBuilder sb = new StringBuilder();
                        sb.append(sectionTitle).append(":\n\n");
                        if (result == null || result.isEmpty()) {
                            sb.append("Записей не обнаружено.");
                        } else {
                            int idx = 1;
                            for (FunstatClient.HistoryItem item : result) {
                                sb.append(idx++).append(". ").append(item.formatLine()).append("\n");
                            }
                        }
                        String rendered = sb.toString().trim();
                        detailsView.setText(rendered);
                        fullReportBuffer.append("\n").append(rendered).append("\n");
                    }

                    @Override
                    public void onError(String error) {
                        if (!isFinishing()) detailsView.setText(sectionTitle + ":\n" + error);
                    }
                };

        switch (mode) {
            case 1: client.getUsernamesHistory(activeUserId, cb); break;
            case 2: client.getNamesHistory(activeUserId, cb); break;
            case 3: client.getGroupsHistory(activeUserId, cb); break;
            case 4: client.getMentions(activeUserId, cb); break;
        }
    }

    private void copyDossier() {
        String text = fullReportBuffer.length() > 0
                ? fullReportBuffer.toString().trim()
                : (profileNameTv.getText() + "\n" + summaryView.getText());
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("OnionGram OSINT", text));
            OnionTheme.showTelegramToast(rootOverlay, theme, "Досье скопировано");
        }
    }

    private TextView makeBtn(String label, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(theme.dp(14), theme.dp(10), theme.dp(14), theme.dp(10));
        if (primary) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setBackground(theme.pillDrawable(theme.accent, 12));
        } else {
            tv.setTextColor(theme.accent);
            tv.setBackground(theme.inputDrawable());
        }
        return tv;
    }

    private TextView makeWideBtn(String label) {
        TextView tv = makeBtn(label, false);
        tv.setTextColor(theme.textPrimary);
        tv.setBackground(theme.cardDrawable());
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return tv;
    }

    private View hSpace(int dpVal) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(dpVal), 1));
        return v;
    }

    private static boolean isNumericId(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private static String nonNull(String s) {
        return s == null ? "" : s.trim();
    }
}
