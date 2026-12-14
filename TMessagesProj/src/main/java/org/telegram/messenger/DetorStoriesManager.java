package org.telegram.messenger;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class DetorStoriesManager {

    public static final String API_URL = "https://vippanel12.site/DetorGram/detor_stories.php";
    private static final String API_KEY = "DETORGRAM_STORIES_V4_KEY";
    private static final long MAX_VIDEO_BYTES = 14L * 1024L * 1024L;
    private static final long REFRESH_INTERVAL_MS = 35_000L;

    public static class ViewerEntry {
        public long userId;
        public String name;
        public String username;
        public long viewedAt;
    }

    public static class StoryItem {
        public String id;
        public long userId;
        public String name;
        public String username;
        public String mediaType; // "photo" or "video"
        public String mediaUrl;
        public String caption;
        public long createdAt;
        public long expiresAt;
        public int viewsCount;
        public boolean viewed;
        public List<ViewerEntry> viewers = new ArrayList<>();
    }

    public interface FeedCallback {
        void onResult(List<StoryItem> stories, String error);
    }

    public interface ViewersCallback {
        void onResult(List<ViewerEntry> viewers, String error);
    }

    public interface UploadCallback {
        void onResult(boolean ok, String message);
    }

    public interface DeleteCallback {
        void onResult(boolean ok, String message);
    }

    public interface BitmapCallback {
        void onLoaded(Bitmap bitmap);
    }

    private static final Object cacheLock = new Object();
    private static final List<StoryItem> cachedStories = new ArrayList<>();
    private static final LinkedHashMap<Long, List<StoryItem>> cachedByUser = new LinkedHashMap<>();
    private static volatile long lastFetchMs = 0L;
    private static volatile boolean isFetching = false;

    private static final LruCache<String, Bitmap> bitmapCache = new LruCache<String, Bitmap>(28) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return 1;
        }
    };

    private static String getOrCreateDeleteToken() {
        SharedPreferences sp = ApplicationLoader.applicationContext.getSharedPreferences("detor_stories_prefs", Activity.MODE_PRIVATE);
        String tok = sp.getString("del_token", null);
        if (TextUtils.isEmpty(tok)) {
            tok = UUID.randomUUID().toString().replace("-", "");
            sp.edit().putString("del_token", tok).apply();
        }
        return tok;
    }

    // ==================== NATIVE STORY BAR CACHE HELPERS ====================
    public static void ensureFeedLoaded(final int account, final boolean force) {
        long now = System.currentTimeMillis();
        if (!force && (isFetching || (now - lastFetchMs < REFRESH_INTERVAL_MS))) {
            return;
        }
        isFetching = true;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        fetchFeedAsync(selfId, (stories, error) -> {
            isFetching = false;
            if (error == null && stories != null) {
                lastFetchMs = System.currentTimeMillis();
                updateCacheAndNotify(account, stories);
            }
        });
    }

    private static void updateCacheAndNotify(int account, List<StoryItem> stories) {
        synchronized (cacheLock) {
            cachedStories.clear();
            cachedByUser.clear();
            if (stories != null) {
                cachedStories.addAll(stories);
                for (StoryItem s : stories) {
                    if (s.userId <= 0) continue;
                    List<StoryItem> uList = cachedByUser.get(s.userId);
                    if (uList == null) {
                        uList = new ArrayList<>();
                        cachedByUser.put(s.userId, uList);
                    }
                    uList.add(s);
                }
            }
        }

        try {
            MessagesController mc = MessagesController.getInstance(account);
            if (stories != null) {
                for (StoryItem s : stories) {
                    if (s.userId <= 0) continue;
                    if (mc.getUser(s.userId) == null) {
                        TLRPC.TL_user synth = new TLRPC.TL_user();
                        synth.id = s.userId;
                        synth.first_name = TextUtils.isEmpty(s.name) ? "Detor User" : s.name;
                        synth.last_name = "";
                        if (!TextUtils.isEmpty(s.username)) {
                            synth.username = s.username;
                            synth.flags |= 8;
                        }
                        mc.putUser(synth, true);
                    }
                }
            }
        } catch (Throwable ignored) {}

        try {
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.storiesUpdated);
        } catch (Throwable ignored) {}
    }

    public static boolean hasAnyStories() {
        synchronized (cacheLock) {
            return !cachedByUser.isEmpty();
        }
    }

    public static boolean hasUserStories(long userId) {
        if (userId <= 0) return false;
        synchronized (cacheLock) {
            List<StoryItem> list = cachedByUser.get(userId);
            return list != null && !list.isEmpty();
        }
    }

    public static boolean hasUnreadUserStories(long userId) {
        if (userId <= 0) return false;
        synchronized (cacheLock) {
            List<StoryItem> list = cachedByUser.get(userId);
            if (list == null) return false;
            for (StoryItem s : list) {
                if (!s.viewed) return true;
            }
            return false;
        }
    }

    public static List<Long> getStoryUserIds() {
        synchronized (cacheLock) {
            return new ArrayList<>(cachedByUser.keySet());
        }
    }

    public static List<StoryItem> getUserStories(long userId) {
        synchronized (cacheLock) {
            List<StoryItem> list = cachedByUser.get(userId);
            return list != null ? new ArrayList<>(list) : new ArrayList<>();
        }
    }

    public static List<StoryItem> getAllCachedStories() {
        synchronized (cacheLock) {
            return new ArrayList<>(cachedStories);
        }
    }

    public static void markStoryViewedAndNotify(int account, StoryItem item, long viewerId) {
        if (item == null || TextUtils.isEmpty(item.id) || viewerId <= 0) return;
        // Owner viewing own story should not inflate viewer count (Instagram/WhatsApp/Telegram behavior)
        if (item.userId == viewerId) {
            item.viewed = true;
            return;
        }
        TLRPC.User me = UserConfig.getInstance(account).getCurrentUser();
        String myName = me != null ? UserObject.getUserName(me) : ("User " + viewerId);
        String myUname = me != null ? UserObject.getPublicUsername(me) : "";
        if (myUname == null) myUname = "";

        if (!item.viewed) {
            item.viewed = true;
            item.viewsCount++;
            synchronized (cacheLock) {
                for (StoryItem s : cachedStories) {
                    if (item.id.equals(s.id)) {
                        s.viewed = true;
                        s.viewsCount = item.viewsCount;
                        break;
                    }
                }
            }
            try {
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.storiesUpdated);
            } catch (Throwable ignored) {}
        }
        markViewedAsync(item.id, viewerId, myName, myUname);
    }

    // ==================== BACKEND NETWORK CALLS ====================
    public static void fetchFeedAsync(final long viewerId, final FeedCallback cb) {
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                String urlStr = API_URL + "?action=feed&viewer_id=" + viewerId;
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("X-Detor-Key", API_KEY);
                conn.setRequestProperty("User-Agent", "DetorGram/" + DetorConfig.VERSION_NAME);

                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                String body = readStream(is);
                if (code != 200) {
                    postFeed(cb, null, "Server error (" + code + ")");
                    return;
                }
                JSONObject root = new JSONObject(body);
                if (!root.optBoolean("ok", false)) {
                    postFeed(cb, null, root.optString("error", "Failed to load stories"));
                    return;
                }
                JSONArray arr = root.optJSONArray("stories");
                List<StoryItem> list = new ArrayList<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        StoryItem item = new StoryItem();
                        item.id = o.optString("id", "");
                        item.userId = parseLongSafe(o.optString("user_id", "0"));
                        item.name = o.optString("name", "Detor User");
                        item.username = o.optString("username", "");
                        item.mediaType = o.optString("media_type", "photo");
                        item.mediaUrl = o.optString("media_url", "");
                        item.caption = o.optString("caption", "");
                        item.createdAt = o.optLong("created_at", 0L);
                        item.expiresAt = o.optLong("expires_at", 0L);
                        item.viewsCount = o.optInt("views_count", 0);
                        item.viewed = o.optBoolean("viewed", false);
                        item.viewers = parseViewersArray(o.optJSONArray("viewers_list"));
                        if (!item.id.isEmpty() && !item.mediaUrl.isEmpty()) {
                            list.add(item);
                        }
                    }
                }
                postFeed(cb, list, null);
            } catch (Throwable t) {
                postFeed(cb, null, t.getMessage() != null ? t.getMessage() : "Network error");
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    public static void fetchViewersAsync(final String storyId, final ViewersCallback cb) {
        if (TextUtils.isEmpty(storyId)) {
            postViewers(cb, new ArrayList<>(), null);
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                String urlStr = API_URL + "?action=viewers&story_id=" + URLEncoder.encode(storyId, "UTF-8");
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("X-Detor-Key", API_KEY);
                conn.setRequestProperty("User-Agent", "DetorGram/" + DetorConfig.VERSION_NAME);

                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                String body = readStream(is);
                if (code != 200) {
                    postViewers(cb, null, "Server error (" + code + ")");
                    return;
                }
                JSONObject root = new JSONObject(body);
                if (!root.optBoolean("ok", false)) {
                    postViewers(cb, null, root.optString("error", "Could not load viewers"));
                    return;
                }
                List<ViewerEntry> viewers = parseViewersArray(root.optJSONArray("viewers"));
                synchronized (cacheLock) {
                    for (StoryItem s : cachedStories) {
                        if (storyId.equals(s.id)) {
                            s.viewers = viewers;
                            s.viewsCount = viewers.size();
                            break;
                        }
                    }
                }
                postViewers(cb, viewers, null);
            } catch (Throwable t) {
                postViewers(cb, null, t.getMessage() != null ? t.getMessage() : "Network error");
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static List<ViewerEntry> parseViewersArray(JSONArray arr) {
        List<ViewerEntry> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject vo = arr.optJSONObject(i);
            if (vo == null) continue;
            ViewerEntry ve = new ViewerEntry();
            ve.userId = parseLongSafe(vo.optString("user_id", "0"));
            ve.name = vo.optString("name", "Detor User");
            ve.username = vo.optString("username", "");
            ve.viewedAt = vo.optLong("viewed_at", 0L);
            out.add(ve);
        }
        return out;
    }

    public static void uploadStoryAsync(final int account, final File file, final boolean isVideo, final String caption, final UploadCallback cb) {
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                if (file == null || !file.exists()) {
                    postUpload(cb, false, "File not found");
                    return;
                }

                byte[] mediaBytes;
                String uploadName;
                String mimeType;

                if (isVideo) {
                    if (file.length() > MAX_VIDEO_BYTES) {
                        postUpload(cb, false, "Video 14 MB se chhoti honi chahiye");
                        return;
                    }
                    mediaBytes = readFileBytes(file);
                    uploadName = "story.mp4";
                    mimeType = "video/mp4";
                } else {
                    mediaBytes = compressImageIfNeeded(file);
                    if (mediaBytes == null || mediaBytes.length == 0) {
                        postUpload(cb, false, "Image read failed");
                        return;
                    }
                    uploadName = "story.jpg";
                    mimeType = "image/jpeg";
                }

                long uid = UserConfig.getInstance(account).getClientUserId();
                TLRPC.User me = UserConfig.getInstance(account).getCurrentUser();
                String name = me != null ? UserObject.getUserName(me) : ("User " + uid);
                String uname = me != null ? UserObject.getPublicUsername(me) : "";
                if (uname == null) uname = "";

                String boundary = "----DetorBoundary" + System.currentTimeMillis();
                String lineEnd = "\r\n";

                conn = (HttpURLConnection) new URL(API_URL + "?action=upload").openConnection();
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setDoInput(true);
                conn.setUseCaches(false);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(45000);
                conn.setRequestProperty("X-Detor-Key", API_KEY);
                conn.setRequestProperty("User-Agent", "DetorGram/" + DetorConfig.VERSION_NAME);
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

                DataOutputStream dos = new DataOutputStream(conn.getOutputStream());
                writeFormField(dos, boundary, "user_id", String.valueOf(uid));
                writeFormField(dos, boundary, "name", name);
                writeFormField(dos, boundary, "username", uname);
                writeFormField(dos, boundary, "caption", caption != null ? caption.trim() : "");
                writeFormField(dos, boundary, "delete_token", getOrCreateDeleteToken());

                dos.writeBytes("--" + boundary + lineEnd);
                dos.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"" + uploadName + "\"" + lineEnd);
                dos.writeBytes("Content-Type: " + mimeType + lineEnd + lineEnd);
                dos.write(mediaBytes);
                dos.writeBytes(lineEnd);
                dos.writeBytes("--" + boundary + "--" + lineEnd);
                dos.flush();
                dos.close();

                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                String resp = readStream(is);

                JSONObject obj = new JSONObject(resp);
                if (code == 200 && obj.optBoolean("ok", false)) {
                    ensureFeedLoaded(account, true);
                    postUpload(cb, true, "Story live for 24h on DetorGram!");
                } else {
                    postUpload(cb, false, obj.optString("error", "Upload failed (" + code + ")"));
                }
            } catch (Throwable t) {
                postUpload(cb, false, t.getMessage() != null ? t.getMessage() : "Upload error");
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    public static void markViewedAsync(final String storyId, final long viewerId, final String viewerName, final String viewerUsername) {
        if (TextUtils.isEmpty(storyId) || viewerId <= 0) return;
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                String urlStr = API_URL + "?action=view&story_id=" + URLEncoder.encode(storyId, "UTF-8")
                        + "&viewer_id=" + viewerId
                        + "&viewer_name=" + URLEncoder.encode(viewerName != null ? viewerName : "", "UTF-8")
                        + "&viewer_username=" + URLEncoder.encode(viewerUsername != null ? viewerUsername : "", "UTF-8");
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestProperty("X-Detor-Key", API_KEY);
                conn.getResponseCode();
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    public static void deleteStoryAsync(final int account, final String storyId, final long userId, final DeleteCallback cb) {
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                String urlStr = API_URL + "?action=delete&story_id=" + URLEncoder.encode(storyId, "UTF-8")
                        + "&user_id=" + userId
                        + "&delete_token=" + URLEncoder.encode(getOrCreateDeleteToken(), "UTF-8");
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("X-Detor-Key", API_KEY);
                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                String resp = readStream(is);
                JSONObject obj = new JSONObject(resp);
                if (code == 200 && obj.optBoolean("ok", false)) {
                    ensureFeedLoaded(account, true);
                    postDelete(cb, true, "Story deleted");
                } else {
                    postDelete(cb, false, obj.optString("error", "Delete failed"));
                }
            } catch (Throwable t) {
                postDelete(cb, false, "Network error");
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    public static void loadBitmapAsync(final String urlStr, final BitmapCallback cb) {
        if (TextUtils.isEmpty(urlStr)) {
            if (cb != null) cb.onLoaded(null);
            return;
        }
        Bitmap cached = bitmapCache.get(urlStr);
        if (cached != null && !cached.isRecycled()) {
            if (cb != null) cb.onLoaded(cached);
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            Bitmap bmp = null;
            try {
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "DetorGram/" + DetorConfig.VERSION_NAME);
                if (conn.getResponseCode() == 200) {
                    InputStream is = conn.getInputStream();
                    byte[] data = readInputBytes(is);
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, opts);
                    int sample = 1;
                    while (opts.outWidth / sample > 1280 || opts.outHeight / sample > 1280) {
                        sample *= 2;
                    }
                    opts.inJustDecodeBounds = false;
                    opts.inSampleSize = sample;
                    bmp = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
                    if (bmp != null) {
                        bitmapCache.put(urlStr, bmp);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
            final Bitmap finalBmp = bmp;
            AndroidUtilities.runOnUIThread(() -> {
                if (cb != null) cb.onLoaded(finalBmp);
            });
        });
    }

    public static String formatTimeAgo(long createdSec) {
        long diff = Math.max(0L, (System.currentTimeMillis() / 1000L) - createdSec);
        if (diff < 60) return "Just now";
        if (diff < 3600) return (diff / 60) + "m ago";
        return (diff / 3600) + "h ago";
    }

    public static String formatSeenTime(long viewedSec) {
        if (viewedSec <= 0) return "";
        long diff = Math.max(0L, (System.currentTimeMillis() / 1000L) - viewedSec);
        if (diff < 60) return "Just now";
        if (diff < 3600) return (diff / 60) + "m ago";
        try {
            return new SimpleDateFormat("h:mm a", Locale.US).format(new Date(viewedSec * 1000L));
        } catch (Throwable e) {
            return (diff / 3600) + "h ago";
        }
    }

    private static byte[] compressImageIfNeeded(File file) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        int sample = 1;
        while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 1440) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        if (bmp == null) {
            return readFileBytes(file);
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 84, baos);
        bmp.recycle();
        return baos.toByteArray();
    }

    private static void writeFormField(DataOutputStream dos, String boundary, String name, String value) throws Exception {
        dos.writeBytes("--" + boundary + "\r\n");
        dos.writeBytes("Content-Disposition: form-data; name=\"" + name + "\"\r\n");
        dos.writeBytes("Content-Type: text/plain; charset=UTF-8\r\n\r\n");
        dos.write(value.getBytes("UTF-8"));
        dos.writeBytes("\r\n");
    }

    private static byte[] readFileBytes(File file) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = fis.read(buf)) > 0) baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    private static byte[] readInputBytes(InputStream is) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) > 0) baos.write(buf, 0, n);
        is.close();
        return baos.toByteArray();
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "{}";
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        return sb.toString();
    }

    private static long parseLongSafe(String s) {
        try { return Long.parseLong(s.trim()); } catch (Throwable e) { return 0L; }
    }

    private static void postFeed(FeedCallback cb, List<StoryItem> list, String err) {
        AndroidUtilities.runOnUIThread(() -> {
            if (cb != null) cb.onResult(list, err);
        });
    }

    private static void postViewers(ViewersCallback cb, List<ViewerEntry> list, String err) {
        AndroidUtilities.runOnUIThread(() -> {
            if (cb != null) cb.onResult(list, err);
        });
    }

    private static void postUpload(UploadCallback cb, boolean ok, String msg) {
        AndroidUtilities.runOnUIThread(() -> {
            if (cb != null) cb.onResult(ok, msg);
        });
    }

    private static void postDelete(DeleteCallback cb, boolean ok, String msg) {
        AndroidUtilities.runOnUIThread(() -> {
            if (cb != null) cb.onResult(ok, msg);
        });
    }
}
