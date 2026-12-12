package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DetorConfig;
import org.telegram.messenger.DetorVcAudioEngine;
import org.telegram.messenger.R;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.lang.ref.WeakReference;

public class DetorVcControlSheet {

    private static final int PILL_TAG = 0x44455456;
    private static WeakReference<View> lastHeaderDotRef = new WeakReference<>(null);

    public static View createHeaderButton(final Context ctx) {
        FrameLayout wrap = new FrameLayout(ctx);
        wrap.setClickable(true);
        wrap.setFocusable(true);
        wrap.setContentDescription("DetorGram Voice FX");

        ImageView icon = new ImageView(ctx);
        icon.setImageResource(R.drawable.msg_instant);
        icon.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int p = AndroidUtilities.dp(6);
        icon.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2FB8FF, 0xFF6C3BFF, 0xFFA83BFF}
        );
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(AndroidUtilities.dp(1.2f), 0x88FFFFFF);
        icon.setBackground(bg);
        ScaleStateListAnimator.apply(icon);
        wrap.addView(icon, LayoutHelper.createFrame(30, 30, Gravity.CENTER));

        // Live active FX indicator dot
        View dot = new View(ctx);
        GradientDrawable dbg = new GradientDrawable();
        dbg.setShape(GradientDrawable.OVAL);
        dbg.setColor(0xFFFF3D00);
        dbg.setStroke(AndroidUtilities.dp(1.2f), 0xFF121622);
        dot.setBackground(dbg);
        dot.setVisibility(DetorConfig.isAnyVcFxActive() ? View.VISIBLE : View.GONE);
        wrap.addView(dot, LayoutHelper.createFrame(10, 10, Gravity.TOP | Gravity.RIGHT, 0, 7, 5, 0));
        lastHeaderDotRef = new WeakReference<>(dot);

        wrap.setOnClickListener(v -> show(ctx));
        return wrap;
    }

    public static void refreshHeaderDot() {
        View dot = lastHeaderDotRef.get();
        if (dot != null) {
            AndroidUtilities.runOnUIThread(() -> dot.setVisibility(DetorConfig.isAnyVcFxActive() ? View.VISIBLE : View.GONE));
        }
    }

    public static void attachCallPill(final ViewGroup parent) {
        if (parent == null) return;
        Context ctx = parent.getContext();
        if (ctx == null) return;

        for (int i = 0; i < parent.getChildCount(); i++) {
            Object tag = parent.getChildAt(i).getTag();
            if (tag instanceof Integer && (Integer) tag == PILL_TAG) {
                parent.getChildAt(i).bringToFront();
                return;
            }
        }

        View btn = createHeaderButton(ctx);
        btn.setTag(PILL_TAG);
        int topMargin = Math.max(AndroidUtilities.dp(56), AndroidUtilities.statusBarHeight + AndroidUtilities.dp(52));
        if (parent instanceof FrameLayout) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    AndroidUtilities.dp(42), AndroidUtilities.dp(42), Gravity.TOP | Gravity.RIGHT
            );
            lp.topMargin = topMargin;
            lp.rightMargin = AndroidUtilities.dp(14);
            parent.addView(btn, lp);
        } else {
            parent.addView(btn, LayoutHelper.createFrame(42, 42, Gravity.TOP | Gravity.RIGHT, 0, 58, 14, 0));
        }
        btn.bringToFront();
    }

    public static void show(final Context ctx) {
        if (ctx == null) return;
        DetorVcAudioEngine.syncConfig();

        final ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF0E121D);

        final LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(26));
        scroll.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        BottomSheet.Builder b = new BottomSheet.Builder(ctx);
        b.setApplyBottomPadding(false);
        b.setCustomView(scroll);
        final BottomSheet sheet = b.create();

        rebuildSheet(ctx, root, sheet);
        sheet.show();
    }

    private static void rebuildSheet(Context ctx, LinearLayout root, BottomSheet sheet) {
        root.removeAllViews();
        refreshHeaderDot();

        // Header Banner
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(13), AndroidUtilities.dp(14), AndroidUtilities.dp(13));
        GradientDrawable hbg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2FB8FF, 0xFF6C3BFF, 0xFFA83BFF}
        );
        hbg.setCornerRadius(AndroidUtilities.dp(18));
        hbg.setStroke(AndroidUtilities.dp(1), 0x44FFFFFF);
        header.setBackground(hbg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = AndroidUtilities.dp(12);
        header.setLayoutParams(hlp);

        ImageView hIcon = DetorUiTools.makeVectorBadge(ctx, R.drawable.msg_calls, 0x33FFFFFF, 0x22000000, 38, 8);
        header.addView(hIcon, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout hCol = new LinearLayout(ctx);
        hCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(ctx);
        title.setText("DetorGram Voice Studio v4");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        hCol.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText("500% Boost • 7 Hindi Voices • Soundboard • Rec");
        sub.setTextColor(0xDDFFFFFF);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        hCol.addView(sub);
        header.addView(hCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView resetBtn = new TextView(ctx);
        resetBtn.setText("Reset");
        resetBtn.setTextColor(Color.WHITE);
        resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        resetBtn.setTypeface(Typeface.DEFAULT_BOLD);
        resetBtn.setPadding(AndroidUtilities.dp(11), AndroidUtilities.dp(6), AndroidUtilities.dp(11), AndroidUtilities.dp(6));
        GradientDrawable rbg = new GradientDrawable();
        rbg.setCornerRadius(AndroidUtilities.dp(11));
        rbg.setColor(0x33000000);
        rbg.setStroke(AndroidUtilities.dp(1), 0x55FFFFFF);
        resetBtn.setBackground(rbg);
        resetBtn.setOnClickListener(v -> {
            DetorConfig.setCallMicBoost(100);
            DetorConfig.setCallSpeakerBoost(100);
            DetorConfig.setCallVoicePreset(0);
            DetorConfig.setCallGlitchMode(0);
            DetorConfig.setCallBassBoost(false);
            DetorConfig.setCallEcho(false);
            DetorConfig.setCallRawAudio(false);
            DetorConfig.setCallUseDeviceAudio(false);
            DetorConfig.setCallDeviceAudioOnly(false);
            DetorVcAudioEngine.stopSoundboard();
            Toast.makeText(ctx, "All Voice FX Reset", Toast.LENGTH_SHORT).show();
            rebuildSheet(ctx, root, sheet);
        });
        header.addView(resetBtn);
        root.addView(header);

        // Quick Action Bar: Voice Self-Test (5s) + Secret Local VC Recorder
        LinearLayout quickRow = new LinearLayout(ctx);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qlp.bottomMargin = AndroidUtilities.dp(12);
        quickRow.setLayoutParams(qlp);

        boolean testing = DetorVcAudioEngine.isSelfTestRunning();
        TextView testBtn = makeActionPill(ctx, testing ? "Stop Test..." : "Test My Voice (5s)",
                testing ? 0xFFFF9800 : 0xFF1E88E5, v -> {
                    DetorVcAudioEngine.startVoiceSelfTest(() -> rebuildSheet(ctx, root, sheet));
                    rebuildSheet(ctx, root, sheet);
                });
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        t1.rightMargin = AndroidUtilities.dp(5);
        quickRow.addView(testBtn, t1);

        boolean rec = DetorVcAudioEngine.isRecordingVc();
        TextView recBtn = makeActionPill(ctx, rec ? "■ Stop VC Rec" : "● Record VC (Secret)",
                rec ? 0xFFE53935 : 0xFF00897B, v -> {
                    if (DetorVcAudioEngine.isRecordingVc()) {
                        String path = DetorVcAudioEngine.stopVcRecording();
                        Toast.makeText(ctx, path != null ? ("Saved: " + path) : "Recording stopped", Toast.LENGTH_LONG).show();
                    } else {
                        String path = DetorVcAudioEngine.startVcRecording(ctx);
                        Toast.makeText(ctx, path != null ? "Secret VC Recording Started" : "Storage permission needed", Toast.LENGTH_SHORT).show();
                    }
                    rebuildSheet(ctx, root, sheet);
                });
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        t2.leftMargin = AndroidUtilities.dp(5);
        quickRow.addView(recBtn, t2);
        root.addView(quickRow);

        // 1. Real Volume Boost Card
        LinearLayout volCard = makeDarkCard(ctx, "Real Volume Boost (100% - 500%)");
        addSliderRow(ctx, volCard, "Outgoing Mic Boost (Apni Aawaz)", 100, 500, DetorConfig.getCallMicBoost(), "%",
                val -> { DetorConfig.setCallMicBoost(val); refreshHeaderDot(); });
        addSliderRow(ctx, volCard, "Incoming Speaker Boost (Dusron ki Aawaz)", 100, 500, DetorConfig.getCallSpeakerBoost(), "%",
                val -> { DetorConfig.setCallSpeakerBoost(val); refreshHeaderDot(); });
        root.addView(volCard);

        // 2. 7 Hindi-Tuned Voice Changer Card
        LinearLayout voiceCard = makeDarkCard(ctx, "Voice Changer (7 Hindi-Tuned Voices)");
        HorizontalScrollView vScroll = new HorizontalScrollView(ctx);
        vScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout vRow = new LinearLayout(ctx);
        vRow.setOrientation(LinearLayout.HORIZONTAL);
        vRow.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(4), AndroidUtilities.dp(2), AndroidUtilities.dp(6));
        int activeVoice = DetorConfig.getCallVoicePreset();
        for (int i = 0; i < DetorVcAudioEngine.VOICE_NAMES.length; i++) {
            final int idx = i;
            vRow.addView(makeChip(ctx, DetorVcAudioEngine.VOICE_NAMES[i], idx == activeVoice, 0xFF7C4DFF, v -> {
                DetorConfig.setCallVoicePreset(idx);
                rebuildSheet(ctx, root, sheet);
            }));
        }
        vScroll.addView(vRow);
        voiceCard.addView(vScroll);
        root.addView(voiceCard);

        // 3. In-Call 6-Pad Soundboard Card
        LinearLayout sbCard = makeDarkCard(ctx, "In-Call Soundboard (Tap=Play, Long-Press=Assign)");
        int activeSlot = DetorVcAudioEngine.getActiveSoundboardSlot();
        for (int r = 0; r < 2; r++) {
            LinearLayout padRow = new LinearLayout(ctx);
            padRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams prp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            prp.bottomMargin = AndroidUtilities.dp(8);
            padRow.setLayoutParams(prp);

            for (int c = 0; c < 3; c++) {
                final int slot = r * 3 + c;
                String pPath = DetorConfig.getSoundboardPath(slot);
                boolean hasClip = !TextUtils.isEmpty(pPath);
                boolean playing = (slot == activeSlot);
                TextView pad = new TextView(ctx);
                pad.setText(playing ? ("■ " + DetorConfig.getSoundboardName(slot))
                        : (hasClip ? DetorConfig.getSoundboardName(slot) : ("+ Pad " + (slot + 1))));
                pad.setSingleLine(true);
                pad.setEllipsize(TextUtils.TruncateAt.END);
                pad.setGravity(Gravity.CENTER);
                pad.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                pad.setTypeface(playing || hasClip ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                pad.setTextColor(playing ? Color.WHITE : (hasClip ? 0xFFE3F2FD : 0x88FFFFFF));
                pad.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(10), AndroidUtilities.dp(8), AndroidUtilities.dp(10));
                GradientDrawable pbg = new GradientDrawable();
                pbg.setCornerRadius(AndroidUtilities.dp(12));
                pbg.setColor(playing ? 0xFFFF5252 : (hasClip ? 0xFF283556 : 0xFF1A2030));
                pbg.setStroke(AndroidUtilities.dp(1), playing ? 0xAAFFFFFF : (hasClip ? 0x444FC3F7 : 0x22FFFFFF));
                pad.setBackground(pbg);
                ScaleStateListAnimator.apply(pad);

                pad.setOnClickListener(v -> {
                    if (!hasClip) {
                        DetorUiTools.showSoundboardAssignPicker(ctx, slot, () -> rebuildSheet(ctx, root, sheet));
                    } else {
                        DetorVcAudioEngine.playSoundboardSlot(slot, () -> rebuildSheet(ctx, root, sheet));
                    }
                });
                pad.setOnLongClickListener(v -> {
                    DetorUiTools.showSoundboardAssignPicker(ctx, slot, () -> rebuildSheet(ctx, root, sheet));
                    return true;
                });

                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c < 2) plp.rightMargin = AndroidUtilities.dp(6);
                padRow.addView(pad, plp);
            }
            sbCard.addView(padRow);
        }
        addSliderRow(ctx, sbCard, "Soundboard Clip Volume", 40, 300, DetorConfig.getSoundboardGain(), "%",
                val -> DetorConfig.setSoundboardGain(val));
        addDarkToggle(ctx, sbCard, "Mute Mic While Pad Plays", "Sirf soundboard audio VC me jaye",
                DetorConfig.isSoundboardMuteMic(), v -> {
                    DetorConfig.setSoundboardMuteMic(v);
                    rebuildSheet(ctx, root, sheet);
                });
        root.addView(sbCard);

        // 4. Real Glitch Voice Card
        LinearLayout glitchCard = makeDarkCard(ctx, "Glitch Voice (Ruk-Ruk Kar Aawaz)");
        HorizontalScrollView gScroll = new HorizontalScrollView(ctx);
        gScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout gRow = new LinearLayout(ctx);
        gRow.setOrientation(LinearLayout.HORIZONTAL);
        gRow.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(4), AndroidUtilities.dp(2), AndroidUtilities.dp(8));
        int activeGlitch = DetorConfig.getCallGlitchMode();
        for (int i = 0; i < DetorVcAudioEngine.GLITCH_NAMES.length; i++) {
            final int idx = i;
            gRow.addView(makeChip(ctx, DetorVcAudioEngine.GLITCH_NAMES[i], idx == activeGlitch, 0xFFFF5252, v -> {
                DetorConfig.setCallGlitchMode(idx);
                rebuildSheet(ctx, root, sheet);
            }));
        }
        gScroll.addView(gRow);
        glitchCard.addView(gScroll);
        if (activeGlitch != 0) {
            addSliderRow(ctx, glitchCard, "Glitch Intensity / Cut Speed", 20, 95, DetorConfig.getCallGlitchIntensity(), "%",
                    val -> DetorConfig.setCallGlitchIntensity(val));
        }
        root.addView(glitchCard);

        // 5. Stealth, Device Audio & Call Controls Card
        LinearLayout callCard = makeDarkCard(ctx, "Stealth, Device Audio & Studio");
        addDarkToggle(ctx, callCard, "Mic Blink Off (Real C++ Stealth)", "Dusron ki screen par bhi speaking/blink hide kare",
                DetorConfig.isCallMicBlinkOff(), v -> {
                    DetorConfig.setCallMicBlinkOff(v);
                    rebuildSheet(ctx, root, sheet);
                });
        addDarkToggle(ctx, callCard, "Ghost Speak (Mute Par Bhi Bolein)", "Self-mute hone par bhi mic live rakhe",
                DetorConfig.isCallGhostSpeak(), v -> {
                    DetorConfig.setCallGhostSpeak(v);
                    try {
                        VoIPService vs = VoIPService.getSharedInstance();
                        if (vs != null) vs.detorSyncGhostSpeak();
                    } catch (Throwable ignored) {}
                    rebuildSheet(ctx, root, sheet);
                });
        addDarkToggle(ctx, callCard, "Use Device Audio (Full Vol)", "Screen-share active hone par full internal audio stream kare",
                DetorConfig.isCallUseDeviceAudio(), v -> {
                    DetorConfig.setCallUseDeviceAudio(v);
                    rebuildSheet(ctx, root, sheet);
                });
        if (DetorConfig.isCallUseDeviceAudio()) {
            addDarkToggle(ctx, callCard, "Device Audio Only (Mute Mic)", "Sirf phone ka media/music VC me jaye, mic nahi",
                    DetorConfig.isCallDeviceAudioOnly(), v -> {
                        DetorConfig.setCallDeviceAudioOnly(v);
                        rebuildSheet(ctx, root, sheet);
                    });
            addSliderRow(ctx, callCard, "Device Audio Volume", 50, 350, DetorConfig.getCallDeviceAudioGain(), "%",
                    val -> DetorConfig.setCallDeviceAudioGain(val));
        }
        addDarkToggle(ctx, callCard, "Studio Raw Audio (NS Off)", "Built-in Noise Suppression disable (music/crisp mic)",
                DetorConfig.isCallRawAudio(), v -> {
                    DetorConfig.setCallRawAudio(v);
                    try {
                        VoIPService vs = VoIPService.getSharedInstance();
                        if (vs != null) vs.setNoiseSupressionEnabled(!v);
                    } catch (Throwable ignored) {}
                    rebuildSheet(ctx, root, sheet);
                });
        addDarkToggle(ctx, callCard, "Live Bass Boost", "Warm deep voice low-end boost",
                DetorConfig.isCallBassBoost(), v -> {
                    DetorConfig.setCallBassBoost(v);
                    rebuildSheet(ctx, root, sheet);
                });
        addDarkToggle(ctx, callCard, "Live Echo / Reverb", "Smooth concert echo tail",
                DetorConfig.isCallEcho(), v -> {
                    DetorConfig.setCallEcho(v);
                    rebuildSheet(ctx, root, sheet);
                });
        root.addView(callCard);
    }

    private static TextView makeActionPill(Context ctx, String text, int color, View.OnClickListener click) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(11), AndroidUtilities.dp(10), AndroidUtilities.dp(11));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(14));
        bg.setColor(color);
        bg.setStroke(AndroidUtilities.dp(1), 0x44FFFFFF);
        tv.setBackground(bg);
        ScaleStateListAnimator.apply(tv);
        tv.setOnClickListener(click);
        return tv;
    }

    private static LinearLayout makeDarkCard(Context ctx, String headerText) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(16));
        bg.setColor(0xFF171D2D);
        bg.setStroke(AndroidUtilities.dp(1), 0x1FFFFFFF);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(12);
        card.setLayoutParams(lp);

        TextView tv = new TextView(ctx);
        tv.setText(headerText);
        tv.setTextColor(0xFF7CC6FF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, AndroidUtilities.dp(8));
        card.addView(tv);
        return card;
    }

    private static View makeChip(Context ctx, String label, boolean selected, int activeColor, View.OnClickListener click) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setTextColor(selected ? Color.WHITE : 0xCCCFD8DC);
        tv.setPadding(AndroidUtilities.dp(13), AndroidUtilities.dp(8), AndroidUtilities.dp(13), AndroidUtilities.dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(14));
        bg.setColor(selected ? activeColor : 0xFF232B3F);
        bg.setStroke(AndroidUtilities.dp(1), selected ? 0x88FFFFFF : 0x22FFFFFF);
        tv.setBackground(bg);
        ScaleStateListAnimator.apply(tv);
        tv.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = AndroidUtilities.dp(8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private interface IntSetter { void onChange(int val); }
    private interface BoolSetter { void onChange(boolean val); }

    private static void addSliderRow(Context ctx, LinearLayout parent, String label, int min, int max, int current, String unit, IntSetter setter) {
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView lt = new TextView(ctx);
        lt.setText(label);
        lt.setTextColor(Color.WHITE);
        lt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        top.addView(lt, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final TextView vt = new TextView(ctx);
        vt.setText(current + unit);
        vt.setTextColor(current > 200 ? 0xFFFF8A65 : 0xFF4FC3F7);
        vt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        vt.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(vt);
        parent.addView(top);

        SeekBar sb = new SeekBar(ctx);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, current - min)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = min + progress;
                vt.setText(val + unit);
                vt.setTextColor(val > 200 ? 0xFFFF8A65 : 0xFF4FC3F7);
                if (fromUser) setter.onChange(val);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = AndroidUtilities.dp(2);
        slp.bottomMargin = AndroidUtilities.dp(8);
        parent.addView(sb, slp);
    }

    private static void addDarkToggle(Context ctx, LinearLayout parent, String title, String sub, boolean checked, BoolSetter setter) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(8), AndroidUtilities.dp(2), AndroidUtilities.dp(8));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(t);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextColor(0x99FFFFFF);
        s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        col.addView(s);
        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView pill = new TextView(ctx);
        pill.setText(checked ? "ON" : "OFF");
        pill.setTextColor(Color.WHITE);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(5), AndroidUtilities.dp(12), AndroidUtilities.dp(5));
        GradientDrawable pbg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                checked ? new int[]{0xFF00C853, 0xFF009688} : new int[]{0xFF455A64, 0xFF37474F}
        );
        pbg.setCornerRadius(AndroidUtilities.dp(12));
        pill.setBackground(pbg);
        row.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 10, 0, 0, 0));

        row.setOnClickListener(v -> setter.onChange(!checked));
        parent.addView(row);
    }
}
