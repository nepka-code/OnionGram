package com.oniongram.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.exteragram.messenger.preferences.BasePreferencesActivity;
import com.oniongram.AppThemeBridge;
import com.oniongram.OnionConfig;
import com.oniongram.badges.OnionBadgeManager;
import com.oniongram.host.OnionHostEngine;
import com.oniongram.net.OnionMtpEngine;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.SettingsActivity;

import java.util.ArrayList;

/**
 * Unified onionGram 4.0.0 Settings Hub built with CherryGram's signature visual grammar
 * (2-color gradient squircle SettingCell cards + quick pill chips + animated OnionIntroView hero),
 * consolidating all customization, chats, router, Funstat, privacy/ghost, and host controls in ONE screen.
 */
public class OnionMainPreferencesActivity extends BasePreferencesActivity {

    private static final int ID_HEADER = 198;
    private static final int ID_GENERAL = 1;
    private static final int ID_ROUTER = 2;
    private static final int ID_FUNSTAT = 3;
    private static final int ID_PRIVACY = 5;
    private static final int ID_HOST = 6;
    private static final int ID_CHANNEL = 8;
    private static final int ID_CHAT = 9;
    private static final int ID_SUPPORT = 10;

    // Exact CherryGram Lcb2 2-tone gradient squircle palette
    private static final int CG_BLUE_TOP = 0xFF1CA5ED;
    private static final int CG_BLUE_BOT = 0xFF1488E1;
    private static final int CG_BLUE_DEEP_TOP = 0xFF4F85F6;
    private static final int CG_BLUE_DEEP_BOT = 0xFF3568E8;
    private static final int CG_CYAN_TOP = 0xFF28C9F5;
    private static final int CG_CYAN_BOT = 0xFF1697E3;
    private static final int CG_PURPLE_TOP = 0xFFA05DFF;
    private static final int CG_PURPLE_BOT = 0xFF7B3CE8;
    private static final int CG_GREEN_TOP = 0xFF55CA47;
    private static final int CG_GREEN_BOT = 0xFF27B434;
    private static final int CG_ORANGE_TOP = 0xFFF28B31;
    private static final int CG_ORANGE_BOT = 0xFFE26314;
    private static final int CG_CHERRY_TOP = 0xFFE54C7F;
    private static final int CG_CHERRY_BOT = 0xFFA33156;

    private LinearLayout headerCell;
    private OnionIntroView animatedLogo;
    private int logoTapCount = 0;

    static int resDrawable(Context ctx, String name) {
        if (ctx == null || name == null) return 0;
        return ctx.getResources().getIdentifier(name, "drawable", ctx.getPackageName());
    }

    @Override
    public String getTitle() {
        return "Настройки onionGram";
    }

    @Override
    public boolean needHideTitle() {
        return true;
    }

    @Override
    public boolean hasHeaderFade() {
        return false;
    }

    @Override
    public int getListTopPadding(int topInset) {
        return topInset + AndroidUtilities.dp(10.0f);
    }

    @Override
    public View createView(Context context) {
        try {
            this.headerCell = buildCherryHeroHeader(context);
        } catch (Throwable ignored) {
            this.headerCell = null;
        }
        View view = super.createView(context);
        this.fragmentView = view;
        return view;
    }

    private LinearLayout buildCherryHeroHeader(final Context context) {
        final OnionTheme theme = OnionTheme.from(context);
        final float d = context.getResources().getDisplayMetrics().density;

        LinearLayout cell = new LinearLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(
                        View.MeasureSpec.makeMeasureSpec(View.MeasureSpec.getSize(widthMeasureSpec), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                );
            }
        };
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(Math.round(16 * d), Math.round(8 * d), Math.round(16 * d), Math.round(14 * d));

        // Animated levitating onionGram squircle hero with orbital rings & silver particles
        animatedLogo = new OnionIntroView(context);
        int logoBox = Math.round(118 * d);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(logoBox, logoBox);
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        cell.addView(animatedLogo, logoLp);

