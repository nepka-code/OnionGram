package com.oniongram.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.exteragram.messenger.preferences.BasePreferencesActivity;
import com.oniongram.AppThemeBridge;
import com.oniongram.AyuBridge;
import com.oniongram.OnionConfig;
import com.oniongram.OnionCrashGuard;
import com.oniongram.badges.OnionBadgeManager;
import com.oniongram.sync.OnionCloudSync;
import com.oniongram.update.OnionUpdater;

import org.json.JSONObject;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Native BasePreferencesActivity for onionGram Customization.
 * Matches Telegram/AyuGram/exteraGram settings 1:1 (native switches, headers, shadows, swipe-back),
 * with inline Liquid Glass AGSL Lab, Accent Picker, and Geometry sliders.
 */
public class OnionCustomizationPreferencesActivity extends BasePreferencesActivity {

    private static final int ID_LG_ENABLE = 100;
    private static final int ID_LG_LAB = 101;
    private static final int ID_THEME_SPARK = 102;
    private static final int ID_THEME_WINTER = 103;
    private static final int ID_THEME_DARK = 104;
    private static final int ID_THEME_AMOLED = 105;
    private static final int ID_ACCENT_PICKER = 106;
    private static final int ID_GEOMETRY = 107;

    private static final int ID_SQUARE_AVATARS = 201;
    private static final int ID_HIDE_PHONE = 202;
    private static final int ID_HIDE_STORIES = 203;
    private static final int ID_LOCAL_PREMIUM = 204;
    private static final int ID_HIDE_CAMERA = 205;
    private static final int ID_HIDE_SEARCH = 206;
    private static final int ID_HIDE_FAB = 207;
    private static final int ID_HIDE_KB_SCROLL = 208;
    private static final int ID_HIDE_NAV_LABELS = 209;
    private static final int ID_HIDE_REACTIONS = 210;
    private static final int ID_HIDE_SHARE = 211;
    private static final int ID_HIDE_ARCHIVE = 212;
    private static final int ID_MINI_AVATARS = 213;
    private static final int ID_EDITED_ICON = 214;
    private static final int ID_SEMI_DELETED = 215;
    private static final int ID_HIDE_AB_STATUS = 216;
    private static final int ID_DISABLE_NEXT_CH = 217;
    private static final int ID_ASK_CALL = 218;
    private static final int ID_DISABLE_VIBRO = 219;
    private static final int ID_CENTER_TITLE = 220;
    private static final int ID_HIDE_SEND_AS = 221;
    private static final int ID_DISABLE_VIDEO_AUTO = 222;
    private static final int ID_DISABLE_DIVIDERS = 223;
    private static final int ID_SMOOTH_SCROLL = 224;

    private static final int ID_EXPORT_JSON = 301;
    private static final int ID_RESET_ACCENT = 302;
    private static final int ID_AB_FORCE_DL = 311;
    private static final int ID_AB_DISABLE_ADS = 312;
    private static final int ID_AB_DPI_BYPASS = 313;
    private static final int ID_AB_MTP_FALLBACK = 314;
    private static final int ID_FREE_BADGE = 320;
    private static final int ID_PREVIEW_BADGE = 321;
    private static final int ID_PROFILE_BACKDROP = 322;
    private static final int ID_CLOUD_SYNC = 323;
    private static final int ID_CHECK_UPDATES = 324;
    private static final int ID_CRASH_LOG = 325;
    private static final int ID_3D_SHOWCASE = 326;
    private static final int ID_BADGE_3D_COLOR = 327;
    private static final int ID_PROFILE_BG_COLOR = 328;
    private static final int ID_PROFILE_BG_PHOTO = 329;
    private static final int ID_CHERRY_VISUAL_PRESET = 330;

    private LinearLayout lgLabContainer;
    private OnionLiquidGlass.LiquidGlassSandboxView lgSandboxView;
    private LinearLayout accentContainer;
    private LinearLayout geometryContainer;

    @Override
    public String getTitle() {
        return "Основные";
    }

