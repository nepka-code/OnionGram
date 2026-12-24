package com.oniongram.reposts;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.oniongram.OnionConfig;
import com.oniongram.sync.OnionCloudSync;
import com.oniongram.ui.OnionTheme;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reposts manager for onionGram v3.0.0:
 *  - Real Telegram message-bubble rendering in Profile "Репосты" tab (TAB_REPOSTS_ID = 29, separate from Gifts=14)
 *  - In-channel live repost counter badge drawn on channel message bubbles ("↻ N")
 *  - Channel popup menu: "Репост" / "Убрать репост" (id 9801) + "Репосты: N (кто репостнул)" (id 9802)
 *  - Contacts-only Reposters BottomSheet: shows total count + ONLY contacts from Telegram ContactsController
 *    (plus yourself), keeping non-contacts anonymous in the total count.
 *  - PrivacySettingsActivity row ("Репосты": Все / Контакты / Никто)
 */
public final class OnionRepostsManager {

    public static final int OPTION_REPOST_ID = 9801;       // 0x2649
    public static final int OPTION_WHO_REPOSTED_ID = 9802; // 0x264a
    public static final int TAB_REPOSTS_ID = 29;           // Unused SharedMediaLayout tab id (14 is ProfileGifts!)

    private static final String PREFS = "oniongram_reposts_store";
    private static final String KEY_LIST = "reposts_json";
    private static final String KEY_GLOBAL_REPOSTERS = "channel_reposters_json";
    private static final int REPOSTS_OVERLAY_TAG = 0x4F4E5250; // "ONRP"

    private static final ConcurrentHashMap<String, List<ReposterEntry>> repostersIndex =
            new ConcurrentHashMap<String, List<ReposterEntry>>();
    private static volatile boolean indexLoaded = false;

    private static final Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint badgeStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF badgeRect = new RectF();

    // Cached Field handles so ChatMessageCell.onDraw() NEVER does per-frame reflection!
    private static volatile boolean cellFieldsResolved = false;
    private static Field fCellMsgObj;
    private static Field fCellBgRight;
    private static Field fCellBgTop;
    private static Field fMsgOwner;
    private static Field fOwnerPeerId;
    private static Field fOwnerId;
    private static Field fPeerChannelId;

    static {
        badgeBgPaint.setStyle(Paint.Style.FILL);
        badgeStrokePaint.setStyle(Paint.Style.STROKE);
        badgeTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
    }

    public static void warmupAsync(Context ctx) {
        if (ctx != null) ensureIndexLoaded(ctx);
    }

    public static final class RepostItem {
        public long channelId;
        public String channelTitle;
        public String channelUsername;
        public int msgId;
        public String text;
        public String mediaLabel;
        public int views;
        public long dateSec;
        public long repostedAtMs;
    }

    public static final class ReposterEntry {
        public long userId;
        public String displayName;
        public String username;
        public long atMs;
    }

    private static String msgKey(long channelId, int msgId) {
        return Math.abs(channelId) + "_" + msgId;
    }

