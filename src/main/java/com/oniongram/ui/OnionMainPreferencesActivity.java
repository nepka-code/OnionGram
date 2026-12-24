package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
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
import com.oniongram.host.OnionHostEngine;
import com.oniongram.net.OnionMtpEngine;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

/**
 * Native onionGram Main Preferences screen built on BasePreferencesActivity (exact AyuGram scheme).
 * Features animated levitating onionGram logo header, v3.0.0, and ordered categories:
 * Основные, onionRouter, Анализ Funstat, Приватность (with Инструменты защиты inside), onionHost.
 */
public class OnionMainPreferencesActivity extends BasePreferencesActivity {

    private static final int ID_HEADER = 198;
    private static final int ID_GENERAL = 1;
    private static final int ID_ROUTER = 2;
    private static final int ID_FUNSTAT = 3;
    private static final int ID_PRIVACY = 4;
    private static final int ID_HOST = 5;
    private static final int ID_CHANNEL = 8;
    private static final int ID_CHAT = 9;

    private LinearLayout headerCell;
    private OnionIntroView animatedLogo;
    private int logoTapCount = 0;

    static int resDrawable(Context ctx, String name) {
        if (ctx == null || name == null) return 0;
        return ctx.getResources().getIdentifier(name, "drawable", ctx.getPackageName());
    }

    @Override
    public String getTitle() {
        return "onionGram";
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
        return topInset + AndroidUtilities.dp(12.0f);
    }

    @Override
    public View createView(Context context) {
        try {
            this.headerCell = buildAnimatedHeaderCell(context);
        } catch (Throwable ignored) {
            this.headerCell = null;
        }
        View view = super.createView(context);
        this.fragmentView = view;
        return view;
    }

    private LinearLayout buildAnimatedHeaderCell(Context context) {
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
        cell.setPadding(0, Math.round(10 * d), 0, Math.round(20 * d));

        // Moving animated onionGram squircle logo with orbital rings, levitation & floating particles
        animatedLogo = new OnionIntroView(context);
        int logoBox = Math.round(122 * d);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(logoBox, logoBox);
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        cell.addView(animatedLogo, logoLp);

        TextView title = new TextView(context);
        title.setText("onionGram");
        title.setTextColor(theme.textPrimary);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setSingleLine(true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = Math.round(4 * d);
        cell.addView(title, tLp);

        TextView subtitle = new TextView(context);
        subtitle.setText(OnionConfig.VERSION_LABEL);
        subtitle.setTextColor(theme.textSecondary);
        subtitle.setTypeface(AndroidUtilities.bold());
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        subtitle.setSingleLine(true);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = Math.round(2 * d);
        cell.addView(subtitle, sLp);

        return cell;
    }

    @Override
    public void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        Context ctx = getParentActivity();
        if (ctx == null) ctx = getContext();
        OnionConfig cfg = ctx != null ? OnionConfig.getInstance(ctx) : null;

        if (headerCell != null) {
            items.add(UItem.asCustomShadow(headerCell, ID_HEADER));
        }

        items.add(UItem.asHeader("Категории"));

        String themeBadge = null;
        if (cfg != null) {
            if (cfg.isWinterTheme()) themeBadge = "Winter";
            else if (cfg.isSparkTheme()) themeBadge = "Spark";
        }
        items.add(button(ID_GENERAL, resDrawable(ctx, "msg_settings"), "Основные", themeBadge));

        String routerBadge = null;
        try {
            OnionMtpEngine mtp = OnionMtpEngine.getInstance();
            if (mtp.isRunning()) {
                OnionMtpEngine.Node act = mtp.getActiveNode();
                routerBadge = act != null ? (act.pingMs + " мс") : "Активен";
            }
        } catch (Throwable ignored) {}
        items.add(button(ID_ROUTER, resDrawable(ctx, "msg_language"), "onionRouter", routerBadge));

        items.add(button(ID_FUNSTAT, resDrawable(ctx, "msg_stats"), "Анализ Funstat", null));
        items.add(button(ID_PRIVACY, resDrawable(ctx, "ayu_ghost"), "Приватность", null));

        String hostBadge = null;
        try {
            if (OnionHostEngine.getInstance().isAnyActive()) hostBadge = "Активен";
        } catch (Throwable ignored) {}
        items.add(button(ID_HOST, resDrawable(ctx, "msg_bots"), "onionHost", hostBadge));

        items.add(UItem.asShadow());
        items.add(UItem.asHeader("Ссылки"));

        items.add(button(ID_CHANNEL, resDrawable(ctx, "msg_channel"), "Канал", OnionConfig.CHANNEL_USERNAME));
        items.add(button(ID_CHAT, resDrawable(ctx, "msg_groups"), "Чат", OnionConfig.CHAT_USERNAME));
    }

    private static UItem button(int id, int iconRes, String title, String value) {
        if (value != null && !value.isEmpty()) {
            return iconRes != 0 ? UItem.asButton(id, iconRes, title, value) : UItem.asButton(id, title, value);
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
            default:
                break;
        }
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
