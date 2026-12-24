package com.oniongram.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import com.exteragram.messenger.preferences.BasePreferencesActivity;
import com.oniongram.OnionConfig;

import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

/**
 * Native BasePreferencesActivity for Funstat / Telelog OSINT settings.
 */
public class OnionFunstatPreferencesActivity extends BasePreferencesActivity {

    private static final int ID_ENABLED = 1;
    private static final int ID_NAME_HISTORY = 2;
    private static final int ID_COMMON_GROUPS = 3;
    private static final int ID_CONFIRM_PAID = 4;
    private static final int ID_SET_TOKEN = 5;
    private static final int ID_OPEN_ANALYZER = 6;
    private static final int ID_CLEAR_TOKEN = 7;

    @Override
    public String getTitle() {
        return "Анализ Funstat";
    }

    @Override
    public void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        Context ctx = getParentActivity();
        if (ctx == null) ctx = getContext();
        if (ctx == null) return;
        OnionConfig cfg = OnionConfig.getInstance(ctx);

        items.add(UItem.asHeader("Аналитика профилей (Telelog / Funstat)"));
        items.add(UItem.asCheck(ID_ENABLED, "Кнопка Funstat в профиле",
                "Пункт «Анализ аккаунта» в меню профиля (три точки)", false)
                .setChecked(cfg.isFunstatEnabled()));
        items.add(UItem.asCheck(ID_NAME_HISTORY, "История имён и @username",
                "Отображать прошлые никнеймы и даты их смены", false)
                .setChecked(cfg.isFunstatNameHistory()));
        items.add(UItem.asCheck(ID_COMMON_GROUPS, "Общие группы и активность",
                "Показывать публичные чаты и статистику сообщений", false)
                .setChecked(cfg.isFunstatCommonGroups()));
        items.add(UItem.asCheck(ID_CONFIRM_PAID, "Подтверждать платные запросы API",
                "Спрашивать подтверждение перед открытием платных архивов", false)
                .setChecked(cfg.isConfirmPaidRequests()));
        items.add(UItem.asShadow());

        items.add(UItem.asHeader("Токен и OSINT-поиск"));
        String tok = cfg.getFunstatToken();
        boolean hasTok = tok != null && !tok.trim().isEmpty();
        items.add(UItem.asButton(ID_SET_TOKEN, "API-токен Funstat / Telelog",
                hasTok ? "Установлен" : "Не задан"));
        items.add(UItem.asButton(ID_OPEN_ANALYZER, "Открыть OSINT-анализатор"));
        items.add(UItem.asButton(ID_CLEAR_TOKEN, "Очистить токен").red());
        items.add(UItem.asShadow("Введите собственный JWT-токен Funstat / Telelog для выполнения запросов анализа."));
    }

    @Override
    public void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        Activity act = getParentActivity();
        if (act == null) return;
        OnionConfig cfg = OnionConfig.getInstance(act);

        switch (item.id) {
            case ID_ENABLED:
                cfg.setFunstatEnabled(!cfg.isFunstatEnabled());
                refresh();
                break;
            case ID_NAME_HISTORY:
                cfg.setFunstatNameHistory(!cfg.isFunstatNameHistory());
                refresh();
                break;
            case ID_COMMON_GROUPS:
                cfg.setFunstatCommonGroups(!cfg.isFunstatCommonGroups());
                refresh();
                break;
            case ID_CONFIRM_PAID:
                cfg.setConfirmPaidRequests(!cfg.isConfirmPaidRequests());
                refresh();
                break;
            case ID_SET_TOKEN: {
                final EditText et = new EditText(act);
                et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
                et.setHint("Вставьте свой Funstat / Telelog JWT токен");
                et.setText(cfg.getFunstatToken());
                new AlertDialog.Builder(act)
                        .setTitle("API-токен Funstat")
                        .setView(et)
                        .setPositiveButton("Сохранить", (d, w) -> {
                            cfg.setFunstatToken(et.getText().toString().trim());
                            refresh();
                            Toast.makeText(act, "Токен сохранён", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Отмена", null)
                        .show();
                break;
            }
            case ID_OPEN_ANALYZER:
                act.startActivity(new Intent(act, OnionDossierActivity.class));
                break;
            case ID_CLEAR_TOKEN:
                cfg.setFunstatToken("");
                refresh();
                Toast.makeText(act, "Токен очищен", Toast.LENGTH_SHORT).show();
                break;
            default:
                break;
        }
    }

    private void refresh() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }
}