    private static SharedPreferences prefs(Context ctx) {
        Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        return app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void ensureIndexLoaded(Context ctx) {
        if (indexLoaded || ctx == null) return;
        synchronized (repostersIndex) {
            if (indexLoaded) return;
            try {
                String raw = prefs(ctx).getString(KEY_GLOBAL_REPOSTERS, "{}");
                JSONObject root = new JSONObject(raw);
                java.util.Iterator<String> keys = root.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    JSONArray arr = root.optJSONArray(k);
                    if (arr == null) continue;
                    List<ReposterEntry> list = new ArrayList<ReposterEntry>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        ReposterEntry e = new ReposterEntry();
                        e.userId = o.optLong("uid", 0L);
                        e.displayName = o.optString("name", "Пользователь");
                        e.username = o.optString("user", "");
                        e.atMs = o.optLong("at", 0L);
                        list.add(e);
                    }
                    if (!list.isEmpty()) repostersIndex.put(k, list);
                }
                // Ensure any existing own reposts are also indexed
                for (RepostItem it : getAll(ctx)) {
                    String k = msgKey(it.channelId, it.msgId);
                    if (!repostersIndex.containsKey(k)) {
                        List<ReposterEntry> list = new ArrayList<ReposterEntry>();
                        ReposterEntry self = new ReposterEntry();
                        self.userId = -1L; // marker for own repost if id unknown
                        self.displayName = "Вы";
                        self.username = "";
                        self.atMs = it.repostedAtMs;
                        list.add(self);
                        repostersIndex.put(k, list);
                    }
                }
            } catch (Throwable ignored) {}
            indexLoaded = true;
        }
    }

    private static void saveIndex(Context ctx) {
        if (ctx == null) return;
        try {
            JSONObject root = new JSONObject();
            for (Map.Entry<String, List<ReposterEntry>> en : repostersIndex.entrySet()) {
                List<ReposterEntry> list = en.getValue();
                if (list == null || list.isEmpty()) continue;
                JSONArray arr = new JSONArray();
                for (ReposterEntry r : list) {
                    JSONObject o = new JSONObject();
                    o.put("uid", r.userId);
                    o.put("name", r.displayName != null ? r.displayName : "");
                    o.put("user", r.username != null ? r.username : "");
                    o.put("at", r.atMs);
                    arr.put(o);
                }
                root.put(en.getKey(), arr);
            }
            prefs(ctx).edit().putString(KEY_GLOBAL_REPOSTERS, root.toString()).apply();
        } catch (Throwable ignored) {}
    }

    public static int getRepostCount(Context ctx, long channelId, int msgId) {
        if (channelId == 0L || msgId == 0) return 0;
        ensureIndexLoaded(ctx);
        OnionCloudSync.ensureInit(ctx);
        return mergeReposters(channelId, msgId).size();
    }

    private static List<ReposterEntry> mergeReposters(long channelId, int msgId) {
        String k = msgKey(channelId, msgId);
        List<ReposterEntry> local = repostersIndex.get(k);
        List<OnionCloudSync.SyncedRepost> cloud = OnionCloudSync.getRepostersForMessage(channelId, msgId);
        if ((local == null || local.isEmpty()) && (cloud == null || cloud.isEmpty())) {
            return java.util.Collections.emptyList();
        }
        java.util.LinkedHashMap<Long, ReposterEntry> merged = new java.util.LinkedHashMap<Long, ReposterEntry>();
        if (local != null) {
            for (ReposterEntry e : local) {
                merged.put(Long.valueOf(e.userId), e);
            }
        }
        if (cloud != null) {
            for (OnionCloudSync.SyncedRepost cr : cloud) {
                if (cr.userId == 0L) continue;
                ReposterEntry e = new ReposterEntry();
                e.userId = cr.userId;
                e.displayName = cr.displayName;
                e.username = cr.username;
                e.atMs = cr.atMs;
                merged.put(Long.valueOf(e.userId), e);
            }
        }
        return new ArrayList<ReposterEntry>(merged.values());
    }

    public static List<RepostItem> getAll(Context ctx) {
        List<RepostItem> out = new ArrayList<RepostItem>();
        if (ctx == null) return out;
        try {
            String raw = prefs(ctx).getString(KEY_LIST, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                RepostItem it = new RepostItem();
                it.channelId = o.optLong("cid", 0L);
                it.channelTitle = o.optString("title", "Канал");
                it.channelUsername = o.optString("user", "");
                it.msgId = o.optInt("mid", 0);
                it.text = o.optString("text", "");
                it.mediaLabel = o.optString("media", "");
                it.views = o.optInt("views", 0);
                it.dateSec = o.optLong("date", 0L);
                it.repostedAtMs = o.optLong("at", 0L);
                out.add(it);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static void saveAll(Context ctx, List<RepostItem> list) {
        try {
            JSONArray arr = new JSONArray();
            for (RepostItem it : list) {
                JSONObject o = new JSONObject();
                o.put("cid", it.channelId);
                o.put("title", it.channelTitle != null ? it.channelTitle : "");
                o.put("user", it.channelUsername != null ? it.channelUsername : "");
                o.put("mid", it.msgId);
                o.put("text", it.text != null ? it.text : "");
                o.put("media", it.mediaLabel != null ? it.mediaLabel : "");
                o.put("views", it.views);
                o.put("date", it.dateSec);
                o.put("at", it.repostedAtMs);
                arr.put(o);
            }
            prefs(ctx).edit().putString(KEY_LIST, arr.toString()).apply();
        } catch (Throwable ignored) {}
    }

    public static boolean isReposted(Context ctx, long channelId, int msgId) {
        if (ctx == null || msgId == 0) return false;
        long absCid = Math.abs(channelId);
        for (RepostItem it : getAll(ctx)) {
            if (Math.abs(it.channelId) == absCid && it.msgId == msgId) return true;
        }
        return false;
    }

    /**
     * Hook called from ChatActivity when building the message popup menu.
     * Adds "Репост" / "Убрать репост" (id 9801) and, if count > 0, "Репосты: N • кто репостнул" (id 9802).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void appendChannelPopupItems(Object chatActivity, ArrayList items, ArrayList options, ArrayList icons) {
        if (chatActivity == null || items == null || options == null || icons == null) return;
        if (!isChannelChat(chatActivity)) return;
        try {
            Activity act = (Activity) invokeNoArg(chatActivity, "getParentActivity");
            if (act == null) return;
            Object chat = getField(chatActivity, "currentChat");
            long cid = getLongField(chat, "id");
            Object selObj = getField(chatActivity, "selectedObject");
            int msgId = extractMsgId(selObj);

            boolean already = isReposted(act, cid, msgId);
            int count = getRepostCount(act, cid, msgId);

            int fwdIcon = act.getResources().getIdentifier("msg_forward", "drawable", act.getPackageName());
            int grpIcon = act.getResources().getIdentifier("msg_groups", "drawable", act.getPackageName());

            items.add(already ? "Убрать репост" : "Репост");
            options.add(Integer.valueOf(OPTION_REPOST_ID));
            icons.add(Integer.valueOf(fwdIcon));

            if (count > 0) {
                items.add("Репосты: " + count);
                options.add(Integer.valueOf(OPTION_WHO_REPOSTED_ID));
                icons.add(Integer.valueOf(grpIcon != 0 ? grpIcon : fwdIcon));
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Called when user taps "Репост" / "Убрать репост" in a channel message popup menu.
     */
    public static void toggleRepostFromChat(Object chatActivity, Object messageObject) {
        if (chatActivity == null || messageObject == null) return;
        try {
            Activity act = (Activity) invokeNoArg(chatActivity, "getParentActivity");
            if (act == null) return;
            ensureIndexLoaded(act);

            Object chat = getField(chatActivity, "currentChat");
            long cid = Math.abs(getLongField(chat, "id"));
            String title = getStringField(chat, "title");
            String username = getStringField(chat, "username");
            if (title == null || title.isEmpty()) title = "Канал";

            int msgId = extractMsgId(messageObject);
            String text = "";
            Object mt = getField(messageObject, "messageText");
            if (mt != null) text = mt.toString().trim();
            if (text.isEmpty()) {
                Object cap = getField(messageObject, "caption");
                if (cap != null) text = cap.toString().trim();
            }
            String mediaLabel = detectMediaLabel(messageObject);
            if (text.isEmpty() && !mediaLabel.isEmpty()) {
                text = "";
            } else if (text.isEmpty()) {
                text = "Медиасообщение";
            }
            if (text.length() > 600) text = text.substring(0, 597) + "...";

            long dateSec = System.currentTimeMillis() / 1000L;
            int views = 0;
            Object owner = getField(messageObject, "messageOwner");
            if (owner != null) {
                long d = getLongField(owner, "date");
                if (d > 0) dateSec = d;
                views = (int) getLongField(owner, "views");
            }

            // Extract current user info for the reposter list
            long myUid = 0L;
            String myName = "Вы";
            String myUser = "";
            try {
                Object uc = invokeNoArg(chatActivity, "getUserConfig");
                if (uc != null) {
                    Object idObj = invokeNoArg(uc, "getClientUserId");
                    if (idObj instanceof Number) myUid = ((Number) idObj).longValue();
                    Object curUser = invokeNoArg(uc, "getCurrentUser");
                    if (curUser != null) {
                        String fn = getStringField(curUser, "first_name");
                        String ln = getStringField(curUser, "last_name");
                        String un = getStringField(curUser, "username");
                        String full = ((fn != null ? fn : "") + " " + (ln != null ? ln : "")).trim();
                        if (!full.isEmpty()) myName = full;
                        if (un != null) myUser = un;
                    }
                }
            } catch (Throwable ignored) {}

            List<RepostItem> list = getAll(act);
            int existing = -1;
            for (int i = 0; i < list.size(); i++) {
                if (Math.abs(list.get(i).channelId) == cid && list.get(i).msgId == msgId) {
                    existing = i;
                    break;
                }
            }

            String k = msgKey(cid, msgId);
            List<ReposterEntry> reps = repostersIndex.get(k);
            if (reps == null) reps = new ArrayList<ReposterEntry>();
            else reps = new ArrayList<ReposterEntry>(reps);

            if (existing >= 0) {
                list.remove(existing);
                saveAll(act, list);
                for (int i = reps.size() - 1; i >= 0; i--) {
                    long ruid = reps.get(i).userId;
                    if (ruid == myUid || ruid == -1L) reps.remove(i);
                }
                if (reps.isEmpty()) repostersIndex.remove(k);
                else repostersIndex.put(k, reps);
                saveIndex(act);
                OnionCloudSync.SyncedRepost delEvt = new OnionCloudSync.SyncedRepost();
                delEvt.channelId = cid;
                delEvt.msgId = msgId;
                delEvt.userId = myUid != 0L ? myUid : -1L;
                OnionCloudSync.publishRepostEventAsync(act, false, delEvt);
                Toast.makeText(act, "Репост удалён из профиля", Toast.LENGTH_SHORT).show();
            } else {
                RepostItem item = new RepostItem();
                item.channelId = cid;
                item.channelTitle = title;
                item.channelUsername = username != null ? username : "";
                item.msgId = msgId;
                item.text = text;
                item.mediaLabel = mediaLabel;
                item.views = views;
                item.dateSec = dateSec;
                item.repostedAtMs = System.currentTimeMillis();
                list.add(0, item);
                saveAll(act, list);

                boolean hasMe = false;
                for (ReposterEntry r : reps) {
                    if (r.userId == myUid || r.userId == -1L) { hasMe = true; break; }
                }
                if (!hasMe) {
                    ReposterEntry me = new ReposterEntry();
                    me.userId = myUid != 0L ? myUid : -1L;
                    me.displayName = myName;
                    me.username = myUser;
                    me.atMs = System.currentTimeMillis();
                    reps.add(0, me);
                    repostersIndex.put(k, reps);
                    saveIndex(act);
                }
                OnionCloudSync.SyncedRepost addEvt = new OnionCloudSync.SyncedRepost();
                addEvt.channelId = cid;
                addEvt.channelTitle = title;
                addEvt.channelUsername = username != null ? username : "";
                addEvt.msgId = msgId;
                addEvt.text = text;
                addEvt.mediaLabel = mediaLabel;
                addEvt.views = views;
                addEvt.dateSec = dateSec;
                addEvt.userId = myUid != 0L ? myUid : -1L;
                addEvt.displayName = myName;
                addEvt.username = myUser;
                addEvt.privacy = OnionConfig.getInstance(act).getRepostsPrivacy();
                addEvt.atMs = System.currentTimeMillis();
                OnionCloudSync.publishRepostEventAsync(act, true, addEvt);
                Toast.makeText(act, "Репост добавлен в профиль", Toast.LENGTH_SHORT).show();
            }

            // Refresh visible ChatListView cells immediately so the "↻ N" pill updates live
            try {
                Object listView = getField(chatActivity, "chatListView");
                if (listView instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) listView;
                    for (int i = 0; i < vg.getChildCount(); i++) {
                        vg.getChildAt(i).invalidate();
                    }
                }
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
    }

    /**
     * Opens a Telegram-styled BottomSheet showing TOTAL reposts count and ONLY contacts
     * (from Telegram ContactsController) who reposted this channel message.
     */
    public static void showWhoRepostedSheet(Object chatActivity, Object messageObject) {
        if (chatActivity == null || messageObject == null) return;
        try {
            final Activity act = (Activity) invokeNoArg(chatActivity, "getParentActivity");
            if (act == null || act.isFinishing()) return;
            ensureIndexLoaded(act);

            Object chat = getField(chatActivity, "currentChat");
            long cid = Math.abs(getLongField(chat, "id"));
            int msgId = extractMsgId(messageObject);
            OnionCloudSync.ensureInit(act);
            List<ReposterEntry> all = mergeReposters(cid, msgId);
            int total = all.size();

            long myUid = 0L;
            try {
                Object uc = invokeNoArg(chatActivity, "getUserConfig");
                if (uc != null) {
                    Object idObj = invokeNoArg(uc, "getClientUserId");
                    if (idObj instanceof Number) myUid = ((Number) idObj).longValue();
                }
            } catch (Throwable ignored) {}

            // Fetch user's real Telegram contacts map via ContactsController.contactsDict
            Map<?, ?> contactsMap = null;
            try {
                Object cc = invokeNoArg(chatActivity, "getContactsController");
                if (cc != null) {
                    Object dict = getField(cc, "contactsDict");
                    if (dict instanceof Map) contactsMap = (Map<?, ?>) dict;
                }
            } catch (Throwable ignored) {}

            List<ReposterEntry> visibleContacts = new ArrayList<ReposterEntry>();
            int otherHiddenCount = 0;
            if (all != null) {
                for (ReposterEntry r : all) {
                    boolean isMe = (r.userId == -1L || (myUid != 0L && r.userId == myUid));
                    boolean isContact = (contactsMap != null && r.userId > 0L && contactsMap.containsKey(Long.valueOf(r.userId)));
                    if (isMe || isContact) {
                        visibleContacts.add(r);
                    } else {
                        otherHiddenCount++;
                    }
                }
            }

            final OnionTheme theme = OnionTheme.from(act);
            final float d = act.getResources().getDisplayMetrics().density;

            final Dialog dialog = new Dialog(act);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            LinearLayout sheet = new LinearLayout(act);
            sheet.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable sheetBg = new GradientDrawable();
            sheetBg.setColor(theme.dark ? 0xFF16181D : 0xFFFFFFFF);
            float topR = 22f * d;
            sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
            sheet.setBackground(sheetBg);

            // Header bar: "Репосты сообщения" + "Всего: N" pill
            LinearLayout head = new LinearLayout(act);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(Math.round(20 * d), Math.round(18 * d), Math.round(20 * d), Math.round(12 * d));

            TextView titleTv = new TextView(act);
            titleTv.setText("Репосты сообщения");
            titleTv.setTextColor(theme.textPrimary);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
            titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            titleTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(titleTv);

            TextView countPill = new TextView(act);
            countPill.setText("Всего: " + total);
            countPill.setTextColor(Color.WHITE);
            countPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            countPill.setTypeface(Typeface.DEFAULT_BOLD);
            countPill.setPadding(Math.round(12 * d), Math.round(5 * d), Math.round(12 * d), Math.round(5 * d));
            GradientDrawable cpBg = new GradientDrawable();
            cpBg.setColor(theme.accent);
            cpBg.setCornerRadius(999f);
            countPill.setBackground(cpBg);
            head.addView(countPill);
            sheet.addView(head);

            // Section subtitle
            TextView sec = new TextView(act);
            sec.setText("Из ваших контактов (" + visibleContacts.size() + ")");
            sec.setTextColor(theme.accent);
            sec.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            sec.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            sec.setPadding(Math.round(20 * d), Math.round(2 * d), Math.round(20 * d), Math.round(8 * d));
            sheet.addView(sec);

            ScrollView sv = new ScrollView(act);
            LinearLayout listCol = new LinearLayout(act);
            listCol.setOrientation(LinearLayout.VERTICAL);
            listCol.setPadding(Math.round(16 * d), 0, Math.round(16 * d), Math.round(16 * d));

            SimpleDateFormat tf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
            if (visibleContacts.isEmpty()) {
                TextView empty = new TextView(act);
                empty.setText("Никто из ваших контактов пока не репостнул это сообщение.");
                empty.setTextColor(theme.textSecondary);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                empty.setPadding(Math.round(6 * d), Math.round(12 * d), Math.round(6 * d), Math.round(12 * d));
                listCol.addView(empty);
            } else {
                for (final ReposterEntry r : visibleContacts) {
                    boolean isMe = (r.userId == -1L || (myUid != 0L && r.userId == myUid));
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Math.round(8 * d), Math.round(10 * d), Math.round(8 * d), Math.round(10 * d));

                    // Circular initials avatar
                    TextView av = new TextView(act);
                    String letter = (r.displayName != null && !r.displayName.isEmpty())
                            ? r.displayName.substring(0, 1).toUpperCase(Locale.getDefault()) : "U";
                    av.setText(letter);
                    av.setTextColor(Color.WHITE);
                    av.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
                    av.setTypeface(Typeface.DEFAULT_BOLD);
                    av.setGravity(Gravity.CENTER);
                    GradientDrawable avBg = new GradientDrawable();
                    avBg.setShape(GradientDrawable.OVAL);
                    avBg.setColor(pickAvatarColor(r.userId != 0L ? r.userId : letter.hashCode()));
                    av.setBackground(avBg);
                    LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(42 * d));
                    avLp.rightMargin = Math.round(12 * d);
                    row.addView(av, avLp);

                    LinearLayout col = new LinearLayout(act);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView nm = new TextView(act);
                    nm.setText(isMe ? (r.displayName + " (Вы)") : r.displayName);
                    nm.setTextColor(theme.textPrimary);
                    nm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
                    nm.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    col.addView(nm);

                    String subLine = (r.username != null && !r.username.isEmpty() ? "@" + r.username + " • " : "")
                            + (r.atMs > 0 ? tf.format(new Date(r.atMs)) : "недавно");
                    TextView subTv = new TextView(act);
                    subTv.setText(subLine);
                    subTv.setTextColor(theme.textSecondary);
                    subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    col.addView(subTv);
                    row.addView(col);

                    if (r.username != null && !r.username.isEmpty()) {
                        row.setOnClickListener(v -> {
                            dialog.dismiss();
                            openUrlInApp(act, "https://t.me/" + r.username);
                        });
                    }
                    listCol.addView(row);
                }
            }

            if (otherHiddenCount > 0) {
                TextView hiddenNote = new TextView(act);
                hiddenNote.setText("+ ещё " + otherHiddenCount + " репостов от других пользователей (не в контактах)");
                hiddenNote.setTextColor(theme.textSecondary);
                hiddenNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                hiddenNote.setPadding(Math.round(8 * d), Math.round(10 * d), Math.round(8 * d), Math.round(4 * d));
                listCol.addView(hiddenNote);
            }

            TextView privFooter = new TextView(act);
            privFooter.setText("Имена показываются только для ваших контактов. Остальные учитываются в общем счётчике.");
            privFooter.setTextColor(0xFF7B8190);
            privFooter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            privFooter.setPadding(Math.round(8 * d), Math.round(10 * d), Math.round(8 * d), Math.round(8 * d));
            listCol.addView(privFooter);

            sv.addView(listCol);
            sheet.addView(sv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            dialog.setContentView(sheet);
            dialog.setCanceledOnTouchOutside(true);
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                w.setGravity(Gravity.BOTTOM);
                WindowManager.LayoutParams wlp = w.getAttributes();
                wlp.dimAmount = 0.55f;
                w.setAttributes(wlp);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            }
            sheet.setTranslationY(180f * d);
            sheet.setAlpha(0f);
            dialog.show();
            sheet.animate().translationY(0f).alpha(1f).setDuration(220)
                    .setInterpolator(new DecelerateInterpolator(2f)).start();
        } catch (Throwable ignored) {}
    }

    private static Field findFieldOnce(Class<?> c, String name) {
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static int getRepostCountFast(long channelId, int msgId) {
        String k = Math.abs(channelId) + "_" + msgId;
        List<ReposterEntry> local = repostersIndex.get(k);
        int localSz = local != null ? local.size() : 0;
        if (!OnionCloudSync.hasAnyReposts()) return localSz;
        List<OnionCloudSync.SyncedRepost> cloud = OnionCloudSync.getRepostersForMessage(channelId, msgId);
        if (cloud == null || cloud.isEmpty()) return localSz;
        if (localSz == 0) return cloud.size();
        return mergeReposters(channelId, msgId).size();
    }

    /**
     * Ultra-fast hook called from ChatMessageCell.onDraw(Canvas):
     * 1-nanosecond zero-allocation fast exit when no reposts exist; cached Field handles otherwise!
     */
    public static void drawChannelRepostBadge(Object chatMessageCell, Canvas canvas) {
        if (chatMessageCell == null || canvas == null) return;
        // 1ns fast-path: skip immediately when neither local nor cloud has any reposts
        if (repostersIndex.isEmpty() && !OnionCloudSync.hasAnyReposts()) return;
        try {
            if (!(chatMessageCell instanceof View)) return;
            View cellView = (View) chatMessageCell;

            if (!cellFieldsResolved) {
                Class<?> cellCls = chatMessageCell.getClass();
                fCellMsgObj = findFieldOnce(cellCls, "currentMessageObject");
                fCellBgRight = findFieldOnce(cellCls, "backgroundDrawableRight");
                fCellBgTop = findFieldOnce(cellCls, "backgroundDrawableTop");
                cellFieldsResolved = true;
            }
            if (fCellMsgObj == null) return;
            Object msgObj = fCellMsgObj.get(chatMessageCell);
            if (msgObj == null) return;

            if (fMsgOwner == null) fMsgOwner = findFieldOnce(msgObj.getClass(), "messageOwner");
            if (fMsgOwner == null) return;
            Object owner = fMsgOwner.get(msgObj);
            if (owner == null) return;

            if (fOwnerPeerId == null) fOwnerPeerId = findFieldOnce(owner.getClass(), "peer_id");
            if (fOwnerId == null) fOwnerId = findFieldOnce(owner.getClass(), "id");
            if (fOwnerPeerId == null || fOwnerId == null) return;

            Object peer = fOwnerPeerId.get(owner);
            if (peer == null) return;
            if (fPeerChannelId == null) fPeerChannelId = findFieldOnce(peer.getClass(), "channel_id");
            if (fPeerChannelId == null) return;

            long channelId = fPeerChannelId.getLong(peer);
            if (channelId == 0L) return;

            int msgId = fOwnerId.getInt(owner);
            if (msgId <= 0) return;

            int count = getRepostCountFast(channelId, msgId);
            if (count <= 0) return;

            int right = fCellBgRight != null ? fCellBgRight.getInt(chatMessageCell) : 0;
            int top = fCellBgTop != null ? fCellBgTop.getInt(chatMessageCell) : 0;
            if (right <= 0) return;

            float d = cellView.getResources().getDisplayMetrics().density;
            String label = "\u21BB " + count;
            badgeTextPaint.setTextSize(11.5f * d);
            float tw = badgeTextPaint.measureText(label);
            float padH = 7.5f * d;
            float pillW = tw + padH * 2f;
            float pillH = 20f * d;

            float pxRight = right - 8f * d;
            float pxLeft = pxRight - pillW;
            float pxTop = Math.max(4f * d, top + 6f * d);
            float pxBot = pxTop + pillH;

            badgeRect.set(pxLeft, pxTop, pxRight, pxBot);
            badgeBgPaint.setColor(0xCC181B22);
            canvas.drawRoundRect(badgeRect, pillH * 0.5f, pillH * 0.5f, badgeBgPaint);

            badgeStrokePaint.setStrokeWidth(1f * d);
            badgeStrokePaint.setColor(0x38FFFFFF);
            canvas.drawRoundRect(badgeRect, pillH * 0.5f, pillH * 0.5f, badgeStrokePaint);

            badgeTextPaint.setColor(0xFFE5E7EB);
            Paint.FontMetrics fm = badgeTextPaint.getFontMetrics();
            float textY = pxTop + (pillH - (fm.descent - fm.ascent)) * 0.5f - fm.ascent;
            canvas.drawText(label, pxLeft + padH, textY, badgeTextPaint);
        } catch (Throwable ignored) {}
    }

    public static boolean isChannelChat(Object chatActivity) {
        if (chatActivity == null) return false;
        try {
            Object chat = getField(chatActivity, "currentChat");
            if (chat == null) return false;
            Object bc = getField(chat, "broadcast");
            if (bc instanceof Boolean && ((Boolean) bc).booleanValue()) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    public static String getPrivacyValue(Context ctx) {
        return ctx == null ? "Все" : OnionConfig.getInstance(ctx).getRepostsPrivacyLabel();
    }

    public static void openPrivacyForActivity(final Object privacyActivity) {
        if (privacyActivity == null) return;
        try {
            final Activity act = (Activity) invokeNoArg(privacyActivity, "getParentActivity");
            if (act == null) return;
            openPrivacyDialog(act, new Runnable() {
                @Override
                public void run() {
                    try {
                        Object adapter = getField(privacyActivity, "listAdapter");
                        if (adapter != null) invokeNoArg(adapter, "notifyDataSetChanged");
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}
    }

    public static void openPrivacyDialog(final Context ctx, final Runnable onChanged) {
        if (ctx == null) return;
        final OnionConfig cfg = OnionConfig.getInstance(ctx);
        final String[] options = new String[]{"Все", "Контакты", "Никто"};
        int current = cfg.getRepostsPrivacy();

        new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Кто видит Ваши репосты?")
                .setSingleChoiceItems(options, current, (dialog, which) -> {
                    cfg.setRepostsPrivacy(which);
                    dialog.dismiss();
                    if (onChanged != null) onChanged.run();
                    Toast.makeText(ctx, "Репосты: " + options[which], Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /**
     * Builds/populates the Profile "Репосты" tab with REAL Telegram-style channel message bubbles.
     */
    public static void populateRepostsContainer(final FrameLayout root, final Context ctx, final boolean isOwnProfile) {
        populateRepostsContainer(root, ctx, isOwnProfile, 0L, null);
    }

    public static void populateRepostsContainer(final FrameLayout root, final Context ctx, final boolean isOwnProfile,
                                                final long targetUserId, final Object sharedMediaLayout) {
        root.removeAllViews();
        ensureIndexLoaded(ctx);
        OnionCloudSync.ensureInit(ctx);
        final OnionTheme theme = OnionTheme.from(ctx);
        final OnionConfig cfg = OnionConfig.getInstance(ctx);
        float d = ctx.getResources().getDisplayMetrics().density;

        List<RepostItem> items;
        if (isOwnProfile) {
            items = getAll(ctx);
        } else {
            OnionCloudSync.UserProfileCosmetics cos = OnionCloudSync.getUserCosmetics(targetUserId, null);
            int targetPrivacy = cos != null ? cos.repostsPrivacy : 0;
            if (targetPrivacy == 2) {
                addEmptyState(root, ctx, theme, d, "Пользователь скрыл свои репосты в настройках конфиденциальности");
                return;
            }
            if (targetPrivacy == 1 && !isUserInContacts(sharedMediaLayout, targetUserId)) {
                addEmptyState(root, ctx, theme, d, "Репосты этого пользователя видны только его контактам");
                return;
            }
            items = new ArrayList<RepostItem>();
            for (OnionCloudSync.SyncedRepost sr : OnionCloudSync.getRepostsForUser(targetUserId)) {
                if (sr.privacy == 2) continue;
                RepostItem it = new RepostItem();
                it.channelId = sr.channelId;
                it.channelTitle = sr.channelTitle;
                it.channelUsername = sr.channelUsername;
                it.msgId = sr.msgId;
                it.text = sr.text;
                it.mediaLabel = sr.mediaLabel;
                it.views = sr.views;
                it.dateSec = sr.dateSec;
                it.repostedAtMs = sr.atMs;
                items.add(it);
            }
        }
        if (items.isEmpty()) {
            addEmptyState(root, ctx, theme, d, isOwnProfile
                    ? "Репостов пока нет\n\nНажмите на любое сообщение в канале и выберите «Репост»"
                    : "У пользователя пока нет репостов");
            return;
        }

        ScrollView sv = new ScrollView(ctx);
        sv.setFillViewport(true);
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        int padH = Math.round(12 * d);
        list.setPadding(padH, Math.round(10 * d), padH, Math.round(36 * d));

        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
        SimpleDateFormat dateFmt = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());

        int bubbleColor = theme.dark ? 0xFF1B1F27 : 0xFFFFFFFF;
        int bubbleStroke = theme.dark ? 0x1EFFFFFF : 0x14000000;
        int quoteBgColor = theme.dark ? 0x16FFFFFF : 0x0B000000;

        for (final RepostItem it : items) {
            int chanColor = pickAvatarColor(it.channelId != 0L ? it.channelId : it.channelTitle.hashCode());
            int totalReps = Math.max(1, getRepostCount(ctx, it.channelId, it.msgId));

            // Row container: small channel avatar on left + real Telegram message bubble on right
            LinearLayout msgRow = new LinearLayout(ctx);
            msgRow.setOrientation(LinearLayout.HORIZONTAL);
            msgRow.setGravity(Gravity.BOTTOM);
            LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mrLp.bottomMargin = Math.round(10 * d);
            msgRow.setLayoutParams(mrLp);

            // Channel circular avatar
            TextView avatar = new TextView(ctx);
            String initial = (it.channelTitle != null && !it.channelTitle.isEmpty())
                    ? it.channelTitle.substring(0, 1).toUpperCase(Locale.getDefault()) : "C";
            avatar.setText(initial);
            avatar.setTextColor(Color.WHITE);
            avatar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            avatar.setTypeface(Typeface.DEFAULT_BOLD);
            avatar.setGravity(Gravity.CENTER);
            GradientDrawable avBg = new GradientDrawable();
            avBg.setShape(GradientDrawable.OVAL);
            avBg.setColor(chanColor);
            avatar.setBackground(avBg);
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(Math.round(36 * d), Math.round(36 * d));
            avLp.rightMargin = Math.round(8 * d);
            msgRow.addView(avatar, avLp);

            // Real Telegram message bubble (asymmetric bottom-left tail corner like incoming channel post!)
            LinearLayout bubble = new LinearLayout(ctx);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(Math.round(13 * d), Math.round(10 * d), Math.round(13 * d), Math.round(9 * d));
            GradientDrawable bBg = new GradientDrawable();
            bBg.setColor(bubbleColor);
            float rBig = 17f * d;
            float rTail = 5f * d;
            bBg.setCornerRadii(new float[]{rBig, rBig, rBig, rBig, rBig, rBig, rTail, rTail});
            bBg.setStroke(Math.max(1, Math.round(1 * d)), bubbleStroke);
            bubble.setBackground(bBg);
            bubble.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // 1. Forwarded-from-channel quote bar
            LinearLayout fwdBar = new LinearLayout(ctx);
            fwdBar.setOrientation(LinearLayout.HORIZONTAL);
            fwdBar.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable qbBg = new GradientDrawable();
            qbBg.setColor(quoteBgColor);
            qbBg.setCornerRadius(8f * d);
            fwdBar.setBackground(qbBg);
            fwdBar.setPadding(0, Math.round(4 * d), Math.round(8 * d), Math.round(4 * d));
            LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fbLp.bottomMargin = Math.round(7 * d);
            fwdBar.setLayoutParams(fbLp);

            View accentBar = new View(ctx);
            GradientDrawable abBg = new GradientDrawable();
            abBg.setColor(chanColor);
            abBg.setCornerRadius(2f * d);
            accentBar.setBackground(abBg);
            LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(Math.round(3 * d), Math.round(28 * d));
            abLp.leftMargin = Math.round(4 * d);
            abLp.rightMargin = Math.round(8 * d);
            fwdBar.addView(accentBar, abLp);

            LinearLayout chInfo = new LinearLayout(ctx);
            chInfo.setOrientation(LinearLayout.VERTICAL);
            chInfo.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView chName = new TextView(ctx);
            chName.setText(it.channelTitle);
            chName.setTextColor(chanColor);
            chName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            chName.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            chName.setSingleLine(true);
            chInfo.addView(chName);

            TextView chMeta = new TextView(ctx);
            chMeta.setText(it.channelUsername != null && !it.channelUsername.isEmpty()
                    ? ("Репост из @" + it.channelUsername)
                    : "Репост из канала");
            chMeta.setTextColor(theme.textSecondary);
            chMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            chMeta.setSingleLine(true);
            chInfo.addView(chMeta);
            fwdBar.addView(chInfo);
            bubble.addView(fwdBar);

            // 2. Optional media attachment strip
            if (it.mediaLabel != null && !it.mediaLabel.isEmpty()) {
                TextView mediaChip = new TextView(ctx);
                mediaChip.setText(it.mediaLabel);
                mediaChip.setTextColor(theme.accent);
                mediaChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                mediaChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                mediaChip.setPadding(Math.round(10 * d), Math.round(5 * d), Math.round(10 * d), Math.round(5 * d));
                GradientDrawable mcBg = new GradientDrawable();
                mcBg.setColor((0x1F << 24) | (theme.accent & 0x00FFFFFF));
                mcBg.setCornerRadius(10f * d);
                mediaChip.setBackground(mcBg);
                LinearLayout.LayoutParams mcLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                mcLp.bottomMargin = Math.round(6 * d);
                bubble.addView(mediaChip, mcLp);
            }

            // 3. Message text body (uses real Telegram chat font size!)
            if (it.text != null && !it.text.isEmpty()) {
                TextView body = new TextView(ctx);
                body.setText(it.text);
                body.setTextColor(theme.textPrimary);
                body.setTextSize(TypedValue.COMPLEX_UNIT_SP, cfg.getFontSizeSp());
                body.setLineSpacing(2.2f * d, 1f);
                bubble.addView(body);
            }

            // 4. Bottom Telegram message footer: "↻ N" pill on left + views & timestamp on right
            LinearLayout footer = new LinearLayout(ctx);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams ftLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ftLp.topMargin = Math.round(8 * d);
            footer.setLayoutParams(ftLp);

            TextView repPill = new TextView(ctx);
            repPill.setText("\u21BB " + totalReps);
            repPill.setTextColor(theme.accent);
            repPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            repPill.setTypeface(Typeface.DEFAULT_BOLD);
            repPill.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
            GradientDrawable rpBg = new GradientDrawable();
            rpBg.setColor((0x1E << 24) | (theme.accent & 0x00FFFFFF));
            rpBg.setCornerRadius(999f);
            repPill.setBackground(rpBg);
            footer.addView(repPill);

            View spacer = new View(ctx);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            footer.addView(spacer);

            Date dt = new Date(it.dateSec * 1000L);
            StringBuilder meta = new StringBuilder();
            if (it.views > 0) {
                meta.append(formatCompact(it.views)).append(" просм. • ");
            }
            meta.append(dateFmt.format(dt)).append(" ").append(timeFmt.format(dt));
            TextView metaTv = new TextView(ctx);
            metaTv.setText(meta.toString());
            metaTv.setTextColor(theme.textSecondary);
            metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            footer.addView(metaTv);

            bubble.addView(footer);

            // Tap bubble -> jump directly to the real channel message in Telegram!
            bubble.setOnClickListener(v -> {
                if (it.channelUsername != null && !it.channelUsername.isEmpty() && it.msgId > 0) {
                    openUrlInApp(ctx, "https://t.me/" + it.channelUsername + "/" + it.msgId);
                } else if (it.channelId > 0 && it.msgId > 0) {
                    openUrlInApp(ctx, "https://t.me/c/" + it.channelId + "/" + it.msgId);
                }
            });

            if (isOwnProfile) {
                bubble.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle("Удалить репост из профиля?")
                            .setMessage(it.channelTitle)
                            .setPositiveButton("Удалить", (dlg, w) -> {
                                List<RepostItem> cur = getAll(ctx);
                                for (int i = 0; i < cur.size(); i++) {
                                    if (Math.abs(cur.get(i).channelId) == Math.abs(it.channelId) && cur.get(i).msgId == it.msgId) {
                                        cur.remove(i);
                                        break;
                                    }
                                }
                                saveAll(ctx, cur);
                                repostersIndex.remove(msgKey(it.channelId, it.msgId));
                                saveIndex(ctx);
                                populateRepostsContainer(root, ctx, true);
                            })
                            .setNegativeButton("Отмена", null)
                            .show();
                    return true;
                });
            }

            msgRow.addView(bubble);
            list.addView(msgRow);
        }

        sv.addView(list);
        root.addView(sv);
    }

    private static void addEmptyState(FrameLayout root, Context ctx, OnionTheme theme, float d, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(theme.textSecondary);
        tv.setTextSize(14.5f);
        tv.setGravity(Gravity.CENTER);
        int p = Math.round(28 * d);
        tv.setPadding(p, p * 2, p, p);
        root.addView(tv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
    }

    private static String detectMediaLabel(Object messageObject) {
        try {
            Object owner = getField(messageObject, "messageOwner");
            if (owner == null) return "";
            Object media = getField(owner, "media");
            if (media == null) return "";
            String cls = media.getClass().getSimpleName().toLowerCase(Locale.US);
            if (cls.contains("empty")) return "";
            if (cls.contains("photo")) return "Фото";
            if (cls.contains("poll")) return "Опрос";
            if (cls.contains("geo") || cls.contains("venue")) return "Геопозиция";
            if (cls.contains("document")) {
                Object isVid = invokeNoArg(messageObject, "isVideo");
                if (isVid instanceof Boolean && ((Boolean) isVid).booleanValue()) return "Видео";
                Object isVoice = invokeNoArg(messageObject, "isVoice");
                if (isVoice instanceof Boolean && ((Boolean) isVoice).booleanValue()) return "Голосовое сообщение";
                Object isGif = invokeNoArg(messageObject, "isGif");
                if (isGif instanceof Boolean && ((Boolean) isGif).booleanValue()) return "GIF";
                return "Медиафайл";
            }
            if (cls.contains("webpage")) return "Ссылка";
        } catch (Throwable ignored) {}
        return "";
    }

    private static String formatCompact(int n) {
        if (n >= 1000000) return String.format(Locale.US, "%.1fM", n / 1000000f);
        if (n >= 1000) return String.format(Locale.US, "%.1fK", n / 1000f);
        return String.valueOf(n);
    }

    private static int pickAvatarColor(long seed) {
        int[] palette = {0xFF3B82F6, 0xFF8B5CF6, 0xFFEC4899, 0xFFF59E0B, 0xFF10B981, 0xFF06B6D4, 0xFFEF4444};
        int idx = (int) (Math.abs(seed) % palette.length);
        return palette[idx];
    }

    private static void openUrlInApp(Context ctx, String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage(ctx.getPackageName());
            ctx.startActivity(intent);
        } catch (Throwable t) {
            try {
                ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Throwable ignored) {}
        }
    }

    private static int extractMsgId(Object messageObject) {
        if (messageObject == null) return 0;
        try {
            Object midObj = invokeNoArg(messageObject, "getId");
            if (midObj instanceof Number) return ((Number) midObj).intValue();
        } catch (Throwable ignored) {}
        return 0;
    }

    /**
     * Injects the "Репосты" tab into SharedMediaLayout's Pair<Integer, CharSequence> tab list
     * immediately after Stories (8) and Gifts (14).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void injectRepostsTab(Object sharedMediaLayout, java.util.ArrayList tabs) {
        if (sharedMediaLayout == null || tabs == null) return;
        try {
            long dialogId = getLongField(sharedMediaLayout, "dialog_id");
            if (dialogId <= 0L) return;

            for (int i = 0; i < tabs.size(); i++) {
                Object item = tabs.get(i);
                if (item instanceof android.util.Pair) {
                    Object first = ((android.util.Pair) item).first;
                    if (first instanceof Integer && ((Integer) first).intValue() == TAB_REPOSTS_ID) {
                        return;
                    }
                }
            }

            int insertIdx = -1;
            for (int i = 0; i < tabs.size(); i++) {
                Object item = tabs.get(i);
                if (item instanceof android.util.Pair) {
                    Object first = ((android.util.Pair) item).first;
                    if (first instanceof Integer) {
                        int tid = ((Integer) first).intValue();
                        if (tid == 8 || tid == 9 || tid == 10 || tid == 14) {
                            insertIdx = i + 1;
                        }
                    }
                }
            }
            if (insertIdx < 0 || insertIdx > tabs.size()) {
                insertIdx = Math.min(2, tabs.size());
            }
            tabs.add(insertIdx, new android.util.Pair(Integer.valueOf(TAB_REPOSTS_ID), "Репосты"));
        } catch (Throwable ignored) {}
    }

    public static boolean onProfileTabSelected(Object sharedMediaLayout, int tabId) {
        if (!(sharedMediaLayout instanceof FrameLayout)) return false;
        FrameLayout parent = (FrameLayout) sharedMediaLayout;
        View existing = parent.findViewWithTag(Integer.valueOf(REPOSTS_OVERLAY_TAG));

        if (tabId != TAB_REPOSTS_ID) {
            if (existing != null) {
                existing.setVisibility(View.GONE);
            }
            return false;
        }

        try {
            Context ctx = parent.getContext();
            boolean isOwn = isOwnProfile(sharedMediaLayout);

            int topMargin = Math.round(48f * ctx.getResources().getDisplayMetrics().density);
            Object stripObj = getField(sharedMediaLayout, "scrollSlidingTextTabStrip");
            if (stripObj instanceof View) {
                int sh = ((View) stripObj).getHeight();
                if (sh > 0) topMargin = sh;
            }

            FrameLayout overlay;
            int bgCol = OnionTheme.from(ctx).bg;
            if (existing instanceof FrameLayout) {
                overlay = (FrameLayout) existing;
                overlay.setBackgroundColor(bgCol);
            } else {
                overlay = new FrameLayout(ctx);
                overlay.setTag(Integer.valueOf(REPOSTS_OVERLAY_TAG));
                overlay.setBackgroundColor(bgCol);
                overlay.setClickable(true);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                lp.topMargin = topMargin;
                parent.addView(overlay, lp);
            }

            long targetUid = Math.abs(getLongField(sharedMediaLayout, "dialog_id"));
            populateRepostsContainer(overlay, ctx, isOwn, targetUid, sharedMediaLayout);
            overlay.setVisibility(View.VISIBLE);
            overlay.bringToFront();
            if (stripObj instanceof View) {
                ((View) stripObj).bringToFront();
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isUserInContacts(Object sharedMediaLayout, long uid) {
        if (sharedMediaLayout == null || uid == 0L) return false;
        try {
            Object pf = getField(sharedMediaLayout, "parentFragment");
            if (pf != null) {
                Object cc = invokeNoArg(pf, "getContactsController");
                if (cc != null) {
                    Object dict = getField(cc, "contactsDict");
                    if (dict instanceof Map) {
                        return ((Map<?, ?>) dict).containsKey(Long.valueOf(Math.abs(uid)));
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isOwnProfile(Object sharedMediaLayout) {
        try {
            long dialogId = getLongField(sharedMediaLayout, "dialog_id");
            Object pf = getField(sharedMediaLayout, "parentFragment");
            if (pf != null) {
                Object uc = invokeNoArg(pf, "getUserConfig");
                if (uc != null) {
                    Object myId = invokeNoArg(uc, "getClientUserId");
                    if (myId instanceof Number) {
                        return ((Number) myId).longValue() == dialogId;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return true;
    }

    private static Object invokeNoArg(Object target, String name) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m.invoke(target);
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static Object getField(Object target, String name) {
        if (target == null) return null;
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static long getLongField(Object target, String name) {
        Object o = getField(target, name);
        return (o instanceof Number) ? ((Number) o).longValue() : 0L;
    }

    private static String getStringField(Object target, String name) {
        Object o = getField(target, name);
        return (o instanceof String) ? (String) o : null;
    }
}
