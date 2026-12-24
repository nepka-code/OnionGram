package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.view.View;

import com.exteragram.messenger.preferences.BasePreferencesActivity;
import com.oniongram.OnionConfig;

import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

/**
 * Native BasePreferencesActivity for Anti-Block settings.
 */
public class OnionAntiblockPreferencesActivity extends BasePreferencesActivity {

    private static final int ID_FORCE_DOWNLOAD = 1;
    private static final int ID_DISABLE_ADS = 2;
    private static final int ID_DPI_BYPASS = 3;
    private static final int ID_MTPROTO_FALLBACK = 4;
    private static final int ID_OPEN_ROUTER = 5;

    @Override
    public String getTitle() {
        return "Анти-блок";
    }

    @Override
    public void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        Context ctx = getParentActivity();
        if (ctx == null) ctx = getContext();
        if (ctx == null) return;
        OnionConfig cfg = OnionConfig.getInstance(ctx);

        items.add(UItem.asHeader("Обход ограничений контента"));
        items.add(UItem.asCheck(ID_FORCE_DOWNLOAD, "Скачивание из защищённых каналов",
                "Показывать кнопки сохранения для запрещённого контента", false)
                .setChecked(cfg.isForceDownloadEnabled()));
        items.add(UItem.asCheck(ID_DISABLE_ADS, "Убрать рекламу в каналах",
                "Скрывать рекламные посты Telegram (Sponsored)", false)
                .setChecked(cfg.isDisableAdsEnabled()));
        items.add(UItem.asCheck(ID_DPI_BYPASS, "Обход DPI-фильтрации",
                "Фрагментация TLS-пакетов в onionRouter", false)
                .setChecked(cfg.isDpiBypassEnabled()));
        items.add(UItem.asCheck(ID_MTPROTO_FALLBACK, "Резервный MTProto-прокси",
                "Автоматическое переключение между живыми узлами", false)
                .setChecked(cfg.isMtprotoFallbackEnabled()));
        items.add(UItem.asShadow());

        items.add(UItem.asHeader("Сетевой маршрутизатор"));
        items.add(UItem.asButton(ID_OPEN_ROUTER, OnionMainPreferencesActivity.resDrawable(ctx, "msg_language"),
                "Открыть onionRouter"));
        items.add(UItem.asShadow("Управление Fake-TLS узлами, DPI-профилями, Tor и пользовательскими прокси."));
    }

    @Override
    public void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        Activity act = getParentActivity();
        if (act == null) return;
        OnionConfig cfg = OnionConfig.getInstance(act);

        switch (item.id) {
            case ID_FORCE_DOWNLOAD:
                cfg.setForceDownloadEnabled(!cfg.isForceDownloadEnabled());
                refresh();
                break;
            case ID_DISABLE_ADS:
                cfg.setDisableAdsEnabled(!cfg.isDisableAdsEnabled());
                refresh();
                break;
            case ID_DPI_BYPASS:
                cfg.setDpiBypassEnabled(!cfg.isDpiBypassEnabled());
                refresh();
                break;
            case ID_MTPROTO_FALLBACK:
                cfg.setMtprotoFallbackEnabled(!cfg.isMtprotoFallbackEnabled());
                refresh();
                break;
            case ID_OPEN_ROUTER:
                presentFragment(new OnionRouterPreferencesActivity());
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
