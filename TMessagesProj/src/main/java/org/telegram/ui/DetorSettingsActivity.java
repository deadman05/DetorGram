package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DetorAutoGuard;
import org.telegram.messenger.DetorConfig;
import org.telegram.messenger.DetorFontEngine;
import org.telegram.messenger.DetorVcAudioEngine;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.util.List;

public class DetorSettingsActivity extends BaseFragment {

    public static final int PAGE_MAIN = 0;
    public static final int PAGE_PRIVACY = 1;
    public static final int PAGE_MEDIA = 2;
    public static final int PAGE_AUTOREPLY = 3;
    public static final int PAGE_ANTISPAM = 4;
    public static final int PAGE_UI = 5;
    public static final int PAGE_CALLS = 6;
    public static final int PAGE_SYSTEM = 7;

    private final int page;
    private LinearLayout contentList;

    public DetorSettingsActivity() { this(PAGE_MAIN); }

    public DetorSettingsActivity(int page) {
        super();
        this.page = page;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(getPageTitle());
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        contentList = new LinearLayout(context);
        contentList.setOrientation(LinearLayout.VERTICAL);
        contentList.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(34));
        scroll.addView(contentList, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        rebuildContent(context);
        fragmentView = scroll;
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (contentList != null && getContext() != null) {
            rebuildContent(getContext());
        }
    }

    private String getPageTitle() {
        switch (page) {
            case PAGE_PRIVACY: return "Ghost & Privacy";
            case PAGE_MEDIA: return "Speed, Media & History";
            case PAGE_AUTOREPLY: return "Auto-Reply (Away)";
            case PAGE_ANTISPAM: return "Smart Anti-Spam";
            case PAGE_UI: return "Chats, Pins & Appearance";
            case PAGE_CALLS: return "Voice Studio & Calls";
            case PAGE_SYSTEM: return "Backup, Icons & Updates";
            default: return "DetorGram Settings";
        }
    }

    private String getAccountDisplayLabel() {
        TLRPC.User u = UserConfig.getInstance(currentAccount).getCurrentUser();
        if (u == null) return "Account #" + (currentAccount + 1);
        String name = UserObject.getUserName(u);
        String uname = UserObject.getPublicUsername(u);
        return TextUtils.isEmpty(uname) ? name : (name + " (@" + uname + ")");
    }

    private void rebuildContent(Context ctx) {
        contentList.removeAllViews();
        switch (page) {
            case PAGE_MAIN: buildMainPage(ctx); break;
            case PAGE_PRIVACY: buildPrivacyPage(ctx); break;
            case PAGE_MEDIA: buildMediaPage(ctx); break;
            case PAGE_AUTOREPLY: buildAutoReplyPage(ctx); break;
            case PAGE_ANTISPAM: buildAntiSpamPage(ctx); break;
            case PAGE_UI: buildUiPage(ctx); break;
            case PAGE_CALLS: buildCallsPage(ctx); break;
            case PAGE_SYSTEM: buildSystemPage(ctx); break;
        }
    }

