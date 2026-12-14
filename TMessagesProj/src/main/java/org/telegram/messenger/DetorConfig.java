package org.telegram.messenger;

import android.app.Activity;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

public class DetorConfig {

    public static final String VERSION_NAME = "4.0";

    private static SharedPreferences prefs;
    private static Set<String> deletedMessagesCache;
    private static final HashMap<String, Set<Long>> localPinsCache = new HashMap<>();

    private static SharedPreferences getPrefs() {
        if (prefs == null) {
            prefs = ApplicationLoader.applicationContext.getSharedPreferences("detor_config", Activity.MODE_PRIVATE);
        }
        return prefs;
    }

    private static String accKey(int account, String key) {
        long uid = UserConfig.getInstance(account).getClientUserId();
        return (uid != 0 ? ("u" + uid + "_") : ("a" + account + "_")) + key;
    }

    // ==================== 1. PRIVACY & GHOST MODE ====================
    public static boolean isHideSeen() { return getPrefs().getBoolean("hide_seen", false); }
    public static void setHideSeen(boolean v) { getPrefs().edit().putBoolean("hide_seen", v).apply(); }

    public static boolean isHideTyping() { return getPrefs().getBoolean("hide_typing", false); }
    public static void setHideTyping(boolean v) { getPrefs().edit().putBoolean("hide_typing", v).apply(); }

    public static boolean isAlwaysOffline() { return getPrefs().getBoolean("always_offline", false); }
    public static void setAlwaysOffline(boolean v) { getPrefs().edit().putBoolean("always_offline", v).apply(); }

    public static boolean isAnonStoryView() { return getPrefs().getBoolean("anon_story_view", false); }
    public static void setAnonStoryView(boolean v) { getPrefs().edit().putBoolean("anon_story_view", v).apply(); }

    public static boolean isChatGhostHideSeen(long dialogId) {
        return getPrefs().getBoolean("cg_seen_" + dialogId, false);
    }
    public static void setChatGhostHideSeen(long dialogId, boolean v) {
        getPrefs().edit().putBoolean("cg_seen_" + dialogId, v).apply();
    }
    public static boolean isEffectiveHideSeen(long dialogId) {
        return isHideSeen() || (dialogId != 0 && isChatGhostHideSeen(dialogId));
    }

    public static boolean isChatGhostHideTyping(long dialogId) {
        return getPrefs().getBoolean("cg_type_" + dialogId, false);
    }
    public static void setChatGhostHideTyping(long dialogId, boolean v) {
        getPrefs().edit().putBoolean("cg_type_" + dialogId, v).apply();
    }
    public static boolean isEffectiveHideTyping(long dialogId) {
        return isHideTyping() || (dialogId != 0 && isChatGhostHideTyping(dialogId));
    }

    // ==================== 2. ANTI-DELETE, EDIT HISTORY & SPEED ====================
    public static boolean isAntiDelete() { return getPrefs().getBoolean("anti_delete", true); }
    public static void setAntiDelete(boolean v) { getPrefs().edit().putBoolean("anti_delete", v).apply(); }

    public static boolean isEditHistoryEnabled() { return getPrefs().getBoolean("edit_history_enabled", true); }
    public static void setEditHistoryEnabled(boolean v) { getPrefs().edit().putBoolean("edit_history_enabled", v).apply(); }

    public static boolean isDownloadBoostEnabled() { return getPrefs().getBoolean("download_boost_enabled", true); }
    public static void setDownloadBoostEnabled(boolean v) { getPrefs().edit().putBoolean("download_boost_enabled", v).apply(); }

    public static boolean isSaveRestricted() { return getPrefs().getBoolean("save_restricted", true); }
    public static void setSaveRestricted(boolean v) { getPrefs().edit().putBoolean("save_restricted", v).apply(); }

    public static boolean isViewOnceSave() { return getPrefs().getBoolean("view_once_save", true); }
    public static void setViewOnceSave(boolean v) { getPrefs().edit().putBoolean("view_once_save", v).apply(); }

    public static boolean isHideSponsored() { return getPrefs().getBoolean("hide_sponsored", true); }
    public static void setHideSponsored(boolean v) { getPrefs().edit().putBoolean("hide_sponsored", v).apply(); }