    @Override
    public View createView(Context context) {
        lgLabContainer = new LinearLayout(context);
        lgLabContainer.setOrientation(LinearLayout.VERTICAL);
        lgLabContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rebuildLgLab(context);

        accentContainer = new LinearLayout(context);
        accentContainer.setOrientation(LinearLayout.VERTICAL);
        accentContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rebuildAccentPicker(context);

        geometryContainer = new LinearLayout(context);
        geometryContainer.setOrientation(LinearLayout.VERTICAL);
        geometryContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rebuildGeometry(context);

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

        // 0. Free Profile Badge + Animated Profile Backdrop + Cloud Sync (visible to ALL onionGram users!)
        items.add(UItem.asHeader("Профиль и значки (видны всем в onionGram)"));
        items.add(UItem.asButton(ID_FREE_BADGE,
                OnionMainPreferencesActivity.resDrawable(ctx, "msg_fave"),
                "Бесплатный значок профиля", cfg.getFreeBadgeLabel()));
        if (!"none".equals(cfg.getFreeBadgeStyle())) {
            items.add(UItem.asButton(ID_PREVIEW_BADGE, "Предпросмотр анимации значка"));
        }
        items.add(UItem.asButton(ID_3D_SHOWCASE,
                OnionMainPreferencesActivity.resDrawable(ctx, "msg_view_file"),
                "3D-витрина всех значков", "360°"));
        items.add(UItem.asButton(ID_BADGE_3D_COLOR,
                OnionMainPreferencesActivity.resDrawable(ctx, "msg_palette"),
                "Цвет 3D-модели значка", cfg.getBadge3dColorLabel()));
        items.add(UItem.asButton(ID_PROFILE_BACKDROP,
                OnionMainPreferencesActivity.resDrawable(ctx, "msg_theme"),
                "Анимированный фон шапки профиля", cfg.getProfileBackdropLabel()));
        items.add(UItem.asButton(ID_PROFILE_BG_COLOR,
                OnionMainPreferencesActivity.resDrawable(ctx, "msg_palette"),
                "Цвет фона профиля", cfg.getProfileBgColorLabel()));
        String photoBadge = cfg.getProfileBgPhotoPath().isEmpty() ? "Не выбрано" : "Загружено";
        items.add(UItem.asButton(ID_PROFILE_BG_PHOTO,
                OnionMainPreferencesActivity.resDrawable(ctx, "msg_photos"),
                "Фото фона профиля (из галереи)", photoBadge));
        items.add(UItem.asCheck(ID_CLOUD_SYNC, "Синхронизация с пользователями onionGram",
                "Другие пользователи onionGram видят ваш значок, фон профиля и репосты", true)
                .setChecked(cfg.isCloudSyncEnabled()));
        items.add(UItem.asShadow("Значок виден рядом с именем в профиле, чатах и списке диалогов. Премиум-метку Nova можно получить через @Lixce."));

        // 1. CherryGram Visual Preset & Real Liquid Glass
        items.add(UItem.asHeader("Дизайн CherryGram и Liquid Glass"));
        items.add(UItem.asButton(ID_CHERRY_VISUAL_PRESET,
                OnionMainPreferencesActivity.resDrawable(ctx, "msg_theme"),
                "Применить визуал CherryGram", "1 клик"));
        String lgSub = OnionLiquidGlass.isAgslSupported()
                ? "GPU AGSL преломление, RGB-дисперсия, фаска и Френель"
                : "Стеклянный эффект с преломлением и размытием";
        items.add(UItem.asCheck(ID_LG_ENABLE, "Включить Liquid Glass", lgSub, false)
                .setChecked(cfg.isLiquidGlass()));
        if (lgLabContainer != null) {
            items.add(UItem.asCustom(ID_LG_LAB, lgLabContainer));
        }
        items.add(UItem.asShadow());

        // 2. Themes
        items.add(UItem.asHeader("Темы"));
        items.add(UItem.asCheck(ID_THEME_SPARK, "Тема Spark",
                "Чёрный фон с движущимися звёздами", false).setChecked(cfg.isSparkTheme()));
        items.add(UItem.asCheck(ID_THEME_WINTER, "Тема Winter",
                "Тёмный фон с падающим снегом", false).setChecked(cfg.isWinterTheme()));
        items.add(UItem.asCheck(ID_THEME_DARK, "Тёмная тема",
                "Ночной режим во всём приложении", false).setChecked(cfg.isDarkMode()));
        items.add(UItem.asCheck(ID_THEME_AMOLED, "Чистый AMOLED",
                "Глубокий чёрный фон интерфейса", false).setChecked(cfg.isAmoledMode()));
        items.add(UItem.asShadow());

        // 3. Global Accent Color
        items.add(UItem.asHeader("Основной цвет"));
        if (accentContainer != null) {
            items.add(UItem.asCustom(ID_ACCENT_PICKER, accentContainer));
        }
        items.add(UItem.asShadow());

        // 4. Geometry & App Icon
        items.add(UItem.asHeader("Геометрия и иконка приложения"));
        if (geometryContainer != null) {
            items.add(UItem.asCustom(ID_GEOMETRY, geometryContainer));
        }
        items.add(UItem.asShadow());

        // 5. Interface toggles (native Telegram switches!)
        items.add(UItem.asHeader("Интерфейс чатов и списка диалогов"));
        items.add(UItem.asCheck(ID_SQUARE_AVATARS, "Квадратные аватары (Squircle)",
                "Скруглённые квадраты вместо кругов", false).setChecked(cfg.isSquareAvatars()));
        items.add(UItem.asCheck(ID_HIDE_PHONE, "Скрыть номер телефона",
                "Убрать номер из бокового меню и настроек", false).setChecked(cfg.isHidePhoneNumber()));
        items.add(UItem.asCheck(ID_HIDE_STORIES, "Скрыть панель историй",
                "Убрать кружки Stories вверху списка чатов", false).setChecked(cfg.isHideStories()));
        items.add(UItem.asCheck(ID_LOCAL_PREMIUM, "Локальный Telegram Premium",
                "Клиентские бонусы Premium без подписки", false).setChecked(cfg.isLocalPremiumEnabled()));
        items.add(UItem.asCheck(ID_HIDE_CAMERA, "Скрыть кнопку камеры в чатах",
                "Убрать плитку камеры из меню вложений", false).setChecked(exteraBool("getHideCameraTile", false)));
        items.add(UItem.asCheck(ID_HIDE_SEARCH, "Скрыть поиск в списке чатов",
                "Минималистичная шапка без строки поиска", false).setChecked(exteraBool("getHideDialogsSearchBar", false)));
        items.add(UItem.asCheck(ID_HIDE_FAB, "Скрыть плавающую кнопку (FAB)",
                "Убрать круглую кнопку нового чата внизу справа", false).setChecked(exteraBool("getHideFloatingButton", false)));
        items.add(UItem.asCheck(ID_HIDE_KB_SCROLL, "Скрывать клавиатуру при прокрутке",
                "Автоматически прятать клавиатуру при скролле", false).setChecked(exteraBool("getHideKeyboardOnScroll", true)));
        items.add(UItem.asCheck(ID_HIDE_NAV_LABELS, "Скрыть подписи нижней панели",
                "Компактная нижняя навигация только с иконками", false).setChecked(exteraBool("getHideNavigationBarLabels", false)));
        items.add(UItem.asCheck(ID_HIDE_REACTIONS, "Скрыть реакции в каналах",
                "Чистая лента каналов без панели реакций", false).setChecked(exteraBool("getHideReactionsInChannels", false)));
        items.add(UItem.asCheck(ID_HIDE_SHARE, "Скрыть кнопку «Поделиться»",
                "Убрать боковую стрелку пересылки возле постов", false).setChecked(exteraBool("getHideShareButton", false)));
        items.add(UItem.asCheck(ID_HIDE_ARCHIVE, "Скрыть папку «Архив»",
                "Убрать закреплённый архив вверху чатов", false).setChecked(exteraBool("getHideArchiveFolder", false)));
        items.add(UItem.asCheck(ID_MINI_AVATARS, "Мини-аватары отправителей",
                "Показывать миниатюрные аватары в диалогах", false).setChecked(exteraBool("getSenderMiniAvatars", true)));
        items.add(UItem.asCheck(ID_EDITED_ICON, "Иконка вместо слова «изменено»",
                "Компактный карандаш вместо текста в сообщениях", false).setChecked(exteraBool("getReplaceEditedWithIcon", false)));
        items.add(UItem.asCheck(ID_SEMI_DELETED, "Полупрозрачные удалённые сообщения",
                "Визуально выделять сохранённые удалённые сообщения", false).setChecked(ayuBool("getSemiTransparentDeletedMessages", true)));
        items.add(UItem.asCheck(ID_HIDE_AB_STATUS, "Скрыть статус эмодзи в шапке",
                "Убрать иконку премиум-статуса возле названия", false).setChecked(exteraBool("getHideActionBarStatus", false)));
        items.add(UItem.asCheck(ID_DISABLE_NEXT_CH, "Отключить переход на следующий канал",
                "Убрать свайп вверх к следующему каналу", false).setChecked(exteraBool("getDisableJumpToNextChannel", false)));
        items.add(UItem.asCheck(ID_ASK_CALL, "Подтверждать звонки",
                "Спрашивать подтверждение перед звонком", false).setChecked(exteraBool("getAskBeforeCall", true)));
        items.add(UItem.asCheck(ID_DISABLE_VIBRO, "Отключить вибрацию в чатах",
                "Убрать тактильный отклик при свайпах и реакциях", false).setChecked(exteraBool("getDisableVibration", false)));
        items.add(UItem.asCheck(ID_CENTER_TITLE, "Центрировать заголовок шапки",
                "Заголовок onionGram по центру в стиле iOS", false).setChecked(exteraBool("getCenterTitle", false)));
        items.add(UItem.asCheck(ID_HIDE_SEND_AS, "Скрыть кнопку выбора канала отправки",
                "Убрать переключатель отправки от имени канала", false).setChecked(exteraBool("getHideSendAsButton", false)));
        items.add(UItem.asCheck(ID_DISABLE_VIDEO_AUTO, "Отключить авто-воспроизведение кружков",
                "Не запускать видеосообщения без нажатия", false).setChecked(exteraBool("getDisableVideoMessagesAutoplay", false)));
        items.add(UItem.asCheck(ID_DISABLE_DIVIDERS, "Убрать разделители между чатами",
                "Чистый список диалогов без линий", false).setChecked(exteraBool("getDisableDividers", false)));
        items.add(UItem.asCheck(ID_SMOOTH_SCROLL, "Неограниченные недавние стикеры",
                "Расширенный список недавних стикеров", false).setChecked(exteraBool("getUnlimitedRecentStickers", true)));
        items.add(UItem.asShadow());

        // 6. Anti-Block (merged into Основные)
        items.add(UItem.asHeader("Анти-блок и ограничения"));
        items.add(UItem.asCheck(ID_AB_FORCE_DL, "Скачивание из защищённых каналов",
                "Показывать кнопки сохранения для запрещённого контента", true)
                .setChecked(cfg.isForceDownloadEnabled()));
        items.add(UItem.asCheck(ID_AB_DISABLE_ADS, "Убрать рекламу в каналах",
                "Скрывать рекламные посты Telegram (Sponsored)", true)
                .setChecked(cfg.isDisableAdsEnabled()));
        items.add(UItem.asCheck(ID_AB_DPI_BYPASS, "Обход DPI-фильтрации",
                "Фрагментация TLS-пакетов в onionRouter", true)
                .setChecked(cfg.isDpiBypassEnabled()));
        items.add(UItem.asCheck(ID_AB_MTP_FALLBACK, "Резервный MTProto-прокси",
                "Автоматическое переключение между живыми узлами", true)
                .setChecked(cfg.isMtprotoFallbackEnabled()));
        items.add(UItem.asShadow());

        // 7. Config Profile & Updates
        items.add(UItem.asHeader("Обновления и профиль настроек"));
        items.add(UItem.asButton(ID_CHECK_UPDATES, "Проверить обновления onionGram", OnionConfig.VERSION_LABEL));
        String crashBadge = OnionCrashGuard.readLastCrash(ctx) != null ? "Есть лог" : "Чисто";
        items.add(UItem.asButton(ID_CRASH_LOG, "Диагностика сбоев", crashBadge));
        items.add(UItem.asButton(ID_EXPORT_JSON, "Экспорт настроек в JSON"));
        items.add(UItem.asButton(ID_RESET_ACCENT, "Сбросить акцентный цвет"));
        items.add(UItem.asShadow());
    }

