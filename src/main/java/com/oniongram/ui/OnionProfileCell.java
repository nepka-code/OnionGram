package com.oniongram.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.oniongram.OnionConfig;
import com.oniongram.funstat.FunstatClient;
import java.util.List;

/**
 * Reusable minimalist dark-mode OSINT card for embedding into user profiles.
 */
public class OnionProfileCell extends LinearLayout {
    private final FunstatClient funstatClient;
    private final OnionConfig config;
    private final TextView statsText;
    private final TextView historyResultsText;
    private long currentUserId;

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    public OnionProfileCell(Context context) {
        super(context);
        this.config = OnionConfig.getInstance(context);
        this.funstatClient = new FunstatClient(context);

        setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1B1B22"));
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Color.parseColor("#2A2A36"));
        setBackground(bg);
        setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView header = new TextView(context);
        header.setText("АНАЛИТИКА ПРОФИЛЯ (TELELOG / FUNSTAT)");
        header.setTextColor(Color.parseColor("#03DAC6"));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setPadding(0, 0, 0, dp(8));
        addView(header);

        statsText = new TextView(context);
        statsText.setText("Загрузка базовых метаданных...");
        statsText.setTextColor(Color.parseColor("#E6E6F0"));
        statsText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        statsText.setPadding(0, 0, 0, dp(10));
        addView(statsText);

        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView btnUsernames = createActionButton(context, "История @username");
        btnUsernames.setOnClickListener(v -> fetchUsernames());

        TextView btnNames = createActionButton(context, "История имен");
        btnNames.setOnClickListener(v -> confirmAndFetchNames());

        TextView btnFull = createActionButton(context, "Полное досье");
        btnFull.setOnClickListener(v -> {
            Intent intent = new Intent(context, OnionDossierActivity.class);
            intent.putExtra(OnionDossierActivity.EXTRA_USER_ID, currentUserId);
            context.startActivity(intent);
        });

        btnRow.addView(btnUsernames);
        btnRow.addView(btnNames);
        btnRow.addView(btnFull);
        addView(btnRow);

        historyResultsText = new TextView(context);
        historyResultsText.setTextColor(Color.parseColor("#B5B5C5"));
        historyResultsText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        historyResultsText.setPadding(0, dp(8), 0, 0);
        historyResultsText.setVisibility(GONE);
        addView(historyResultsText);
    }

    private TextView createActionButton(Context ctx, String title) {
        TextView btn = new TextView(ctx);
        btn.setText(title);
        btn.setTextColor(Color.parseColor("#BB86FC"));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#252532"));
        bg.setCornerRadius(dp(8));
        btn.setBackground(bg);
        btn.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, dp(8), 0);
        btn.setLayoutParams(params);
        return btn;
    }

    public void bindUser(long userId) {
        this.currentUserId = userId;
        if (!config.isFunstatEnabled()) {
            setVisibility(GONE);
            return;
        }
        setVisibility(VISIBLE);
        historyResultsText.setVisibility(GONE);

        funstatClient.getUserStatsMin(userId, new FunstatClient.Callback<FunstatClient.UserStats>() {
            @Override
            public void onSuccess(FunstatClient.UserStats result) {
                String info = "Сообщений в базе: " + result.totalMsgCount + "\n"
                        + "Общих групп: " + result.totalGroups + " | Админ: " + result.admInGroups + "\n"
                        + "Первая запись: " + (result.firstMsgDate.isEmpty() ? "Неизвестно" : result.firstMsgDate) + "\n"
                        + "Активность: " + (result.isActive ? "Активен" : "Скрыт / Нет данных");
                statsText.setText(info);
            }

            @Override
            public void onError(String error) {
                statsText.setText("Данные OSINT недоступны: " + error);
            }
        });
    }

    private void fetchUsernames() {
        Toast.makeText(getContext(), "Запрос архива @username...", Toast.LENGTH_SHORT).show();
        funstatClient.getUsernames(currentUserId, new FunstatClient.Callback<List<String>>() {
            @Override
            public void onSuccess(List<String> result) {
                historyResultsText.setVisibility(VISIBLE);
                if (result.isEmpty()) {
                    historyResultsText.setText("Смены @username не обнаружены в базе.");
                } else {
                    StringBuilder sb = new StringBuilder("История @username:\n");
                    for (String u : result) {
                        sb.append("- ").append(u).append("\n");
                    }
                    historyResultsText.setText(sb.toString().trim());
                }
            }

            @Override
            public void onError(String error) {
                Toast.makeText(getContext(), error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmAndFetchNames() {
        if (config.isConfirmPaidRequests()) {
            new AlertDialog.Builder(getContext(), AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                    .setTitle("Запрос истории имен")
                    .setMessage("Обращение к архиву имен может использовать баланс API токена. Продолжить?")
                    .setPositiveButton("Запросить", (dialog, which) -> executeNamesFetch())
                    .setNegativeButton("Отмена", null)
                    .show();
        } else {
            executeNamesFetch();
        }
    }

    private void executeNamesFetch() {
        funstatClient.getNamesHistory(currentUserId, new FunstatClient.Callback<List<FunstatClient.HistoryItem>>() {
            @Override
            public void onSuccess(List<FunstatClient.HistoryItem> result) {
                historyResultsText.setVisibility(VISIBLE);
                if (result.isEmpty()) {
                    historyResultsText.setText("История смены имен пуста.");
                } else {
                    StringBuilder sb = new StringBuilder("Архив имен:\n");
                    for (FunstatClient.HistoryItem item : result) {
                        sb.append("- ").append(item.formatLine()).append("\n");
                    }
                    historyResultsText.setText(sb.toString().trim());
                }
            }

            @Override
            public void onError(String error) {
                Toast.makeText(getContext(), error, Toast.LENGTH_LONG).show();
            }
        });
    }
}
