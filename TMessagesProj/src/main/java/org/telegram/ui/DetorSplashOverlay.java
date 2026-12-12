package org.telegram.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

public class DetorSplashOverlay {

    private static volatile boolean shownThisProcess = false;

    public static void showIfColdStart(final Activity activity) {
        if (shownThisProcess || activity == null || activity.isFinishing()) return;
        shownThisProcess = true;

        View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
        if (!(decor instanceof ViewGroup)) return;
        final ViewGroup root = (ViewGroup) decor;

        boolean dark = Theme.isCurrentThemeDark();

        final FrameLayout overlay = new FrameLayout(activity);
        overlay.setClickable(true);
        overlay.setFocusable(true);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                dark ? new int[]{0xFF0D111C, 0xFF13192B, 0xFF0D111C}
                     : new int[]{0xFFF5F8FF, 0xFFFFFFFF, 0xFFF2F5FF}
        );
        overlay.setBackground(bg);

        LinearLayout center = new LinearLayout(activity);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);

        // Glowing rounded logo container
        FrameLayout logoWrap = new FrameLayout(activity);
        logoWrap.setElevation(AndroidUtilities.dp(12));
        logoWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(28));
            }
        });
        logoWrap.setClipToOutline(true);

        ImageView logoImg = new ImageView(activity);
        logoImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int resId = activity.getResources().getIdentifier("detor_brand_icon", "drawable", activity.getPackageName());
        if (resId != 0) {
            logoImg.setImageResource(resId);
        } else {
            try {
                Drawable appIcon = activity.getApplicationInfo().loadIcon(activity.getPackageManager());
                logoImg.setImageDrawable(appIcon);
            } catch (Throwable ignored) {}
        }
        logoWrap.addView(logoImg, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        center.addView(logoWrap, LayoutHelper.createLinear(112, 112, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 20));

        // Gradient "DetorGram" Brand Name
        TextView nameTv = new TextView(activity);
        nameTv.setText("DetorGram");
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 30);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setLetterSpacing(0.03f);
        nameTv.setGravity(Gravity.CENTER);
        nameTv.setTextColor(dark ? Color.WHITE : 0xFF1A1F36);
        nameTv.post(() -> {
            float w = nameTv.getPaint().measureText("DetorGram");
            if (w > 0) {
                Shader shader = new LinearGradient(
                        0, 0, w, 0,
                        new int[]{0xFF2FB8FF, 0xFF6C3BFF, 0xFFA83BFF},
                        null, Shader.TileMode.CLAMP
                );
                nameTv.getPaint().setShader(shader);
                nameTv.invalidate();
            }
        });
        center.addView(nameTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        // Subtle subtitle pill
        TextView subTv = new TextView(activity);
        subTv.setText("PRO • @DetorLab");
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        subTv.setTypeface(Typeface.DEFAULT_BOLD);
        subTv.setTextColor(dark ? 0xCC9EB6FF : 0xFF5C6BC0);
        subTv.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(5), AndroidUtilities.dp(14), AndroidUtilities.dp(5));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(AndroidUtilities.dp(14));
        pillBg.setColor(dark ? 0x1AFFFFFF : 0x126C3BFF);
        pillBg.setStroke(AndroidUtilities.dp(1), dark ? 0x28FFFFFF : 0x266C3BFF);
        subTv.setBackground(pillBg);
        center.addView(subTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 10, 0, 0));

        overlay.addView(center, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
        root.addView(overlay, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Smooth pop-in animation
        center.setScaleX(0.88f);
        center.setScaleY(0.88f);
        center.setAlpha(0f);
        center.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(260)
                .start();

        // Smooth fade-out after 900ms
        AndroidUtilities.runOnUIThread(() -> {
            overlay.animate()
                    .alpha(0f)
                    .setDuration(280)
                    .withEndAction(() -> {
                        try {
                            root.removeView(overlay);
                        } catch (Throwable ignored) {}
                    })
                    .start();
        }, 900);
    }
}
