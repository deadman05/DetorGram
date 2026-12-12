package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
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
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DetorAutoGuard;
import org.telegram.messenger.DetorConfig;
import org.telegram.messenger.DetorFontEngine;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class DetorChatHub {

    public static final int HEADER_HUB_ID = 9989;

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<ChatActivity, ActionBarMenuItem> headerItemMap = new WeakHashMap<>();
    private static final WeakHashMap<ChatActivity, TextView> headerBadgeMap = new WeakHashMap<>();
    private static final HashMap<Long, ActiveJob> activeJobs = new HashMap<>();

    private static class ActiveJob {
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        Runnable pendingRunnable;
        int sent;
        int total;
        String label;

        void cancel() {
            cancelled.set(true);
            if (pendingRunnable != null) {
                mainHandler.removeCallbacks(pendingRunnable);
                pendingRunnable = null;
            }
        }
    }

    // ==================== FIXED TOP HEADER BUTTON (PROFILE / CALL KE SIDE) ====================

    public static void attachHeaderItem(final ChatActivity chat, ActionBarMenu menu) {
        if (chat == null || menu == null || chat.isInPreviewMode() || chat.isInsideContainer) return;
        Context ctx = chat.getParentActivity();
        if (ctx == null) return;

        ActionBarMenuItem item = menu.addItemWithWidth(HEADER_HUB_ID, 0, AndroidUtilities.dp(42));
        item.setContentDescription("DetorGram Chat Hub");

        TextView badge = new TextView(ctx);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(Color.WHITE);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        ScaleStateListAnimator.apply(badge);
        item.addView(badge, LayoutHelper.createFrame(32, 32, Gravity.CENTER));

        headerItemMap.put(chat, item);
        headerBadgeMap.put(chat, badge);

        item.setOnClickListener(v -> showHubCategories(chat));
        item.setOnLongClickListener(v -> {
            showQuickGhostSheet(chat);
            return true;
        });

        refreshVisibility(chat);
        updateHeaderBadge(chat);
    }

    // Compatibility hooks (floating button removed; header button used instead)
    public static void attach(final ChatActivity chat, final ViewGroup parent) {
        refreshVisibility(chat);
    }

    public static void detach(ChatActivity chat) {
        if (chat == null) return;
        headerItemMap.remove(chat);
        headerBadgeMap.remove(chat);
        ActiveJob job = activeJobs.remove(chat.getDialogId());
        if (job != null) {
            job.cancel();
        }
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
        TextView badge = headerBadgeMap.get(chat);
        if (badge == null) return;

        long did = chat.getDialogId();
        ActiveJob job = activeJobs.get(did);
        boolean running = (job != null && !job.cancelled.get());
        boolean fontActive = DetorFontEngine.isAnyAutoStyleActive(did);

        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                running ? new int[]{0xFFFF5252, 0xFFC62828}
                        : (fontActive ? new int[]{0xFF00E676, 0xFF00B0FF}
                        : new int[]{0xFF2FB8FF, 0xFF6C3BFF, 0xFFA83BFF})
        );
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(AndroidUtilities.dp(1.2f), 0x88FFFFFF);
        badge.setBackground(bg);

        if (running) {
            badge.setText(String.valueOf(job.sent));
            badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, job.sent >= 100 ? 9 : 11);
        } else {
            badge.setText("⚡");
            badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        }
    }

    // ==================== CUSTOM DOUBLE-TAP HANDLER ====================

    public static void handleCustomDoubleTap(ChatActivity chat, MessageObject msg) {
        if (chat == null || msg == null) return;
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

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
            toast(activity, "Swipe left to reply");
        } else if (action == 2) {
            CharSequence txt = !TextUtils.isEmpty(msg.messageText) ? msg.messageText : msg.caption;
            if (!TextUtils.isEmpty(txt)) {
                AndroidUtilities.addToClipboard(txt.toString());
                toast(activity, "Message Copied");
            } else {
                toast(activity, "No text to copy");
            }
        } else if (action == 3) {
            long selfId = UserConfig.getInstance(acc).getClientUserId();
            if (msg.isPhoto() || msg.isVideo() || msg.isDocument() || msg.isVoice() || msg.isMusic()) {
                DetorAutoGuard.resendRestrictedMedia(acc, selfId, msg, false, false, 0);
                toast(activity, "Saving media to Saved Messages...");
            } else if (!TextUtils.isEmpty(msg.messageText)) {
                SendMessagesHelper.getInstance(acc).sendMessage(
                        SendMessagesHelper.SendMessageParams.of(
                                msg.messageText.toString(), selfId, null, null, null, false,
                                null, null, null, false, 0, 0, null, false
                        )
                );
                toast(activity, "Saved to Saved Messages");
            }
        } else if (action == 4) {
            if (!TextUtils.isEmpty(msg.messageText)) {
                SendMessagesHelper.getInstance(acc).sendMessage(
                        SendMessagesHelper.SendMessageParams.of(
                                msg.messageText.toString(), chat.getDialogId(), null, null, null, false,
                                null, null, null, true, 0, 0, null, false
                        )
                );
                toast(activity, "Repeated!");
            }
        }
    }

    // ==================== MAIN CHAT HUB (AUTO-FONT + ALL 5 CATEGORIES) ====================

    public static void showHubCategories(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_dialogBackground));

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(22));
        scroll.addView(root, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        BottomSheet.Builder builder = new BottomSheet.Builder(activity);
        builder.setCustomView(scroll);
        final BottomSheet sheet = builder.create();

        rebuildHubSheet(activity, chat, root, sheet);
        sheet.show();
    }

    private static void rebuildHubSheet(Activity activity, ChatActivity chat, LinearLayout root, BottomSheet sheet) {
        root.removeAllViews();
        final long dialogId = chat.getDialogId();

        // 1. Premium Gradient Header
        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        GradientDrawable tbg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2FB8FF, 0xFF6C3BFF, 0xFFA83BFF}
        );
        tbg.setCornerRadius(AndroidUtilities.dp(16));
        top.setBackground(tbg);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = AndroidUtilities.dp(12);
        top.setLayoutParams(tlp);

        TextView hTitle = new TextView(activity);
        hTitle.setText("⚡ DetorGram Chat Hub");
        hTitle.setTextColor(Color.WHITE);
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        hTitle.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(hTitle);

        int effFont = DetorConfig.getEffectiveFont(dialogId);
        TextView hSub = new TextView(activity);
        hSub.setText("Outgoing Font: " + DetorFontEngine.getFontName(effFont)
                + (DetorConfig.getChatAutoFont(dialogId) >= 0 ? " (This Chat)" : " (All Chats)"));
        hSub.setTextColor(0xE6FFFFFF);
        hSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        top.addView(hSub);
        root.addView(top);

        // 2. Stop Active Task Banner (if running)
        ActiveJob running = activeJobs.get(dialogId);
        if (running != null && !running.cancelled.get()) {
            root.addView(makeCategoryCard(activity, "STOP", 0xFFE53935,
                    "Stop Active Task (" + running.label + ")",
                    "Progress: " + running.sent + " / " + running.total + " — Tap to cancel immediately",
                    v -> {
                        running.cancel();
                        activeJobs.remove(dialogId);
                        updateHeaderBadge(chat);
                        toast(activity, "Task stopped");
                        sheet.dismiss();
                    }));
        }

        // 3. Live Auto-Font Selector (Har Message Selected Font Me)
        LinearLayout fontHead = new LinearLayout(activity);
        fontHead.setOrientation(LinearLayout.HORIZONTAL);
        fontHead.setGravity(Gravity.CENTER_VERTICAL);
        fontHead.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), AndroidUtilities.dp(6));

        TextView fLabel = new TextView(activity);
        fLabel.setText("Live Auto-Font (All Outgoing Msgs)");
        fLabel.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        fLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        fLabel.setTypeface(Typeface.DEFAULT_BOLD);
        fontHead.addView(fLabel, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final boolean perChatScope = DetorConfig.getChatAutoFont(dialogId) >= 0;
        TextView scopePill = new TextView(activity);
        scopePill.setText(perChatScope ? "This Chat ↻" : "All Chats ↻");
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
                toast(activity, "Font Scope: All Chats");
            } else {
                DetorConfig.setChatAutoFont(dialogId, DetorConfig.getAutoFont());
                toast(activity, "Font Scope: This Chat Only");
            }
            updateHeaderBadge(chat);
            rebuildHubSheet(activity, chat, root, sheet);
        });
        fontHead.addView(scopePill);
        root.addView(fontHead);

        HorizontalScrollView fontScroll = new HorizontalScrollView(activity);
        fontScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout fontRow = new LinearLayout(activity);
        fontRow.setOrientation(LinearLayout.HORIZONTAL);
        fontRow.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(2), AndroidUtilities.dp(2), AndroidUtilities.dp(10));
        for (int i = 0; i < DetorFontEngine.FONT_NAMES.length; i++) {
            final int fIdx = i;
            fontRow.addView(makeChip(activity, DetorFontEngine.FONT_NAMES[i], fIdx == effFont, 0xFF6C3BFF, v -> {
                if (perChatScope) {
                    DetorConfig.setChatAutoFont(dialogId, fIdx);
                } else {
                    DetorConfig.setAutoFont(fIdx);
                }
                updateHeaderBadge(chat);
                toast(activity, "Auto-Font: " + DetorFontEngine.FONT_NAMES[fIdx]);
                rebuildHubSheet(activity, chat, root, sheet);
            }));
        }
        fontScroll.addView(fontRow);
        root.addView(fontScroll);

        // 4. Auto-Style Quick Chips
        HorizontalScrollView styleScroll = new HorizontalScrollView(activity);
        styleScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout styleRow = new LinearLayout(activity);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        styleRow.setPadding(AndroidUtilities.dp(2), 0, AndroidUtilities.dp(2), AndroidUtilities.dp(14));

        styleRow.addView(makeChip(activity, "❝ Auto-Quote", DetorConfig.isAutoBlockquote(), 0xFF00BFA5, v -> {
            DetorConfig.setAutoBlockquote(!DetorConfig.isAutoBlockquote());
            updateHeaderBadge(chat);
            rebuildHubSheet(activity, chat, root, sheet);
        }));
        styleRow.addView(makeChip(activity, "🌫️ Auto-Spoiler", DetorConfig.isAutoSpoiler(), 0xFFE91E63, v -> {
            DetorConfig.setAutoSpoiler(!DetorConfig.isAutoSpoiler());
            updateHeaderBadge(chat);
            rebuildHubSheet(activity, chat, root, sheet);
        }));
        styleRow.addView(makeChip(activity, "🔁 Reverse", DetorConfig.isAutoReverse(), 0xFFFF9800, v -> {
            DetorConfig.setAutoReverse(!DetorConfig.isAutoReverse());
            updateHeaderBadge(chat);
            rebuildHubSheet(activity, chat, root, sheet);
        }));
        styleRow.addView(makeChip(activity, "🤪 MoCkInG", DetorConfig.isAutoMocking(), 0xFF9C27B0, v -> {
            DetorConfig.setAutoMocking(!DetorConfig.isAutoMocking());
            updateHeaderBadge(chat);
            rebuildHubSheet(activity, chat, root, sheet);
        }));
        boolean hasAffix = !TextUtils.isEmpty(DetorConfig.getMsgPrefix()) || !TextUtils.isEmpty(DetorConfig.getMsgSuffix());
        styleRow.addView(makeChip(activity, "✨ Prefix/Suffix", hasAffix, 0xFF2196F3, v -> {
            sheet.dismiss();
            showPrefixSuffixDialog(chat);
        }));
        styleScroll.addView(styleRow);
        root.addView(styleScroll);

        // 5. All 5 Original Categories in Clean Glass Cards (Zero Features Lost)
        root.addView(makeCategoryCard(activity, "SPAM", 0xFFF45255,
                "Auto Sender (Spam & Mix)",
                "Count (up to 500), safe delay, single/mixed & silent",
                v -> {
                    sheet.dismiss();
                    showAutoSenderDialog(chat);
                }));

        root.addView(makeCategoryCard(activity, "POST", 0xFF9C27B0,
                "Multi-Post & Schedule",
                "Broadcast to 60 chats, schedule multi-post & story unlock",
                v -> {
                    sheet.dismiss();
                    showMultiPostMenu(chat);
                }));

        root.addView(makeCategoryCard(activity, "TEXT", 0xFFFF9800,
                "Text Tools, Blanks & Templates",
                "Convert box text, 4 blank formats & quick templates",
                v -> {
                    sheet.dismiss();
                    showTextToolsMenu(chat);
                }));

        root.addView(makeCategoryCard(activity, "UTIL", 0xFF2196F3,
                "Chat Utilities",
                "Jump to 1st msg, purge my msgs, mention active & copy ID",
                v -> {
                    sheet.dismiss();
                    showUtilitiesMenu(chat);
                }));

        root.addView(makeCategoryCard(activity, "GHOST", 0xFF009688,
                "Quick Ghost Mode",
                "Per-chat & global privacy toggles without leaving chat",
                v -> {
                    sheet.dismiss();
                    showQuickGhostSheet(chat);
                }));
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

    private static View makeCategoryCard(Context ctx, String badge, int color, String title, String sub, View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(16));
        bg.setColor(Theme.isCurrentThemeDark() ? 0x1EFFFFFF : 0x0C000000);
        bg.setStroke(AndroidUtilities.dp(1), Theme.isCurrentThemeDark() ? 0x26FFFFFF : 0x16000000);
        card.setBackground(bg);
        ScaleStateListAnimator.apply(card);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardLp.bottomMargin = AndroidUtilities.dp(10);
        card.setLayoutParams(cardLp);

        TextView icon = new TextView(ctx);
        icon.setText(badge);
        icon.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
        icon.setTypeface(Typeface.DEFAULT_BOLD);
        icon.setTextColor(Color.WHITE);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(AndroidUtilities.dp(10));
        badgeBg.setColor(color);
        icon.setBackground(badgeBg);
        card.addView(icon, LayoutHelper.createLinear(46, 38, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        col.addView(t);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        s.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        col.addView(s);

        card.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        card.setOnClickListener(onClick);
        return card;
    }

    // ==================== PREFIX / SUFFIX DIALOG ====================

    private static void showPrefixSuffixDialog(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);

        EditText etPre = makeEditText(activity, "Prefix (e.g. ⚡ or [Detor])", false);
        etPre.setText(DetorConfig.getMsgPrefix());
        box.addView(etPre);

        EditText etSuf = makeEditText(activity, "Suffix (e.g. ✨)", false);
        etSuf.setText(DetorConfig.getMsgSuffix());
        box.addView(etSuf);

        new AlertDialog.Builder(activity)
                .setTitle("Auto Prefix & Suffix")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    DetorConfig.setMsgPrefix(etPre.getText().toString().trim());
                    DetorConfig.setMsgSuffix(etSuf.getText().toString().trim());
                    updateHeaderBadge(chat);
                    toast(activity, "Prefix/Suffix updated");
                })
                .setNeutralButton("Clear", (d, w) -> {
                    DetorConfig.setMsgPrefix("");
                    DetorConfig.setMsgSuffix("");
                    updateHeaderBadge(chat);
                    toast(activity, "Cleared");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==================== CATEGORY 1: AUTO SENDER (SPAM & MIX) ====================

    private static void showAutoSenderDialog(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        ScrollView scroll = new ScrollView(activity);
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(10));
        scroll.addView(layout);

        EditText msgInput = makeEditText(activity, "Message text (for Mixed mode: separate by comma or new line)\ne.g. Hello, Hii, Kya kar rhe", true);
        if (chat.chatActivityEnterView != null && !TextUtils.isEmpty(chat.chatActivityEnterView.getFieldText())) {
            msgInput.setText(chat.chatActivityEnterView.getFieldText().toString());
        }
        layout.addView(msgInput);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        EditText countInput = makeEditText(activity, "Count (e.g. 10)", false);
        countInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        countInput.setText("10");
        EditText delayInput = makeEditText(activity, "Delay sec (1.5 safe)", false);
        delayInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        delayInput.setText("1.5");
        row.addView(countInput, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));
        row.addView(delayInput, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 8, 0, 0, 0));
        layout.addView(row);

        CheckBox mixCheck = makeCheckBox(activity, "Mixed Text Mode (split by comma or new line)", true);
        CheckBox randomCheck = makeCheckBox(activity, "Randomize mix order (unchecked = sequential)", true);
        CheckBox silentCheck = makeCheckBox(activity, "Send silently (no notification sound)", false);
        layout.addView(mixCheck);
        layout.addView(randomCheck);
        layout.addView(silentCheck);

        TextView note = new TextView(activity);
        note.setText("Default 1.5s delay is Telegram flood-safe. Keep >= 1.0s for large counts.");
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        note.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        note.setPadding(0, AndroidUtilities.dp(6), 0, 0);
        layout.addView(note);

        new AlertDialog.Builder(activity)
                .setTitle("Auto Sender (Spam & Mix)")
                .setView(scroll)
                .setPositiveButton("Start", (d, w) -> {
                    String raw = msgInput.getText().toString().trim();
                    if (raw.isEmpty()) {
                        toast(activity, "Enter at least one message");
                        return;
                    }
                    int count = parseIntSafe(countInput.getText().toString(), 5);
                    if (count < 1) count = 1;
                    if (count > 500) count = 500;

                    double delaySec = parseDoubleSafe(delayInput.getText().toString(), 1.5);
                    if (delaySec < 0.3) delaySec = 0.3;
                    long delayMs = (long) (delaySec * 1000L);

                    List<String> pool = parseMessagePool(raw, mixCheck.isChecked());
                    if (pool.isEmpty()) {
                        toast(activity, "No valid text found");
                        return;
                    }
                    startAutoSendJob(chat, pool, count, delayMs, randomCheck.isChecked(), !silentCheck.isChecked());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static List<String> parseMessagePool(String raw, boolean mixed) {
        List<String> pool = new ArrayList<>();
        if (!mixed) {
            pool.add(raw);
            return pool;
        }
        String[] parts = raw.split("[,\\n]+");
        for (String p : parts) {
            String trimmed = p.trim();
            if (!trimmed.isEmpty()) {
                pool.add(trimmed);
            }
        }
        if (pool.isEmpty()) {
            pool.add(raw);
        }
        return pool;
    }

    private static void startAutoSendJob(ChatActivity chat, List<String> pool, int totalCount, long delayMs, boolean randomOrder, boolean notify) {
        final long dialogId = chat.getDialogId();
        final int account = chat.getCurrentAccount();

        ActiveJob old = activeJobs.remove(dialogId);
        if (old != null) old.cancel();

        final ActiveJob job = new ActiveJob();
        job.total = totalCount;
        job.label = "Auto Sender";
        activeJobs.put(dialogId, job);
        updateHeaderBadge(chat);

        final Random rnd = new Random();
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (job.cancelled.get() || job.sent >= totalCount) {
                activeJobs.remove(dialogId);
                updateHeaderBadge(chat);
                if (!job.cancelled.get() && chat.getParentActivity() != null) {
                    toast(chat.getParentActivity(), "Sent " + job.sent + " messages");
                }
                return;
            }
            String text = randomOrder
                    ? pool.get(rnd.nextInt(pool.size()))
                    : pool.get(job.sent % pool.size());

            SendMessagesHelper.getInstance(account).sendMessage(
                    SendMessagesHelper.SendMessageParams.of(text, dialogId, null, null, null, false, null, null, null, notify, 0, 0, null, false)
            );
            job.sent++;
            updateHeaderBadge(chat);

            if (job.sent < totalCount && !job.cancelled.get()) {
                job.pendingRunnable = step[0];
                mainHandler.postDelayed(step[0], delayMs);
            } else {
                activeJobs.remove(dialogId);
                updateHeaderBadge(chat);
                if (chat.getParentActivity() != null) {
                    toast(chat.getParentActivity(), "Completed: " + job.sent + " sent");
                }
            }
        };
        mainHandler.post(step[0]);
    }

    // ==================== CATEGORY 2: MULTI-POST & STORIES ====================

    private static void showMultiPostMenu(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_dialogBackground));
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(16));
        scroll.addView(box);

        HeaderCell hdr = new HeaderCell(activity);
        hdr.setText("Multi-Post & Stories");
        box.addView(hdr);

        final BottomSheet[] sheetHolder = new BottomSheet[1];

        TextCheckCell storyUnlock = new TextCheckCell(activity);
        storyUnlock.setTextAndCheck("Unlimited Stories (Bypass Client Limits)", DetorConfig.isMultiStoryUnlock(), true);
        storyUnlock.setOnClickListener(v -> {
            boolean nv = !storyUnlock.isChecked();
            storyUnlock.setChecked(nv);
            DetorConfig.setMultiStoryUnlock(nv);
            toast(activity, nv ? "Multi-story client limit unlocked" : "Default story limit restored");
        });
        box.addView(storyUnlock);

        box.addView(makeActionRow(activity, "Multi-Chat Broadcaster", "Send single or mixed post to multiple chats/groups/channels", v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            showMultiChatBroadcaster(chat);
        }));

        box.addView(makeActionRow(activity, "Schedule Multi-Post (Current Chat)", "Queue multiple scheduled posts at fixed intervals", v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            showScheduledMultiPostDialog(chat);
        }));

        BottomSheet.Builder b = new BottomSheet.Builder(activity);
        b.setCustomView(scroll);
        sheetHolder[0] = b.show();
    }

    private static void showMultiChatBroadcaster(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        final int account = chat.getCurrentAccount();
        MessagesController mc = MessagesController.getInstance(account);
        ArrayList<TLRPC.Dialog> allDialogs = new ArrayList<>(mc.getAllDialogs());

        final ArrayList<Long> dialogIds = new ArrayList<>();
        final ArrayList<String> dialogNames = new ArrayList<>();
        for (int i = 0; i < allDialogs.size() && dialogIds.size() < 60; i++) {
            TLRPC.Dialog d = allDialogs.get(i);
            if (d == null || d.id == 0) continue;
            String name = null;
            if (DialogObject.isUserDialog(d.id)) {
                TLRPC.User u = mc.getUser(d.id);
                if (u != null && !u.deleted) name = "[User] " + UserObject.getUserName(u);
            } else if (DialogObject.isChatDialog(d.id)) {
                TLRPC.Chat c = mc.getChat(-d.id);
                if (c != null && !c.left && !c.deactivated) {
                    name = (ChatObject.isChannel(c) && !c.megagroup ? "[Ch] " : "[Grp] ") + c.title;
                }
            }
            if (!TextUtils.isEmpty(name)) {
                dialogIds.add(d.id);
                dialogNames.add(name);
            }
        }

        if (dialogIds.isEmpty()) {
            toast(activity, "No chats loaded yet");
            return;
        }

        ScrollView scroll = new ScrollView(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(8), AndroidUtilities.dp(18), AndroidUtilities.dp(10));
        scroll.addView(root);

        EditText postInput = makeEditText(activity, "Post text (separate by --- for rotating mixed posts)", true);
        if (chat.chatActivityEnterView != null && !TextUtils.isEmpty(chat.chatActivityEnterView.getFieldText())) {
            postInput.setText(chat.chatActivityEnterView.getFieldText().toString());
        }
        root.addView(postInput);

        EditText delayInput = makeEditText(activity, "Delay between chats in sec (2.0 recommended)", false);
        delayInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        delayInput.setText("2.0");
        root.addView(delayInput);

        TextView pickLabel = new TextView(activity);
        pickLabel.setText("Select target chats (" + dialogIds.size() + " recent):");
        pickLabel.setTypeface(Typeface.DEFAULT_BOLD);
        pickLabel.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        pickLabel.setPadding(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(6));
        root.addView(pickLabel);

        final ArrayList<CheckBox> checks = new ArrayList<>();
        for (int i = 0; i < dialogIds.size(); i++) {
            CheckBox cb = makeCheckBox(activity, dialogNames.get(i), dialogIds.get(i) == chat.getDialogId());
            checks.add(cb);
            root.addView(cb);
        }

        new AlertDialog.Builder(activity)
                .setTitle("Multi-Chat Broadcaster")
                .setView(scroll)
                .setPositiveButton("Broadcast", (d, w) -> {
                    String raw = postInput.getText().toString().trim();
                    if (raw.isEmpty()) {
                        toast(activity, "Enter post text first");
                        return;
                    }
                    ArrayList<Long> targets = new ArrayList<>();
                    for (int i = 0; i < checks.size(); i++) {
                        if (checks.get(i).isChecked()) {
                            targets.add(dialogIds.get(i));
                        }
                    }
                    if (targets.isEmpty()) {
                        toast(activity, "Select at least 1 chat");
                        return;
                    }
                    List<String> variants = new ArrayList<>();
                    for (String part : raw.split("---")) {
                        if (!part.trim().isEmpty()) variants.add(part.trim());
                    }
                    if (variants.isEmpty()) variants.add(raw);

                    long delayMs = (long) (Math.max(1.0, parseDoubleSafe(delayInput.getText().toString(), 2.0)) * 1000L);
                    startBroadcastJob(chat, targets, variants, delayMs);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void startBroadcastJob(ChatActivity chat, ArrayList<Long> targets, List<String> variants, long delayMs) {
        final long hostDialogId = chat.getDialogId();
        final int account = chat.getCurrentAccount();

        ActiveJob old = activeJobs.remove(hostDialogId);
        if (old != null) old.cancel();

        final ActiveJob job = new ActiveJob();
        job.total = targets.size();
        job.label = "Multi-Post";
        activeJobs.put(hostDialogId, job);
        updateHeaderBadge(chat);

        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (job.cancelled.get() || job.sent >= targets.size()) {
                activeJobs.remove(hostDialogId);
                updateHeaderBadge(chat);
                if (!job.cancelled.get() && chat.getParentActivity() != null) {
                    toast(chat.getParentActivity(), "Broadcast done: " + job.sent + " chats");
                }
                return;
            }
            long targetDid = targets.get(job.sent);
            String text = variants.get(job.sent % variants.size());
            SendMessagesHelper.getInstance(account).sendMessage(
                    SendMessagesHelper.SendMessageParams.of(text, targetDid, null, null, null, false, null, null, null, true, 0, 0, null, false)
            );
            job.sent++;
            updateHeaderBadge(chat);

            if (job.sent < targets.size() && !job.cancelled.get()) {
                job.pendingRunnable = step[0];
                mainHandler.postDelayed(step[0], delayMs);
            } else {
                activeJobs.remove(hostDialogId);
                updateHeaderBadge(chat);
                if (chat.getParentActivity() != null) {
                    toast(chat.getParentActivity(), "Broadcast done: " + job.sent + " chats");
                }
            }
        };
        mainHandler.post(step[0]);
    }

    private static void showScheduledMultiPostDialog(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(10));

        EditText postsInput = makeEditText(activity, "Enter multiple posts (1 per line)", true);
        EditText gapMinInput = makeEditText(activity, "Gap between posts in minutes (e.g. 15)", false);
        gapMinInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        gapMinInput.setText("15");
        layout.addView(postsInput);
        layout.addView(gapMinInput);

        new AlertDialog.Builder(activity)
                .setTitle("Schedule Multi-Post")
                .setView(layout)
                .setPositiveButton("Schedule All", (d, w) -> {
                    String[] lines = postsInput.getText().toString().split("\\n");
                    List<String> valid = new ArrayList<>();
                    for (String s : lines) {
                        if (!s.trim().isEmpty()) valid.add(s.trim());
                    }
                    if (valid.isEmpty()) {
                        toast(activity, "Enter at least 1 post");
                        return;
                    }
                    int gapMin = Math.max(1, parseIntSafe(gapMinInput.getText().toString(), 15));
                    int account = chat.getCurrentAccount();
                    long dialogId = chat.getDialogId();
                    int baseTime = ConnectionsManager.getInstance(account).getCurrentTime() + 60;
                    for (int i = 0; i < valid.size(); i++) {
                        int sched = baseTime + (i * gapMin * 60);
                        SendMessagesHelper.getInstance(account).sendMessage(
                                SendMessagesHelper.SendMessageParams.of(valid.get(i), dialogId, null, null, null, false, null, null, null, true, sched, 0, null, false)
                        );
                    }
                    toast(activity, "Scheduled " + valid.size() + " posts!");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==================== CATEGORY 3: TEXT TOOLS & TEMPLATES ====================

    private static void showTextToolsMenu(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_dialogBackground));
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(16));
        scroll.addView(box);

        HeaderCell hdr = new HeaderCell(activity);
        hdr.setText("Text Tools & Templates");
        box.addView(hdr);

        final BottomSheet[] sheetHolder = new BottomSheet[1];

        box.addView(makeActionRow(activity, "Convert Input -> ꜱᴍᴀʟʟᴄᴀᴘꜱ", "Transforms text typed in input box", v -> {
            transformInputText(chat, s -> DetorFontEngine.applyFontSafe(s, DetorFontEngine.FONT_SMALLCAPS));
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
        }));
        box.addView(makeActionRow(activity, "Convert Input -> 𝗕𝗼𝗹𝗱 𝗦𝘁𝘆𝗹𝗶𝘀𝗵", "Unicode bold font (links & @mentions safe)", v -> {
            transformInputText(chat, s -> DetorFontEngine.applyFontSafe(s, DetorFontEngine.FONT_BOLD));
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
        }));
        box.addView(makeActionRow(activity, "Convert Input -> 𝙼𝚘𝚗𝚘𝚜𝚙𝚊𝚌𝚎", "Unicode monospace font", v -> {
            transformInputText(chat, s -> DetorFontEngine.applyFontSafe(s, DetorFontEngine.FONT_MONO));
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
        }));
        box.addView(makeActionRow(activity, "Convert Input -> 𝒮𝒸𝓇𝒾𝓅𝓉 / 𝔻𝕠𝕦𝕓𝕝𝕖", "Choose Script, Italic or Double-Struck", v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            final String[] opts = {"𝘐𝘵𝘢𝘭𝘪𝘤", "𝘽𝙤𝙡𝙙 𝙄𝙩𝙖𝙡𝙞𝙘", "𝒮𝒸𝓇𝒾𝓅𝓉", "𝔻𝕠𝕦𝕓𝕝𝕖"};
            final int[] ids = {DetorFontEngine.FONT_ITALIC, DetorFontEngine.FONT_BOLD_ITALIC, DetorFontEngine.FONT_SCRIPT, DetorFontEngine.FONT_DOUBLE};
            new AlertDialog.Builder(activity).setTitle("Convert Input Font").setItems(opts, (d, which) ->
                    transformInputText(chat, s -> DetorFontEngine.applyFontSafe(s, ids[which]))
            ).show();
        }));
        box.addView(makeActionRow(activity, "Reverse Input Text", "Flips text backwards", v -> {
            transformInputText(chat, s -> new StringBuilder(s).reverse().toString());
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
        }));
        box.addView(makeActionRow(activity, "Send Invisible Blank Message", "Choose Telegram-safe blank format (No error)", v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            final String[] modes = {
                    "Invisible Blank (Hangul Filler - Best)",
                    "Invisible Blank (Jungseong Filler)",
                    "Invisible Blank (Combining Joiner)",
                    "Invisible Spoiler Dot"
            };
            new AlertDialog.Builder(activity)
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
        }));
        box.addView(makeActionRow(activity, "Quick Saved Templates", "Save, insert, delete & 1-tap send frequent replies", v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            showTemplatesDialog(chat);
        }));

        BottomSheet.Builder b = new BottomSheet.Builder(activity);
        b.setCustomView(scroll);
        sheetHolder[0] = b.show();
    }

    private interface TextTransform {
        String apply(String in);
    }

    private static void transformInputText(ChatActivity chat, TextTransform fn) {
        Activity activity = chat.getParentActivity();
        if (chat.chatActivityEnterView == null) return;
        CharSequence cur = chat.chatActivityEnterView.getFieldText();
        if (TextUtils.isEmpty(cur)) {
            toast(activity, "Type some text in the chat box first");
            return;
        }
        chat.chatActivityEnterView.setFieldText(fn.apply(cur.toString()));
    }

    private static void showTemplatesDialog(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        List<String> templates = DetorConfig.getTemplates();
        String[] items = new String[templates.size() + 1];
        items[0] = "+ Add New Template";
        for (int i = 0; i < templates.size(); i++) {
            items[i + 1] = templates.get(i);
        }

        new AlertDialog.Builder(activity)
                .setTitle("Quick Templates (Tap to Use)")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        EditText input = makeEditText(activity, "Enter template text", true);
                        LinearLayout pad = new LinearLayout(activity);
                        pad.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);
                        pad.addView(input, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                        new AlertDialog.Builder(activity)
                                .setTitle("New Quick Template")
                                .setView(pad)
                                .setPositiveButton("Save", (d2, w2) -> {
                                    String t = input.getText().toString().trim();
                                    if (!t.isEmpty()) {
                                        DetorConfig.addTemplate(t);
                                        toast(activity, "Template saved");
                                    }
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    } else {
                        final String selected = templates.get(which - 1);
                        new AlertDialog.Builder(activity)
                                .setTitle("Template Action")
                                .setMessage(selected)
                                .setPositiveButton("Send Now", (d2, w2) -> SendMessagesHelper.getInstance(chat.getCurrentAccount()).sendMessage(
                                        SendMessagesHelper.SendMessageParams.of(selected, chat.getDialogId(), null, null, null, false, null, null, null, true, 0, 0, null, false)
                                ))
                                .setNeutralButton("Insert in Box", (d2, w2) -> {
                                    if (chat.chatActivityEnterView != null) {
                                        chat.chatActivityEnterView.setFieldText(selected);
                                    }
                                })
                                .setNegativeButton("Delete", (d2, w2) -> {
                                    DetorConfig.removeTemplate(selected);
                                    toast(activity, "Deleted");
                                })
                                .show();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ==================== CATEGORY 4: CHAT UTILITIES ====================

    private static void showUtilitiesMenu(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_dialogBackground));
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(16));
        scroll.addView(box);

        HeaderCell hdr = new HeaderCell(activity);
        hdr.setText("Chat Utilities");
        box.addView(hdr);

        final BottomSheet[] sheetHolder = new BottomSheet[1];

        box.addView(makeActionRow(activity, "Jump to First Message", "Scroll directly to message #1", v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            chat.scrollToMessageId(1, 0, true, 0, true, 0);
        }));

        box.addView(makeActionRow(activity, "Purge My Recent Messages", "Delete your last N messages in this chat", v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            showPurgeDialog(chat);
        }));

        box.addView(makeActionRow(activity, "Mention Active Members", "Insert @usernames of recent chatters into box", v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            mentionRecentMembers(chat);
        }));

        box.addView(makeActionRow(activity, "Copy Chat / User ID", "Current ID: " + chat.getDialogId(), v -> {
            AndroidUtilities.addToClipboard(String.valueOf(chat.getDialogId()));
            toast(activity, "Copied ID: " + chat.getDialogId());
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
        }));

        BottomSheet.Builder b = new BottomSheet.Builder(activity);
        b.setCustomView(scroll);
        sheetHolder[0] = b.show();
    }

    private static void showPurgeDialog(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;

        final String[] labels = {"Last 5 of my messages", "Last 15 of my messages", "Last 30 of my messages", "Last 50 of my messages"};
        final int[] limits = {5, 15, 30, 50};

        new AlertDialog.Builder(activity)
                .setTitle("Purge My Messages")
                .setItems(labels, (d, which) -> {
                    int limit = limits[which];
                    ArrayList<Integer> ids = new ArrayList<>();
                    if (chat.messages != null) {
                        for (int i = 0; i < chat.messages.size() && ids.size() < limit; i++) {
                            MessageObject m = chat.messages.get(i);
                            if (m != null && m.isOutOwner() && m.getId() > 0) {
                                ids.add(m.getId());
                            }
                        }
                    }
                    if (ids.isEmpty()) {
                        toast(activity, "No loaded outgoing messages found");
                        return;
                    }
                    long dialogId = chat.getDialogId();
                    int account = chat.getCurrentAccount();
                    if (dialogId < 0 && ChatObject.isChannel(MessagesController.getInstance(account).getChat(-dialogId))) {
                        TLRPC.TL_channels_deleteMessages req = new TLRPC.TL_channels_deleteMessages();
                        req.channel = MessagesController.getInstance(account).getInputChannel(-dialogId);
                        req.id.addAll(ids);
                        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() ->
                                toast(activity, err == null ? "Purged " + ids.size() + " messages" : "Error: " + err.text)
                        ));
                    } else {
                        TLRPC.TL_messages_deleteMessages req = new TLRPC.TL_messages_deleteMessages();
                        req.revoke = true;
                        req.id.addAll(ids);
                        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() ->
                                toast(activity, err == null ? "Purged " + ids.size() + " messages" : "Error: " + err.text)
                        ));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void mentionRecentMembers(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null || chat.chatActivityEnterView == null || chat.messages == null) return;

        MessagesController mc = MessagesController.getInstance(chat.getCurrentAccount());
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        for (int i = 0; i < chat.messages.size() && tags.size() < 20; i++) {
            MessageObject m = chat.messages.get(i);
            if (m == null || m.isOutOwner()) continue;
            long fromId = m.getFromChatId();
            if (fromId > 0) {
                TLRPC.User u = mc.getUser(fromId);
                if (u != null && !u.bot && !u.deleted) {
                    String uname = UserObject.getPublicUsername(u);
                    if (!TextUtils.isEmpty(uname)) {
                        tags.add("@" + uname);
                    }
                }
            }
        }
        if (tags.isEmpty()) {
            toast(activity, "No recent @usernames found in loaded chat");
            return;
        }
        String joined = TextUtils.join(" ", tags);
        CharSequence existing = chat.chatActivityEnterView.getFieldText();
        String finalTxt = TextUtils.isEmpty(existing) ? joined : existing + " " + joined;
        chat.chatActivityEnterView.setFieldText(finalTxt);
        toast(activity, "Inserted " + tags.size() + " mentions");
    }

    // ==================== CATEGORY 5: QUICK GHOST (PER-CHAT + GLOBAL) ====================

    private static void showQuickGhostSheet(final ChatActivity chat) {
        Activity activity = chat.getParentActivity();
        if (activity == null) return;
        final long did = chat.getDialogId();

        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_dialogBackground));
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(16));
        scroll.addView(box);

        HeaderCell hdr1 = new HeaderCell(activity);
        hdr1.setText("This Chat Only (Override)");
        box.addView(hdr1);
        addQuickToggle(activity, box, "Hide Seen (This Chat Only)", DetorConfig.isChatGhostHideSeen(did),
                v -> DetorConfig.setChatGhostHideSeen(did, v));
        addQuickToggle(activity, box, "Hide Typing (This Chat Only)", DetorConfig.isChatGhostHideTyping(did),
                v -> DetorConfig.setChatGhostHideTyping(did, v));

        HeaderCell hdr2 = new HeaderCell(activity);
        hdr2.setText("Global Ghost Controls");
        box.addView(hdr2);
        addQuickToggle(activity, box, "Hide Seen (Ghost Read)", DetorConfig.isHideSeen(), DetorConfig::setHideSeen);
        addQuickToggle(activity, box, "Hide Typing / Recording", DetorConfig.isHideTyping(), DetorConfig::setHideTyping);
        addQuickToggle(activity, box, "Always Offline", DetorConfig.isAlwaysOffline(), DetorConfig::setAlwaysOffline);
        addQuickToggle(activity, box, "Anonymous Story View", DetorConfig.isAnonStoryView(), DetorConfig::setAnonStoryView);
        addQuickToggle(activity, box, "Anti-Delete + Deleted Tag", DetorConfig.isAntiDelete(), DetorConfig::setAntiDelete);

        BottomSheet.Builder b = new BottomSheet.Builder(activity);
        b.setCustomView(scroll);
        b.show();
    }

    private static void addQuickToggle(Context ctx, LinearLayout parent, String label, boolean init, DetorSettingsSheet.BoolSetter setter) {
        TextCheckCell cell = new TextCheckCell(ctx);
        cell.setTextAndCheck(label, init, true);
        cell.setOnClickListener(v -> {
            boolean nv = !cell.isChecked();
            cell.setChecked(nv);
            setter.set(nv);
        });
        parent.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    // ==================== HELPERS ====================

    private static View makeActionRow(Context ctx, String title, String sub, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(12), AndroidUtilities.dp(20), AndroidUtilities.dp(12));
        row.setBackground(Theme.getSelectorDrawable(false));

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        row.addView(t);

        if (!TextUtils.isEmpty(sub)) {
            TextView s = new TextView(ctx);
            s.setText(sub);
            s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            s.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
            row.addView(s);
        }
        row.setOnClickListener(click);
        return row;
    }

    private static EditText makeEditText(Context ctx, String hint, boolean multiline) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        et.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        et.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        et.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        if (multiline) {
            et.setMinLines(3);
            et.setMaxLines(6);
            et.setGravity(Gravity.TOP | Gravity.LEFT);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(10));
        bg.setStroke(AndroidUtilities.dp(1), 0x44888888);
        et.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(10);
        et.setLayoutParams(lp);
        return et;
    }

    private static CheckBox makeCheckBox(Context ctx, String text, boolean checked) {
        CheckBox cb = new CheckBox(ctx);
        cb.setText(text);
        cb.setChecked(checked);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        cb.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        return cb;
    }

    private static int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private static double parseDoubleSafe(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }

    private static void toast(Context ctx, String msg) {
        if (ctx != null) {
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
        }
    }
}