        TextView title = new TextView(context);
        title.setText("onionGram");
        title.setTextColor(theme.textPrimary);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        title.setSingleLine(true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = Math.round(2 * d);
        cell.addView(title, tLp);

        // Version pill badge in CherryGram glass aesthetic
        TextView badge = new TextView(context);
        badge.setText("v" + OnionConfig.VERSION_LABEL + " • Liquid Glass");
        badge.setTextColor(0xFFE4E4E7);
        badge.setTypeface(AndroidUtilities.bold());
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        badge.setPadding(Math.round(12 * d), Math.round(4 * d), Math.round(12 * d), Math.round(4 * d));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setShape(GradientDrawable.RECTANGLE);
        pillBg.setCornerRadius(999f);
        pillBg.setColor(0x22FFFFFF);
        pillBg.setStroke(Math.max(1, Math.round(1 * d)), 0x38FFFFFF);
        badge.setBackground(pillBg);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = Math.round(6 * d);
        cell.addView(badge, bLp);

        // Quick-action glass pills row (CherryGram-style shortcuts)
        LinearLayout pillRow = new LinearLayout(context);
        pillRow.setOrientation(LinearLayout.HORIZONTAL);
        pillRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = Math.round(14 * d);
        pillRow.addView(makeQuickPill(context, d, "3D-значки", () -> open3dShowcase()));
        pillRow.addView(makeQuickPill(context, d, "Фон профиля", () -> {
            Activity act = getParentActivity();
            if (act != null) {
                act.startActivity(new Intent(act, OnionProfilePhotoPickerActivity.class));
            }
        }));
        pillRow.addView(makeQuickPill(context, d, "onionRouter", () ->
                presentFragment(new OnionRouterPreferencesActivity())));
        cell.addView(pillRow, rowLp);

        return cell;
    }

    private TextView makeQuickPill(Context ctx, float d, String label, final Runnable action) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(0xFFF4F4F5);
        tv.setTypeface(AndroidUtilities.bold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(Math.round(13 * d), Math.round(8 * d), Math.round(13 * d), Math.round(8 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(14f * d);
        bg.setColor(0x1EFFFFFF);
        bg.setStroke(Math.max(1, Math.round(1 * d)), 0x30FFFFFF);
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Math.round(4 * d);
        lp.rightMargin = Math.round(4 * d);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(v -> {
            if (action != null) action.run();
        });
        return tv;
    }

    @Override
    public void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        Context ctx = getParentActivity();
        if (ctx == null) ctx = getContext();
        OnionConfig cfg = ctx != null ? OnionConfig.getInstance(ctx) : null;

        if (headerCell != null) {
            items.add(UItem.asCustomShadow(headerCell, ID_HEADER));
        }

        items.add(UItem.asHeader("Категории onionGram " + OnionConfig.VERSION_LABEL));

        String themeBadge = "Spark";
        if (cfg != null) {
            if (cfg.isWinterTheme()) themeBadge = "Winter";
            else if (cfg.isSparkTheme()) themeBadge = "Spark";
            else themeBadge = cfg.isDarkMode() ? "Тёмная" : "Светлая";
        }
        items.add(cherryCard(
                ID_GENERAL, CG_BLUE_TOP, CG_BLUE_BOT,
                resDrawable(ctx, "msg_settings"),
                "Основные и Внешний вид",
                "Liquid Glass, Cherry-стиль, фон и фото профиля, 3D-значки, чаты",
                themeBadge
        ));

        String routerBadge = "Выкл";
        try {
            OnionMtpEngine mtp = OnionMtpEngine.getInstance();
            if (mtp.isRunning()) {
                OnionMtpEngine.Node act = mtp.getActiveNode();
                routerBadge = act != null ? (act.pingMs + " мс") : "Активен";
            }
        } catch (Throwable ignored) {}
        items.add(cherryCard(
                ID_ROUTER, CG_CYAN_TOP, CG_CYAN_BOT,
                resDrawable(ctx, "msg_language"),
                "onionRouter",
                "Локальный MTProto без VPN, Wi-Fi ↔ 4G, обход белых списков",
                routerBadge
        ));

        items.add(cherryCard(
                ID_FUNSTAT, CG_PURPLE_TOP, CG_PURPLE_BOT,
                resDrawable(ctx, "msg_stats"),
                "Анализ Funstat",
                "OSINT-досье пользователей и свой API-токен",
                null
        ));

        items.add(cherryCard(
                ID_PRIVACY, CG_GREEN_TOP, CG_GREEN_BOT,
                resDrawable(ctx, "ayu_ghost"),
                "Приватность и Призрак",
                "Режим призрака, удалённые сообщения, репосты, инструменты защиты",
                null
        ));

        String hostBadge = null;
        try {
            if (OnionHostEngine.getInstance().isAnyActive()) hostBadge = "Активен";
        } catch (Throwable ignored) {}
        items.add(cherryCard(
                ID_HOST, CG_ORANGE_TOP, CG_ORANGE_BOT,
                resDrawable(ctx, "msg_bots"),
                "onionHost",
                "Встроенный локальный хостинг Telegram-ботов",
                hostBadge
        ));

        items.add(UItem.asShadow("Единые настройки onionGram 4.0.0 — все модули интерфейса, приватности и сети в одном центре."));
        items.add(UItem.asHeader("Сообщество и поддержка"));

        items.add(cherryCard(
                ID_CHANNEL, CG_BLUE_DEEP_TOP, CG_BLUE_DEEP_BOT,
                resDrawable(ctx, "msg_channel"),
                "Канал onionGram",
                "Обновления и релизы проекта",
                OnionConfig.CHANNEL_USERNAME
        ));
        items.add(cherryCard(
                ID_CHAT, CG_BLUE_TOP, CG_BLUE_BOT,
                resDrawable(ctx, "msg_groups"),
                "Чат сообщества",
                "Обсуждение и помощь",
                OnionConfig.CHAT_USERNAME
        ));
        items.add(cherryCard(
                ID_SUPPORT, CG_CHERRY_TOP, CG_CHERRY_BOT,
                resDrawable(ctx, "msg_fave"),
                "Поддержать проект",
                "Премиум-значок Nova и статус поддержки",
                "@Lixce"
        ));
        items.add(UItem.asShadow());
    }

    private static UItem cherryCard(int id, int topColor, int bottomColor, int iconRes,
                                    String title, String subtitle, String badge) {
        try {
            UItem item = SettingsActivity.SettingCell.Factory.of(id, topColor, bottomColor, iconRes, title);
            if (item != null) {
                item.subtext = subtitle;
                item.textValue = badge;
                return item;
            }
        } catch (Throwable ignored) {}
        if (badge != null && !badge.isEmpty()) {
            return iconRes != 0 ? UItem.asButton(id, iconRes, title, badge) : UItem.asButton(id, title, badge);
        }
        return iconRes != 0 ? UItem.asButton(id, iconRes, title) : UItem.asButton(id, title);
    }

    @Override
    public void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        Activity act = getParentActivity();
        if (item.view != null && item.view == headerCell) {
            handleHeaderTap(act);
            return;
        }
        switch (item.id) {
            case ID_GENERAL:
                presentFragment(new OnionCustomizationPreferencesActivity());
                break;
            case ID_ROUTER:
                presentFragment(new OnionRouterPreferencesActivity());
                break;
            case ID_FUNSTAT:
                presentFragment(new OnionFunstatPreferencesActivity());
                break;
            case ID_PRIVACY:
                presentFragment(new OnionPrivacyPreferencesActivity());
                break;
            case ID_HOST:
                if (act != null) {
                    act.startActivity(new Intent(act, OnionHostActivity.class));
                }
                break;
            case ID_CHANNEL:
                openUsername("onion_gramm");
                break;
            case ID_CHAT:
                openUsername("oniongramchat");
                break;
            case ID_SUPPORT:
                openUsername("Lixce");
                break;
            default:
                break;
        }
    }