    // ==================== 3. POWER-USER & INTERFACE ====================
    public static boolean isShowIdDc() { return getPrefs().getBoolean("show_id_dc", true); }
    public static void setShowIdDc(boolean v) { getPrefs().edit().putBoolean("show_id_dc", v).apply(); }

    public static boolean isShowSecondsTimestamp() { return getPrefs().getBoolean("show_seconds_ts", false); }
    public static void setShowSecondsTimestamp(boolean v) { getPrefs().edit().putBoolean("show_seconds_ts", v).apply(); }

    public static boolean isShowActiveStyleBar() { return getPrefs().getBoolean("show_active_style_bar", true); }
    public static void setShowActiveStyleBar(boolean v) { getPrefs().edit().putBoolean("show_active_style_bar", v).apply(); }

    public static boolean isConfirmCall() { return getPrefs().getBoolean("confirm_call", true); }
    public static void setConfirmCall(boolean v) { getPrefs().edit().putBoolean("confirm_call", v).apply(); }

    public static boolean isHideStoriesBar() { return getPrefs().getBoolean("hide_stories_bar_v2", false); }
    public static void setHideStoriesBar(boolean v) {
        getPrefs().edit().putBoolean("hide_stories_bar_v2", v).apply();
        try {
            NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(NotificationCenter.storiesUpdated);
        } catch (Throwable ignored) {}
    }

    public static boolean isForwardNoQuote() { return getPrefs().getBoolean("forward_no_quote", false); }
    public static void setForwardNoQuote(boolean v) { getPrefs().edit().putBoolean("forward_no_quote", v).apply(); }

    public static boolean isShowChatFab() { return getPrefs().getBoolean("show_chat_fab", true); }
    public static void setShowChatFab(boolean v) { getPrefs().edit().putBoolean("show_chat_fab", v).apply(); }

    public static boolean isMultiStoryUnlock() { return getPrefs().getBoolean("multi_story_unlock", true); }
    public static void setMultiStoryUnlock(boolean v) { getPrefs().edit().putBoolean("multi_story_unlock", v).apply(); }

    public static int getDoubleTapAction() { return getPrefs().getInt("double_tap_action", 0); }
    public static void setDoubleTapAction(int v) { getPrefs().edit().putInt("double_tap_action", v).apply(); }

    public static String getTranslateTargetLang() { return getPrefs().getString("translate_target_lang", "hi"); }
    public static void setTranslateTargetLang(String lang) { getPrefs().edit().putString("translate_target_lang", lang).apply(); }

    // ==================== 4. CHAT AUTO-FONT & TEXT ENGINE ====================
    public static int getAutoFont() { return getPrefs().getInt("auto_font_global", 0); }
    public static void setAutoFont(int f) { getPrefs().edit().putInt("auto_font_global", f).apply(); }

    public static int getChatAutoFont(long dialogId) {
        return getPrefs().getInt("auto_font_chat_" + dialogId, -1);
    }
    public static void setChatAutoFont(long dialogId, int f) {
        if (f < 0) {
            getPrefs().edit().remove("auto_font_chat_" + dialogId).apply();
        } else {
            getPrefs().edit().putInt("auto_font_chat_" + dialogId, f).apply();
        }
    }
    public static int getEffectiveFont(long dialogId) {
        int chatFont = dialogId != 0 ? getChatAutoFont(dialogId) : -1;
        return chatFont >= 0 ? chatFont : getAutoFont();
    }

    public static boolean isAutoBlockquote() { return getPrefs().getBoolean("auto_blockquote", false); }
    public static void setAutoBlockquote(boolean v) { getPrefs().edit().putBoolean("auto_blockquote", v).apply(); }

    public static boolean isAutoSpoiler() { return getPrefs().getBoolean("auto_spoiler", false); }
    public static void setAutoSpoiler(boolean v) { getPrefs().edit().putBoolean("auto_spoiler", v).apply(); }

    public static boolean isAutoReverse() { return getPrefs().getBoolean("auto_reverse", false); }
    public static void setAutoReverse(boolean v) { getPrefs().edit().putBoolean("auto_reverse", v).apply(); }

