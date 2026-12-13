package org.telegram.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DetorAutoGuard;
import org.telegram.messenger.DetorConfig;
import org.telegram.messenger.DetorFontEngine;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.WeakHashMap;

public class DetorChatHub {

    public static final int HEADER_HUB_ID = 9989;

    // Invisible Hangul Filler + Word Joiner (never trimmed by Telegram server)
    public static final String BLANK_MESSAGE_PAYLOAD = "\u3164";

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<ChatActivity, ActionBarMenuItem> headerItemMap = new WeakHashMap<>();
    private static final WeakHashMap<ChatActivity, ImageView> headerBadgeMap = new WeakHashMap<>();
    private static final WeakHashMap<ChatActivity, LinearLayout> styleBarMap = new WeakHashMap<>();
    private static final WeakHashMap<ChatActivity, TextView> styleBarTextMap = new WeakHashMap<>();
    private static final HashMap<Long, ActiveJob> activeJobs = new HashMap<>();

    private static class ActiveJob {
        volatile boolean cancelled = false;
        int sent = 0;
        int total = 0;
        Runnable nextRunnable;
    }

    // ==================== FIXED TOP HEADER BUTTON ====================
    public static void attachHeaderItem(final ChatActivity chat, ActionBarMenu menu) {
        if (chat == null || menu == null) return;
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;

        ActionBarMenuItem item = menu.addItemWithWidth(HEADER_HUB_ID, 0, AndroidUtilities.dp(40));
        item.setContentDescription("DetorGram Chat Studio");

        ImageView badge = new ImageView(ctx);
        badge.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int p = AndroidUtilities.dp(6);
        badge.setPadding(p, p, p, p);
        badge.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        ScaleStateListAnimator.apply(badge);
        item.addView(badge, LayoutHelper.createFrame(32, 32, Gravity.CENTER));

        headerItemMap.put(chat, item);
        headerBadgeMap.put(chat, badge);

        item.setOnClickListener(v -> {
            long did = chat.getDialogId();
            ActiveJob job = activeJobs.get(did);
            if (job != null && !job.cancelled) {
                job.cancelled = true;
                if (job.nextRunnable != null) mainHandler.removeCallbacks(job.nextRunnable);
                activeJobs.remove(did);
                updateHeaderBadge(chat);
                toast(ctx, "Auto-Sender Stopped (" + job.sent + "/" + job.total + ")");
                return;
            }
            showHubCategories(chat);
        });

        item.setOnLongClickListener(v -> {
            showQuickPerChatGhost(chat);
            return true;
        });

        refreshVisibility(chat);
        updateHeaderBadge(chat);
    }

