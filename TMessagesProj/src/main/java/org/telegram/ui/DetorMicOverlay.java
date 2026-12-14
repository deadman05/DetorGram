package org.telegram.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DetorConfig;
import org.telegram.messenger.DetorVcAudioEngine;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.lang.ref.WeakReference;

public class DetorMicOverlay {

    private static WeakReference<LaunchActivity> hostRef = new WeakReference<>(null);
    private static WeakReference<View> fabRef = new WeakReference<>(null);
    private static WeakReference<View> panelScrimRef = new WeakReference<>(null);

    public static void attachToLaunchActivity(final LaunchActivity activity) {
        if (activity == null || activity.frameLayout == null) return;
        hostRef = new WeakReference<>(activity);

        // Remove stale instance if activity recreated
        View oldFab = fabRef.get();
        if (oldFab != null && oldFab.getParent() instanceof ViewGroup) {
            ((ViewGroup) oldFab.getParent()).removeView(oldFab);
        }
        dismissPanel();

        final Context ctx = activity;
        final LightningFabView fab = new LightningFabView(ctx);
        fab.setElevation(AndroidUtilities.dp(10));

        FrameLayout.LayoutParams lp = LayoutHelper.createFrame(44, 44, Gravity.TOP | Gravity.RIGHT, 0, 0, 10, 0);
        lp.topMargin = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(56);
        activity.frameLayout.addView(fab, lp);
        fabRef = new WeakReference<>(fab);

        // Draggable + Tap to toggle Mic System overlay
        final float[] downRawX = {0f}, downRawY = {0f};
        final float[] startTx = {0f}, startTy = {0f};
        final boolean[] dragging = {false};

        fab.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX[0] = ev.getRawX();
                    downRawY[0] = ev.getRawY();
                    startTx[0] = v.getTranslationX();
                    startTy[0] = v.getTranslationY();
                    dragging[0] = false;
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = ev.getRawX() - downRawX[0];
                    float dy = ev.getRawY() - downRawY[0];
                    if (Math.abs(dx) > AndroidUtilities.dp(6) || Math.abs(dy) > AndroidUtilities.dp(6)) {
                        dragging[0] = true;
                    }
                    if (dragging[0]) {
                        int maxW = Math.max(1, activity.frameLayout.getWidth() - v.getWidth() - AndroidUtilities.dp(12));
                        int maxH = Math.max(1, activity.frameLayout.getHeight() - v.getHeight() - AndroidUtilities.dp(90));
                        float nx = Math.max(-maxW, Math.min(0f, startTx[0] + dx));
                        float ny = Math.max(-AndroidUtilities.dp(40), Math.min(maxH, startTy[0] + dy));
                        v.setTranslationX(nx);
                        v.setTranslationY(ny);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(90).start();
                    if (!dragging[0] && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                        togglePanel(activity);
                    } else if (dragging[0]) {
                        // Snap to nearest horizontal screen edge
                        int maxW = Math.max(1, activity.frameLayout.getWidth() - v.getWidth() - AndroidUtilities.dp(12));
                        float snapX = (Math.abs(v.getTranslationX()) > maxW / 2f) ? -maxW : 0f;
                        v.animate().translationX(snapX).setDuration(180).start();
                    }
                    return true;
            }
            return true;
        });

        refreshVisibility();
    }

    public static void refreshVisibility() {
        View fab = fabRef.get();
        if (fab != null) {
            fab.setVisibility(DetorConfig.isFloatingMicButton() ? View.VISIBLE : View.GONE);
        }
    }

    public static void togglePanel(LaunchActivity activity) {
        if (panelScrimRef.get() != null) {
            dismissPanel();
        } else {
            showPanel(activity);
        }
    }

    public static void dismissPanel() {
        View scrim = panelScrimRef.get();
        panelScrimRef = new WeakReference<>(null);
        if (scrim != null && scrim.getParent() instanceof ViewGroup) {
            ((ViewGroup) scrim.getParent()).removeView(scrim);
        }
    }

    public static void showPanel(final LaunchActivity activity) {
        if (activity == null || activity.frameLayout == null) return;
        dismissPanel();

        final Context ctx = activity;
        final FrameLayout scrim = new FrameLayout(ctx);
        scrim.setBackgroundColor(0x55000000);
        scrim.setElevation(AndroidUtilities.dp(16));
        scrim.setOnClickListener(v -> dismissPanel());

        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);

        // Main dark semi-transparent card (exact AkhandGram / Detor-Gram Mic System aesthetic)
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(0xE8131722);
        cardBg.setCornerRadius(AndroidUtilities.dp(16));
        cardBg.setStroke(AndroidUtilities.dp(1), 0x44FF3D4D);
        card.setBackground(cardBg);
        card.setClickable(true);

        // Header Row: "⚠ DETOR-GRAM MIC SYSTEM" + Red [X] button
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(ctx);
        titleTv.setText("⚠  DETOR-GRAM MIC SYSTEM");
        titleTv.setTextColor(0xFFFF4557);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(titleTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView closeBtn = new TextView(ctx);
        closeBtn.setText("✕");
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        closeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        closeBtn.setGravity(Gravity.CENTER);
        GradientDrawable xBg = new GradientDrawable();
        xBg.setColor(0xFFD32F2F);
        xBg.setCornerRadius(AndroidUtilities.dp(6));
        closeBtn.setBackground(xBg);
        ScaleStateListAnimator.apply(closeBtn);
        closeBtn.setOnClickListener(v -> dismissPanel());
        header.addView(closeBtn, LayoutHelper.createLinear(34, 30));
        card.addView(header);

        TextView subTv = new TextView(ctx);
        subTv.setText("Voice Amplifier Controls");
        subTv.setTextColor(0xCCFFFFFF);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        subTv.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(10));
        card.addView(subTv);

        final TextView statusTv = new TextView(ctx);

        // 5 Live Amplifier Sliders (GAIN, VOLUME, BASS, TREBLE, ECHO)
        final SeekBar[] ampBars = new SeekBar[5];
        final TextView[] ampVals = new TextView[5];

        Runnable updateStatus = () -> {
            if (!DetorConfig.isMicAmpMasterOn()) {
                statusTv.setText("Status: Bypassed (OFF) • Tap ON to activate DSP");
                statusTv.setTextColor(0xFFFFAB40);
            } else {
                statusTv.setText("Status: Ready • Live VC DSP Active");
                statusTv.setTextColor(0xFF69F0AE);
            }
        };

        card.addView(makeAmpSliderRow(ctx, "GAIN", DetorConfig.getMicAmpGain(), 0, ampBars, ampVals, val -> {
            DetorConfig.setMicAmpGain(val);
            updateStatus.run();
        }));
        card.addView(makeAmpSliderRow(ctx, "VOLUME", DetorConfig.getMicAmpVolume(), 1, ampBars, ampVals, val -> {
            DetorConfig.setMicAmpVolume(val);
            updateStatus.run();
        }));
        card.addView(makeAmpSliderRow(ctx, "BASS", DetorConfig.getMicAmpBass(), 2, ampBars, ampVals, val -> {
            DetorConfig.setMicAmpBass(val);
            updateStatus.run();
        }));
        card.addView(makeAmpSliderRow(ctx, "TREBLE", DetorConfig.getMicAmpTreble(), 3, ampBars, ampVals, val -> {
            DetorConfig.setMicAmpTreble(val);
            updateStatus.run();
        }));
        card.addView(makeAmpSliderRow(ctx, "ECHO", DetorConfig.getMicAmpEcho(), 4, ampBars, ampVals, val -> {
            DetorConfig.setMicAmpEcho(val);
            updateStatus.run();
        }));

        // Gold Quick Card (Screenshot 2: Mic Volume 0-500% + Mids 1 kHz -12..+12 dB + ON/OFF pill)
        final View goldCard = buildGoldMicBoostCard(ctx, updateStatus);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = AndroidUtilities.dp(10);
        glp.bottomMargin = AndroidUtilities.dp(10);
        card.addView(goldCard, glp);

        // Footer Row: Status + Reset + DetorGram Features shortcut
        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);

        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        statusTv.setTypeface(Typeface.DEFAULT_BOLD);
        updateStatus.run();
        footer.addView(statusTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView resetBtn = new TextView(ctx);
        resetBtn.setText("Reset");
        resetBtn.setTextColor(0xFFFF8A80);
        resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        resetBtn.setTypeface(Typeface.DEFAULT_BOLD);
        resetBtn.setPadding(AndroidUtilities.dp(9), AndroidUtilities.dp(5), AndroidUtilities.dp(9), AndroidUtilities.dp(5));
        GradientDrawable rBg = new GradientDrawable();
        rBg.setColor(0x22FF5252);
        rBg.setCornerRadius(AndroidUtilities.dp(8));
        resetBtn.setBackground(rBg);
        ScaleStateListAnimator.apply(resetBtn);
        resetBtn.setOnClickListener(v -> {
            DetorConfig.setMicAmpMasterOn(true);
            DetorConfig.setMicAmpGain(50);
            DetorConfig.setMicAmpVolume(50);
            DetorConfig.setMicAmpBass(50);
            DetorConfig.setMicAmpTreble(50);
            DetorConfig.setMicAmpEcho(0);
            DetorConfig.setCallMicBoost(100);
            DetorConfig.setMicAmpMidsDb(0);
            DetorVcAudioEngine.syncConfig();
            Toast.makeText(ctx, "Mic System reset to neutral", Toast.LENGTH_SHORT).show();
            showPanel(activity);
        });
        footer.addView(resetBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));

        TextView featBtn = new TextView(ctx);
        featBtn.setText("Features");
        featBtn.setTextColor(Color.WHITE);
        featBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        featBtn.setTypeface(Typeface.DEFAULT_BOLD);
        featBtn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(5), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
        GradientDrawable fBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF2FB8FF, 0xFF6C3BFF});
        fBg.setCornerRadius(AndroidUtilities.dp(8));
        featBtn.setBackground(fBg);
        ScaleStateListAnimator.apply(featBtn);
        featBtn.setOnClickListener(v -> {
            dismissPanel();
            BaseFragment last = LaunchActivity.getLastFragment();
            if (last != null) {
                last.presentFragment(new DetorSettingsActivity());
            }
        });
        footer.addView(featBtn);
        card.addView(footer);

        scroll.addView(card, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams clp = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.CENTER, 12, 40, 12, 40);
        scrim.addView(scroll, clp);

        activity.frameLayout.addView(scrim, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        panelScrimRef = new WeakReference<>(scrim);
    }

    // Reusable Gold Booster Card (used in both Overlay & DetorSettingsActivity)
    public static LinearLayout buildGoldMicBoostCard(final Context ctx, final Runnable onStateChanged) {
        LinearLayout gold = new LinearLayout(ctx);
        gold.setOrientation(LinearLayout.VERTICAL);
        gold.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable gbg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFFF5CC, 0xFFFFD54F, 0xFFFFB300, 0xFFFFF8E1}
        );
        gbg.setCornerRadius(AndroidUtilities.dp(16));
        gbg.setStroke(AndroidUtilities.dp(1), 0x88FFA000);
        gold.setBackground(gbg);

        // Row 1: Mic Volume (0% - 500%)
        final TextView volLabel = new TextView(ctx);
        volLabel.setText("Mic Volume: " + DetorConfig.getCallMicBoost() + "%");
        volLabel.setTextColor(0xFF1A1400);
        volLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        volLabel.setTypeface(Typeface.DEFAULT_BOLD);
        gold.addView(volLabel);

        SeekBar volBar = new SeekBar(ctx);
        volBar.setMax(500);
        volBar.setProgress(Math.max(0, Math.min(500, DetorConfig.getCallMicBoost())));
        volBar.setProgressTintList(ColorStateList.valueOf(0xFF1A1400));
        volBar.setThumbTintList(ColorStateList.valueOf(0xFF1A1400));
        volBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x551A1400));
        volBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                volLabel.setText("Mic Volume: " + p + "%");
                if (fromUser) {
                    DetorConfig.setCallMicBoost(p);
                    if (onStateChanged != null) onStateChanged.run();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = AndroidUtilities.dp(2);
        vlp.bottomMargin = AndroidUtilities.dp(8);
        gold.addView(volBar, vlp);

        // Row 2: Mids (1 kHz): +12 dB + [ON / OFF] black pill toggle
        LinearLayout midRow = new LinearLayout(ctx);
        midRow.setOrientation(LinearLayout.HORIZONTAL);
        midRow.setGravity(Gravity.CENTER_VERTICAL);

        final TextView midLabel = new TextView(ctx);
        int curMid = DetorConfig.getMicAmpMidsDb();
        midLabel.setText("Mids (1 kHz): " + (curMid >= 0 ? "+" : "") + curMid + " dB");
        midLabel.setTextColor(0xFF1A1400);
        midLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        midLabel.setTypeface(Typeface.DEFAULT_BOLD);
        midRow.addView(midLabel, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final TextView onPill = new TextView(ctx);
        onPill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        onPill.setTypeface(Typeface.DEFAULT_BOLD);
        onPill.setGravity(Gravity.CENTER);
        onPill.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(5), AndroidUtilities.dp(16), AndroidUtilities.dp(5));
        ScaleStateListAnimator.apply(onPill);

        Runnable stylePill = () -> {
            boolean isOn = DetorConfig.isMicAmpMasterOn();
            onPill.setText(isOn ? "ON" : "OFF");
            onPill.setTextColor(isOn ? 0xFFFFE082 : 0xCCFFFFFF);
            GradientDrawable pbg = new GradientDrawable();
            pbg.setCornerRadius(AndroidUtilities.dp(14));
            pbg.setColor(isOn ? 0xFF1A1400 : 0x8837474F);
            onPill.setBackground(pbg);
        };
        stylePill.run();
        onPill.setOnClickListener(v -> {
            DetorConfig.setMicAmpMasterOn(!DetorConfig.isMicAmpMasterOn());
            stylePill.run();
            if (onStateChanged != null) onStateChanged.run();
        });
        midRow.addView(onPill);
        gold.addView(midRow);

        SeekBar midBar = new SeekBar(ctx);
        midBar.setMax(24); // 0..24 maps to -12..+12 dB
        midBar.setProgress(Math.max(0, Math.min(24, curMid + 12)));
        midBar.setProgressTintList(ColorStateList.valueOf(0xFF1A1400));
        midBar.setThumbTintList(ColorStateList.valueOf(0xFF1A1400));
        midBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x551A1400));
        midBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int db = p - 12;
                midLabel.setText("Mids (1 kHz): " + (db >= 0 ? "+" : "") + db + " dB");
                if (fromUser) {
                    DetorConfig.setMicAmpMidsDb(db);
                    if (onStateChanged != null) onStateChanged.run();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        gold.addView(midBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        return gold;
    }

    private interface IntConsumer {
        void accept(int val);
    }

    private static View makeAmpSliderRow(Context ctx, String label, int initial, int idx, SeekBar[] bars, TextView[] vals, IntConsumer onChange) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));

        TextView lbl = new TextView(ctx);
        lbl.setText(label);
        lbl.setTextColor(0xDDFFFFFF);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(lbl, LayoutHelper.createLinear(68, LayoutHelper.WRAP_CONTENT));

        final TextView valTv = new TextView(ctx);
        valTv.setText(String.valueOf(initial));
        valTv.setTextColor(0xFFFF4557);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        valTv.setTypeface(Typeface.DEFAULT_BOLD);
        valTv.setGravity(Gravity.RIGHT);

        SeekBar sb = new SeekBar(ctx);
        sb.setMax(100);
        sb.setProgress(Math.max(0, Math.min(100, initial)));
        sb.setProgressTintList(ColorStateList.valueOf(0xFF90A4AE));
        sb.setThumbTintList(ColorStateList.valueOf(0xFFB0BEC5));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(0x44FFFFFF));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int p, boolean fromUser) {
                valTv.setText(String.valueOf(p));
                if (fromUser && onChange != null) onChange.accept(p);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        bars[idx] = sb;
        vals[idx] = valTv;

        row.addView(sb, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        row.addView(valTv, LayoutHelper.createLinear(34, LayoutHelper.WRAP_CONTENT));
        return row;
    }

    // Crisp Vector-Drawn Red Square with Yellow Lightning Bolt (matches Screenshot 1)
    private static class LightningFabView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boltPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path boltPath = new Path();

        LightningFabView(Context ctx) {
            super(ctx);
            bgPaint.setColor(0xFFD32F2F);
            borderPaint.setColor(0x88FFEB3B);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(AndroidUtilities.dp(1.2f));
            boltPaint.setColor(0xFFFFD600);
            boltPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float r = AndroidUtilities.dp(9);
            canvas.drawRoundRect(0, 0, w, h, r, r, bgPaint);
            canvas.drawRoundRect(1, 1, w - 1, h - 1, r, r, borderPaint);

            boltPath.reset();
            boltPath.moveTo(w * 0.57f, h * 0.16f);
            boltPath.lineTo(w * 0.28f, h * 0.54f);
            boltPath.lineTo(w * 0.49f, h * 0.54f);
            boltPath.lineTo(w * 0.41f, h * 0.85f);
            boltPath.lineTo(w * 0.73f, h * 0.45f);
            boltPath.lineTo(w * 0.52f, h * 0.45f);
            boltPath.close();
            canvas.drawPath(boltPath, boltPaint);
        }
    }
}