    public static boolean isAutoMocking() { return getPrefs().getBoolean("auto_mocking", false); }
    public static void setAutoMocking(boolean v) { getPrefs().edit().putBoolean("auto_mocking", v).apply(); }

    public static String getMsgPrefix() { return getPrefs().getString("msg_prefix", ""); }
    public static void setMsgPrefix(String s) { getPrefs().edit().putString("msg_prefix", s != null ? s : "").apply(); }

    public static String getMsgSuffix() { return getPrefs().getString("msg_suffix", ""); }
    public static void setMsgSuffix(String s) { getPrefs().edit().putString("msg_suffix", s != null ? s : "").apply(); }

    public static void clearAllAutoStyles(long dialogId) {
        if (dialogId != 0 && getChatAutoFont(dialogId) >= 0) {
            setChatAutoFont(dialogId, 0);
        } else {
            setAutoFont(0);
        }
        setAutoBlockquote(false);
        setAutoSpoiler(false);
        setAutoReverse(false);
        setAutoMocking(false);
        setMsgPrefix("");
        setMsgSuffix("");
    }

    // ==================== 5. UNLIMITED LOCAL CHAT PINS (10+ PINS) ====================
    public static boolean isUnlimitedPinsEnabled() { return getPrefs().getBoolean("unlimited_pins", true); }
    public static void setUnlimitedPinsEnabled(boolean v) { getPrefs().edit().putBoolean("unlimited_pins", v).apply(); }

    private static synchronized Set<Long> getLocalPinsSet(int account) {
        String key = accKey(account, "local_pins");
        Set<Long> set = localPinsCache.get(key);
        if (set == null) {
            set = new HashSet<>();
            Set<String> raw = getPrefs().getStringSet(key, Collections.emptySet());
            for (String s : raw) {
                try {
                    set.add(Long.parseLong(s));
                } catch (Throwable ignored) {}
            }
            localPinsCache.put(key, set);
        }
        return set;
    }

    public static synchronized boolean isLocalPinned(int account, long dialogId) {
        if (!isUnlimitedPinsEnabled()) return false;
        return getLocalPinsSet(account).contains(dialogId);
    }

    public static synchronized void setLocalPin(int account, long dialogId, boolean pinned) {
        String key = accKey(account, "local_pins");
        Set<Long> set = getLocalPinsSet(account);
        if (pinned) {
            set.add(dialogId);
            getPrefs().edit().putInt(accKey(account, "local_pin_ord_" + dialogId), (int) (System.currentTimeMillis() / 1000L)).apply();
        } else {
            set.remove(dialogId);
            getPrefs().edit().remove(accKey(account, "local_pin_ord_" + dialogId)).apply();
        }
        Set<String> out = new HashSet<>();
        for (Long id : set) out.add(String.valueOf(id));
        getPrefs().edit().putStringSet(key, out).apply();
    }

    public static int getLocalPinOrder(int account, long dialogId) {
        return getPrefs().getInt(accKey(account, "local_pin_ord_" + dialogId), 100000);
    }

    public static synchronized int getLocalPinCount(int account) {
        return getLocalPinsSet(account).size();
    }

    // ==================== 6. CALLS, VC AUDIO ENGINE & SOUNDBOARD ====================
    public static boolean isCallMicBlinkOff() { return getPrefs().getBoolean("call_mic_blink_off", false); }
    public static void setCallMicBlinkOff(boolean v) {
        getPrefs().edit().putBoolean("call_mic_blink_off", v).apply();
        try { org.telegram.messenger.voip.NativeInstance.setDetorMicBlinkOff(v); } catch (Throwable ignored) {}
    }

    public static boolean isCallGhostSpeak() { return getPrefs().getBoolean("call_ghost_speak", false); }
    public static void setCallGhostSpeak(boolean v) {
        getPrefs().edit().putBoolean("call_ghost_speak", v).apply();
        try { org.telegram.messenger.voip.NativeInstance.setDetorGhostSpeak(v); } catch (Throwable ignored) {}
    }

    public static boolean isCallAutoMuteOnJoin() { return getPrefs().getBoolean("call_auto_mute_join", false); }
    public static void setCallAutoMuteOnJoin(boolean v) { getPrefs().edit().putBoolean("call_auto_mute_join", v).apply(); }