    // ==================== LIVE ACTIVE STYLE WARNING PILL BAR ====================
    public static void attach(final ChatActivity chat, final ViewGroup parent) {
        if (chat == null || parent == null) return;
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;

        if (!styleBarMap.containsKey(chat)) {
            LinearLayout bar = new LinearLayout(ctx);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(6));
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xE6222B45, 0xE63B256B}
            );
            bg.setCornerRadius(AndroidUtilities.dp(16));
            bg.setStroke(AndroidUtilities.dp(1), 0x554FC3F7);
            bar.setBackground(bg);
            bar.setElevation(AndroidUtilities.dp(6));

            TextView label = new TextView(ctx);
            label.setTextColor(Color.WHITE);
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            bar.addView(label, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

            TextView clearBtn = new TextView(ctx);
            clearBtn.setText("✕ Off");
            clearBtn.setTextColor(0xFFFF8A80);
            clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            clearBtn.setTypeface(Typeface.DEFAULT_BOLD);
            clearBtn.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(3), AndroidUtilities.dp(8), AndroidUtilities.dp(3));
            GradientDrawable cbg = new GradientDrawable();
            cbg.setCornerRadius(AndroidUtilities.dp(10));
            cbg.setColor(0x33FF5252);
            clearBtn.setBackground(cbg);
            clearBtn.setOnClickListener(v -> {
                DetorConfig.clearAllAutoStyles(chat.getDialogId());
                updateHeaderBadge(chat);
                toast(ctx, "All Auto-Styles Cleared");
            });
            bar.addView(clearBtn);

            bar.setOnClickListener(v -> showHubCategories(chat));

            int topOff = AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight() + AndroidUtilities.dp(8);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL
            );
            lp.topMargin = topOff;
            parent.addView(bar, lp);

            styleBarMap.put(chat, bar);
            styleBarTextMap.put(chat, label);
        }
        refreshVisibility(chat);
    }

    public static void detach(ChatActivity chat) {
        if (chat == null) return;
        headerItemMap.remove(chat);
        headerBadgeMap.remove(chat);
        styleBarMap.remove(chat);
        styleBarTextMap.remove(chat);
    }

    public static void refreshVisibility(ChatActivity chat) {
        if (chat == null) return;
        ActionBarMenuItem item = headerItemMap.get(chat);
        if (item != null) {
            item.setVisibility(DetorConfig.isShowChatFab() ? View.VISIBLE : View.GONE);
        }
        updateHeaderBadge(chat);
    }

    private static void updateHeaderBadge(ChatActivity chat) {
        if (chat == null) return;
        long did = chat.getDialogId();
        ActiveJob job = activeJobs.get(did);
        boolean running = (job != null && !job.cancelled);
        boolean styleActive = DetorFontEngine.isAnyAutoStyleActive(did);

        ImageView badge = headerBadgeMap.get(chat);
        if (badge != null) {
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    running ? new int[]{0xFFFF5252, 0xFFC62828}
                            : (styleActive ? new int[]{0xFF00E676, 0xFF00B0FF}
                            : new int[]{0xFF2FB8FF, 0xFF6C3BFF, 0xFFA83BFF})
            );
            bg.setShape(GradientDrawable.OVAL);
            bg.setStroke(AndroidUtilities.dp(1.2f), 0x88FFFFFF);
            badge.setBackground(bg);
            badge.setImageResource(running ? R.drawable.msg_clear : R.drawable.msg_instant);
        }

        LinearLayout bar = styleBarMap.get(chat);
        TextView barText = styleBarTextMap.get(chat);
        if (bar != null && barText != null) {
            if (styleActive && DetorConfig.isShowActiveStyleBar()) {
                List<String> tags = new ArrayList<>();
                int f = DetorConfig.getEffectiveFont(did);
                if (f != 0) tags.add(DetorFontEngine.getFontName(f));
                if (DetorConfig.isAutoBlockquote()) tags.add("Quote");
                if (DetorConfig.isAutoSpoiler()) tags.add("Spoiler");
                if (DetorConfig.isAutoReverse()) tags.add("Reverse");
                if (DetorConfig.isAutoMocking()) tags.add("Mocking");
                if (!TextUtils.isEmpty(DetorConfig.getMsgPrefix()) || !TextUtils.isEmpty(DetorConfig.getMsgSuffix())) tags.add("Affix");
                barText.setText("Active: " + TextUtils.join(" • ", tags));
                bar.setVisibility(View.VISIBLE);
                bar.bringToFront();
            } else {
                bar.setVisibility(View.GONE);
            }
        }
    }

    // ==================== CUSTOM DOUBLE-TAP HANDLER ====================
    public static void handleCustomDoubleTap(ChatActivity chat, MessageObject msg) {
        if (chat == null || msg == null) return;
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        int action = DetorConfig.getDoubleTapAction();
        int acc = chat.getCurrentAccount();

        if (action == 1) {
            try {
                for (Method m : ChatActivity.class.getDeclaredMethods()) {
                    if (m.getName().equals("showFieldPanelForReply")) {
                        Class<?>[] p = m.getParameterTypes();
                        if (p.length == 1 && p[0] == MessageObject.class) {
                            m.setAccessible(true);
                            m.invoke(chat, msg);
                            return;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            toast(ctx, "Swipe left to reply");
        } else if (action == 2) {
            CharSequence txt = !TextUtils.isEmpty(msg.messageText) ? msg.messageText : msg.caption;
            if (!TextUtils.isEmpty(txt)) {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("DetorGram", txt.toString()));
                    toast(ctx, "Message Copied");
                }
            } else {
                toast(ctx, "No text to copy");
            }
        } else if (action == 3) {
            long selfId = UserConfig.getInstance(acc).getClientUserId();
            if (msg.isPhoto() || msg.isVideo() || msg.isDocument() || msg.isVoice() || msg.isMusic()) {
                DetorAutoGuard.resendRestrictedMedia(acc, selfId, msg, false, false, 0);
                toast(ctx, "Saving media to Saved Messages...");
            } else if (!TextUtils.isEmpty(msg.messageText)) {
                SendMessagesHelper.getInstance(acc).sendMessage(
                        SendMessagesHelper.SendMessageParams.of(
                                msg.messageText.toString(), selfId, null, null, null, false,
                                null, null, null, false, 0, 0, null, false
                        )
                );
                toast(ctx, "Saved to Saved Messages");
            }
        } else if (action == 4) {
            if (!TextUtils.isEmpty(msg.messageText)) {
                SendMessagesHelper.getInstance(acc).sendMessage(
                        SendMessagesHelper.SendMessageParams.of(
                                msg.messageText.toString(), chat.getDialogId(), null, null, null, false,
                                null, null, null, true, 0, 0, null, false
                        )
                );
                toast(ctx, "Repeated!");
            }
        }
    }

    // ==================== MAIN CHAT STUDIO SHEET (FULL v3 + v4 TOOLS) ====================
    public static void showHubCategories(final ChatActivity chat) {
        if (chat == null || chat.getParentActivity() == null) return;
        final Context ctx = chat.getParentActivity();
        final long dialogId = chat.getDialogId();

        final ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        final LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(24));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        BottomSheet.Builder b = new BottomSheet.Builder(ctx);
        b.setCustomView(scroll);
        final BottomSheet sheet = b.create();

        rebuildHubSheet(ctx, chat, dialogId, root, sheet);
        sheet.show();
    }

    private static void rebuildHubSheet(Context ctx, ChatActivity chat, long dialogId, LinearLayout root, BottomSheet sheet) {
        root.removeAllViews();

        // 1. Native Gradient Banner
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable tbg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2FB8FF, 0xFF6C3BFF, 0xFFA83BFF}
        );
        tbg.setCornerRadius(AndroidUtilities.dp(16));
        top.setBackground(tbg);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = AndroidUtilities.dp(14);
        top.setLayoutParams(tlp);

        top.addView(DetorUiTools.makeVectorBadge(ctx, R.drawable.msg_instant, 0x33FFFFFF, 0x22000000, 36, 8),
                LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout hCol = new LinearLayout(ctx);
        hCol.setOrientation(LinearLayout.VERTICAL);
        TextView hTitle = new TextView(ctx);
        hTitle.setText("DetorGram Chat Studio");
        hTitle.setTextColor(Color.WHITE);
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        hTitle.setTypeface(Typeface.DEFAULT_BOLD);
        hCol.addView(hTitle);

        int effFont = DetorConfig.getEffectiveFont(dialogId);
        TextView hSub = new TextView(ctx);
        hSub.setText("Font: " + DetorFontEngine.getFontName(effFont)
                + (DetorConfig.getChatAutoFont(dialogId) >= 0 ? " (This Chat)" : " (All Chats)"));
        hSub.setTextColor(0xE0FFFFFF);
        hSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        hCol.addView(hSub);
        top.addView(hCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        root.addView(top);

        // 2. Live Auto-Font Selector
        LinearLayout fontHead = new LinearLayout(ctx);
        fontHead.setOrientation(LinearLayout.HORIZONTAL);
        fontHead.setGravity(Gravity.CENTER_VERTICAL);
        fontHead.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), AndroidUtilities.dp(6));

        TextView fLabel = new TextView(ctx);
        fLabel.setText("Auto-Font (Outgoing)");
        fLabel.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        fLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        fLabel.setTypeface(Typeface.DEFAULT_BOLD);
        fontHead.addView(fLabel, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final boolean perChatScope = DetorConfig.getChatAutoFont(dialogId) >= 0;
        TextView scopePill = new TextView(ctx);
        scopePill.setText(perChatScope ? "This Chat Only" : "All Chats");
        scopePill.setTextColor(Color.WHITE);
        scopePill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        scopePill.setTypeface(Typeface.DEFAULT_BOLD);
        scopePill.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(4), AndroidUtilities.dp(10), AndroidUtilities.dp(4));
        GradientDrawable spBg = new GradientDrawable();
        spBg.setCornerRadius(AndroidUtilities.dp(10));
        spBg.setColor(perChatScope ? 0xFF7C4DFF : 0xFF2196F3);
        scopePill.setBackground(spBg);
        scopePill.setOnClickListener(v -> {
            if (perChatScope) {
                DetorConfig.setChatAutoFont(dialogId, -1);
                toast(ctx, "Font Scope: All Chats");
            } else {
                DetorConfig.setChatAutoFont(dialogId, DetorConfig.getAutoFont());
                toast(ctx, "Font Scope: This Chat Only");
            }
            updateHeaderBadge(chat);
            rebuildHubSheet(ctx, chat, dialogId, root, sheet);
        });
        fontHead.addView(scopePill);
        root.addView(fontHead);

        HorizontalScrollView fontScroll = new HorizontalScrollView(ctx);
        fontScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout fontRow = new LinearLayout(ctx);
        fontRow.setOrientation(LinearLayout.HORIZONTAL);
        fontRow.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(2), AndroidUtilities.dp(2), AndroidUtilities.dp(10));
        for (int i = 0; i < DetorFontEngine.FONT_NAMES.length; i++) {
            final int fIdx = i;
            fontRow.addView(makeChip(ctx, DetorFontEngine.FONT_NAMES[i], fIdx == effFont, 0xFF6C3BFF, v -> {
                if (perChatScope) DetorConfig.setChatAutoFont(dialogId, fIdx);
                else DetorConfig.setAutoFont(fIdx);
                updateHeaderBadge(chat);
                rebuildHubSheet(ctx, chat, dialogId, root, sheet);
            }));
        }
        fontScroll.addView(fontRow);
        root.addView(fontScroll);

        // 3. Auto-Style Chips
        HorizontalScrollView styleScroll = new HorizontalScrollView(ctx);
        styleScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout styleRow = new LinearLayout(ctx);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        styleRow.setPadding(AndroidUtilities.dp(2), 0, AndroidUtilities.dp(2), AndroidUtilities.dp(14));

        styleRow.addView(makeChip(ctx, "Auto-Quote", DetorConfig.isAutoBlockquote(), 0xFF00BFA5, v -> {
            DetorConfig.setAutoBlockquote(!DetorConfig.isAutoBlockquote());
            updateHeaderBadge(chat);
            rebuildHubSheet(ctx, chat, dialogId, root, sheet);
        }));
        styleRow.addView(makeChip(ctx, "Auto-Spoiler", DetorConfig.isAutoSpoiler(), 0xFFE91E63, v -> {
            DetorConfig.setAutoSpoiler(!DetorConfig.isAutoSpoiler());
            updateHeaderBadge(chat);
            rebuildHubSheet(ctx, chat, dialogId, root, sheet);
        }));
        styleRow.addView(makeChip(ctx, "Reverse", DetorConfig.isAutoReverse(), 0xFFFF9800, v -> {
            DetorConfig.setAutoReverse(!DetorConfig.isAutoReverse());
            updateHeaderBadge(chat);
            rebuildHubSheet(ctx, chat, dialogId, root, sheet);
        }));
        styleRow.addView(makeChip(ctx, "MoCkInG", DetorConfig.isAutoMocking(), 0xFF9C27B0, v -> {
            DetorConfig.setAutoMocking(!DetorConfig.isAutoMocking());
            updateHeaderBadge(chat);
            rebuildHubSheet(ctx, chat, dialogId, root, sheet);
        }));
        boolean hasAffix = !TextUtils.isEmpty(DetorConfig.getMsgPrefix()) || !TextUtils.isEmpty(DetorConfig.getMsgSuffix());
        styleRow.addView(makeChip(ctx, "Prefix / Suffix", hasAffix, 0xFF2196F3, v -> {
            sheet.dismiss();
            showPrefixSuffixDialog(chat);
        }));
        styleScroll.addView(styleRow);
        root.addView(styleScroll);

        // 4. Native Vector 2-Column Chat Tools Grid (ALL v3 + v4 tools)
        LinearLayout row1 = makeGridRow(ctx);
        row1.addView(makeGridCard(ctx, R.drawable.msg_forward, 0xFF42A5F5, 0xFF1565C0, "Auto Sender", "Up to 500 • Mix • Silent", v -> {
            sheet.dismiss();
            showAutoSenderDialog(chat);
        }), makeGridLp(true));
        row1.addView(makeGridCard(ctx, R.drawable.msg_channel, 0xFF9C27B0, 0xFF6A1B9A, "Post & Broadcast", "Multi-Chat & Schedule", v -> {
            sheet.dismiss();
            showPostAndBroadcastMenu(chat);
        }), makeGridLp(false));
        root.addView(row1);

        LinearLayout row2 = makeGridRow(ctx);
        row2.addView(makeGridCard(ctx, R.drawable.msg_video, 0xFFEC407A, 0xFFC2185B, "Video to Circle", "Visual Gallery -> Round", v -> {
            sheet.dismiss();
            DetorUiTools.showVideoToCirclePicker(chat);
        }), makeGridLp(true));
        row2.addView(makeGridCard(ctx, R.drawable.msg_search, 0xFF26A69A, 0xFF00796B, "Jump to First Msg", "Top of chat in 1 tap", v -> {
            sheet.dismiss();
            DetorUiTools.jumpToFirstMessage(chat);
        }), makeGridLp(false));
        root.addView(row2);

        LinearLayout row3 = makeGridRow(ctx);
        row3.addView(makeGridCard(ctx, R.drawable.msg_secret, 0xFF00BFA5, 0xFF00695C, "Per-Chat Ghost", "Hide Seen/Typing here", v -> {
            sheet.dismiss();
            showQuickPerChatGhost(chat);
        }), makeGridLp(true));
        row3.addView(makeGridCard(ctx, R.drawable.msg_copy, 0xFF7E57C2, 0xFF4527A0, "Quick Templates", "Saved 1-tap texts", v -> {
            sheet.dismiss();
            showTemplatesDialog(chat);
        }), makeGridLp(false));
        root.addView(row3);

        LinearLayout row4 = makeGridRow(ctx);
        row4.addView(makeGridCard(ctx, R.drawable.msg_edit, 0xFFFFA726, 0xFFEF6C00, "Blank Message", "Send invisible text", v -> {
            sheet.dismiss();
            sendBlankMessage(chat);
        }), makeGridLp(true));
        row4.addView(makeGridCard(ctx, R.drawable.msg_delete, 0xFFEF5350, 0xFFC62828, "Purge My Msgs", "Clean recent messages", v -> {
            sheet.dismiss();
            showPurgeDialog(chat);
        }), makeGridLp(false));
        root.addView(row4);

        LinearLayout row5 = makeGridRow(ctx);
        row5.addView(makeGridCard(ctx, R.drawable.msg_calls, 0xFFAB47BC, 0xFF6A1B9A, "Voice Studio FX", "Boost, Voices & Pads", v -> {
            sheet.dismiss();
            DetorVcControlSheet.show(ctx);
        }), makeGridLp(true));
        row5.addView(makeGridCard(ctx, R.drawable.msg_translate, 0xFF29B6F6, 0xFF0277BD, "Quick Translate", "Free text translator", v -> {
            sheet.dismiss();
            showQuickTranslateInput(chat);
        }), makeGridLp(false));
        root.addView(row5);
    }

    // ==================== RESTORED v3: POST, MULTI-CHAT BROADCAST & SCHEDULED MULTI-POST ====================
    private static void showPostAndBroadcastMenu(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        String[] items = {
                "Broadcast to Multiple Chats (Groups / Channels / DMs)",
                "Schedule Multi-Post (Current Chat at Fixed Intervals)"
        };
        new AlertDialog.Builder(ctx)
                .setTitle("Post & Broadcast Tools")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        showMultiChatBroadcastDialog(chat);
                    } else {
                        showScheduledMultiPostDialog(chat);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void showMultiChatBroadcastDialog(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        int acc = chat.getCurrentAccount();
        ArrayList<TLRPC.Dialog> dialogs = MessagesController.getInstance(acc).getDialogs(0);
        final List<Long> targetIds = new ArrayList<>();
        final List<String> targetNames = new ArrayList<>();

        for (int i = 0; i < dialogs.size() && targetIds.size() < 40; i++) {
            TLRPC.Dialog d = dialogs.get(i);
            long id = d.id;
            if (DialogObject.isEncryptedDialog(id)) continue;
            String name = null;
            if (id > 0) {
                TLRPC.User u = MessagesController.getInstance(acc).getUser(id);
                if (u != null && !u.deleted) name = UserObject.getUserName(u);
            } else {
                TLRPC.Chat c = MessagesController.getInstance(acc).getChat(-id);
                if (c != null && !c.left) name = c.title;
            }
            if (!TextUtils.isEmpty(name)) {
                targetIds.add(id);
                targetNames.add(name);
            }
        }

        if (targetIds.isEmpty()) {
            toast(ctx, "No chats loaded yet");
            return;
        }

        final boolean[] checked = new boolean[targetIds.size()];
        ScrollView sv = new ScrollView(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(10), AndroidUtilities.dp(18), AndroidUtilities.dp(8));

        final EditText etMsg = makeEditText(ctx, "Broadcast message text...", true);
        box.addView(etMsg);

        final CheckBox cbSilent = makeCheckBox(ctx, "Send silently (no notification)", false);
        box.addView(cbSilent);

        TextView lbl = new TextView(ctx);
        lbl.setText("Select target chats (" + targetIds.size() + " recent):");
        lbl.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        lbl.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(4));
        box.addView(lbl);

        for (int i = 0; i < targetIds.size(); i++) {
            final int idx = i;
            CheckBox cb = makeCheckBox(ctx, targetNames.get(i), false);
            cb.setOnCheckedChangeListener((b, isChecked) -> checked[idx] = isChecked);
            box.addView(cb);
        }
        sv.addView(box);

        new AlertDialog.Builder(ctx)
                .setTitle("Multi-Chat Broadcast")
                .setView(sv)
                .setPositiveButton("Broadcast", (d, w) -> {
                    String msg = etMsg.getText().toString().trim();
                    if (msg.isEmpty()) {
                        toast(ctx, "Enter message first");
                        return;
                    }
                    final List<Long> chosen = new ArrayList<>();
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i]) chosen.add(targetIds.get(i));
                    }
                    if (chosen.isEmpty()) {
                        toast(ctx, "Select at least 1 chat");
                        return;
                    }
                    final boolean notify = !cbSilent.isChecked();
                    toast(ctx, "Broadcasting to " + chosen.size() + " chats...");
                    for (int i = 0; i < chosen.size(); i++) {
                        final long tid = chosen.get(i);
                        mainHandler.postDelayed(() -> {
                            try {
                                SendMessagesHelper.getInstance(acc).sendMessage(
                                        SendMessagesHelper.SendMessageParams.of(
                                                msg, tid, null, null, null, false,
                                                null, null, null, notify, 0, 0, null, false
                                        )
                                );
                            } catch (Throwable ignored) {}
                        }, i * 1100L);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void showScheduledMultiPostDialog(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);

        final EditText etMsg = makeEditText(ctx, "Post text (1 line = 1 scheduled post)", true);
        box.addView(etMsg);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = AndroidUtilities.dp(10);

        final EditText etStartMin = makeEditText(ctx, "Start after (min)", false);
        etStartMin.setInputType(InputType.TYPE_CLASS_NUMBER);
        etStartMin.setText("5");
        row.addView(etStartMin, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        final EditText etGapMin = makeEditText(ctx, "Interval (min)", false);
        etGapMin.setInputType(InputType.TYPE_CLASS_NUMBER);
        etGapMin.setText("10");
        row.addView(etGapMin, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        box.addView(row, rlp);

        final EditText etCount = makeEditText(ctx, "Total posts (max 30)", false);
        etCount.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCount.setText("3");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = AndroidUtilities.dp(8);
        box.addView(etCount, clp);

        new AlertDialog.Builder(ctx)
                .setTitle("Schedule Multi-Post")
                .setView(box)
                .setPositiveButton("Schedule All", (d, w) -> {
                    String raw = etMsg.getText().toString().trim();
                    if (raw.isEmpty()) {
                        toast(ctx, "Enter message first");
                        return;
                    }
                    int startMin = Math.max(1, parseIntSafe(etStartMin.getText().toString(), 5));
                    int gapMin = Math.max(1, parseIntSafe(etGapMin.getText().toString(), 10));
                    int count = Math.max(1, Math.min(30, parseIntSafe(etCount.getText().toString(), 3)));
                    List<String> lines = new ArrayList<>();
                    for (String l : raw.split("\n")) {
                        if (!l.trim().isEmpty()) lines.add(l.trim());
                    }
                    if (lines.isEmpty()) lines.add(raw);

                    int acc = chat.getCurrentAccount();
                    long did = chat.getDialogId();
                    int now = ConnectionsManager.getInstance(acc).getCurrentTime();
                    for (int i = 0; i < count; i++) {
                        final String text = lines.get(i % lines.size());
                        final int schedTime = now + (startMin + i * gapMin) * 60;
                        mainHandler.postDelayed(() -> {
                            try {
                                SendMessagesHelper.getInstance(acc).sendMessage(
                                        SendMessagesHelper.SendMessageParams.of(
                                                text, did, null, null, null, false,
                                                null, null, null, true, schedTime, 0, null, false
                                        )
                                );
                            } catch (Throwable ignored) {}
                        }, i * 350L);
                    }
                    toast(ctx, "Scheduled " + count + " posts (every " + gapMin + "m)");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void showQuickTranslateInput(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        EditText et = makeEditText(ctx, "Type or paste text to translate...", true);
        LinearLayout box = new LinearLayout(ctx);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);
        box.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        new AlertDialog.Builder(ctx)
                .setTitle("Free Quick Translator")
                .setView(box)
                .setPositiveButton("Translate", (d, w) -> {
                    String t = et.getText().toString().trim();
                    if (!t.isEmpty()) DetorUiTools.showFreeTranslateTextSheet(ctx, t);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void showPrefixSuffixDialog(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);

        final EditText etPre = makeEditText(ctx, "Prefix (e.g. [Detor])", false);
        etPre.setText(DetorConfig.getMsgPrefix());
        box.addView(etPre);

        final EditText etSuf = makeEditText(ctx, "Suffix", false);
        etSuf.setText(DetorConfig.getMsgSuffix());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = AndroidUtilities.dp(10);
        box.addView(etSuf, lp);

        new AlertDialog.Builder(ctx)
                .setTitle("Auto Prefix & Suffix")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    DetorConfig.setMsgPrefix(etPre.getText().toString().trim());
                    DetorConfig.setMsgSuffix(etSuf.getText().toString().trim());
                    updateHeaderBadge(chat);
                    toast(ctx, "Prefix/Suffix updated");
                })
                .setNeutralButton("Clear", (d, w) -> {
                    DetorConfig.setMsgPrefix("");
                    DetorConfig.setMsgSuffix("");
                    updateHeaderBadge(chat);
                    toast(ctx, "Cleared");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void showQuickPerChatGhost(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        final long did = chat.getDialogId();

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(12), AndroidUtilities.dp(20), AndroidUtilities.dp(6));

        final CheckBox cbSeen = makeCheckBox(ctx, "Hide Seen (This Chat Only)", DetorConfig.isChatGhostHideSeen(did));
        final CheckBox cbType = makeCheckBox(ctx, "Hide Typing (This Chat Only)", DetorConfig.isChatGhostHideTyping(did));
        box.addView(cbSeen);
        box.addView(cbType);

        new AlertDialog.Builder(ctx)
                .setTitle("Per-Chat Ghost Override")
                .setView(box)
                .setPositiveButton("Apply", (d, w) -> {
                    DetorConfig.setChatGhostHideSeen(did, cbSeen.isChecked());
                    DetorConfig.setChatGhostHideTyping(did, cbType.isChecked());
                    toast(ctx, "Per-Chat Ghost saved");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void showAutoSenderDialog(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);

        final EditText etMsg = makeEditText(ctx, "Message (1 line = 1 variant)", true);
        box.addView(etMsg);

        LinearLayout numRow = new LinearLayout(ctx);
        numRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = AndroidUtilities.dp(10);

        final EditText etCount = makeEditText(ctx, "Count (1-500)", false);
        etCount.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCount.setText("5");
        numRow.addView(etCount, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        final EditText etDelay = makeEditText(ctx, "Delay sec", false);
        etDelay.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDelay.setText("1.5");
        numRow.addView(etDelay, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        box.addView(numRow, rlp);

        final CheckBox cbRandom = makeCheckBox(ctx, "Randomize lines (Mix mode)", false);
        final CheckBox cbSilent = makeCheckBox(ctx, "Send silently (no notification sound)", false);
        box.addView(cbRandom);
        box.addView(cbSilent);

        new AlertDialog.Builder(ctx)
                .setTitle("Auto Sender (Up to 500)")
                .setView(box)
                .setPositiveButton("Start", (d, w) -> {
                    String raw = etMsg.getText().toString().trim();
                    if (raw.isEmpty()) {
                        toast(ctx, "Enter message first");
                        return;
                    }
                    int count = Math.max(1, Math.min(500, parseIntSafe(etCount.getText().toString(), 5)));
                    long delayMs = Math.max(400L, (long) (parseDoubleSafe(etDelay.getText().toString(), 1.5) * 1000L));
                    List<String> pool = new ArrayList<>();
                    for (String line : raw.split("\n")) {
                        if (!line.trim().isEmpty()) pool.add(line.trim());
                    }
                    if (pool.isEmpty()) pool.add(raw);
                    startAutoSendJob(chat, pool, count, delayMs, cbRandom.isChecked(), !cbSilent.isChecked());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void startAutoSendJob(final ChatActivity chat, final List<String> pool, final int totalCount, final long delayMs, final boolean randomOrder, final boolean notify) {
        final long did = chat.getDialogId();
        final int acc = chat.getCurrentAccount();
        final ActiveJob job = new ActiveJob();
        job.total = totalCount;
        activeJobs.put(did, job);
        updateHeaderBadge(chat);

        final Random rnd = new Random();
        Runnable step = new Runnable() {
            @Override
            public void run() {
                if (job.cancelled || job.sent >= job.total) {
                    activeJobs.remove(did);
                    updateHeaderBadge(chat);
                    return;
                }
                String txt = randomOrder ? pool.get(rnd.nextInt(pool.size())) : pool.get(job.sent % pool.size());
                try {
                    SendMessagesHelper.getInstance(acc).sendMessage(
                            SendMessagesHelper.SendMessageParams.of(
                                    txt, did, null, null, null, false,
                                    null, null, null, notify, 0, 0, null, false
                            )
                    );
                } catch (Throwable ignored) {}
                job.sent++;
                if (job.sent < job.total && !job.cancelled) {
                    job.nextRunnable = this;
                    mainHandler.postDelayed(this, delayMs);
                } else {
                    activeJobs.remove(did);
                    updateHeaderBadge(chat);
                }
            }
        };
        mainHandler.post(step);
    }

    private static void sendBlankMessage(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        final String[] modes = {
                "Invisible Blank (Hangul Filler - Best)",
                "Invisible Blank (Jungseong Filler)",
                "Invisible Blank (Combining Joiner)",
                "Invisible Spoiler Dot"
        };
        new AlertDialog.Builder(ctx)
                .setTitle("Send Blank Message")
                .setItems(modes, (d, which) -> {
                    if (which == 3) {
                        ArrayList<TLRPC.MessageEntity> ents = new ArrayList<>();
                        TLRPC.TL_messageEntitySpoiler sp = new TLRPC.TL_messageEntitySpoiler();
                        sp.offset = 0;
                        sp.length = 1;
                        ents.add(sp);
                        SendMessagesHelper.getInstance(chat.getCurrentAccount()).sendMessage(
                                SendMessagesHelper.SendMessageParams.of(".", chat.getDialogId(), null, null, null, false, ents, null, null, true, 0, 0, null, false)
                        );
                    } else {
                        String payload = which == 0 ? "\u115F" : (which == 1 ? "\u1160" : "\u034F\u115F");
                        SendMessagesHelper.getInstance(chat.getCurrentAccount()).sendMessage(
                                SendMessagesHelper.SendMessageParams.of(payload, chat.getDialogId(), null, null, null, false, null, null, null, true, 0, 0, null, false)
                        );
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void showTemplatesDialog(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        final List<String> list = DetorConfig.getTemplates();
        String[] items = new String[list.size() + 1];
        items[0] = "+ Add New Template";
        for (int i = 0; i < list.size(); i++) {
            String s = list.get(i);
            items[i + 1] = s.length() > 48 ? (s.substring(0, 48) + "...") : s;
        }
        new AlertDialog.Builder(ctx)
                .setTitle("Quick Templates")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        EditText et = makeEditText(ctx, "Type template message...", true);
                        LinearLayout box = new LinearLayout(ctx);
                        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);
                        box.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                        new AlertDialog.Builder(ctx)
                                .setTitle("New Quick Template")
                                .setView(box)
                                .setPositiveButton("Save", (d2, w2) -> {
                                    String t = et.getText().toString().trim();
                                    if (!t.isEmpty()) {
                                        DetorConfig.addTemplate(t);
                                        toast(ctx, "Template Saved");
                                    }
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    } else {
                        String chosen = list.get(which - 1);
                        SendMessagesHelper.getInstance(chat.getCurrentAccount()).sendMessage(
                                SendMessagesHelper.SendMessageParams.of(
                                        chosen, chat.getDialogId(), null, null, null, false,
                                        null, null, null, true, 0, 0, null, false
                                )
                        );
                    }
                })
                .show();
    }

    private static void showPurgeDialog(final ChatActivity chat) {
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;
        final String[] opts = {"Delete My Last 10 Loaded Msgs", "Delete My Last 25 Loaded Msgs", "Delete My Last 50 Loaded Msgs"};
        final int[] limits = {10, 25, 50};
        new AlertDialog.Builder(ctx)
                .setTitle("Smart Chat Cleaner")
                .setItems(opts, (d, which) -> purgeMyMessages(chat, limits[which]))
                .show();
    }

    private static void purgeMyMessages(ChatActivity chat, int limit) {
        Context ctx = chat.getParentActivity();
        int acc = chat.getCurrentAccount();
        long did = chat.getDialogId();
        ArrayList<Integer> ids = new ArrayList<>();
        try {
            ArrayList<MessageObject> list = MessagesController.getInstance(acc).dialogMessage.get(did);
            if (list != null) {
                for (int i = 0; i < list.size() && ids.size() < limit; i++) {
                    MessageObject m = list.get(i);
                    if (m != null && m.isOutOwner() && m.getId() > 0) ids.add(m.getId());
                }
            }
            if (ids.isEmpty()) {
                toast(ctx, "No loaded outgoing messages found");
                return;
            }
            long channelId = did < 0 ? -did : 0;
            MessagesController mc = MessagesController.getInstance(acc);
            for (Method m : MessagesController.class.getDeclaredMethods()) {
                if (!m.getName().equals("deleteMessages")) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length >= 6 && p[0] == ArrayList.class && p[1] == ArrayList.class && p[3] == long.class) {
                    m.setAccessible(true);
                    Object[] args = new Object[p.length];
                    args[0] = ids;
                    args[1] = null;
                    args[2] = null;
                    args[3] = channelId;
                    for (int k = 4; k < p.length; k++) {
                        if (p[k] == boolean.class) args[k] = true;
                        else if (p[k] == int.class) args[k] = 0;
                        else if (p[k] == long.class) args[k] = 0L;
                        else args[k] = null;
                    }
                    m.invoke(mc, args);
                    toast(ctx, "Deleted " + ids.size() + " messages");
                    return;
                }
            }
        } catch (Throwable t) {
            toast(ctx, "Unable to purge in this chat");
        }
    }

    private static View makeChip(Context ctx, String label, boolean selected, int activeColor, View.OnClickListener click) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setTextColor(selected ? Color.WHITE : Theme.getColor(Theme.key_dialogTextBlack));
        tv.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(7), AndroidUtilities.dp(12), AndroidUtilities.dp(7));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(14));
        bg.setColor(selected ? activeColor : (Theme.isCurrentThemeDark() ? 0x1EFFFFFF : 0x12000000));
        bg.setStroke(AndroidUtilities.dp(1), selected ? 0x66FFFFFF : (Theme.isCurrentThemeDark() ? 0x22FFFFFF : 0x14000000));
        tv.setBackground(bg);
        ScaleStateListAnimator.apply(tv);
        tv.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = AndroidUtilities.dp(8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static LinearLayout makeGridRow(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(10);
        row.setLayoutParams(lp);
        return row;
    }

    private static LinearLayout.LayoutParams makeGridLp(boolean isLeft) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.rightMargin = AndroidUtilities.dp(5);
        else lp.leftMargin = AndroidUtilities.dp(5);
        return lp;
    }

    private static View makeGridCard(Context ctx, int iconRes, int cTop, int cBot, String title, String sub, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(16));
        bg.setColor(Theme.isCurrentThemeDark() ? 0x1AFFFFFF : 0x0A000000);
        bg.setStroke(AndroidUtilities.dp(1), Theme.isCurrentThemeDark() ? 0x24FFFFFF : 0x14000000);
        card.setBackground(bg);
        ScaleStateListAnimator.apply(card);

        card.addView(DetorUiTools.makeVectorBadge(ctx, iconRes, cTop, cBot, 34, 7),
                LayoutHelper.createLinear(34, 34, Gravity.LEFT, 0, 0, 0, 8));

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setSingleLine(true);
        card.addView(t);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        s.setSingleLine(true);
        s.setPadding(0, AndroidUtilities.dp(2), 0, 0);
        card.addView(s);

        card.setOnClickListener(click);
        return card;
    }

    private static EditText makeEditText(Context ctx, String hint, boolean multiline) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        et.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        et.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        if (multiline) {
            et.setMinLines(3);
            et.setMaxLines(6);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        }
        return et;
    }

    private static CheckBox makeCheckBox(Context ctx, String text, boolean checked) {
        CheckBox cb = new CheckBox(ctx);
        cb.setText(text);
        cb.setChecked(checked);
        cb.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        return cb;
    }

    private static int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Throwable e) { return def; }
    }

    private static double parseDoubleSafe(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Throwable e) { return def; }
    }

    private static void toast(Context ctx, String msg) {
        if (ctx != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
    }
}
