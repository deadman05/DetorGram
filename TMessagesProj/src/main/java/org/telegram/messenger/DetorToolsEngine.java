package org.telegram.messenger;

import android.app.Activity;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

public class DetorToolsEngine {

    private static SharedPreferences editPrefs;
    private static final ConcurrentHashMap<String, String> lastSeenTextCache = new ConcurrentHashMap<>();

    private static SharedPreferences getEditPrefs() {
        if (editPrefs == null) {
            editPrefs = ApplicationLoader.applicationContext.getSharedPreferences("detor_edit_history", Activity.MODE_PRIVATE);
        }
        return editPrefs;
    }

    // ==================== 1. EXACT SECONDS TIMESTAMP ====================
    public static String formatMessageTime(int dateSec) {
        long ms = ((long) dateSec) * 1000L;
        if (!DetorConfig.isShowSecondsTimestamp()) {
            return LocaleController.getInstance().getFormatterDay().format(ms);
        }
        String pattern = LocaleController.is24HourFormat ? "HH:mm:ss" : "h:mm:ss a";
        return new SimpleDateFormat(pattern, Locale.US).format(new Date(ms));
    }

    // ==================== 2. LOCAL MESSAGE EDIT HISTORY ====================
    private static String msgKey(int account, long dialogId, int msgId) {
        return account + "_" + dialogId + "_" + msgId;
    }

    public static void recordMessageSnapshot(int account, MessageObject msg) {
        try {
            if (!DetorConfig.isEditHistoryEnabled() || msg == null || msg.messageOwner == null) return;
            int id = msg.getId();
            if (id <= 0) return;
            CharSequence raw = !TextUtils.isEmpty(msg.messageText) ? msg.messageText : msg.caption;
            if (TextUtils.isEmpty(raw)) return;
            String text = raw.toString();
            String key = msgKey(account, msg.getDialogId(), id);

            String prev = lastSeenTextCache.get(key);
            if (prev == null) {
                lastSeenTextCache.put(key, text);
                String stored = getEditPrefs().getString(key, null);
                if (stored != null) {
                    JSONArray arr = new JSONArray(stored);
                    if (arr.length() > 0) {
                        String lastStored = arr.getJSONObject(arr.length() - 1).optString("t", "");
                        if (!lastStored.equals(text)) {
                            appendVersion(key, text);
                        }
                    }
                }
                return;
            }
            if (!prev.equals(text)) {
                lastSeenTextCache.put(key, text);
                String stored = getEditPrefs().getString(key, null);
                if (stored == null) {
                    JSONArray arr = new JSONArray();
                    JSONObject first = new JSONObject();
                    first.put("t", prev);
                    first.put("ts", System.currentTimeMillis() - 1000L);
                    arr.put(first);
                    JSONObject second = new JSONObject();
                    second.put("t", text);
                    second.put("ts", System.currentTimeMillis());
                    arr.put(second);
                    saveEditArray(key, arr);
                } else {
                    appendVersion(key, text);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void appendVersion(String key, String text) {
        try {
            String stored = getEditPrefs().getString(key, "[]");
            JSONArray arr = new JSONArray(stored);
            if (arr.length() > 0) {
                String last = arr.getJSONObject(arr.length() - 1).optString("t", "");
                if (last.equals(text)) return;
            }
            JSONObject entry = new JSONObject();
            entry.put("t", text);
            entry.put("ts", System.currentTimeMillis());
            arr.put(entry);
            while (arr.length() > 15) {
                JSONArray trimmed = new JSONArray();
                for (int i = 1; i < arr.length(); i++) trimmed.put(arr.get(i));
                arr = trimmed;
            }
            saveEditArray(key, arr);
        } catch (Throwable ignored) {}
    }

    private static void saveEditArray(String key, JSONArray arr) {
        SharedPreferences sp = getEditPrefs();
        if (sp.getAll().size() > 400) {
            sp.edit().clear().apply();
        }
        sp.edit().putString(key, arr.toString()).apply();
    }

    public static boolean hasEditHistory(int account, long dialogId, int msgId) {
        if (!DetorConfig.isEditHistoryEnabled() || msgId <= 0) return false;
        return getEditPrefs().contains(msgKey(account, dialogId, msgId));
    }

    public static List<String> getEditHistoryFormatted(int account, long dialogId, int msgId) {
        List<String> out = new ArrayList<>();
        try {
            String raw = getEditPrefs().getString(msgKey(account, dialogId, msgId), null);
            if (raw == null) return out;
            JSONArray arr = new JSONArray(raw);
            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM, hh:mm:ss a", Locale.US);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String t = o.optString("t", "");
                long ts = o.optLong("ts", 0);
                String label = (i == 0 ? "Original" : ("Edit #" + i)) + (ts > 0 ? (" • " + sdf.format(new Date(ts))) : "");
                out.add(label + "\n" + t);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    // ==================== 3. FREE BUILT-IN TRANSLATOR (NO PREMIUM) ====================
    public interface TranslateCallback {
        void onResult(String translated, String detectedLang, String error);
    }

    public static void translateFreeAsync(final String text, final String targetLang, final TranslateCallback cb) {
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                String q = URLEncoder.encode(text, "UTF-8");
                String urlStr = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl="
                        + URLEncoder.encode(targetLang, "UTF-8") + "&dt=t&q=" + q;
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                int code = conn.getResponseCode();
                if (code != 200) {
                    postTranslate(cb, null, null, "HTTP " + code);
                    return;
                }
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONArray root = new JSONArray(sb.toString());
                JSONArray segs = root.getJSONArray(0);
                StringBuilder translated = new StringBuilder();
                for (int i = 0; i < segs.length(); i++) {
                    JSONArray part = segs.optJSONArray(i);
                    if (part != null && !part.isNull(0)) {
                        translated.append(part.getString(0));
                    }
                }
                String detected = root.length() > 2 ? root.optString(2, "auto") : "auto";
                postTranslate(cb, translated.toString(), detected, null);
            } catch (Throwable t) {
                postTranslate(cb, null, null, t.getMessage() != null ? t.getMessage() : "Network error");
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static void postTranslate(TranslateCallback cb, String res, String det, String err) {
        AndroidUtilities.runOnUIThread(() -> {
            if (cb != null) cb.onResult(res, det, err);
        });
    }
}
