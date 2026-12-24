package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;

import com.exteragram.messenger.preferences.BasePreferencesActivity;
import com.oniongram.OnionConfig;
import com.oniongram.reposts.OnionRepostsManager;

import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

/**
 * Native BasePreferencesActivity for onionGram Privacy settings.
 */
public class OnionPrivacyPreferencesActivity extends BasePreferencesActivity {

    private static final int ID_GHOST = 1;
    private static final int ID_HIDE_TYPING = 2;
    private static final int ID_ANTI_DELETE = 3;
    private static final int ID_ANTI_EDIT = 4;
    private static final int ID_VIEW_ONCE = 5;
    private static final int ID_HIDE_SCREENSHOT = 6;
    private static final int ID_STRIP_EXIF = 7;
    private static final int ID_REPOSTS_PRIVACY = 8;
    private static final int ID_PHOTO_AMBIENT = 9;
    private static final int ID_SECURITY_TOOLS = 10;

    @Override
    public String getTitle() {
        return "Приватность";
    }

    @Override
    public void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        Context ctx = getParentActivity();
        if (ctx == null) ctx = getContext();
        if (ctx == null) return;
        OnionConfig cfg = OnionConfig.getInstance(ctx);

        items.add(UItem.asHeader("Анонимность и защита данных"));
        items.add(UItem.asCheck(ID_GHOST, "Режим Призрака (Ghost Mode)",
                "Не отправлять статус прочтения сообщений, историй и «В сети»", false)
                .setChecked(cfg.isGhostModeEnabled()));
        items.add(UItem.asCheck(ID_HIDE_TYPING, "Скрыть набор текста",
                "Отключить индикаторы «печатает...» и «записывает голос»", false)
                .setChecked(cfg.isHideTypingEnabled()));
        items.add(UItem.asCheck(ID_ANTI_DELETE, "Сохранять удалённые сообщения",
                "Оставлять удалённые собеседником сообщения локально", false)
                .setChecked(cfg.isAntiDeleteEnabled()));
        items.add(UItem.asCheck(ID_ANTI_EDIT, "Сохранять историю правок",
                "Записывать предыдущие версии отредактированных сообщений", false)
                .setChecked(cfg.isAntiEditEnabled()));
        items.add(UItem.asCheck(ID_VIEW_ONCE, "Сохранять View-Once медиа",
                "Предотвращать самоуничтожение одноразовых фото и видео", false)
                .setChecked(cfg.isSaveViewOnceEnabled()));
        items.add(UItem.asCheck(ID_HIDE_SCREENSHOT, "Скрыть уведомление о скриншоте",
                "Не отправлять сигнал о снимке экрана в секретных чатах", false)
                .setChecked(cfg.isHideScreenshotEnabled()));
        items.add(UItem.asCheck(ID_STRIP_EXIF, "Очищать EXIF-метаданные",
                "Очиститель EXIF также доступен в «Инструментах защиты»", false)
                .setChecked(cfg.isStripExifEnabled()));
        items.add(UItem.asShadow());

        items.add(UItem.asHeader("Профиль и медиа"));
        items.add(UItem.asButton(ID_REPOSTS_PRIVACY, "Репосты в профиле", cfg.getRepostsPrivacyLabel()));
        items.add(UItem.asCheck(ID_PHOTO_AMBIENT, "Цветовая подсветка краёв фото и видео",
                "Адаптивная подсветка под цветовую гамму открытого медиа", true)
                .setChecked(cfg.isPhotoAmbientGlowEnabled()));
        items.add(UItem.asShadow());

        items.add(UItem.asHeader("Инструменты защиты"));
        items.add(UItem.asButton(ID_SECURITY_TOOLS,
                OnionMainPreferencesActivity.resDrawable(ctx, "msg_settings"),
                "Инструменты защиты"));
        items.add(UItem.asShadow("Проверка IP и Tor, очистка EXIF-метаданных фото, зашифрованный сейф заметок и генератор паролей."));
    }

    @Override
    public void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        Activity act = getParentActivity();
        if (act == null) return;
        OnionConfig cfg = OnionConfig.getInstance(act);

        switch (item.id) {
            case ID_GHOST:
                cfg.setGhostModeEnabled(!cfg.isGhostModeEnabled());
                refresh();
                break;
            case ID_HIDE_TYPING:
                cfg.setHideTypingEnabled(!cfg.isHideTypingEnabled());
                refresh();
                break;
            case ID_ANTI_DELETE:
                cfg.setAntiDeleteEnabled(!cfg.isAntiDeleteEnabled());
                refresh();
                break;
            case ID_ANTI_EDIT:
                cfg.setAntiEditEnabled(!cfg.isAntiEditEnabled());
                refresh();
                break;
            case ID_VIEW_ONCE:
                cfg.setSaveViewOnceEnabled(!cfg.isSaveViewOnceEnabled());
                refresh();
                break;
            case ID_HIDE_SCREENSHOT:
                cfg.setHideScreenshotEnabled(!cfg.isHideScreenshotEnabled());
                refresh();
                break;
            case ID_STRIP_EXIF:
                cfg.setStripExifEnabled(!cfg.isStripExifEnabled());
                refresh();
                break;
            case ID_REPOSTS_PRIVACY:
                OnionRepostsManager.openPrivacyDialog(act, this::refresh);
                break;
            case ID_PHOTO_AMBIENT:
                cfg.setPhotoAmbientGlowEnabled(!cfg.isPhotoAmbientGlowEnabled());
                refresh();
                break;
            case ID_SECURITY_TOOLS:
                act.startActivity(new Intent(act, OnionToolsActivity.class));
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