    @Override
    public void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        Activity act = getParentActivity();
        if (act == null) return;
        OnionConfig cfg = OnionConfig.getInstance(act);

        switch (item.id) {
            case ID_FREE_BADGE:
                showFreeBadgePicker(act, cfg);
                break;
            case ID_PREVIEW_BADGE: {
                String st = cfg.getFreeBadgeStyle();
                if (!"none".equals(st)) {
                    int num = OnionBadgeManager.getBadgeNumber("free_" + st, currentAccount + 777L, "oniongram");
                    OnionBadgeManager.showBadgeBottomSheet(act, "free_" + st, "Ваш профиль", num);
                }
                break;
            }
            case ID_3D_SHOWCASE: {
                final String[] names = new String[]{
                        "Swifft (оригинальный аккаунт)",
                        "Spark (проект Spark)",
                        "Support (поддержка onionGram)",
                        "Nova (премиум-поддержка)",
                        "Снежинка (бесплатный)",
                        "Звезда (бесплатный)",
                        "Кристалл (бесплатный)",
                        "Молния (бесплатный)",
                        "Луна (бесплатный)",
                        "Искра (бесплатный)"
                };
                final String[] keys = new String[]{
                        "swifft", "spark", "support", "nova",
                        "free_snow", "free_star", "free_crystal", "free_bolt", "free_moon", "free_flame"
                };
                new AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("Выберите 3D-модель (крутить 360°)")
                        .setItems(names, (d, which) -> {
                            String k = keys[which];
                            int num = OnionBadgeManager.getBadgeNumber(k, currentAccount + 777L, "oniongram");
                            OnionBadgeManager.showBadgeBottomSheet(act, k, "onionGram", num);
                        })
                        .setNegativeButton("Закрыть", null)
                        .show();
                break;
            }
            case ID_PROFILE_BACKDROP:
                showProfileBackdropPicker(act, cfg);
                break;
            case ID_BADGE_3D_COLOR:
                showBadge3dColorPicker(act, cfg);
                break;
            case ID_PROFILE_BG_COLOR:
                showProfileBgColorPicker(act, cfg);
                break;
            case ID_PROFILE_BG_PHOTO:
                showProfileBgPhotoDialog(act, cfg);
                break;
            case ID_CHERRY_VISUAL_PRESET: {
                cfg.setLiquidGlass(true);
                AyuBridge.applyTelegramLiquidGlass(act, true);
                AyuBridge.setExteraBoolean("setCenterTitle", true);
                AyuBridge.setExteraBoolean("setDisableDividers", true);
                AyuBridge.setExteraBoolean("setSenderMiniAvatars", true);
                AyuBridge.setExteraBoolean("setHideKeyboardOnScroll", true);
                AyuBridge.setExteraBoolean("setReplaceEditedWithIcon", true);
                cfg.setSquareAvatars(false);
                refreshAll();
                toast(act, "Визуал CherryGram + Liquid Glass применён");
                break;
            }
            case ID_CLOUD_SYNC: {
                boolean next = !cfg.isCloudSyncEnabled();
                cfg.setCloudSyncEnabled(next);
                if (next) publishOwnCosmetics(act);
                refreshAll();
                toast(act, next ? "Синхронизация с onionGram включена" : "Синхронизация отключена");
                break;
            }
            case ID_CHECK_UPDATES:
                OnionUpdater.checkManual(act);
                break;
            case ID_CRASH_LOG: {
                final String log = OnionCrashGuard.readLastCrash(act);
                if (log == null) {
                    toast(act, "Сбоев не зафиксировано");
                } else {
                    new AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle("Последний сбой onionGram")
                            .setMessage(log.length() > 3500 ? log.substring(0, 3500) : log)
                            .setPositiveButton("Копировать", (d, w) -> {
                                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("onionGram Crash", log));
                                toast(act, "Лог сбоя скопирован");
                            })
                            .setNeutralButton("Очистить", (d, w) -> {
                                OnionCrashGuard.clearLastCrash(act);
                                refreshAll();
                                toast(act, "Лог очищен");
                            })
                            .setNegativeButton("Закрыть", null)
                            .show();
                }
                break;
            }
            case ID_LG_ENABLE: {
                boolean next = !cfg.isLiquidGlass();
                cfg.setLiquidGlass(next);
                AyuBridge.applyTelegramLiquidGlass(act, next);
                refreshAll();
                toast(act, next ? "Liquid Glass включён" : "Liquid Glass отключён");
                break;
            }
            case ID_THEME_SPARK: {
                boolean next = !cfg.isSparkTheme();
                cfg.setSparkTheme(next);
                if (next) {
                    cfg.setThemeAppliedAppWide(true);
                    cfg.setAccentColorHex("#D4D4D8");
                    cfg.setAccentAppliedAppWide(true);
                    AppThemeBridge.applyBaseTheme(true, true);
                    AppThemeBridge.applyAccent("#D4D4D8");
                }
                SparkStarfieldView.syncWithTelegram(act);
                rebuildCustomPanels(act);
                refreshAll();
                toast(act, next ? "Тема Spark активирована" : "Тема Spark отключена");
                break;
            }
            case ID_THEME_WINTER: {
                boolean next = !cfg.isWinterTheme();
                cfg.setWinterTheme(next);
                if (next) {
                    cfg.setThemeAppliedAppWide(true);
                    cfg.setAccentColorHex("#D4D4D8");
                    cfg.setAccentAppliedAppWide(true);
                    AppThemeBridge.applyBaseTheme(true, true);
                    AppThemeBridge.applyAccent("#D4D4D8");
                }
                SparkStarfieldView.syncWithTelegram(act);
                rebuildCustomPanels(act);
                refreshAll();
                toast(act, next ? "Тема Winter активирована" : "Тема Winter отключена");
                break;
            }
            case ID_THEME_DARK: {
                boolean next = !cfg.isDarkMode();
                cfg.setDarkMode(next);
                if (!next) {
                    cfg.setSparkTheme(false);
                    cfg.setWinterTheme(false);
                }
                cfg.setThemeAppliedAppWide(true);
                AppThemeBridge.applyBaseTheme(next, cfg.isAmoledMode());
                SparkStarfieldView.syncWithTelegram(act);
                rebuildCustomPanels(act);
                refreshAll();
                toast(act, next ? "Тёмная тема применена" : "Светлая тема применена");
                break;
            }
            case ID_THEME_AMOLED: {
                boolean next = !cfg.isAmoledMode();
                cfg.setAmoledMode(next);
                if (next) cfg.setDarkMode(true);
                cfg.setThemeAppliedAppWide(true);
                AppThemeBridge.applyBaseTheme(cfg.isDarkMode(), next);
                rebuildCustomPanels(act);
                refreshAll();
                break;
            }
            case ID_SQUARE_AVATARS:
                cfg.setSquareAvatars(!cfg.isSquareAvatars());
                refreshAll();
                break;
            case ID_HIDE_PHONE:
                cfg.setHidePhoneNumber(!cfg.isHidePhoneNumber());
                refreshAll();
                break;
            case ID_HIDE_STORIES:
                cfg.setHideStories(!cfg.isHideStories());
                refreshAll();
                break;
            case ID_LOCAL_PREMIUM:
                cfg.setLocalPremiumEnabled(!cfg.isLocalPremiumEnabled());
                refreshAll();
                break;
            case ID_HIDE_CAMERA:
                toggleExtera("getHideCameraTile", "setHideCameraTile", false);
                break;
            case ID_HIDE_SEARCH:
                toggleExtera("getHideDialogsSearchBar", "setHideDialogsSearchBar", false);
                break;
            case ID_HIDE_FAB:
                toggleExtera("getHideFloatingButton", "setHideFloatingButton", false);
                break;
            case ID_HIDE_KB_SCROLL:
                toggleExtera("getHideKeyboardOnScroll", "setHideKeyboardOnScroll", true);
                break;
            case ID_HIDE_NAV_LABELS:
                toggleExtera("getHideNavigationBarLabels", "setHideNavigationBarLabels", false);
                break;
            case ID_HIDE_REACTIONS:
                toggleExtera("getHideReactionsInChannels", "setHideReactionsInChannels", false);
                break;
            case ID_HIDE_SHARE:
                toggleExtera("getHideShareButton", "setHideShareButton", false);
                break;
            case ID_HIDE_ARCHIVE:
                toggleExtera("getHideArchiveFolder", "setHideArchiveFolder", false);
                break;
            case ID_MINI_AVATARS:
                toggleExtera("getSenderMiniAvatars", "setSenderMiniAvatars", true);
                break;
            case ID_EDITED_ICON:
                toggleExtera("getReplaceEditedWithIcon", "setReplaceEditedWithIcon", false);
                break;
            case ID_SEMI_DELETED: {
                boolean next = !ayuBool("getSemiTransparentDeletedMessages", true);
                AyuBridge.setAyuBoolean("setSemiTransparentDeletedMessages", next);
                refreshAll();
                break;
            }
            case ID_HIDE_AB_STATUS:
                toggleExtera("getHideActionBarStatus", "setHideActionBarStatus", false);
                break;
            case ID_DISABLE_NEXT_CH:
                toggleExtera("getDisableJumpToNextChannel", "setDisableJumpToNextChannel", false);
                break;
            case ID_ASK_CALL:
                toggleExtera("getAskBeforeCall", "setAskBeforeCall", true);
                break;
            case ID_DISABLE_VIBRO:
                toggleExtera("getDisableVibration", "setDisableVibration", false);
                break;
            case ID_CENTER_TITLE:
                toggleExtera("getCenterTitle", "setCenterTitle", false);
                break;
            case ID_HIDE_SEND_AS:
                toggleExtera("getHideSendAsButton", "setHideSendAsButton", false);
                break;
            case ID_DISABLE_VIDEO_AUTO:
                toggleExtera("getDisableVideoMessagesAutoplay", "setDisableVideoMessagesAutoplay", false);
                break;
            case ID_DISABLE_DIVIDERS:
                toggleExtera("getDisableDividers", "setDisableDividers", false);
                break;
            case ID_SMOOTH_SCROLL:
                toggleExtera("getUnlimitedRecentStickers", "setUnlimitedRecentStickers", true);
                break;
            case ID_AB_FORCE_DL:
                cfg.setForceDownloadEnabled(!cfg.isForceDownloadEnabled());
                refreshAll();
                break;
            case ID_AB_DISABLE_ADS:
                cfg.setDisableAdsEnabled(!cfg.isDisableAdsEnabled());
                refreshAll();
                break;
            case ID_AB_DPI_BYPASS:
                cfg.setDpiBypassEnabled(!cfg.isDpiBypassEnabled());
                refreshAll();
                break;
            case ID_AB_MTP_FALLBACK:
                cfg.setMtprotoFallbackEnabled(!cfg.isMtprotoFallbackEnabled());
                refreshAll();
                break;
            case ID_EXPORT_JSON:
                exportConfigJson(act, cfg);
                break;
            case ID_RESET_ACCENT:
                cfg.setAccentColorHex("#3A82C4");
                cfg.setAccentAppliedAppWide(false);
                AppThemeBridge.applyBaseTheme(cfg.isDarkMode(), cfg.isAmoledMode());
                rebuildCustomPanels(act);
                refreshAll();
                toast(act, "Акцент сброшен на стандартный");
                break;
            default:
                break;
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshAll();
    }

    private void showBadge3dColorPicker(final Activity act, final OnionConfig cfg) {
        final String[] labels = {
                "Оригинал (3D-материал)",
                "Неон-циан (#38BDF8)",
                "Аметист (#A855F7)",
                "Изумруд (#10B981)",
                "Золото (#F59E0B)",
                "Рубин (#F43F5E)",
                "Лёд (#E0F2FE)",
                "Закат (#FB923C)",
                "Графит (#94A3B8)"
        };
        final int[] colors = {
                0, 0xFF38BDF8, 0xFFA855F7, 0xFF10B981, 0xFFF59E0B,
                0xFFF43F5E, 0xFFE0F2FE, 0xFFFB923C, 0xFF94A3B8
        };
        int cur = 0;
        int active = cfg.getBadge3dColor();
        for (int i = 0; i < colors.length; i++) {
            if (colors[i] == active) cur = i;
        }
        new AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Цвет 3D-модели значка")
                .setSingleChoiceItems(labels, cur, (dlg, which) -> {
                    cfg.setBadge3dColor(colors[which]);
                    OnionBadgeManager.clearDialogBadgeCache();
                    dlg.dismiss();
                    refreshAll();
                    toast(act, "Цвет 3D-модели: " + labels[which]);
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showProfileBgColorPicker(final Activity act, final OnionConfig cfg) {
        final String[] labels = {
                "По умолчанию (тема Telegram)",
                "Глубокий космос (#0F172A)",
                "Вишнёвый неон (#9F1239)",
                "Королевский индиго (#312E81)",
                "Ночной изумруд (#064E3B)",
                "Тёмный сапфир (#1E3A8A)",
                "Винный аметист (#581C87)",
                "Тёплый янтарь (#78350F)",
                "Чистый графит (#18181B)"
        };
        final int[] colors = {
                0, 0xFF0F172A, 0xFF9F1239, 0xFF312E81, 0xFF064E3B,
                0xFF1E3A8A, 0xFF581C87, 0xFF78350F, 0xFF18181B
        };
        int cur = 0;
        int active = cfg.getProfileBgColor();
        for (int i = 0; i < colors.length; i++) {
            if (colors[i] == active) cur = i;
        }
        new AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Цвет фона шапки профиля")
                .setSingleChoiceItems(labels, cur, (dlg, which) -> {
                    cfg.setProfileBgColor(colors[which]);
                    OnionProfileBackdrop.invalidateCache();
                    dlg.dismiss();
                    refreshAll();
                    toast(act, "Цвет фона профиля обновлён");
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showProfileBgPhotoDialog(final Activity act, final OnionConfig cfg) {
        boolean hasPhoto = !cfg.getProfileBgPhotoPath().isEmpty();
        final String[] opts = hasPhoto
                ? new String[]{"Выбрать новое фото из галереи", "Затемнение фото: Слабое (20%)", "Затемнение фото: Среднее (36%)", "Затемнение фото: Сильное (58%)", "Удалить фото фона"}
                : new String[]{"Выбрать фото из галереи"};
        new AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Фото фона профиля")
                .setItems(opts, (dlg, which) -> {
                    if (which == 0) {
                        act.startActivity(new Intent(act, OnionProfilePhotoPickerActivity.class));
                    } else if (which == 1) {
                        cfg.setProfileBgPhotoDim(0.20f);
                        OnionProfileBackdrop.invalidateCache();
                        toast(act, "Затемнение: 20%");
                    } else if (which == 2) {
                        cfg.setProfileBgPhotoDim(0.36f);
                        OnionProfileBackdrop.invalidateCache();
                        toast(act, "Затемнение: 36%");
                    } else if (which == 3) {
                        cfg.setProfileBgPhotoDim(0.58f);
                        OnionProfileBackdrop.invalidateCache();
                        toast(act, "Затемнение: 58%");
                    } else if (which == 4) {
                        OnionProfileBackdrop.clearProfilePhoto(act);
                        refreshAll();
                        toast(act, "Фото фона удалено");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showFreeBadgePicker(Activity act, OnionConfig cfg) {
        final String[] keys = {"none", "snow", "star", "crystal", "bolt", "moon", "flame"};
        final String[] labels = {
                "Без значка",
                "Снежинка (анимированная)",
                "Звезда (обычная, с анимацией)",
                "Кристалл (с анимацией)",
                "Молния (с анимацией)",
                "Луна (с анимацией)",
                "Искра (с анимацией)"
        };
        int cur = 0;
        String active = cfg.getFreeBadgeStyle();
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(active)) cur = i;
        }
        new AlertDialog.Builder(act)
                .setTitle("Бесплатный значок профиля")
                .setSingleChoiceItems(labels, cur, (dlg, which) -> {
                    String chosen = keys[which];
                    cfg.setFreeBadgeStyle(chosen);
                    OnionBadgeManager.clearDialogBadgeCache();
                    publishOwnCosmetics(act);
                    dlg.dismiss();
                    refreshAll();
                    if (!"none".equals(chosen)) {
                        int num = OnionBadgeManager.getBadgeNumber("free_" + chosen, currentAccount + 777L, "oniongram");
                        OnionBadgeManager.showBadgeBottomSheet(act, "free_" + chosen, "Ваш профиль", num);
                    } else {
                        toast(act, "Значок профиля скрыт");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showProfileBackdropPicker(Activity act, OnionConfig cfg) {
        final String[] keys = {"spark", "winter", "aurora", "nebula", "matrix", "none"};
        final String[] labels = {
                "Звёздная пыль (Spark)",
                "Зимний снег (Winter)",
                "Северное сияние (Aurora)",
                "Космическая туманность (Nebula)",
                "Кибер-поток (Matrix Pulse)",
                "Выкл (стандартный фон)"
        };
        int cur = 0;
        String active = cfg.getProfileBackdropStyle();
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(active)) cur = i;
        }
        new AlertDialog.Builder(act)
                .setTitle("Анимированный фон шапки профиля")
                .setSingleChoiceItems(labels, cur, (dlg, which) -> {
                    cfg.setProfileBackdropStyle(keys[which]);
                    publishOwnCosmetics(act);
                    dlg.dismiss();
                    refreshAll();
                    toast(act, "Фон профиля: " + labels[which]);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void publishOwnCosmetics(Context ctx) {
        try {
            Class<?> ucCls = Class.forName("org.telegram.messenger.UserConfig");
            Object uc = ucCls.getMethod("getInstance", int.class).invoke(null, currentAccount);
            Object idObj = ucCls.getMethod("getClientUserId").invoke(uc);
            Object curUser = ucCls.getMethod("getCurrentUser").invoke(uc);
            long uid = (idObj instanceof Number) ? ((Number) idObj).longValue() : 0L;
            String uname = "";
            if (curUser != null) {
                Object u = curUser.getClass().getField("username").get(curUser);
                if (u instanceof String) uname = (String) u;
            }
            if (uid != 0L) {
                OnionCloudSync.publishOwnProfileAsync(ctx, uid, uname);
            }
        } catch (Throwable ignored) {}
    }

    private void toggleExtera(String getter, String setter, boolean def) {
        boolean next = !exteraBool(getter, def);
        AyuBridge.setExteraBoolean(setter, next);
        refreshAll();
    }

    private void refreshAll() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void rebuildCustomPanels(Context ctx) {
        if (lgLabContainer != null) rebuildLgLab(ctx);
        if (accentContainer != null) rebuildAccentPicker(ctx);
        if (geometryContainer != null) rebuildGeometry(ctx);
    }

    private void rebuildLgLab(final Context ctx) {
        lgLabContainer.removeAllViews();
        final OnionConfig cfg = OnionConfig.getInstance(ctx);
        final OnionTheme theme = OnionTheme.from(ctx);
        int p = theme.dp(16);
        lgLabContainer.setPadding(p, theme.dp(10), p, theme.dp(14));

        lgSandboxView = new OnionLiquidGlass.LiquidGlassSandboxView(ctx);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, theme.dp(186));
        sbLp.bottomMargin = theme.dp(10);
        lgSandboxView.setLayoutParams(sbLp);
        lgLabContainer.addView(lgSandboxView);

        // 3 presets
        LinearLayout presetRow = new LinearLayout(ctx);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        prLp.bottomMargin = theme.dp(10);
        presetRow.setLayoutParams(prLp);

        TextView pCrystal = makeBtn(ctx, theme, "Кристалл", false);
        pCrystal.setOnClickListener(v -> applyLgPreset(ctx, 0.85f, 0.22f, 0.10f, 0.30f, 0.35f, 1.15f, 26, 0, "Кристалл"));
        TextView pFrosted = makeBtn(ctx, theme, "Матовое", false);
        pFrosted.setOnClickListener(v -> applyLgPreset(ctx, 0.55f, 0.52f, 0.05f, 0.22f, 0.20f, 0.90f, 20, 0, "Матовое"));
        TextView pDome = makeBtn(ctx, theme, "Линза Купол", false);
        pDome.setOnClickListener(v -> applyLgPreset(ctx, 1.15f, 0.12f, 0.14f, 0.28f, 0.42f, 1.30f, 36, 1, "Линза Купол"));

        addWeighted(presetRow, pCrystal, 1f, 0, theme);
        addWeighted(presetRow, pFrosted, 1f, 6, theme);
        addWeighted(presetRow, pDome, 1f, 6, theme);
        lgLabContainer.addView(presetRow);

        addSlider(ctx, theme, lgLabContainer, "Преломление (Refraction)", Math.round(cfg.getLgRefraction() * 50), 80,
                v -> String.format(Locale.US, "%.2f", v / 50f),
                v -> cfg.setLgRefraction(v / 50f));
        addSlider(ctx, theme, lgLabContainer, "Размытие стекла (Blur)", Math.round(cfg.getLgBlur() * 100), 100,
                v -> v + "%",
                v -> cfg.setLgBlur(v / 100f));
        addSlider(ctx, theme, lgLabContainer, "Дисперсия RGB (Chroma)", Math.round(cfg.getLgChroma() * 200), 60,
                v -> String.format(Locale.US, "%.3f", v / 200f),
                v -> cfg.setLgChroma(v / 200f));
        addSlider(ctx, theme, lgLabContainer, "Подсветка граней (Edge)", Math.round(cfg.getLgEdgeHighlight() * 100), 100,
                v -> String.format(Locale.US, "%.2f", v / 100f),
                v -> cfg.setLgEdgeHighlight(v / 100f));
        addSlider(ctx, theme, lgLabContainer, "Блики (Specular)", Math.round(cfg.getLgSpecular() * 100), 100,
                v -> String.format(Locale.US, "%.2f", v / 100f),
                v -> cfg.setLgSpecular(v / 100f));
        addSlider(ctx, theme, lgLabContainer, "Эффект Френеля (Fresnel)", Math.round(cfg.getLgFresnel() * 50), 100,
                v -> String.format(Locale.US, "%.2f", v / 50f),
                v -> cfg.setLgFresnel(v / 50f));
        addSlider(ctx, theme, lgLabContainer, "Глубина фаски (zRadius)", Math.max(0, cfg.getLgZRadius() - 6), 50,
                v -> (v + 6) + " dp",
                v -> cfg.setLgZRadius(v + 6));

        // Bevel mode row
        LinearLayout modeRow = new LinearLayout(ctx);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mrLp.topMargin = theme.dp(10);
        modeRow.setLayoutParams(mrLp);

        boolean isDome = cfg.getLgBevelMode() == 1;
        TextView mPill = makeBtn(ctx, theme, "Двояковыпуклая (Pill)", !isDome);
        mPill.setOnClickListener(v -> {
            cfg.setLgBevelMode(0);
            rebuildLgLab(ctx);
            toast(ctx, "Форма линзы: Pill");
        });
        TextView mDome = makeBtn(ctx, theme, "Купол-лупа (Dome)", isDome);
        mDome.setOnClickListener(v -> {
            cfg.setLgBevelMode(1);
            rebuildLgLab(ctx);
            toast(ctx, "Форма линзы: Dome");
        });
        addWeighted(modeRow, mPill, 1f, 0, theme);
        addWeighted(modeRow, mDome, 1f, 8, theme);
        lgLabContainer.addView(modeRow);
    }

    private void applyLgPreset(Context ctx, float refr, float blur, float chroma, float edge,
                               float spec, float fresnel, int zR, int mode, String name) {
        OnionConfig cfg = OnionConfig.getInstance(ctx);
        cfg.setLiquidGlass(true);
        cfg.setLgRefraction(refr);
        cfg.setLgBlur(blur);
        cfg.setLgChroma(chroma);
        cfg.setLgEdgeHighlight(edge);
        cfg.setLgSpecular(spec);
        cfg.setLgFresnel(fresnel);
        cfg.setLgZRadius(zR);
        cfg.setLgBevelMode(mode);
        AyuBridge.applyTelegramLiquidGlass(ctx, true);
        rebuildLgLab(ctx);
        refreshAll();
        toast(ctx, "Пресет «" + name + "» применён");
    }

    private void rebuildAccentPicker(final Context ctx) {
        accentContainer.removeAllViews();
        final OnionConfig cfg = OnionConfig.getInstance(ctx);
        final OnionTheme theme = OnionTheme.from(ctx);
        int p = theme.dp(16);
        accentContainer.setPadding(p, theme.dp(10), p, theme.dp(14));

        String activeHex = cfg.getAccentColorHex();
        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout swatchRow = new LinearLayout(ctx);
            swatchRow.setOrientation(LinearLayout.HORIZONTAL);
            swatchRow.setGravity(Gravity.CENTER);
            if (rowIdx > 0) {
                LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                srLp.topMargin = theme.dp(10);
                swatchRow.setLayoutParams(srLp);
            }
            int start = rowIdx * 5;
            int end = Math.min(OnionTheme.ACCENT_HEXES.length, start + 5);
            for (int i = start; i < end; i++) {
                final String hex = OnionTheme.ACCENT_HEXES[i];
                final String name = OnionTheme.ACCENT_NAMES[i];
                LinearLayout item = new LinearLayout(ctx);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER_HORIZONTAL);
                item.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                View dot = new View(ctx);
                GradientDrawable d = new GradientDrawable();
                d.setShape(GradientDrawable.OVAL);
                d.setColor(Color.parseColor(hex));
                d.setStroke(theme.dp(hex.equalsIgnoreCase(activeHex) ? 3 : 1),
                        hex.equalsIgnoreCase(activeHex) ? theme.textPrimary : 0x44888888);
                dot.setBackground(d);
                dot.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(34), theme.dp(34)));
                item.addView(dot);

                TextView lbl = new TextView(ctx);
                lbl.setText(name);
                lbl.setTextColor(theme.textSecondary);
                lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                lbl.setGravity(Gravity.CENTER);
                lbl.setPadding(0, theme.dp(3), 0, 0);
                item.addView(lbl);

                item.setOnClickListener(v -> {
                    if ("Liquid Glass".equals(name)) {
                        cfg.setLiquidGlass(true);
                    } else if ("Spark".equals(name)) {
                        cfg.setSparkTheme(true);
                        cfg.setDarkMode(true);
                        cfg.setAmoledMode(true);
                        AppThemeBridge.applyBaseTheme(true, true);
                        SparkStarfieldView.syncWithTelegram(ctx);
                    }
                    applyGlobalAccent(ctx, hex, "Цвет «" + name + "» применён");
                });
                swatchRow.addView(item);
            }
            accentContainer.addView(swatchRow);
        }

        // Custom HEX input
        LinearLayout hexRow = new LinearLayout(ctx);
        hexRow.setOrientation(LinearLayout.HORIZONTAL);
        hexRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = theme.dp(12);
        hexRow.setLayoutParams(hlp);

        final EditText hexInput = new EditText(ctx);
        hexInput.setText(activeHex);
        hexInput.setHint("#8B5CF6");
        hexInput.setTextColor(theme.textPrimary);
        hexInput.setHintTextColor(theme.textSecondary);
        hexInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        hexInput.setSingleLine(true);
        hexInput.setBackground(theme.inputDrawable());
        hexInput.setPadding(theme.dp(12), theme.dp(9), theme.dp(12), theme.dp(9));
        LinearLayout.LayoutParams hiLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hiLp.rightMargin = theme.dp(8);
        hexInput.setLayoutParams(hiLp);

        TextView applyBtn = makeBtn(ctx, theme, "Применить", true);
        applyBtn.setOnClickListener(v -> {
            String raw = hexInput.getText().toString().trim();
            if (!raw.startsWith("#")) raw = "#" + raw;
            try {
                Color.parseColor(raw);
                applyGlobalAccent(ctx, raw, "Цвет " + raw + " применён");
            } catch (Throwable t) {
                toast(ctx, "Неверный HEX (пример: #8B5CF6)");
            }
        });
        hexRow.addView(hexInput);
        hexRow.addView(applyBtn);
        accentContainer.addView(hexRow);
    }

    private void applyGlobalAccent(Context ctx, String hex, String msg) {
        OnionConfig cfg = OnionConfig.getInstance(ctx);
        cfg.setAccentColorHex(hex);
        cfg.setAccentAppliedAppWide(true);
        AppThemeBridge.installThemeObserver(ctx);
        AppThemeBridge.applyAccent(hex);
        rebuildCustomPanels(ctx);
        refreshAll();
        toast(ctx, msg);
    }

    private void rebuildGeometry(final Context ctx) {
        geometryContainer.removeAllViews();
        final OnionConfig cfg = OnionConfig.getInstance(ctx);
        final OnionTheme theme = OnionTheme.from(ctx);
        int p = theme.dp(16);
        geometryContainer.setPadding(p, theme.dp(10), p, theme.dp(14));

        addSlider(ctx, theme, geometryContainer, "Скругление пузырей и карточек",
                Math.max(0, cfg.getCardRadiusDp() - 8), 20,
                v -> (v + 8) + " dp",
                v -> {
                    int val = v + 8;
                    cfg.setCardRadiusDp(val);
                    AyuBridge.setTelegramBubbleRadius(ctx, Math.min(17, Math.max(2, val - 8)));
                });

        addSlider(ctx, theme, geometryContainer, "Размер шрифта сообщений",
                Math.max(0, cfg.getFontSizeSp() - 12), 8,
                v -> (v + 12) + " sp",
                v -> {
                    int val = v + 12;
                    cfg.setFontSizeSp(val);
                    AyuBridge.setTelegramFontSize(ctx, val);
                });

        TextView iconLbl = new TextView(ctx);
        iconLbl.setText("Иконка на рабочем столе");
        iconLbl.setTextColor(theme.textSecondary);
        iconLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        iconLbl.setPadding(0, theme.dp(10), 0, theme.dp(8));
        geometryContainer.addView(iconLbl);

        LinearLayout iRow = new LinearLayout(ctx);
        iRow.setOrientation(LinearLayout.HORIZONTAL);
        String[][] icons = {
                {"Onion", "org.telegram.ui.LaunchActivity"},
                {"Amethyst", "com.exteragram.messenger.AmethystIcon"},
                {"Cyber", "com.exteragram.messenger.CyberpunkIcon"},
                {"Aurora", "com.exteragram.messenger.AuroraIcon"},
        };
        for (int i = 0; i < icons.length; i++) {
            final String label = icons[i][0];
            final String alias = icons[i][1];
            TextView b = makeBtn(ctx, theme, label, i == 0);
            b.setOnClickListener(v -> {
                AyuBridge.switchLauncherIcon(ctx, alias);
                toast(ctx, "Иконка «" + label + "» установлена");
            });
            addWeighted(iRow, b, 1f, i == 0 ? 0 : 6, theme);
        }
        geometryContainer.addView(iRow);
    }

    private interface IntFmt { String fmt(int v); }
    private interface IntApply { void apply(int v); }

    private void addSlider(Context ctx, OnionTheme theme, LinearLayout parent, String title,
                           int initial, int max, IntFmt fmt, IntApply onApply) {
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setPadding(0, theme.dp(6), 0, 0);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(theme.textSecondary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView valTv = new TextView(ctx);
        valTv.setText(fmt.fmt(initial));
        valTv.setTextColor(theme.textPrimary);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        valTv.setTypeface(Typeface.DEFAULT_BOLD);

        head.addView(t);
        head.addView(valTv);
        parent.addView(head);

        SeekBar sb = new SeekBar(ctx);
        sb.setMax(max);
        sb.setProgress(Math.max(0, Math.min(max, initial)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                valTv.setText(fmt.fmt(progress));
                onApply.apply(progress);
                if (lgSandboxView != null) lgSandboxView.refreshNow();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        parent.addView(sb);
    }

    private static TextView makeBtn(Context ctx, OnionTheme theme, String text, boolean primary) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(theme.dp(10), theme.dp(9), theme.dp(10), theme.dp(9));
        if (primary) {
            tv.setTextColor(theme.contrastTextFor(theme.accent));
            tv.setBackground(theme.pillDrawable(theme.accent, 12));
        } else {
            tv.setTextColor(theme.textPrimary);
            tv.setBackground(theme.inputDrawable());
        }
        return tv;
    }

    private static void addWeighted(LinearLayout row, View child, float w, int leftMarginDp, OnionTheme theme) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
        if (leftMarginDp > 0) lp.leftMargin = theme.dp(leftMarginDp);
        row.addView(child, lp);
    }

    private static void exportConfigJson(Context ctx, OnionConfig cfg) {
        try {
            JSONObject j = new JSONObject();
            j.put("dark", cfg.isDarkMode());
            j.put("amoled", cfg.isAmoledMode());
            j.put("spark", cfg.isSparkTheme());
            j.put("winter", cfg.isWinterTheme());
            j.put("accent", cfg.getAccentColorHex());
            j.put("radius", cfg.getCardRadiusDp());
            j.put("font", cfg.getFontSizeSp());
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("onionGram", j.toString(2)));
                toast(ctx, "Конфигурация скопирована (JSON)");
            }
        } catch (Throwable ignored) {}
    }

    private static boolean exteraBool(String getter, boolean def) {
        Boolean b = AyuBridge.getExteraBoolean(getter);
        return b != null ? b : def;
    }

    private static boolean ayuBool(String getter, boolean def) {
        Boolean b = AyuBridge.getAyuBoolean(getter);
        return b != null ? b : def;
    }

    private static void toast(Context ctx, String msg) {
        if (ctx != null && msg != null) {
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
        }
    }
}