    private void open3dShowcase() {
        Activity act = getParentActivity();
        if (act == null) return;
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
                .setTitle("3D-значки onionGram (360° без лагов)")
                .setItems(names, (d, which) -> {
                    String k = keys[which];
                    int num = OnionBadgeManager.getBadgeNumber(k, currentAccount + 777L, "oniongram");
                    OnionBadgeManager.showBadgeBottomSheet(act, k, "onionGram", num);
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void handleHeaderTap(Activity act) {
        if (animatedLogo != null) {
            animatedLogo.animate().scaleX(0.90f).scaleY(0.90f).setDuration(90)
                    .withEndAction(() -> animatedLogo.animate().scaleX(1f).scaleY(1f).setDuration(150).start())
                    .start();
        }
        if (act == null) return;
        logoTapCount++;
        if (logoTapCount >= 5) {
            logoTapCount = 0;
            OnionConfig cfg = OnionConfig.getInstance(act);
            boolean next = !cfg.isDarkMode();
            cfg.setDarkMode(next);
            cfg.setThemeAppliedAppWide(true);
            AppThemeBridge.applyBaseTheme(next, cfg.isAmoledMode());
            Toast.makeText(act,
                    next ? "Тёмная тема применена" : "Светлая тема применена",
                    Toast.LENGTH_SHORT).show();
        } else if (logoTapCount == 1) {
            Toast.makeText(act, "onionGram " + OnionConfig.VERSION_LABEL, Toast.LENGTH_SHORT).show();
        }
    }

    private void openUsername(String username) {
        try {
            MessagesController mc = getMessagesController();
            if (mc != null) {
                mc.openByUserName(username, this, 1);
            }
        } catch (Throwable ignored) {}
    }
}
