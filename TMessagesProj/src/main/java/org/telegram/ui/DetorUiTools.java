package org.telegram.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.os.Environment;
import android.provider.MediaStore;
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
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class DetorUiTools {

    public static final int OPTION_DETOR_EDIT_HISTORY = 9991;
    public static final int OPTION_DETOR_FREE_TRANSLATE = 9992;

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
            final int idx = i;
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

    // ==================== 4. GALLERY VIDEO -> ROUND VIDEO NOTE (CIRCLE) ====================
    public static void showVideoToCirclePicker(final ChatActivity chat) {
        if (chat == null || chat.getParentActivity() == null) return;
        final Context ctx = chat.getParentActivity();
        final List<String> names = new ArrayList<>();
        final List<String> paths = new ArrayList<>();

        Cursor cur = null;
        try {
            String[] proj = {MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DATA, MediaStore.Video.Media.DURATION};
            cur = ctx.getContentResolver().query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    proj, null, null, MediaStore.Video.Media.DATE_MODIFIED + " DESC"
            );
            while (cur != null && cur.moveToNext() && paths.size() < 25) {
                String p = cur.getString(1);
                if (TextUtils.isEmpty(p) || !new File(p).exists()) continue;
                String n = cur.getString(0);
                long dur = cur.getLong(2) / 1000L;
                names.add((TextUtils.isEmpty(n) ? new File(p).getName() : n) + " (" + dur + "s)");
                paths.add(p);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) try { cur.close(); } catch (Throwable ignored) {}
        }

        if (paths.isEmpty()) {
            toast(ctx, "No gallery videos found (allow Media permission)");
            return;
        }

        new AlertDialog.Builder(ctx)
                .setTitle("Send Video as Round Circle")
                .setItems(names.toArray(new String[0]), (d, which) -> sendVideoAsCircle(chat, paths.get(which)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void sendVideoAsCircle(ChatActivity chat, String videoPath) {
        Context ctx = chat.getParentActivity();
        int acc = chat.getCurrentAccount();
        long did = chat.getDialogId();
        Utilities.globalQueue.postRunnable(() -> {
            try {
                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                mmr.setDataSource(videoPath);
                int w = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), 480);
                int h = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT), 480);
                long durMs = parseLong(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION), 5000L);
                int rot = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION), 0);
                mmr.release();

                VideoEditedInfo info = new VideoEditedInfo();
                setFieldSafe(info, "originalPath", videoPath);
                setFieldSafe(info, "originalWidth", w);
                setFieldSafe(info, "originalHeight", h);
                setFieldSafe(info, "resultWidth", 384);
                setFieldSafe(info, "resultHeight", 384);
                setFieldSafe(info, "rotationValue", rot);
                setFieldSafe(info, "roundVideo", true);
                setFieldSafe(info, "startTime", 0L);
                setFieldSafe(info, "endTime", Math.min(durMs, 59_000L) * 1000L);
                setFieldSafe(info, "estimatedDuration", Math.min(durMs, 59_000L));
                setFieldSafe(info, "bitrate", 1000000);
                setFieldSafe(info, "framerate", 30);

                AccountInstance ai = AccountInstance.getInstance(acc);
                boolean sent = false;
                for (Method m : SendMessagesHelper.class.getDeclaredMethods()) {
                    if (!m.getName().equals("prepareSendingVideo")) continue;
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length >= 6 && p[0] == AccountInstance.class && p[1] == String.class) {
                        m.setAccessible(true);
                        Object[] args = new Object[p.length];
                        args[0] = ai;
                        args[1] = videoPath;
                        boolean veiSet = false;
                        for (int i = 2; i < p.length; i++) {
                            if (p[i] == VideoEditedInfo.class && !veiSet) {
                                args[i] = info;
                                veiSet = true;
                            } else if (p[i] == long.class && i <= 5) {
                                args[i] = did;
                            } else if (p[i] == long.class) {
                                args[i] = 0L;
                            } else if (p[i] == boolean.class) {
                                args[i] = (i == p.length - 4);
                            } else if (p[i] == int.class) {
                                args[i] = 0;
                            } else {
                                args[i] = null;
                            }
                        }
                        if (veiSet) {
                            m.invoke(null, args);
                            sent = true;
                            break;
                        }
                    }
                }
                final boolean ok = sent;
                AndroidUtilities.runOnUIThread(() -> toast(ctx, ok ? "Converting & sending Round Video Note..." : "Could not send video note"));
            } catch (Throwable t) {
                AndroidUtilities.runOnUIThread(() -> toast(ctx, "Video conversion failed"));
            }
        });
    }

    // ==================== 5. SOUNDBOARD AUDIO PICKER ====================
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

        if (paths.isEmpty()) {
            // Manual path fallback if scoped storage restricts query
            EditText et = new EditText(ctx);
            et.setHint("/sdcard/Download/meme.mp3");
            et.setText(DetorConfig.getSoundboardPath(slot));
            new AlertDialog.Builder(ctx)
                    .setTitle("Assign Audio Path to Pad " + (slot + 1))
                    .setView(et)
                    .setPositiveButton("Save", (d, w) -> {
                        String p = et.getText().toString().trim();
                        if (!p.isEmpty() && new File(p).exists()) {
                            DetorConfig.setSoundboardPath(slot, p);
                            DetorConfig.setSoundboardName(slot, shortName(new File(p).getName()));
                            toast(ctx, "Pad " + (slot + 1) + " assigned!");
                            if (onDone != null) onDone.run();
                        } else {
                            toast(ctx, "File not found");
                        }
                    })
                    .setNeutralButton("Clear Pad", (d, w) -> {
                        DetorConfig.setSoundboardPath(slot, "");
                        DetorConfig.setSoundboardName(slot, "Pad " + (slot + 1));
                        if (onDone != null) onDone.run();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        names.add(0, "[Clear This Pad]");
        new AlertDialog.Builder(ctx)
                .setTitle("Assign Audio to Pad " + (slot + 1))
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    if (which == 0) {
                        DetorConfig.setSoundboardPath(slot, "");
                        DetorConfig.setSoundboardName(slot, "Pad " + (slot + 1));
                    } else {
                        String p = paths.get(which - 1);
                        DetorConfig.setSoundboardPath(slot, p);
                        DetorConfig.setSoundboardName(slot, shortName(names.get(which)));
                        toast(ctx, "Assigned to Pad " + (slot + 1));
                    }
                    if (onDone != null) onDone.run();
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

    // ==================== 7. GITHUB UPDATE CHECKER ====================
    public static void checkGitHubUpdates(final Context ctx) {
        toast(ctx, "Checking GitHub for updates...");
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL("https://api.github.com/repos/deadman05/DetorGram/releases/latest").openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "DetorGram/" + DetorConfig.VERSION_NAME);
                int code = conn.getResponseCode();
                if (code == 404) {
                    AndroidUtilities.runOnUIThread(() -> new AlertDialog.Builder(ctx)
                            .setTitle("DetorGram v" + DetorConfig.VERSION_NAME)
                            .setMessage("Aap latest DetorGram v" + DetorConfig.VERSION_NAME + " chala rahe hain. GitHub Releases par abhi koi naya release published nahi hai.")
                            .setPositiveButton("Open Repo", (d, w) -> Browser.openUrl(ctx, "https://github.com/deadman05/DetorGram"))
                            .setNegativeButton("OK", null)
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
                String notes = obj.optString("body", "New DetorGram release available.");
                String url = obj.optString("html_url", "https://github.com/deadman05/DetorGram/releases");

                AndroidUtilities.runOnUIThread(() -> new AlertDialog.Builder(ctx)
                        .setTitle("Latest Release: " + tag)
                        .setMessage("Current: v" + DetorConfig.VERSION_NAME + "\n\n" + notes)
                        .setPositiveButton("Download", (d, w) -> Browser.openUrl(ctx, url))
                        .setNegativeButton("Close", null)
                        .show());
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
