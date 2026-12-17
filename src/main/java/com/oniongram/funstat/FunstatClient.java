package com.oniongram.funstat;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import com.oniongram.OnionConfig;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Live OSINT client for Telelog / FunStat API v1 (https://telelog.org/api/v1).
 */
public class FunstatClient {
    private static final String BASE_URL = "https://telelog.org/api/v1";
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) onionGram/2.0.0";

    private final Context appContext;
    private volatile String overrideToken;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String error);
    }

    public static class UserStats {
        public long id;
        public String firstName = "";
        public String lastName = "";
        public String username = "";
        public int totalMsgCount;
        public int msgInGroupsCount;
        public int admInGroups;
        public int totalGroups;
        public int usernamesCount;
        public int namesCount;
        public String firstMsgDate = "";
        public String lastMsgDate = "";
        public boolean isBot;
        public boolean isActive;
        public double currentBalance = -1;
    }

    public static class HistoryItem {
        public final String value;
        public final String dateInfo;

        public HistoryItem(String value, String dateInfo) {
            this.value = value != null ? value : "";
            this.dateInfo = dateInfo != null ? dateInfo : "";
        }

        public String formatLine() {
            if (dateInfo.isEmpty()) return value;
            return value + "  [" + dateInfo + "]";
        }
    }

    public FunstatClient() {
        this.appContext = null;
        this.overrideToken = null;
    }

    public FunstatClient(Context context) {
        this.appContext = context != null ? context.getApplicationContext() : null;
        this.overrideToken = null;
    }

    public void setToken(String token) {
        this.overrideToken = (token != null && !token.trim().isEmpty()) ? token.trim() : null;
        if (appContext != null && this.overrideToken != null) {
            OnionConfig.getInstance(appContext).setFunstatToken(this.overrideToken);
        }
    }

    private String resolveActiveToken() {
        if (overrideToken != null && !overrideToken.isEmpty()) {
            return overrideToken;
        }
        if (appContext != null) {
            return OnionConfig.getInstance(appContext).getFunstatToken();
        }
        return OnionConfig.DEFAULT_FUNSTAT_TOKEN;
    }

    private String makeGetRequest(String endpoint) throws Exception {
        String token = resolveActiveToken();
        if (token == null || token.trim().isEmpty()) {
            throw new Exception("Токен Funstat не указан. Введите ваш API-токен в Настройках onionGram → Анализ Funstat.");
        }
        URL url = new URL(BASE_URL + endpoint);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Authorization", "Bearer " + token);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            String body = "";
            if (stream != null) {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                }
                body = sb.toString();
            }

            if (code == 401) {
                throw new Exception("Ошибка авторизации API (401): проверьте FunStat/Telelog JWT токен");
            } else if (code == 402) {
                throw new Exception("Недостаточно средств на балансе токена FunStat/Telelog (402)");
            } else if (code == 404) {
                throw new Exception("Пользователь пока не найден в базе OSINT (404)");
            } else if (code == 422) {
                throw new Exception("Некорректный параметр запроса (422)");
            } else if (code == 429) {
                throw new Exception("Превышен лимит запросов API (429), повторите через несколько секунд");
            } else if (code < 200 || code >= 300) {
                throw new Exception("Ошибка сервера OSINT (" + code + ")");
            }
            return body;
        } finally {
            conn.disconnect();
        }
    }

    /**
     * Free base profile analytics: /users/{id}/stats_min (cost = 0).
     */
    public void getUserStatsMin(long userId, Callback<UserStats> callback) {
        executor.execute(() -> {
            try {
                String raw = makeGetRequest("/users/" + userId + "/stats_min");
                JSONObject root = new JSONObject(raw);
                JSONObject obj = (root.has("data") && !root.isNull("data") && root.optJSONObject("data") != null)
                        ? root.getJSONObject("data")
                        : root;

                UserStats stats = parseUserStatsObject(obj, userId);
                JSONObject tech = root.optJSONObject("tech");
                if (tech != null) {
                    stats.currentBalance = tech.optDouble("current_ballance",
                            tech.optDouble("current_balance", -1));
                }
                mainHandler.post(() -> callback.onSuccess(stats));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(cleanError(e)));
            }
        });
    }

    /**
     * Resolves @username into Telegram User ID via /users/resolve_username?name=...
     */
    public void resolveUsername(String rawUsername, Callback<UserStats> callback) {
        executor.execute(() -> {
            try {
                String clean = rawUsername == null ? "" : rawUsername.trim()
                        .replace("https://t.me/", "")
                        .replace("http://t.me/", "")
                        .replace("t.me/", "")
                        .replace("@", "");
                if (clean.isEmpty()) {
                    throw new Exception("Введите корректный @username или ID");
                }
                String encoded = Uri.encode(clean);
                String raw = makeGetRequest("/users/resolve_username?name=" + encoded);
                JSONObject root = new JSONObject(raw);

                JSONObject targetObj = null;
                if (root.has("data") && !root.isNull("data")) {
                    Object d = root.get("data");
                    if (d instanceof JSONArray) {
                        JSONArray arr = (JSONArray) d;
                        if (arr.length() > 0) {
                            targetObj = arr.optJSONObject(0);
                        }
                    } else if (d instanceof JSONObject) {
                        targetObj = (JSONObject) d;
                    }
                } else if (root.has("id")) {
                    targetObj = root;
                }

                if (targetObj == null || targetObj.optLong("id", 0) == 0) {
                    throw new Exception("Аккаунт @" + clean + " не найден в базе индексации Telelog");
                }

                long uid = targetObj.optLong("id", 0);
                UserStats resolved = parseUserStatsObject(targetObj, uid);
                resolved.username = clean;
                JSONObject tech = root.optJSONObject("tech");
                if (tech != null) {
                    resolved.currentBalance = tech.optDouble("current_ballance",
                            tech.optDouble("current_balance", -1));
                }
                mainHandler.post(() -> callback.onSuccess(resolved));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(cleanError(e)));
            }
        });
    }

    /**
     * Username history: /users/{id}/usernames
     */
    public void getUsernamesHistory(long userId, Callback<List<HistoryItem>> callback) {
        executor.execute(() -> {
            try {
                String raw = makeGetRequest("/users/" + userId + "/usernames");
                List<HistoryItem> list = parseHistoryList(raw, true);
                mainHandler.post(() -> callback.onSuccess(list));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(cleanError(e)));
            }
        });
    }

    /**
     * Backward-compatible string list wrapper for OnionProfileCell.
     */
    public void getUsernames(long userId, Callback<List<String>> callback) {
        getUsernamesHistory(userId, new Callback<List<HistoryItem>>() {
            @Override
            public void onSuccess(List<HistoryItem> result) {
                List<String> out = new ArrayList<>();
                for (HistoryItem item : result) {
                    out.add(item.formatLine());
                }
                callback.onSuccess(out);
            }

            @Override
            public void onError(String error) {
                callback.onError(error);
            }
        });
    }

    /**
     * Name history: /users/{id}/names
     */
    public void getNamesHistory(long userId, Callback<List<HistoryItem>> callback) {
        executor.execute(() -> {
            try {
                String raw = makeGetRequest("/users/" + userId + "/names");
                List<HistoryItem> list = parseHistoryList(raw, false);
                mainHandler.post(() -> callback.onSuccess(list));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(cleanError(e)));
            }
        });
    }

    /**
     * Groups where user appeared: /users/{id}/groups
     */
    public void getGroupsHistory(long userId, Callback<List<HistoryItem>> callback) {
        executor.execute(() -> {
            try {
                String raw = makeGetRequest("/users/" + userId + "/groups");
                List<HistoryItem> list = parseGroupsList(raw);
                mainHandler.post(() -> callback.onSuccess(list));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(cleanError(e)));
            }
        });
    }

    /**
     * Mentions of user: /users/{id}/mentions
     */
    public void getMentions(long userId, Callback<List<HistoryItem>> callback) {
        executor.execute(() -> {
            try {
                String raw = makeGetRequest("/users/" + userId + "/mentions");
                List<HistoryItem> list = parseMentionsList(raw);
                mainHandler.post(() -> callback.onSuccess(list));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(cleanError(e)));
            }
        });
    }

    /**
     * Search messages across indexed public chats: /text/search?text=...
     */
    public void searchText(String query, Callback<List<HistoryItem>> callback) {
        executor.execute(() -> {
            try {
                String clean = query == null ? "" : query.trim();
                if (clean.length() < 3) {
                    throw new Exception("Введите минимум 3 символа для поиска по тексту");
                }
                String raw = makeGetRequest("/text/search?text=" + Uri.encode(clean));
                List<HistoryItem> list = parseMentionsList(raw);
                mainHandler.post(() -> callback.onSuccess(list));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(cleanError(e)));
            }
        });
    }

    private static UserStats parseUserStatsObject(JSONObject obj, long fallbackId) {
        UserStats stats = new UserStats();
        stats.id = obj.optLong("id", fallbackId);
        stats.firstName = optCleanString(obj, "first_name");
        stats.lastName = optCleanString(obj, "last_name");
        stats.username = optCleanString(obj, "username");
        stats.totalMsgCount = obj.optInt("total_msg_count", obj.optInt("total_messages", 0));
        stats.msgInGroupsCount = obj.optInt("msg_in_groups_count", 0);
        stats.admInGroups = obj.optInt("adm_in_groups", 0);
        stats.totalGroups = obj.optInt("total_groups", obj.optInt("common_groups", 0));
        stats.usernamesCount = obj.optInt("usernames_count", 0);
        stats.namesCount = obj.optInt("names_count", 0);
        stats.firstMsgDate = formatIsoDate(optCleanString(obj, "first_msg_date"));
        stats.lastMsgDate = formatIsoDate(optCleanString(obj, "last_msg_date"));
        stats.isBot = obj.optBoolean("is_bot", false);
        stats.isActive = obj.optBoolean("is_active", true);
        return stats;
    }

    private static List<HistoryItem> parseHistoryList(String rawJson, boolean isUsername) throws Exception {
        List<HistoryItem> items = new ArrayList<>();
        JSONArray arr = extractDataArray(rawJson);
        if (arr == null) return items;

        for (int i = 0; i < arr.length(); i++) {
            Object elem = arr.get(i);
            if (elem instanceof JSONObject) {
                JSONObject o = (JSONObject) elem;
                String val;
                if (isUsername) {
                    String u = firstNonEmpty(o, "username", "name", "value");
                    if (!u.isEmpty() && !u.startsWith("@")) {
                        u = "@" + u;
                    }
                    val = u;
                } else {
                    String fn = optCleanString(o, "first_name");
                    String ln = optCleanString(o, "last_name");
                    String full = (fn + " " + ln).trim();
                    if (full.isEmpty()) {
                        full = firstNonEmpty(o, "name", "full_name", "value");
                    }
                    val = full;
                }
                String date = formatIsoDate(firstNonEmpty(o, "date", "date_time", "updated_at", "first_seen", "created_at"));
                if (!val.isEmpty()) {
                    items.add(new HistoryItem(val, date));
                }
            } else if (elem != null && elem != JSONObject.NULL) {
                String s = String.valueOf(elem).trim();
                if (!s.isEmpty()) {
                    if (isUsername && !s.startsWith("@")) s = "@" + s;
                    items.add(new HistoryItem(s, ""));
                }
            }
        }
        return items;
    }

    private static List<HistoryItem> parseGroupsList(String rawJson) throws Exception {
        List<HistoryItem> items = new ArrayList<>();
        JSONArray arr = extractDataArray(rawJson);
        if (arr == null) return items;

        for (int i = 0; i < arr.length(); i++) {
            Object elem = arr.get(i);
            if (elem instanceof JSONObject) {
                JSONObject o = (JSONObject) elem;
                JSONObject groupObj = o.optJSONObject("group");
                JSONObject src = groupObj != null ? groupObj : o;

                String title = firstNonEmpty(src, "title", "name", "group_title");
                String uname = firstNonEmpty(src, "username", "link");
                int msgs = o.optInt("messages_count", o.optInt("msg_count", -1));
                boolean isAdmin = o.optBoolean("is_admin", false);

                StringBuilder label = new StringBuilder();
                if (!title.isEmpty()) {
                    label.append(title);
                }
                if (!uname.isEmpty()) {
                    if (label.length() > 0) label.append(" ");
                    label.append("(").append(uname.startsWith("@") || uname.startsWith("http") ? uname : "@" + uname).append(")");
                }
                if (label.length() == 0) {
                    long gid = src.optLong("id", o.optLong("group_id", 0));
                    label.append("Группа ID ").append(gid);
                }

                StringBuilder meta = new StringBuilder();
                if (msgs >= 0) {
                    meta.append("сообщ: ").append(msgs);
                }
                if (isAdmin) {
                    if (meta.length() > 0) meta.append(", ");
                    meta.append("админ");
                }
                String lastDate = formatIsoDate(firstNonEmpty(o, "last_msg_date", "date", "updated_at"));
                if (!lastDate.isEmpty()) {
                    if (meta.length() > 0) meta.append(" | ");
                    meta.append(lastDate);
                }
                items.add(new HistoryItem(label.toString(), meta.toString()));
            } else if (elem != null && elem != JSONObject.NULL) {
                items.add(new HistoryItem(String.valueOf(elem), ""));
            }
        }
        return items;
    }

    private static List<HistoryItem> parseMentionsList(String rawJson) throws Exception {
        List<HistoryItem> items = new ArrayList<>();
        JSONArray arr = extractDataArray(rawJson);
        if (arr == null) return items;

        for (int i = 0; i < arr.length(); i++) {
            Object elem = arr.get(i);
            if (elem instanceof JSONObject) {
                JSONObject o = (JSONObject) elem;
                String text = firstNonEmpty(o, "text", "message", "snippet", "username");
                String chat = firstNonEmpty(o, "chat_title", "group_title", "title");
                String date = formatIsoDate(firstNonEmpty(o, "date", "created_at"));
                String meta = (!chat.isEmpty() && !date.isEmpty()) ? (chat + " | " + date)
                        : (!chat.isEmpty() ? chat : date);
                if (!text.isEmpty()) {
                    items.add(new HistoryItem(text, meta));
                }
            } else if (elem != null && elem != JSONObject.NULL) {
                String s = String.valueOf(elem).trim();
                if (!s.isEmpty()) {
                    items.add(new HistoryItem(s, ""));
                }
            }
        }
        return items;
    }

    private static JSONArray extractDataArray(String rawJson) throws Exception {
        String trimmed = rawJson == null ? "" : rawJson.trim();
        if (trimmed.isEmpty()) return new JSONArray();
        if (trimmed.startsWith("[")) {
            return new JSONArray(trimmed);
        }
        JSONObject root = new JSONObject(trimmed);
        if (root.has("data") && !root.isNull("data")) {
            Object d = root.get("data");
            if (d instanceof JSONArray) {
                return (JSONArray) d;
            }
            if (d instanceof JSONObject) {
                JSONObject dataObj = (JSONObject) d;
                for (String key : new String[]{"items", "list", "results", "usernames", "names", "groups", "mentions"}) {
                    if (dataObj.optJSONArray(key) != null) {
                        return dataObj.optJSONArray(key);
                    }
                }
            }
        }
        return new JSONArray();
    }

    private static String firstNonEmpty(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = optCleanString(o, k);
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    private static String optCleanString(JSONObject obj, String key) {
        if (obj == null || key == null || obj.isNull(key)) {
            return "";
        }
        String v = obj.optString(key, "");
        if (v == null || "null".equalsIgnoreCase(v.trim())) {
            return "";
        }
        return v.trim();
    }

    public static String formatIsoDate(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String s = raw.trim();
        if (s.length() >= 16 && s.charAt(10) == 'T') {
            return s.substring(0, 10) + " " + s.substring(11, 16);
        }
        return s;
    }

    private static String cleanError(Exception e) {
        if (e == null || e.getMessage() == null || e.getMessage().isEmpty()) {
            return "Неизвестная ошибка сети";
        }
        return e.getMessage();
    }
}
