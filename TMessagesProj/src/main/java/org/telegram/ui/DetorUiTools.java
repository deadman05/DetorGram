package org.telegram.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DetorConfig;
import org.telegram.messenger.DetorToolsEngine;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DetorUiTools {

    public static final int OPTION_DETOR_EDIT_HISTORY = 9991;
    public static final int OPTION_DETOR_FREE_TRANSLATE = 9992;

    public static final int REQ_PICK_VIDEO_CIRCLE = 9441;
    public static final int REQ_PICK_STORY_MEDIA = 9442;
    public static final int REQ_PICK_SOUNDBOARD_AUDIO = 9443;

    // Pending ActivityResult targets
    private static WeakReference<ChatActivity> pendingCircleChatRef = new WeakReference<>(null);
    private static int pendingStoryAccount = 0;
    private static Runnable pendingStoryOnPosted = null;
    private static int pendingSbSlot = -1;
    private static Runnable pendingSbOnDone = null;

    // ==================== NATIVE ACTIVITY RESULT ROUTER ====================
    public static boolean handleActivityResult(final Activity activity, int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_PICK_VIDEO_CIRCLE
                && requestCode != REQ_PICK_STORY_MEDIA
                && requestCode != REQ_PICK_SOUNDBOARD_AUDIO) {
            return false;
        }
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return true;
        }
        final Uri uri = data.getData();

        if (requestCode == REQ_PICK_VIDEO_CIRCLE) {
            final ChatActivity chat = pendingCircleChatRef.get();
            pendingCircleChatRef = new WeakReference<>(null);
            if (chat == null) return true;
            toast(activity, "Preparing round video note...");
            Utilities.globalQueue.postRunnable(() -> {
                File local = copyUriToCacheFile(activity, uri, "detor_circle_", ".mp4");
                if (local == null || !local.exists() || local.length() == 0) {
                    AndroidUtilities.runOnUIThread(() -> toast(activity, "Could not read selected video"));
                    return;
                }
                sendVideoAsCircleInternal(chat, local.getAbsolutePath());
            });
            return true;
        }

        if (requestCode == REQ_PICK_STORY_MEDIA) {
            final int acc = pendingStoryAccount;
            final Runnable onPosted = pendingStoryOnPosted;
            pendingStoryOnPosted = null;
            toast(activity, "Loading selected media...");
            Utilities.globalQueue.postRunnable(() -> {
                String mime = null;
                try { mime = activity.getContentResolver().getType(uri); } catch (Throwable ignored) {}
                String dispName = queryDisplayName(activity, uri);
                boolean isVideo = (mime != null && mime.startsWith("video/"))
                        || (dispName != null && (dispName.toLowerCase(Locale.US).endsWith(".mp4")
                        || dispName.toLowerCase(Locale.US).endsWith(".mov")
                        || dispName.toLowerCase(Locale.US).endsWith(".mkv")
                        || dispName.toLowerCase(Locale.US).endsWith(".webm")));
                String ext = isVideo ? ".mp4" : ".jpg";
                File local = copyUriToCacheFile(activity, uri, "detor_story_", ext);
                if (local == null || !local.exists() || local.length() == 0) {
                    AndroidUtilities.runOnUIThread(() -> toast(activity, "Could not load selected media"));
                    return;
                }
                final boolean finalIsVideo = isVideo;
                AndroidUtilities.runOnUIThread(() ->
                        DetorStoriesSheet.showPreviewAndPostDialog(activity, acc, local, finalIsVideo, onPosted)
                );
            });
            return true;
        }

        if (requestCode == REQ_PICK_SOUNDBOARD_AUDIO) {
            final int slot = pendingSbSlot;
            final Runnable onDone = pendingSbOnDone;
            pendingSbSlot = -1;
            pendingSbOnDone = null;
            if (slot < 0) return true;
            Utilities.globalQueue.postRunnable(() -> {
                String disp = queryDisplayName(activity, uri);
                String ext = ".mp3";
                if (!TextUtils.isEmpty(disp) && disp.contains(".")) {
                    ext = disp.substring(disp.lastIndexOf('.'));
                }
                File dir = new File(activity.getFilesDir(), "detor_soundboard");
                if (!dir.exists()) dir.mkdirs();
                File dest = new File(dir, "pad_" + slot + ext);
                boolean ok = copyUriToFile(activity, uri, dest);
                AndroidUtilities.runOnUIThread(() -> {
                    if (ok) {
                        DetorConfig.setSoundboardPath(slot, dest.getAbsolutePath());
                        DetorConfig.setSoundboardName(slot, shortName(TextUtils.isEmpty(disp) ? ("Pad " + (slot + 1)) : disp));
                        toast(activity, "Assigned to Pad " + (slot + 1));
                        if (onDone != null) onDone.run();
                    } else {
                        toast(activity, "Failed to import audio clip");
                    }
                });
            });
            return true;
        }

        return true;
    }

    public static void launchStoryGalleryPicker(Context ctx, int account, Runnable onPosted) {
        if (!(ctx instanceof Activity)) {
            toast(ctx, "Cannot open gallery right now");
            return;
        }
        pendingStoryAccount = account;
        pendingStoryOnPosted = onPosted;
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
            ((Activity) ctx).startActivityForResult(Intent.createChooser(intent, "Select Photo or Video for Story"), REQ_PICK_STORY_MEDIA);
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                fallback.setType("image/* video/*");
                ((Activity) ctx).startActivityForResult(fallback, REQ_PICK_STORY_MEDIA);
            } catch (Throwable t2) {
                toast(ctx, "Gallery app not available");
            }
        }
    }

    public static void launchSoundboardAudioPicker(Context ctx, int slot, Runnable onDone) {
        if (!(ctx instanceof Activity)) return;
        pendingSbSlot = slot;
        pendingSbOnDone = onDone;
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("audio/*");
            ((Activity) ctx).startActivityForResult(Intent.createChooser(intent, "Pick Audio Clip for Pad " + (slot + 1)), REQ_PICK_SOUNDBOARD_AUDIO);
        } catch (Throwable t) {
            toast(ctx, "No audio picker found");
        }
    }

    private static File copyUriToCacheFile(Context ctx, Uri uri, String prefix, String ext) {
        File cacheDir = new File(ctx.getCacheDir(), "detor_media");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        // Clean old temp files older than 1 hour
        try {
            long cutoff = System.currentTimeMillis() - 3600_000L;
            File[] existing = cacheDir.listFiles();
            if (existing != null) {
                for (File f : existing) {
                    if (f.lastModified() < cutoff) f.delete();
                }
            }
        } catch (Throwable ignored) {}
        File out = new File(cacheDir, prefix + System.currentTimeMillis() + ext);
        return copyUriToFile(ctx, uri, out) ? out : null;
    }

    private static boolean copyUriToFile(Context ctx, Uri uri, File dest) {
        InputStream is = null;
        FileOutputStream fos = null;
        try {
            is = ctx.getContentResolver().openInputStream(uri);
            if (is == null) return false;
            fos = new FileOutputStream(dest);
            byte[] buf = new byte[32768];
            int n;
            while ((n = is.read(buf)) > 0) {
                fos.write(buf, 0, n);
            }
            fos.flush();
            return dest.exists() && dest.length() > 0;
        } catch (Throwable t) {
            return false;
        } finally {
            try { if (is != null) is.close(); } catch (Throwable ignored) {}
            try { if (fos != null) fos.close(); } catch (Throwable ignored) {}
        }
    }

    private static String queryDisplayName(Context ctx, Uri uri) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
        return null;
    }

    // ==================== NATIVE VECTOR ICON BADGE HELPER ====================
    public static ImageView makeVectorBadge(Context ctx, int drawableRes, int cTop, int cBottom, int sizeDp, int padDp) {
        ImageView iv = new ImageView(ctx);
        iv.setImageResource(drawableRes);
        iv.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int p = AndroidUtilities.dp(padDp);
        iv.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{cTop, cBottom});
        bg.setCornerRadius(AndroidUtilities.dp(sizeDp / 3f));
        bg.setStroke(AndroidUtilities.dp(1), 0x33FFFFFF);
        iv.setBackground(bg);
        return iv;
    }

    public static void dismissChatPopupSafe(ChatActivity chat) {
        if (chat == null) return;
        try {
            Field f = ChatActivity.class.getDeclaredField("scrimPopupWindow");
            f.setAccessible(true);
            Object pop = f.get(chat);
            if (pop != null) {
                Method dismiss = pop.getClass().getMethod("dismiss");
                dismiss.invoke(pop);
            }
        } catch (Throwable ignored) {}
    }

    // ==================== 1. EDIT HISTORY TIMELINE DIALOG ====================
    public static void showEditHistoryDialog(ChatActivity chat, int account, long dialogId, MessageObject msg) {
        if (chat == null || msg == null) return;
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        dismissChatPopupSafe(chat);

        List<String> versions = DetorToolsEngine.getEditHistoryFormatted(account, dialogId, msg.getId());
        String body;
        if (versions.isEmpty()) {
            body = "Is message ka koi purana local edit save nahi mila.\n\n(Note: Edit History sirf un messages ka original text save karti hai jo edit hone se pehle aapne chat me dekhe hon.)";
        } else {
            body = TextUtils.join("\n\n──────────────\n\n", versions);
        }

        new AlertDialog.Builder(ctx)
                .setTitle("Local Edit History")
                .setMessage(body)
                .setPositiveButton("Close", null)
                .setNeutralButton("Copy All", (d, w) -> {
                    copyText(ctx, body);
                    toast(ctx, "Edit history copied");
                })
                .show();
    }

    // ==================== 2. FREE MESSAGE TRANSLATOR SHEET ====================
    private static final String[][] LANGS = {
            {"hi", "Hindi"},
            {"en", "English"},
            {"ur", "Urdu"},
            {"bn", "Bengali"},
            {"mr", "Marathi"},
            {"ta", "Tamil"},
            {"ar", "Arabic"},
            {"ru", "Russian"},
            {"es", "Spanish"}
    };

    public static void showFreeTranslateDialog(ChatActivity chat, MessageObject msg) {
        if (chat == null || msg == null) return;
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        dismissChatPopupSafe(chat);

        CharSequence raw = !TextUtils.isEmpty(msg.messageText) ? msg.messageText : msg.caption;
        if (TextUtils.isEmpty(raw)) {
            toast(ctx, "No text to translate");
            return;
        }
        showFreeTranslateTextSheet(ctx, raw.toString());
    }

    public static void showFreeTranslateTextSheet(final Context ctx, final String sourceText) {
        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(24));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(ctx);
        title.setText("DetorGram Free Translator");
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        root.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText("No Premium required • Instant translation");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        sub.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        sub.setPadding(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(12));
        root.addView(sub);

        final TextView resultBox = new TextView(ctx);
        resultBox.setText("Translating...");
        resultBox.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        resultBox.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        resultBox.setTextIsSelectable(true);
        resultBox.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable rbg = new GradientDrawable();
        rbg.setCornerRadius(AndroidUtilities.dp(14));
        rbg.setColor(Theme.isCurrentThemeDark() ? 0x1EFFFFFF : 0x0C000000);
        resultBox.setBackground(rbg);

        HorizontalScrollView langScroll = new HorizontalScrollView(ctx);
        langScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout langRow = new LinearLayout(ctx);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        langRow.setPadding(0, 0, 0, AndroidUtilities.dp(12));

        final TextView[] chipRefs = new TextView[LANGS.length];
        final Runnable[] doTranslateRef = new Runnable[1];

        for (int i = 0; i < LANGS.length; i++) {
            final String code = LANGS[i][0];
            TextView chip = new TextView(ctx);
            chip.setText(LANGS[i][1]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            chip.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(7), AndroidUtilities.dp(12), AndroidUtilities.dp(7));
            ScaleStateListAnimator.apply(chip);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = AndroidUtilities.dp(8);
            chip.setLayoutParams(lp);
            chipRefs[i] = chip;
            chip.setOnClickListener(v -> {
                DetorConfig.setTranslateTargetLang(code);
                styleLangChips(chipRefs);
                doTranslateRef[0].run();
            });
            langRow.addView(chip);
        }
        styleLangChips(chipRefs);
        langScroll.addView(langRow);
        root.addView(langScroll);
        root.addView(resultBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        TextView copyBtn = new TextView(ctx);
        copyBtn.setText("Copy Translation");
        copyBtn.setTextColor(Color.WHITE);
        copyBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        copyBtn.setTypeface(Typeface.DEFAULT_BOLD);
        copyBtn.setGravity(Gravity.CENTER);
        copyBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(11), AndroidUtilities.dp(16), AndroidUtilities.dp(11));
        GradientDrawable cbg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF2FB8FF, 0xFF6C3BFF});
        cbg.setCornerRadius(AndroidUtilities.dp(14));
        copyBtn.setBackground(cbg);
        ScaleStateListAnimator.apply(copyBtn);
        copyBtn.setOnClickListener(v -> {
            copyText(ctx, resultBox.getText().toString());
            toast(ctx, "Translation copied");
        });
        root.addView(copyBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        doTranslateRef[0] = () -> {
            resultBox.setText("Translating...");
            DetorToolsEngine.translateFreeAsync(sourceText, DetorConfig.getTranslateTargetLang(), (res, det, err) -> {
                if (err != null) {
                    resultBox.setText("Error: " + err);
                } else {
                    resultBox.setText(res);
                }
            });
        };

        BottomSheet.Builder b = new BottomSheet.Builder(ctx);
        b.setCustomView(scroll);
        b.create().show();
        doTranslateRef[0].run();
    }

    private static void styleLangChips(TextView[] chips) {
        String cur = DetorConfig.getTranslateTargetLang();
        for (int i = 0; i < chips.length; i++) {
            boolean sel = LANGS[i][0].equals(cur);
            chips[i].setTextColor(sel ? Color.WHITE : Theme.getColor(Theme.key_dialogTextBlack));
            chips[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(AndroidUtilities.dp(12));
            bg.setColor(sel ? 0xFF6C3BFF : (Theme.isCurrentThemeDark() ? 0x1EFFFFFF : 0x12000000));
            chips[i].setBackground(bg);
        }
    }

    // ==================== 3. JUMP TO FIRST MESSAGE ====================
    public static void jumpToFirstMessage(ChatActivity chat) {
        if (chat == null) return;
        Context ctx = chat.getParentActivity();
        try {
            for (Method m : ChatActivity.class.getDeclaredMethods()) {
                if (!m.getName().equals("scrollToMessageId")) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 6 && p[0] == int.class && p[1] == int.class && p[2] == boolean.class) {
                    m.setAccessible(true);
                    m.invoke(chat, 1, 0, true, 0, true, 0);
                    toast(ctx, "Jumping to first message...");
                    return;
                }
            }
            toast(ctx, "Scroll method unavailable in this chat");
        } catch (Throwable t) {
            toast(ctx, "Unable to jump in this chat");
        }
    }

    // ==================== 4. REAL SYSTEM VIDEO GALLERY -> ROUND VIDEO CIRCLE ====================
    public static void showVideoToCirclePicker(final ChatActivity chat) {
        if (chat == null || chat.getParentActivity() == null) return;
        Activity act = chat.getParentActivity();
        pendingCircleChatRef = new WeakReference<>(chat);
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("video/*");
            act.startActivityForResult(Intent.createChooser(intent, "Select Video for Round Circle"), REQ_PICK_VIDEO_CIRCLE);
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent(Intent.ACTION_PICK, MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
                fallback.setType("video/*");
                act.startActivityForResult(fallback, REQ_PICK_VIDEO_CIRCLE);
            } catch (Throwable t2) {
                toast(act, "Gallery app not available");
            }
        }
    }

    private static void sendVideoAsCircleInternal(final ChatActivity chat, final String videoPath) {
        final Context ctx = chat.getParentActivity();
        final int acc = chat.getCurrentAccount();
        final long did = chat.getDialogId();
        try {
            MediaMetadataRetriever mmr = new MediaMetadataRetriever();
            mmr.setDataSource(videoPath);
            int w = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), 480);
            int h = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT), 480);
            long durMs = parseLong(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION), 5000L);
            if (durMs <= 0) durMs = 5000L;
            int rot = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION), 0);
            mmr.release();

            long targetMs = Math.min(durMs, 59_000L);
            final VideoEditedInfo info = new VideoEditedInfo();
            setFieldSafe(info, "originalPath", videoPath);
            setFieldSafe(info, "originalWidth", w);
            setFieldSafe(info, "originalHeight", h);
            setFieldSafe(info, "resultWidth", 384);
            setFieldSafe(info, "resultHeight", 384);
            setFieldSafe(info, "rotationValue", rot);
            setFieldSafe(info, "roundVideo", true);
            setFieldSafe(info, "startTime", durMs > 59_000L ? 0L : -1L);
            setFieldSafe(info, "endTime", durMs > 59_000L ? 59_000_000L : -1L);
            setFieldSafe(info, "estimatedDuration", targetMs);
            setFieldSafe(info, "originalDuration", durMs * 1000L);
            setFieldSafe(info, "estimatedSize", Math.max(64 * 1024L, new File(videoPath).length()));
            setFieldSafe(info, "bitrate", 1000000);
            setFieldSafe(info, "framerate", 30);
            setFieldSafe(info, "muted", false);
            setFieldSafe(info, "account", acc);

            AndroidUtilities.runOnUIThread(() -> {
                try {
                    SendMessagesHelper.prepareSendingVideo(
                            AccountInstance.getInstance(acc),
                            videoPath,
                            info,
                            (String) null,
                            (TLRPC.Photo) null,
                            did,
                            (MessageObject) null,
                            (MessageObject) null,
                            (TL_stories.StoryItem) null,
                            (ChatActivity.ReplyQuote) null,
                            (ArrayList<TLRPC.MessageEntity>) null,
                            0,
                            (MessageObject) null,
                            true,
                            0,
                            0,
                            false,
                            false,
                            (CharSequence) null,
                            (SendMessagesHelper.SendMessageChatArguments) null,
                            0L,
                            0L
                    );
                    toast(ctx, "Converting & sending Round Video Note...");
                } catch (Throwable t) {
                    toast(ctx, "Send failed: " + t.getMessage());
                }
            });
        } catch (Throwable t) {
            AndroidUtilities.runOnUIThread(() -> toast(ctx, "Video read failed: " + t.getMessage()));
        }
    }

    // ==================== 5. SOUNDBOARD AUDIO PICKER (SYSTEM BROWSE + QUICK LIST) ====================
    public static void showSoundboardAssignPicker(final Context ctx, final int slot, final Runnable onDone) {
        final List<String> names = new ArrayList<>();
        final List<String> paths = new ArrayList<>();
        Cursor cur = null;
        try {
            String[] proj = {MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DATA};
            cur = ctx.getContentResolver().query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    proj, null, null, MediaStore.Audio.Media.DATE_MODIFIED + " DESC"
            );
            while (cur != null && cur.moveToNext() && paths.size() < 40) {
                String p = cur.getString(1);
                if (TextUtils.isEmpty(p) || !new File(p).exists()) continue;
                String n = cur.getString(0);
                names.add(TextUtils.isEmpty(n) ? new File(p).getName() : n);
                paths.add(p);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) try { cur.close(); } catch (Throwable ignored) {}
        }

        names.add(0, "Browse All Phone Audio (System Picker)");
        names.add(1, "[Clear This Pad]");
        new AlertDialog.Builder(ctx)
                .setTitle("Assign Audio to Pad " + (slot + 1))
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    if (which == 0) {
                        launchSoundboardAudioPicker(ctx, slot, onDone);
                    } else if (which == 1) {
                        DetorConfig.setSoundboardPath(slot, "");
                        DetorConfig.setSoundboardName(slot, "Pad " + (slot + 1));
                        if (onDone != null) onDone.run();
                    } else {
                        String p = paths.get(which - 2);
                        DetorConfig.setSoundboardPath(slot, p);
                        DetorConfig.setSoundboardName(slot, shortName(names.get(which)));
                        toast(ctx, "Assigned to Pad " + (slot + 1));
                        if (onDone != null) onDone.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String shortName(String n) {
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        return n.length() > 14 ? n.substring(0, 14) : n;
    }

    // ==================== 6. JSON BACKUP & RESTORE ====================
    public static void exportSettingsBackup(Context ctx) {
        try {
            String json = DetorConfig.exportAllToJson();
            copyText(ctx, json);
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "DetorGram_Backup.json");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(json.getBytes("UTF-8"));
            }
            toast(ctx, "Saved to Download/DetorGram_Backup.json (+ Copied)");
        } catch (Throwable t) {
            toast(ctx, "Backup copied to clipboard");
        }
    }

    public static void importSettingsBackup(final Context ctx, final Runnable onRestored) {
        File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DetorGram_Backup.json");
        if (f.exists()) {
            new AlertDialog.Builder(ctx)
                    .setTitle("Restore DetorGram Settings")
                    .setMessage("Found Download/DetorGram_Backup.json. Restore from file or paste JSON?")
                    .setPositiveButton("Restore File", (d, w) -> {
                        try {
                            byte[] data = new byte[(int) f.length()];
                            try (FileInputStream fis = new FileInputStream(f)) { fis.read(data); }
                            int n = DetorConfig.importAllFromJson(new String(data, "UTF-8"));
                            toast(ctx, "Restored " + n + " settings!");
                            if (onRestored != null) onRestored.run();
                        } catch (Throwable t) {
                            toast(ctx, "Failed to read backup file");
                        }
                    })
                    .setNeutralButton("Paste JSON", (d, w) -> showPasteRestoreDialog(ctx, onRestored))
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            showPasteRestoreDialog(ctx, onRestored);
        }
    }

    private static void showPasteRestoreDialog(Context ctx, Runnable onRestored) {
        EditText et = new EditText(ctx);
        et.setHint("Paste DetorGram backup JSON here...");
        et.setMinLines(4);
        et.setMaxLines(8);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(ctx)
                .setTitle("Paste JSON Backup")
                .setView(et)
                .setPositiveButton("Restore", (d, w) -> {
                    try {
                        int n = DetorConfig.importAllFromJson(et.getText().toString().trim());
                        toast(ctx, "Restored " + n + " settings!");
                        if (onRestored != null) onRestored.run();
                    } catch (Throwable t) {
                        toast(ctx, "Invalid JSON backup");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==================== 7. PRIVATE UPDATE CHECKER (NO REPO LINK EXPOSED) ====================
    public static void checkGitHubUpdates(final Context ctx) {
        toast(ctx, "Checking for updates...");
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL("https://api.github.com/repos/deadman05/DetorGram/releases/latest").openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "DetorGram/" + DetorConfig.VERSION_NAME);
                int code = conn.getResponseCode();
                if (code != 200) {
                    AndroidUtilities.runOnUIThread(() -> new AlertDialog.Builder(ctx)
                            .setTitle("DetorGram v" + DetorConfig.VERSION_NAME)
                            .setMessage("Aap latest DetorGram v" + DetorConfig.VERSION_NAME + " chala rahe hain. Abhi koi naya update available nahi hai.")
                            .setPositiveButton("OK", null)
                            .show());
                    return;
                }
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject obj = new JSONObject(sb.toString());
                String tag = obj.optString("tag_name", DetorConfig.VERSION_NAME);
                String notes = obj.optString("body", "New DetorGram update available.");

                String directApkUrl = null;
                JSONArray assets = obj.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "").toLowerCase(Locale.US);
                        String dl = a.optString("browser_download_url", "");
                        if (name.endsWith(".apk") && !dl.isEmpty()) {
                            directApkUrl = dl;
                            if (name.contains("arm64") || name.contains("afat") || name.contains("universal")) {
                                break;
                            }
                        }
                    }
                }

                final String finalApkUrl = directApkUrl;
                final boolean sameVer = tag.replace("v", "").trim().equalsIgnoreCase(DetorConfig.VERSION_NAME.trim());

                AndroidUtilities.runOnUIThread(() -> {
                    AlertDialog.Builder ab = new AlertDialog.Builder(ctx);
                    if (sameVer) {
                        ab.setTitle("DetorGram v" + DetorConfig.VERSION_NAME)
                                .setMessage("Aap already latest version (" + tag + ") chala rahe hain.")
                                .setPositiveButton("OK", null);
                    } else if (finalApkUrl != null) {
                        ab.setTitle("Update Available: " + tag)
                                .setMessage("Current: v" + DetorConfig.VERSION_NAME + "\n\n" + notes)
                                .setPositiveButton("Download APK", (d, w) -> Browser.openUrl(ctx, finalApkUrl))
                                .setNegativeButton("Later", null);
                    } else {
                        ab.setTitle("Update Available: " + tag)
                                .setMessage("Current: v" + DetorConfig.VERSION_NAME + "\n\n" + notes + "\n\nLatest APK ke liye @DetorLab channel check karein.")
                                .setPositiveButton("Open @DetorLab", (d, w) -> Browser.openUrl(ctx, "https://t.me/+FJWj9qdmM3g1MjRl"))
                                .setNegativeButton("Close", null);
                    }
                    ab.show();
                });
            } catch (Throwable t) {
                AndroidUtilities.runOnUIThread(() -> toast(ctx, "Update check failed: check internet"));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    // ==================== 8. APP ICON SWITCHER (ALL ICONS UNLOCKED) ====================
    public static void showIconSwitcherDialog(final Context ctx) {
        final LauncherIconController.LauncherIcon[] icons = LauncherIconController.LauncherIcon.values();
        String[] labels = new String[icons.length];
        for (int i = 0; i < icons.length; i++) {
            labels[i] = icons[i].name() + (i == 0 ? " (DetorGram Default)" : " (Unlocked)");
        }
        new AlertDialog.Builder(ctx)
                .setTitle("Switch App Icon")
                .setItems(labels, (d, which) -> {
                    try {
                        LauncherIconController.setIcon(icons[which]);
                        toast(ctx, "App icon switched to " + icons[which].name());
                    } catch (Throwable t) {
                        toast(ctx, "Icon switch unavailable on this launcher");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void setFieldSafe(Object target, String name, Object val) {
        try {
            Field f = target.getClass().getField(name);
            f.set(target, val);
        } catch (Throwable ignored) {}
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (Throwable e) { return def; }
    }

    private static long parseLong(String s, long def) {
        try { return Long.parseLong(s); } catch (Throwable e) { return def; }
    }

    private static void copyText(Context ctx, String text) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("DetorGram", text));
    }

    private static void toast(Context ctx, String msg) {
        if (ctx != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
    }
}