    public static boolean isCallUseDeviceAudio() { return getPrefs().getBoolean("call_use_device_audio", false); }
    public static void setCallUseDeviceAudio(boolean v) {
        getPrefs().edit().putBoolean("call_use_device_audio", v).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static boolean isCallDeviceAudioOnly() { return getPrefs().getBoolean("call_device_audio_only", false); }
    public static void setCallDeviceAudioOnly(boolean v) {
        getPrefs().edit().putBoolean("call_device_audio_only", v).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static int getCallDeviceAudioGain() { return getPrefs().getInt("call_device_audio_gain", 150); }
    public static void setCallDeviceAudioGain(int v) {
        getPrefs().edit().putInt("call_device_audio_gain", Math.max(50, Math.min(350, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static int getCallMicBoost() { return getPrefs().getInt("call_mic_boost", 100); }
    public static void setCallMicBoost(int v) {
        getPrefs().edit().putInt("call_mic_boost", Math.max(100, Math.min(500, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static int getCallSpeakerBoost() { return getPrefs().getInt("call_speaker_boost", 100); }
    public static void setCallSpeakerBoost(int v) {
        getPrefs().edit().putInt("call_speaker_boost", Math.max(100, Math.min(500, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static int getCallGlitchMode() { return getPrefs().getInt("call_glitch_mode", 0); }
    public static void setCallGlitchMode(int v) {
        getPrefs().edit().putInt("call_glitch_mode", Math.max(0, Math.min(3, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static int getCallGlitchIntensity() { return getPrefs().getInt("call_glitch_intensity", 55); }
    public static void setCallGlitchIntensity(int v) {
        getPrefs().edit().putInt("call_glitch_intensity", Math.max(20, Math.min(95, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static int getCallVoicePreset() { return getPrefs().getInt("call_voice_preset", 0); }
    public static void setCallVoicePreset(int v) {
        getPrefs().edit().putInt("call_voice_preset", Math.max(0, Math.min(7, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static boolean isCallRawAudio() { return getPrefs().getBoolean("call_raw_audio", false); }
    public static void setCallRawAudio(boolean v) {
        getPrefs().edit().putBoolean("call_raw_audio", v).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static boolean isCallBassBoost() { return getPrefs().getBoolean("call_bass_boost", false); }
    public static void setCallBassBoost(boolean v) {
        getPrefs().edit().putBoolean("call_bass_boost", v).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static boolean isCallEcho() { return getPrefs().getBoolean("call_echo", false); }
    public static void setCallEcho(boolean v) {
        getPrefs().edit().putBoolean("call_echo", v).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static boolean isCallMaxVol500() { return getPrefs().getBoolean("call_max_vol_500", true); }
    public static void setCallMaxVol500(boolean v) { getPrefs().edit().putBoolean("call_max_vol_500", v).apply(); }

    public static String getSoundboardPath(int slot) { return getPrefs().getString("sb_path_" + slot, ""); }
    public static void setSoundboardPath(int slot, String path) { getPrefs().edit().putString("sb_path_" + slot, path != null ? path : "").apply(); }

    public static String getSoundboardName(int slot) { return getPrefs().getString("sb_name_" + slot, "Pad " + (slot + 1)); }
    public static void setSoundboardName(int slot, String name) { getPrefs().edit().putString("sb_name_" + slot, name != null ? name : ("Pad " + (slot + 1))).apply(); }

    public static int getSoundboardGain() { return getPrefs().getInt("sb_gain", 130); }
    public static void setSoundboardGain(int v) {
        getPrefs().edit().putInt("sb_gain", Math.max(40, Math.min(300, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static boolean isSoundboardMuteMic() { return getPrefs().getBoolean("sb_mute_mic", false); }
    public static void setSoundboardMuteMic(boolean v) {
        getPrefs().edit().putBoolean("sb_mute_mic", v).apply();
        DetorVcAudioEngine.syncConfig();
    }

    public static boolean isAnyVcFxActive() {
        return getCallVoicePreset() != 0
                || getCallGlitchMode() != 0
                || getCallMicBoost() > 100
                || getCallSpeakerBoost() > 100
                || isCallUseDeviceAudio()
                || isCallMicBlinkOff()
                || isCallGhostSpeak()
                || isCallBassBoost()
                || isCallEcho()
                || DetorVcAudioEngine.isRecordingVc()
                || DetorVcAudioEngine.isSoundboardPlaying();
    }

    // ==================== 7. AUTO-REPLY (PER ACCOUNT) ====================
    public static boolean isAutoReplyEnabled(int account) { return getPrefs().getBoolean(accKey(account, "ar_enabled"), false); }
    public static void setAutoReplyEnabled(int account, boolean v) { getPrefs().edit().putBoolean(accKey(account, "ar_enabled"), v).apply(); }

    public static boolean isAutoReplyBgOnly(int account) { return getPrefs().getBoolean(accKey(account, "ar_bg_only"), true); }
    public static void setAutoReplyBgOnly(int account, boolean v) { getPrefs().edit().putBoolean(accKey(account, "ar_bg_only"), v).apply(); }

    public static boolean isAutoReplyNonContactsOnly(int account) { return getPrefs().getBoolean(accKey(account, "ar_non_contacts"), false); }
    public static void setAutoReplyNonContactsOnly(int account, boolean v) { getPrefs().edit().putBoolean(accKey(account, "ar_non_contacts"), v).apply(); }

    public static String getAutoReplyText(int account) {
        return getPrefs().getString(accKey(account, "ar_text"), "Hey! I'm currently offline/busy. I'll reply as soon as I'm back.");
    }
    public static void setAutoReplyText(int account, String s) { getPrefs().edit().putString(accKey(account, "ar_text"), s).apply(); }

    public static int getAutoReplyCooldownMin(int account) { return getPrefs().getInt(accKey(account, "ar_cooldown_min"), 30); }
    public static void setAutoReplyCooldownMin(int account, int m) { getPrefs().edit().putInt(accKey(account, "ar_cooldown_min"), m).apply(); }

    // ==================== 8. SMART ANTI-SPAM (PER ACCOUNT) ====================
    public static boolean isAntiSpamEnabled(int account) { return getPrefs().getBoolean(accKey(account, "as_enabled"), false); }
    public static void setAntiSpamEnabled(int account, boolean v) { getPrefs().edit().putBoolean(accKey(account, "as_enabled"), v).apply(); }

    public static boolean isAntiSpamIgnoreContacts(int account) { return getPrefs().getBoolean(accKey(account, "as_ignore_contacts"), true); }
    public static void setAntiSpamIgnoreContacts(int account, boolean v) { getPrefs().edit().putBoolean(accKey(account, "as_ignore_contacts"), v).apply(); }

    public static boolean isAntiSpamLinkDetect(int account) { return getPrefs().getBoolean(accKey(account, "as_link_detect"), true); }
    public static void setAntiSpamLinkDetect(int account, boolean v) { getPrefs().edit().putBoolean(accKey(account, "as_link_detect"), v).apply(); }

    public static boolean isAntiSpamRepeatDetect(int account) { return getPrefs().getBoolean(accKey(account, "as_repeat_detect"), true); }
    public static void setAntiSpamRepeatDetect(int account, boolean v) { getPrefs().edit().putBoolean(accKey(account, "as_repeat_detect"), v).apply(); }

    public static int getAntiSpamThreshold(int account) { return getPrefs().getInt(accKey(account, "as_threshold"), 5); }
    public static void setAntiSpamThreshold(int account, int n) { getPrefs().edit().putInt(accKey(account, "as_threshold"), n).apply(); }

    public static String getAntiSpamWarnMsg(int account) {
        return getPrefs().getString(accKey(account, "as_warn_msg"), "Warning {count}/3 ({reason}): Please stop spamming or you will be automatically blocked.");
    }
    public static void setAntiSpamWarnMsg(int account, String s) { getPrefs().edit().putString(accKey(account, "as_warn_msg"), s).apply(); }

    public static String getAntiSpamBlockMsg(int account) {
        return getPrefs().getString(accKey(account, "as_block_msg"), "Warning 3/3 ({reason}): Spam limit exceeded. You have been automatically blocked.");
    }
    public static void setAntiSpamBlockMsg(int account, String s) { getPrefs().edit().putString(accKey(account, "as_block_msg"), s).apply(); }

    public static String getGuardWhitelist(int account) { return getPrefs().getString(accKey(account, "guard_whitelist"), ""); }
    public static void setGuardWhitelist(int account, String s) { getPrefs().edit().putString(accKey(account, "guard_whitelist"), s).apply(); }

    public static boolean isWhitelisted(int account, long userId) {
        String raw = getGuardWhitelist(account);
        if (raw == null || raw.trim().isEmpty()) return false;
        String target = String.valueOf(userId);
        for (String p : raw.split("[,\\s]+")) {
            if (target.equals(p.trim())) return true;
        }
        return false;
    }

    private static final String LOG_SEP = "\n<<<DETOR_LOG>>>\n";

    public static java.util.List<String> getSpamLog(int account) {
        String raw = getPrefs().getString(accKey(account, "as_block_log"), "");
        java.util.ArrayList<String> list = new java.util.ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            for (String p : raw.split(java.util.regex.Pattern.quote(LOG_SEP))) {
                if (!p.isEmpty()) list.add(p);
            }
        }
        return list;
    }

    public static void addSpamLog(int account, String entry) {
        java.util.List<String> list = getSpamLog(account);
        list.add(0, entry);
        while (list.size() > 50) list.remove(list.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(LOG_SEP);
            sb.append(list.get(i));
        }
        getPrefs().edit().putString(accKey(account, "as_block_log"), sb.toString()).apply();
    }

    public static void clearSpamLog(int account) {
        getPrefs().edit().remove(accKey(account, "as_block_log")).apply();
    }

    // Backward-compatible 0-arg fallbacks
    public static boolean isAutoReplyEnabled() { return isAutoReplyEnabled(UserConfig.selectedAccount); }
    public static void setAutoReplyEnabled(boolean v) { setAutoReplyEnabled(UserConfig.selectedAccount, v); }
    public static boolean isAutoReplyBgOnly() { return isAutoReplyBgOnly(UserConfig.selectedAccount); }
    public static void setAutoReplyBgOnly(boolean v) { setAutoReplyBgOnly(UserConfig.selectedAccount, v); }
    public static boolean isAutoReplyNonContactsOnly() { return isAutoReplyNonContactsOnly(UserConfig.selectedAccount); }
    public static void setAutoReplyNonContactsOnly(boolean v) { setAutoReplyNonContactsOnly(UserConfig.selectedAccount, v); }
    public static String getAutoReplyText() { return getAutoReplyText(UserConfig.selectedAccount); }
    public static void setAutoReplyText(String s) { setAutoReplyText(UserConfig.selectedAccount, s); }
    public static int getAutoReplyCooldownMin() { return getAutoReplyCooldownMin(UserConfig.selectedAccount); }
    public static void setAutoReplyCooldownMin(int m) { setAutoReplyCooldownMin(UserConfig.selectedAccount, m); }
    public static boolean isAntiSpamEnabled() { return isAntiSpamEnabled(UserConfig.selectedAccount); }
    public static void setAntiSpamEnabled(boolean v) { setAntiSpamEnabled(UserConfig.selectedAccount, v); }
    public static boolean isAntiSpamIgnoreContacts() { return isAntiSpamIgnoreContacts(UserConfig.selectedAccount); }
    public static void setAntiSpamIgnoreContacts(boolean v) { setAntiSpamIgnoreContacts(UserConfig.selectedAccount, v); }
    public static boolean isAntiSpamLinkDetect() { return isAntiSpamLinkDetect(UserConfig.selectedAccount); }
    public static void setAntiSpamLinkDetect(boolean v) { setAntiSpamLinkDetect(UserConfig.selectedAccount, v); }
    public static boolean isAntiSpamRepeatDetect() { return isAntiSpamRepeatDetect(UserConfig.selectedAccount); }
    public static void setAntiSpamRepeatDetect(boolean v) { setAntiSpamRepeatDetect(UserConfig.selectedAccount, v); }
    public static int getAntiSpamThreshold() { return getAntiSpamThreshold(UserConfig.selectedAccount); }
    public static void setAntiSpamThreshold(int n) { setAntiSpamThreshold(UserConfig.selectedAccount, n); }
    public static String getAntiSpamWarnMsg() { return getAntiSpamWarnMsg(UserConfig.selectedAccount); }
    public static void setAntiSpamWarnMsg(String s) { setAntiSpamWarnMsg(UserConfig.selectedAccount, s); }
    public static String getAntiSpamBlockMsg() { return getAntiSpamBlockMsg(UserConfig.selectedAccount); }
    public static void setAntiSpamBlockMsg(String s) { setAntiSpamBlockMsg(UserConfig.selectedAccount, s); }
    public static String getGuardWhitelist() { return getGuardWhitelist(UserConfig.selectedAccount); }
    public static void setGuardWhitelist(String s) { setGuardWhitelist(UserConfig.selectedAccount, s); }
    public static boolean isWhitelisted(long userId) { return isWhitelisted(UserConfig.selectedAccount, userId); }
    public static java.util.List<String> getSpamLog() { return getSpamLog(UserConfig.selectedAccount); }
    public static void addSpamLog(String entry) { addSpamLog(UserConfig.selectedAccount, entry); }
    public static void clearSpamLog() { clearSpamLog(UserConfig.selectedAccount); }

    // ==================== 9. QUICK SAVED TEMPLATES ====================
    private static final String TPL_SEP = "\n<<<DETOR_TPL>>>\n";

    public static java.util.List<String> getTemplates() {
        String raw = getPrefs().getString("quick_templates", "");
        java.util.ArrayList<String> list = new java.util.ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            String[] parts = raw.split(java.util.regex.Pattern.quote(TPL_SEP));
            for (String p : parts) {
                if (!p.isEmpty()) list.add(p);
            }
        }
        return list;
    }

    public static void addTemplate(String text) {
        java.util.List<String> list = getTemplates();
        if (!list.contains(text)) {
            list.add(0, text);
            saveTemplates(list);
        }
    }

    public static void removeTemplate(String text) {
        java.util.List<String> list = getTemplates();
        if (list.remove(text)) {
            saveTemplates(list);
        }
    }

    private static void saveTemplates(java.util.List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(TPL_SEP);
            sb.append(list.get(i));
        }
        getPrefs().edit().putString("quick_templates", sb.toString()).apply();
    }

    // ==================== 10. DELETED MESSAGES TRACKER ====================
    private static synchronized void ensureDeletedCache() {
        if (deletedMessagesCache == null) {
            Set<String> saved = getPrefs().getStringSet("deleted_msgs", Collections.emptySet());
            deletedMessagesCache = new HashSet<>(saved);
        }
    }

    public static synchronized void markMessageDeleted(int account, long channelId, int msgId) {
        ensureDeletedCache();
        String key = account + "_" + channelId + "_" + msgId;
        if (deletedMessagesCache.size() > 5000) {
            deletedMessagesCache.clear();
        }
        if (deletedMessagesCache.add(key)) {
            getPrefs().edit().putStringSet("deleted_msgs", new HashSet<>(deletedMessagesCache)).apply();
        }
    }

    public static synchronized boolean isMessageDeleted(int account, long dialogId, int msgId) {
        ensureDeletedCache();
        long channelId = dialogId < 0 ? -dialogId : 0;
        if (deletedMessagesCache.contains(account + "_" + channelId + "_" + msgId)) {
            return true;
        }
        return deletedMessagesCache.contains(account + "_0_" + msgId);
    }

    // ==================== 11. JSON BACKUP & RESTORE ====================
    public static String exportAllToJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("_detorgram_backup", VERSION_NAME);
        JSONObject data = new JSONObject();
        Map<String, ?> all = getPrefs().getAll();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String k = e.getKey();
            if ("deleted_msgs".equals(k)) continue;
            Object v = e.getValue();
            JSONObject item = new JSONObject();
            if (v instanceof Boolean) {
                item.put("t", "b");
                item.put("v", v);
            } else if (v instanceof Integer) {
                item.put("t", "i");
                item.put("v", v);
            } else if (v instanceof Long) {
                item.put("t", "l");
                item.put("v", v);
            } else if (v instanceof String) {
                item.put("t", "s");
                item.put("v", v);
            } else if (v instanceof Set) {
                item.put("t", "set");
                JSONArray arr = new JSONArray();
                for (Object o : (Set<?>) v) arr.put(String.valueOf(o));
                item.put("v", arr);
            } else {
                continue;
            }
            data.put(k, item);
        }
        root.put("data", data);
        return root.toString(2);
    }

    public static int importAllFromJson(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONObject data = root.has("data") ? root.getJSONObject("data") : root;
        SharedPreferences.Editor ed = getPrefs().edit();
        int count = 0;
        Iterator<String> it = data.keys();
        while (it.hasNext()) {
            String k = it.next();
            if ("_detorgram_backup".equals(k)) continue;
            Object raw = data.get(k);
            if (!(raw instanceof JSONObject)) continue;
            JSONObject item = (JSONObject) raw;
            String t = item.optString("t", "");
            if ("b".equals(t)) {
                ed.putBoolean(k, item.getBoolean("v"));
                count++;
            } else if ("i".equals(t)) {
                ed.putInt(k, item.getInt("v"));
                count++;
            } else if ("l".equals(t)) {
                ed.putLong(k, item.getLong("v"));
                count++;
            } else if ("s".equals(t)) {
                ed.putString(k, item.getString("v"));
                count++;
            } else if ("set".equals(t)) {
                JSONArray arr = item.getJSONArray("v");
                Set<String> set = new HashSet<>();
                for (int i = 0; i < arr.length(); i++) set.add(arr.getString(i));
                ed.putStringSet(k, set);
                count++;
            }
        }
        ed.apply();
        localPinsCache.clear();
        DetorVcAudioEngine.syncConfig();
        return count;
    }

    // ==================== v4.5 DETOR-GRAM MIC SYSTEM CONTROLS ====================
    public static boolean isFloatingMicButton() { return getPrefs().getBoolean("floating_mic_btn", true); }
    public static void setFloatingMicButton(boolean v) {
        getPrefs().edit().putBoolean("floating_mic_btn", v).apply();
        try { org.telegram.ui.DetorMicOverlay.refreshVisibility(); } catch (Throwable ignored) {}
    }
    public static boolean isMicAmpMasterOn() { return getPrefs().getBoolean("mic_amp_master_on", true); }
    public static void setMicAmpMasterOn(boolean v) {
        getPrefs().edit().putBoolean("mic_amp_master_on", v).apply();
        DetorVcAudioEngine.syncConfig();
    }
    public static int getMicAmpGain() { return getPrefs().getInt("mic_amp_gain", 50); }
    public static void setMicAmpGain(int v) {
        getPrefs().edit().putInt("mic_amp_gain", Math.max(0, Math.min(100, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }
    public static int getMicAmpVolume() { return getPrefs().getInt("mic_amp_volume", 50); }
    public static void setMicAmpVolume(int v) {
        getPrefs().edit().putInt("mic_amp_volume", Math.max(0, Math.min(100, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }
    public static int getMicAmpBass() { return getPrefs().getInt("mic_amp_bass", 50); }
    public static void setMicAmpBass(int v) {
        getPrefs().edit().putInt("mic_amp_bass", Math.max(0, Math.min(100, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }
    public static int getMicAmpTreble() { return getPrefs().getInt("mic_amp_treble", 50); }
    public static void setMicAmpTreble(int v) {
        getPrefs().edit().putInt("mic_amp_treble", Math.max(0, Math.min(100, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }
    public static int getMicAmpEcho() { return getPrefs().getInt("mic_amp_echo", 0); }
    public static void setMicAmpEcho(int v) {
        getPrefs().edit().putInt("mic_amp_echo", Math.max(0, Math.min(100, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }
    public static int getMicAmpMidsDb() { return getPrefs().getInt("mic_amp_mids_db", 0); }
    public static void setMicAmpMidsDb(int v) {
        getPrefs().edit().putInt("mic_amp_mids_db", Math.max(-12, Math.min(12, v))).apply();
        DetorVcAudioEngine.syncConfig();
    }

}