    // ==================== MAIN HUB PAGE (NATIVE VECTOR ICONS) ====================
    private void buildMainPage(Context ctx) {
        LinearLayout banner = new LinearLayout(ctx);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(18));
        GradientDrawable bannerBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2FB8FF, 0xFF6C3BFF, 0xFFA83BFF}
        );
        bannerBg.setCornerRadius(AndroidUtilities.dp(20));
        bannerBg.setStroke(AndroidUtilities.dp(1), 0x44FFFFFF);
        banner.setBackground(bannerBg);
        banner.setElevation(AndroidUtilities.dp(6));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = AndroidUtilities.dp(16);
        banner.setLayoutParams(blp);

        banner.addView(DetorUiTools.makeVectorBadge(ctx, R.drawable.msg_instant, 0x33FFFFFF, 0x22000000, 48, 10),
                LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout bCol = new LinearLayout(ctx);
        bCol.setOrientation(LinearLayout.VERTICAL);

        TextView bt = new TextView(ctx);
        bt.setText("DetorGram Pro v" + DetorConfig.VERSION_NAME);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
        bt.setTypeface(Typeface.DEFAULT_BOLD);
        bt.setTextColor(Color.WHITE);
        bCol.addView(bt);

        TextView bs = new TextView(ctx);
        bs.setText(getAccountDisplayLabel());
        bs.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        bs.setTypeface(Typeface.DEFAULT_BOLD);
        bs.setTextColor(0xF0FFFFFF);
        bs.setPadding(0, AndroidUtilities.dp(3), 0, 0);
        bCol.addView(bs);

        TextView bsub = new TextView(ctx);
        bsub.setText("C++ Stealth VC • Speed Boost • Edit History • Free Translate");
        bsub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        bsub.setTextColor(0xCCFFFFFF);
        bsub.setPadding(0, AndroidUtilities.dp(2), 0, 0);
        bCol.addView(bsub);

        banner.addView(bCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        contentList.addView(banner);

        LinearLayout secCard = makeSectionCard(ctx, "Core Modules");
        LinearLayout goldCard = DetorMicOverlay.buildGoldMicBoostCard(ctx, null);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        gLp.setMargins(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        secCard.addView(goldCard, gLp);
        secCard.addView(makeNavRow(ctx, R.drawable.msg_voicechat, 0xFFD32F2F, 0xFFFFB300, "Floating ⚡ Mic System Button",
                "Tap to show/hide floating red ⚡ amp overlay on screen", DetorConfig.isFloatingMicButton() ? "ON" : "OFF", true,
                v -> { DetorConfig.setFloatingMicButton(!DetorConfig.isFloatingMicButton()); android.widget.Toast.makeText(ctx, "Floating ⚡ Button: " + (DetorConfig.isFloatingMicButton() ? "ON" : "OFF"), android.widget.Toast.LENGTH_SHORT).show(); }));
        secCard.addView(makeNavRow(ctx, R.drawable.msg_stories_add, 0xFFFF4081, 0xFF7C4DFF, "DetorGram Stories",
                "Free 24h Photo & Video Stories for DetorGram Users", "24H", true,
                v -> DetorStoriesSheet.show(ctx, currentAccount)));
        secCard.addView(makeNavRow(ctx, R.drawable.msg_calls, 0xFFE040FB, 0xFF7B1FA2, "Voice Studio & Calls",
                "500% Boost, 7 Voices, Soundboard, VC Rec, C++ Mic Stealth",
                DetorConfig.isAnyVcFxActive() ? "FX ON" : null, true,
                v -> presentFragment(new DetorSettingsActivity(PAGE_CALLS))));
        secCard.addView(makeNavRow(ctx, R.drawable.msg_customize, 0xFF29B6F6, 0xFF0277BD, "Chats, Pins & Appearance",
                "Header Hub, Auto-Font, 10+ Pins, Seconds Time, Style Bar", null, true,
                v -> presentFragment(new DetorSettingsActivity(PAGE_UI))));
        secCard.addView(makeNavRow(ctx, R.drawable.msg_speed, 0xFF7C4DFF, 0xFF512DA8, "Speed, Media & History",
                "Turbo Download, Edit History, Anti-Delete, Save Restricted",
                DetorConfig.isDownloadBoostEnabled() ? "TURBO" : null, true,
                v -> presentFragment(new DetorSettingsActivity(PAGE_MEDIA))));
        secCard.addView(makeNavRow(ctx, R.drawable.msg_secret, 0xFF00BFA5, 0xFF00796B, "Ghost & Privacy",
                "Hide Seen, Typing, Always Offline, Anon Story", null, false,
                v -> presentFragment(new DetorSettingsActivity(PAGE_PRIVACY))));
        contentList.addView(secCard);

        LinearLayout autoCard = makeSectionCard(ctx, "Per-Account Automation");
        autoCard.addView(makeNavRow(ctx, R.drawable.msg_notifications, 0xFFFFB74D, 0xFFE65100, "Auto-Reply (Away Mode)",
                "Only for " + getAccountDisplayLabel(),
                DetorConfig.isAutoReplyEnabled(currentAccount) ? "ACTIVE" : "OFF", true,
                v -> presentFragment(new DetorSettingsActivity(PAGE_AUTOREPLY))));
        autoCard.addView(makeNavRow(ctx, R.drawable.msg_clear, 0xFFFF5252, 0xFFC62828, "Smart Anti-Spam Guard",
                "3 warnings -> Auto-Block • Per-account",
                DetorConfig.isAntiSpamEnabled(currentAccount) ? "ACTIVE" : "OFF", false,
                v -> presentFragment(new DetorSettingsActivity(PAGE_ANTISPAM))));
        contentList.addView(autoCard);

        LinearLayout sysCard = makeSectionCard(ctx, "Backup, Icons & Updates");
        sysCard.addView(makeNavRow(ctx, R.drawable.msg_settings, 0xFF5C6BC0, 0xFF283593, "System & Backup Tools",
                "JSON Backup/Restore, App Icon Switcher, GitHub Updater", "v" + DetorConfig.VERSION_NAME, false,
                v -> presentFragment(new DetorSettingsActivity(PAGE_SYSTEM))));
        contentList.addView(sysCard);

        LinearLayout devCard = makeSectionCard(ctx, "Developer Credit");
        devCard.addView(makeNavRow(ctx, R.drawable.msg_contacts, 0xFF42A5F5, 0xFF1565C0, "Made by - Detor", "@iTsDetor", null, true,
                v -> Browser.openUrl(getParentActivity(), "https://t.me/iTsDetor")));
        devCard.addView(makeNavRow(ctx, R.drawable.msg_channel, 0xFFAB47BC, 0xFF6A1B9A, "Dev - Channel", "@DetorLab", null, false,
                v -> Browser.openUrl(getParentActivity(), "https://t.me/+FJWj9qdmM3g1MjRl")));
        contentList.addView(devCard);
    }

    // ==================== SYSTEM, BACKUP & UPDATES PAGE ====================
    private void buildSystemPage(Context ctx) {
        LinearLayout backup = makeSectionCard(ctx, "Settings Backup & Restore");
        backup.addView(makeActionRow(ctx, "Export Backup (JSON)",
                "Save all DetorGram toggles, templates & presets to Download/DetorGram_Backup.json", true,
                v -> DetorUiTools.exportSettingsBackup(ctx)));
        backup.addView(makeActionRow(ctx, "Restore Backup (JSON)",
                "Import from Download/DetorGram_Backup.json or pasted JSON", false,
                v -> DetorUiTools.importSettingsBackup(ctx, () -> rebuildContent(ctx))));
        contentList.addView(backup);

        LinearLayout brand = makeSectionCard(ctx, "App Icon & Updates");
        brand.addView(makeActionRow(ctx, "Switch App Icon (All Unlocked)",
                "Switch between DetorGram Default, Vintage, Aqua, Premium, Turbo & Nox", true,
                v -> DetorUiTools.showIconSwitcherDialog(ctx)));
        brand.addView(makeActionRow(ctx, "Check for Updates",
                "Current Version: DetorGram v" + DetorConfig.VERSION_NAME + " • Tap to check latest release", false,
                v -> DetorUiTools.checkGitHubUpdates(ctx)));
        contentList.addView(brand);
    }

    // ==================== CALLS & VC PAGE ====================
    private void buildCallsPage(Context ctx) {
        LinearLayout liveCard = makeSectionCard(ctx, "Live Voice Studio & Self-Test");
        liveCard.addView(makeActionRow(ctx, "Open Live Voice Studio (FX + Soundboard + Rec)",
                "Mic " + DetorConfig.getCallMicBoost() + "% • Speaker " + DetorConfig.getCallSpeakerBoost()
                        + "% • Voice: " + DetorVcAudioEngine.VOICE_NAMES[DetorConfig.getCallVoicePreset()]
                        + " • Glitch: " + DetorVcAudioEngine.GLITCH_NAMES[DetorConfig.getCallGlitchMode()],
                true, v -> DetorVcControlSheet.show(ctx)));
        liveCard.addView(makeActionRow(ctx,
                DetorVcAudioEngine.isSelfTestRunning() ? "Stop Voice Self-Test" : "Test My Voice (5s Headphone Loopback)",
                "Bol kar khud sunen ki active Voice Changer / Glitch / Boost kaisa lag raha hai",
                false, v -> {
                    DetorVcAudioEngine.startVoiceSelfTest(() -> rebuildContent(ctx));
                    rebuildContent(ctx);
                }));
        contentList.addView(liveCard);

        LinearLayout callCard = makeSectionCard(ctx, "Calls & Stealth Controls");
        addSwitch(ctx, callCard, "Mic Blink Off (Real C++ Stealth)", DetorConfig.isCallMicBlinkOff(), DetorConfig::setCallMicBlinkOff, true);
        addSwitch(ctx, callCard, "Ghost Speak (Speak While Muted)", DetorConfig.isCallGhostSpeak(), DetorConfig::setCallGhostSpeak, true);
        addSwitch(ctx, callCard, "Auto-Mute Mic on VC Join", DetorConfig.isCallAutoMuteOnJoin(), DetorConfig::setCallAutoMuteOnJoin, true);
        addSwitch(ctx, callCard, "Use Device Audio (Full Volume)", DetorConfig.isCallUseDeviceAudio(), DetorConfig::setCallUseDeviceAudio, true);
        addSwitch(ctx, callCard, "Device Audio Only (Mute Mic)", DetorConfig.isCallDeviceAudioOnly(), DetorConfig::setCallDeviceAudioOnly, true);
        addSwitch(ctx, callCard, "Unlock 500% Per-User VC Slider", DetorConfig.isCallMaxVol500(), DetorConfig::setCallMaxVol500, true);
        addSwitch(ctx, callCard, "Studio Raw Audio (Disable NS/AEC)", DetorConfig.isCallRawAudio(), DetorConfig::setCallRawAudio, true);
        addSwitch(ctx, callCard, "Live Bass Boost", DetorConfig.isCallBassBoost(), DetorConfig::setCallBassBoost, true);
        addSwitch(ctx, callCard, "Live Echo / Reverb", DetorConfig.isCallEcho(), DetorConfig::setCallEcho, false);
        contentList.addView(callCard);

        LinearLayout fxCard = makeSectionCard(ctx, "Voice Changers & Glitch");
        fxCard.addView(makeActionRow(ctx, "Voice Changer (7 Hindi-Tuned Voices)",
                DetorVcAudioEngine.VOICE_NAMES[DetorConfig.getCallVoicePreset()], true, v -> {
            new AlertDialog.Builder(ctx).setTitle("Select Voice (Hindi-Tuned)")
                    .setItems(DetorVcAudioEngine.VOICE_NAMES, (d, w) -> {
                        DetorConfig.setCallVoicePreset(w);
                        rebuildContent(ctx);
                    }).show();
        }));
        fxCard.addView(makeActionRow(ctx, "Glitch Voice (Ruk-Ruk Kar)",
                DetorVcAudioEngine.GLITCH_NAMES[DetorConfig.getCallGlitchMode()], false, v -> {
            new AlertDialog.Builder(ctx).setTitle("Select Glitch Mode")
                    .setItems(DetorVcAudioEngine.GLITCH_NAMES, (d, w) -> {
                        DetorConfig.setCallGlitchMode(w);
                        rebuildContent(ctx);
                    }).show();
        }));
        contentList.addView(fxCard);
    }

    // ==================== CHATS, PINS & APPEARANCE PAGE ====================
    private void buildUiPage(Context ctx) {
        LinearLayout card = makeSectionCard(ctx, "Chat Studio, Pins & Timestamps");
        addSwitch(ctx, card, "Show Header Chat Studio Button", DetorConfig.isShowChatFab(), DetorConfig::setShowChatFab, true);
        addSwitch(ctx, card, "Show Live Active-Style Warning Bar", DetorConfig.isShowActiveStyleBar(), DetorConfig::setShowActiveStyleBar, true);
        addSwitch(ctx, card, "Unlimited 10+ Chat Pins (Local)", DetorConfig.isUnlimitedPinsEnabled(), DetorConfig::setUnlimitedPinsEnabled, true);
        addSwitch(ctx, card, "Show Exact Seconds in Timestamp", DetorConfig.isShowSecondsTimestamp(), DetorConfig::setShowSecondsTimestamp, true);
        addSwitch(ctx, card, "Show User / Chat ID & DC", DetorConfig.isShowIdDc(), DetorConfig::setShowIdDc, true);
        addSwitch(ctx, card, "Confirm Before Call", DetorConfig.isConfirmCall(), DetorConfig::setConfirmCall, true);
        addSwitch(ctx, card, "Hide Home Stories Bar", DetorConfig.isHideStoriesBar(), DetorConfig::setHideStoriesBar, true);
        addSwitch(ctx, card, "Forward Without Quote Default", DetorConfig.isForwardNoQuote(), DetorConfig::setForwardNoQuote, false);
        contentList.addView(card);

        final String[] dtLabels = {"Default Reaction", "Reply to Message", "Copy Text", "Save to Saved Messages", "Quick Repeat"};
        int dtIdx = Math.max(0, Math.min(dtLabels.length - 1, DetorConfig.getDoubleTapAction()));

        LinearLayout adv = makeSectionCard(ctx, "Default Auto-Font, Translate & Gestures");
        adv.addView(makeActionRow(ctx, "Default Outgoing Font (All Chats)",
                DetorFontEngine.getFontName(DetorConfig.getAutoFont()), true, v -> {
            new AlertDialog.Builder(ctx).setTitle("Select Outgoing Font")
                    .setItems(DetorFontEngine.FONT_NAMES, (d, w) -> {
                        DetorConfig.setAutoFont(w);
                        rebuildContent(ctx);
                    }).show();
        }));
        adv.addView(makeActionRow(ctx, "Message Double-Tap Action", dtLabels[dtIdx], true, v -> {
            new AlertDialog.Builder(ctx).setTitle("Double-Tap Action")
                    .setItems(dtLabels, (d, w) -> {
                        DetorConfig.setDoubleTapAction(w);
                        rebuildContent(ctx);
                    }).show();
        }));
        adv.addView(makeActionRow(ctx, "Free Translator Default Language",
                "Target code: " + DetorConfig.getTranslateTargetLang().toUpperCase(), true, v -> {
            final String[] names = {"Hindi (hi)", "English (en)", "Urdu (ur)", "Bengali (bn)", "Marathi (mr)", "Tamil (ta)"};
            final String[] codes = {"hi", "en", "ur", "bn", "mr", "ta"};
            new AlertDialog.Builder(ctx).setTitle("Default Translate Language")
                    .setItems(names, (d, w) -> {
                        DetorConfig.setTranslateTargetLang(codes[w]);
                        rebuildContent(ctx);
                    }).show();
        }));
        adv.addView(makeActionRow(ctx, "Local Pinned Chats (This Account)",
                DetorConfig.getLocalPinCount(currentAccount) + " extra chats pinned beyond Telegram limit", false,
                v -> toast(ctx, "Pin any chat normally — 10+ pins save automatically!")));
        contentList.addView(adv);
    }

    // ==================== SPEED, MEDIA & HISTORY PAGE ====================
    private void buildMediaPage(Context ctx) {
        LinearLayout card = makeSectionCard(ctx, "Turbo Download, Edit History & Bypass");
        addSwitch(ctx, card, "Download Speed Boost (Multi-Thread Turbo)", DetorConfig.isDownloadBoostEnabled(), DetorConfig::setDownloadBoostEnabled, true);
        addSwitch(ctx, card, "Local Message Edit History (AyuGram Style)", DetorConfig.isEditHistoryEnabled(), DetorConfig::setEditHistoryEnabled, true);
        addSwitch(ctx, card, "Anti-Delete + Deleted Tag", DetorConfig.isAntiDelete(), DetorConfig::setAntiDelete, true);
        addSwitch(ctx, card, "Save Restricted (Users, Channels & Bots)", DetorConfig.isSaveRestricted(), DetorConfig::setSaveRestricted, true);
        addSwitch(ctx, card, "View-Once Save & Screenshot", DetorConfig.isViewOnceSave(), DetorConfig::setViewOnceSave, true);
        addSwitch(ctx, card, "Hide Sponsored Ads", DetorConfig.isHideSponsored(), DetorConfig::setHideSponsored, true);
        addSwitch(ctx, card, "Multi-Story Limit Bypass", DetorConfig.isMultiStoryUnlock(), DetorConfig::setMultiStoryUnlock, false);
        contentList.addView(card);
    }

    private void buildPrivacyPage(Context ctx) {
        LinearLayout card = makeSectionCard(ctx, "Ghost Mode Toggles");
        addSwitch(ctx, card, "Hide Seen (Ghost Read)", DetorConfig.isHideSeen(), DetorConfig::setHideSeen, true);
        addSwitch(ctx, card, "Hide Typing / Recording", DetorConfig.isHideTyping(), DetorConfig::setHideTyping, true);
        addSwitch(ctx, card, "Always Offline", DetorConfig.isAlwaysOffline(), DetorConfig::setAlwaysOffline, true);
        addSwitch(ctx, card, "Anonymous Story View", DetorConfig.isAnonStoryView(), DetorConfig::setAnonStoryView, false);
        contentList.addView(card);
    }

    private void buildAutoReplyPage(Context ctx) {
        contentList.addView(makeAccountScopeBanner(ctx, 0xFFFF9800, 0xFFE65100));
        LinearLayout card = makeSectionCard(ctx, "Away Auto-Reply");
        addSwitch(ctx, card, "Enable Auto-Reply (This Account)", DetorConfig.isAutoReplyEnabled(currentAccount), v -> {
            DetorConfig.setAutoReplyEnabled(currentAccount, v);
            toast(ctx, v ? "Auto-Reply ON for " + getAccountDisplayLabel() : "Auto-Reply OFF");
        }, true);
        addSwitch(ctx, card, "Only When App in Background (Away)", DetorConfig.isAutoReplyBgOnly(currentAccount),
                v -> DetorConfig.setAutoReplyBgOnly(currentAccount, v), true);
        addSwitch(ctx, card, "Non-Contacts Only", DetorConfig.isAutoReplyNonContactsOnly(currentAccount),
                v -> DetorConfig.setAutoReplyNonContactsOnly(currentAccount, v), false);
        contentList.addView(card);

        LinearLayout cfg = makeSectionCard(ctx, "Reply Message & Rules");
        cfg.addView(makeActionRow(ctx, "Away Message Text", DetorConfig.getAutoReplyText(currentAccount), true, v -> showEditDialog(
                ctx, "Edit Away Message", DetorConfig.getAutoReplyText(currentAccount), true, val -> {
                    DetorConfig.setAutoReplyText(currentAccount, val);
                    rebuildContent(ctx);
                }
        )));
        cfg.addView(makeActionRow(ctx, "Cooldown Per User",
                DetorConfig.getAutoReplyCooldownMin(currentAccount) + " minutes", true, v -> {
            final String[] labels = {"5 minutes", "15 minutes", "30 minutes", "1 hour", "6 hours", "24 hours"};
            final int[] mins = {5, 15, 30, 60, 360, 1440};
            new AlertDialog.Builder(ctx).setTitle("Auto-Reply Cooldown").setItems(labels, (d, which) -> {
                DetorConfig.setAutoReplyCooldownMin(currentAccount, mins[which]);
                rebuildContent(ctx);
            }).show();
        }));
        cfg.addView(makeActionRow(ctx, "Whitelisted User IDs",
                TextUtils.isEmpty(DetorConfig.getGuardWhitelist(currentAccount)) ? "None (tap to add)" : DetorConfig.getGuardWhitelist(currentAccount),
                false, v -> showEditDialog(ctx, "Whitelist User IDs (comma separated)", DetorConfig.getGuardWhitelist(currentAccount), false, val -> {
                    DetorConfig.setGuardWhitelist(currentAccount, val);
                    rebuildContent(ctx);
                })));
        contentList.addView(cfg);
    }

    private void buildAntiSpamPage(Context ctx) {
        contentList.addView(makeAccountScopeBanner(ctx, 0xFFFF5252, 0xFFC62828));
        LinearLayout card = makeSectionCard(ctx, "3-Warning Auto-Block Engine");
        addSwitch(ctx, card, "Enable Anti-Spam Guard (This Account)", DetorConfig.isAntiSpamEnabled(currentAccount), v -> {
            DetorConfig.setAntiSpamEnabled(currentAccount, v);
            toast(ctx, v ? "Anti-Spam ON for " + getAccountDisplayLabel() : "Anti-Spam OFF");
        }, true);
        addSwitch(ctx, card, "Ignore Saved Contacts", DetorConfig.isAntiSpamIgnoreContacts(currentAccount),
                v -> DetorConfig.setAntiSpamIgnoreContacts(currentAccount, v), true);
        addSwitch(ctx, card, "Detect Repeated Text Spam", DetorConfig.isAntiSpamRepeatDetect(currentAccount),
                v -> DetorConfig.setAntiSpamRepeatDetect(currentAccount, v), true);
        addSwitch(ctx, card, "Detect Unsolicited Links (t.me / http)", DetorConfig.isAntiSpamLinkDetect(currentAccount),
                v -> DetorConfig.setAntiSpamLinkDetect(currentAccount, v), false);
        contentList.addView(card);

        LinearLayout rules = makeSectionCard(ctx, "Sensitivity & Messages");
        rules.addView(makeActionRow(ctx, "Flood Sensitivity",
                DetorConfig.getAntiSpamThreshold(currentAccount) + " msgs / 8 sec = 1 Strike", true, v -> {
            final String[] labels = {"Strict (4 msgs / 8s)", "Balanced (5 msgs / 8s)", "Relaxed (8 msgs / 8s)", "Heavy (12 msgs / 8s)"};
            final int[] vals = {4, 5, 8, 12};
            new AlertDialog.Builder(ctx).setTitle("Flood Sensitivity").setItems(labels, (d, which) -> {
                DetorConfig.setAntiSpamThreshold(currentAccount, vals[which]);
                rebuildContent(ctx);
            }).show();
        }));
        rules.addView(makeActionRow(ctx, "Warning Message Template", DetorConfig.getAntiSpamWarnMsg(currentAccount), true,
                v -> showEditDialog(ctx, "Warning Msg ({count}, {reason})", DetorConfig.getAntiSpamWarnMsg(currentAccount), true, val -> {
                    DetorConfig.setAntiSpamWarnMsg(currentAccount, val);
                    rebuildContent(ctx);
                })));
        rules.addView(makeActionRow(ctx, "Final Auto-Block Message", DetorConfig.getAntiSpamBlockMsg(currentAccount), false,
                v -> showEditDialog(ctx, "Block Notice ({reason})", DetorConfig.getAntiSpamBlockMsg(currentAccount), true, val -> {
                    DetorConfig.setAntiSpamBlockMsg(currentAccount, val);
                    rebuildContent(ctx);
                })));
        contentList.addView(rules);

        LinearLayout logs = makeSectionCard(ctx, "Logs & Reset");
        logs.addView(makeActionRow(ctx, "View Auto-Blocked Spammers Log",
                DetorConfig.getSpamLog(currentAccount).size() + " blocked on this account", true, v -> {
            List<String> list = DetorConfig.getSpamLog(currentAccount);
            String msg = list.isEmpty() ? "No spammers blocked yet." : TextUtils.join("\n\n", list);
            new AlertDialog.Builder(ctx).setTitle("Anti-Spam Log").setMessage(msg)
                    .setPositiveButton("OK", null)
                    .setNeutralButton("Clear", (d, w) -> {
                        DetorConfig.clearSpamLog(currentAccount);
                        rebuildContent(ctx);
                    }).show();
        }));
        logs.addView(makeActionRow(ctx, "Reset Strike Counters", "Clears warning counts for this account", false, v -> {
            DetorAutoGuard.clearSpamMemory(currentAccount);
            toast(ctx, "Warning counters cleared");
        }));
        contentList.addView(logs);
    }

    // ==================== NATIVE VECTOR UI HELPERS ====================
    private View makeAccountScopeBanner(Context ctx, int cStart, int cEnd) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{cStart, cEnd});
        bg.setCornerRadius(AndroidUtilities.dp(14));
        box.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(12);
        box.setLayoutParams(lp);

        TextView tv = new TextView(ctx);
        tv.setText("Specific Account Only: " + getAccountDisplayLabel());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(Color.WHITE);
        box.addView(tv);
        return box;
    }

    private LinearLayout makeSectionCard(Context ctx, String headerTitle) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(18));
        bg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        bg.setStroke(AndroidUtilities.dp(1), Theme.isCurrentThemeDark() ? 0x1AFFFFFF : 0x12000000);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(14);
        card.setLayoutParams(lp);
        card.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(6));

        HeaderCell hc = new HeaderCell(ctx);
        hc.setText(headerTitle);
        card.addView(hc);
        return card;
    }

    private View makeNavRow(Context ctx, int iconRes, int cTop, int cBottom, String title, String sub, String statusPill, boolean divider, View.OnClickListener click) {
        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        row.setBackground(Theme.getSelectorDrawable(false));
        ScaleStateListAnimator.apply(row);

        ImageView icon = DetorUiTools.makeVectorBadge(ctx, iconRes, cTop, cBottom, 38, 8);
        row.addView(icon, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        col.addView(t);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.2f);
        s.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        col.addView(s);

        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        if (!TextUtils.isEmpty(statusPill)) {
            boolean active = "ACTIVE".equals(statusPill) || "FX ON".equals(statusPill) || "TURBO".equals(statusPill);
            TextView pill = new TextView(ctx);
            pill.setText(statusPill);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setTextColor(Color.WHITE);
            pill.setPadding(AndroidUtilities.dp(9), AndroidUtilities.dp(4), AndroidUtilities.dp(9), AndroidUtilities.dp(4));
            GradientDrawable pbg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    active ? new int[]{0xFF00C853, 0xFF009688} : new int[]{0xFF5C6BC0, 0xFF3949AB}
            );
            pbg.setCornerRadius(AndroidUtilities.dp(10));
            pill.setBackground(pbg);
            row.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 4, 0));
        }

        TextView chev = new TextView(ctx);
        chev.setText("›");
        chev.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        chev.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        row.addView(chev, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 6, 0, 0, 0));

        row.setOnClickListener(click);
        wrap.addView(row);

        if (divider) {
            View div = new View(ctx);
            div.setBackgroundColor(Theme.isCurrentThemeDark() ? 0x18FFFFFF : 0x10000000);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
            dlp.leftMargin = AndroidUtilities.dp(68);
            wrap.addView(div, dlp);
        }
        return wrap;
    }

    private View makeActionRow(Context ctx, String title, String sub, boolean divider, View.OnClickListener click) {
        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(12), AndroidUtilities.dp(20), AndroidUtilities.dp(12));
        row.setBackground(Theme.getSelectorDrawable(false));

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        row.addView(t);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        s.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        s.setPadding(0, AndroidUtilities.dp(2), 0, 0);
        row.addView(s);

        row.setOnClickListener(click);
        wrap.addView(row);

        if (divider) {
            View div = new View(ctx);
            div.setBackgroundColor(Theme.isCurrentThemeDark() ? 0x18FFFFFF : 0x10000000);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
            dlp.leftMargin = AndroidUtilities.dp(20);
            wrap.addView(div, dlp);
        }
        return wrap;
    }

    private void addSwitch(Context ctx, LinearLayout parent, String title, boolean init, DetorSettingsSheet.BoolSetter setter, boolean divider) {
        TextCheckCell cell = new TextCheckCell(ctx);
        cell.setTextAndCheck(title, init, divider);
        cell.setOnClickListener(v -> {
            boolean nv = !cell.isChecked();
            cell.setChecked(nv);
            setter.set(nv);
        });
        parent.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private interface TextSetter { void onSave(String val); }

    private void showEditDialog(Context ctx, String title, String current, boolean multiline, TextSetter onSave) {
        EditText et = new EditText(ctx);
        et.setText(current);
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        et.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        if (multiline) {
            et.setMinLines(3);
            et.setMaxLines(6);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        }
        LinearLayout box = new LinearLayout(ctx);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);
        box.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Save", (d, w) -> onSave.onSave(et.getText().toString().trim()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void toast(Context ctx, String msg) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
    }
}
