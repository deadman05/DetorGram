package org.telegram.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaScannerConnection;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DetorConfig;
import org.telegram.messenger.DetorStoriesManager;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DetorStoriesSheet {

    public static final int HOME_STORIES_MENU_ID = 9995;
    private static final long PHOTO_DURATION_MS = 6000L;

    // ==================== HOME TOP-BAR QUICK ADD STORY ICON ====================
    public static void attachHomeButton(final DialogsActivity activity, ActionBarMenu menu) {
        if (activity == null || menu == null) return;
        final Context ctx = activity.getParentActivity();
        if (ctx == null) return;

        ActionBarMenuItem item = menu.addItemWithWidth(HOME_STORIES_MENU_ID, 0, AndroidUtilities.dp(40));
        item.setContentDescription("Add DetorGram Story");

        ImageView badge = new ImageView(ctx);
        badge.setImageResource(R.drawable.msg_stories_add);
        badge.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        badge.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int p = AndroidUtilities.dp(6);
        badge.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFF5E9A, 0xFF7C4DFF, 0xFF2FB8FF}
        );
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(AndroidUtilities.dp(1.2f), 0x88FFFFFF);
        badge.setBackground(bg);
        ScaleStateListAnimator.apply(badge);
        item.addView(badge, LayoutHelper.createFrame(30, 30, Gravity.CENTER));

        // 1 Tap -> Open real System Gallery directly to post a Story
        item.setOnClickListener(v -> showMediaPickerForStory(
                activity.getParentActivity(),
                activity.getCurrentAccount(),
                () -> DetorStoriesManager.ensureFeedLoaded(activity.getCurrentAccount(), true)
        ));

        // Long Press -> Open full DetorGram Stories Hub
        item.setOnLongClickListener(v -> {
            show(activity.getParentActivity(), activity.getCurrentAccount());
            return true;
        });
    }

    // ==================== DIRECT SYSTEM GALLERY ENTRYPOINT ====================
    public static void showMediaPickerForStory(final Context ctx, final int account, final Runnable onPosted) {
        DetorUiTools.launchStoryGalleryPicker(ctx, account, onPosted);
    }

    // ==================== PREVIEW + CAPTION DIALOG AFTER PICKING FROM GALLERY ====================
    public static void showPreviewAndPostDialog(final Context ctx, final int account, final File mediaFile, final boolean isVideo, final Runnable onPosted) {
        if (ctx == null || mediaFile == null || !mediaFile.exists()) return;

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(24));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(ctx);
        title.setText("Post " + (isVideo ? "Video" : "Photo") + " to DetorGram Stories");
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        root.addView(title);

        long kb = Math.max(1L, mediaFile.length() / 1024L);
        String sizeStr = kb > 1024 ? String.format(Locale.US, "%.1f MB", kb / 1024.0) : (kb + " KB");
        TextView sub = new TextView(ctx);
        sub.setText("Visible for 24 hours to all DetorGram users • " + sizeStr);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        sub.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        sub.setPadding(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(12));
        root.addView(sub);

        // Preview Box
        FrameLayout prevBox = new FrameLayout(ctx);
        prevBox.setBackgroundColor(0xFF141926);
        prevBox.setClipToOutline(true);
        prevBox.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(16));
            }
        });
        ImageView preview = new ImageView(ctx);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        prevBox.addView(preview, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        if (isVideo) {
            TextView vBadge = new TextView(ctx);
            vBadge.setText("VIDEO STORY");
            vBadge.setTextColor(Color.WHITE);
            vBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            vBadge.setTypeface(Typeface.DEFAULT_BOLD);
            vBadge.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(4), AndroidUtilities.dp(10), AndroidUtilities.dp(4));
            GradientDrawable vb = new GradientDrawable();
            vb.setCornerRadius(AndroidUtilities.dp(10));
            vb.setColor(0xCCFF4081);
            vBadge.setBackground(vb);
            prevBox.addView(vBadge, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                    Gravity.TOP | Gravity.RIGHT, 0, 10, 10, 0));
        }

        root.addView(prevBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 240, 0, 0, 0, 12));

        // Load thumbnail async
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = null;
            try {
                if (isVideo) {
                    @SuppressWarnings("deprecation")
                    Bitmap vb = ThumbnailUtils.createVideoThumbnail(mediaFile.getAbsolutePath(), MediaStore.Images.Thumbnails.FULL_SCREEN_KIND);
                    bmp = vb;
                } else {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(mediaFile.getAbsolutePath(), o);
                    int s = 1;
                    while (o.outWidth / s > 720 || o.outHeight / s > 720) s *= 2;
                    o.inJustDecodeBounds = false;
                    o.inSampleSize = s;
                    bmp = BitmapFactory.decodeFile(mediaFile.getAbsolutePath(), o);
                }
            } catch (Throwable ignored) {}
            final Bitmap fBmp = bmp;
            if (fBmp != null) {
                AndroidUtilities.runOnUIThread(() -> preview.setImageBitmap(fBmp));
            }
        });

        final EditText etCap = new EditText(ctx);
        etCap.setHint("Write a caption (optional)...");
        etCap.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        etCap.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        etCap.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        etCap.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(11), AndroidUtilities.dp(14), AndroidUtilities.dp(11));
        GradientDrawable ebg = new GradientDrawable();
        ebg.setCornerRadius(AndroidUtilities.dp(14));
        ebg.setColor(Theme.isCurrentThemeDark() ? 0x1EFFFFFF : 0x0C000000);
        etCap.setBackground(ebg);
        root.addView(etCap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        BottomSheet.Builder b = new BottomSheet.Builder(ctx);
        b.setCustomView(scroll);
        final BottomSheet sheet = b.create();

        TextView changeBtn = new TextView(ctx);
        changeBtn.setText("Change");
        changeBtn.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        changeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        changeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        changeBtn.setGravity(Gravity.CENTER);
        changeBtn.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable chBg = new GradientDrawable();
        chBg.setCornerRadius(AndroidUtilities.dp(14));
        chBg.setColor(Theme.isCurrentThemeDark() ? 0x22FFFFFF : 0x14000000);
        changeBtn.setBackground(chBg);
        ScaleStateListAnimator.apply(changeBtn);
        changeBtn.setOnClickListener(v -> {
            sheet.dismiss();
            showMediaPickerForStory(ctx, account, onPosted);
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = AndroidUtilities.dp(8);
        btnRow.addView(changeBtn, lp1);

        final TextView postBtn = new TextView(ctx);
        postBtn.setText("Post Story");
        postBtn.setTextColor(Color.WHITE);
        postBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        postBtn.setTypeface(Typeface.DEFAULT_BOLD);
        postBtn.setGravity(Gravity.CENTER);
        postBtn.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable pBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFFF4081, 0xFF7C4DFF});
        pBg.setCornerRadius(AndroidUtilities.dp(14));
        postBtn.setBackground(pBg);
        ScaleStateListAnimator.apply(postBtn);
        postBtn.setOnClickListener(v -> {
            postBtn.setEnabled(false);
            postBtn.setText("Uploading...");
            DetorStoriesManager.uploadStoryAsync(account, mediaFile, isVideo, etCap.getText().toString(), (ok, msg) -> {
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
                if (ok) {
                    sheet.dismiss();
                    if (onPosted != null) onPosted.run();
                } else {
                    postBtn.setEnabled(true);
                    postBtn.setText("Post Story");
                }
            });
        });
        btnRow.addView(postBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
        root.addView(btnRow);

        sheet.show();
    }

    // ==================== DIRECT NATIVE STORY BAR TAP ENTRYPOINT ====================
    public static boolean openUserStoriesViewer(final Context ctx, final int account, final long dialogId) {
        if (ctx == null || dialogId <= 0) return false;
        List<DetorStoriesManager.StoryItem> all = DetorStoriesManager.getAllCachedStories();
        if (all.isEmpty()) return false;

        List<DetorStoriesManager.StoryItem> ordered = new ArrayList<>();
        for (DetorStoriesManager.StoryItem s : all) {
            if (s.userId == dialogId) ordered.add(s);
        }
        if (ordered.isEmpty()) return false;
        for (DetorStoriesManager.StoryItem s : all) {
            if (s.userId != dialogId) ordered.add(s);
        }

        showFullScreenViewer(ctx, account, ordered, 0, () -> DetorStoriesManager.ensureFeedLoaded(account, true));
        return true;
    }

    // ==================== FULL HUB SHEET (SETTINGS / LONG-PRESS SHORTCUT) ====================
    public static void show(final Context ctx, final int account) {
        if (ctx == null) return;

        final ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF0E121D);

        final LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(24));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        BottomSheet.Builder b = new BottomSheet.Builder(ctx);
        b.setApplyBottomPadding(false);
        b.setCustomView(scroll);
        final BottomSheet sheet = b.create();

        loadAndRenderHub(ctx, account, root, sheet);
        sheet.show();
    }

    private static void loadAndRenderHub(final Context ctx, final int account, final LinearLayout root, final BottomSheet sheet) {
        root.removeAllViews();

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(13), AndroidUtilities.dp(14), AndroidUtilities.dp(13));
        GradientDrawable hbg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFF4081, 0xFF7C4DFF, 0xFF29B6F6}
        );
        hbg.setCornerRadius(AndroidUtilities.dp(18));
        hbg.setStroke(AndroidUtilities.dp(1), 0x44FFFFFF);
        header.setBackground(hbg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = AndroidUtilities.dp(12);
        header.setLayoutParams(hlp);

        header.addView(DetorUiTools.makeVectorBadge(ctx, R.drawable.msg_stories_add, 0x33FFFFFF, 0x22000000, 38, 8),
                LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        LinearLayout hCol = new LinearLayout(ctx);
        hCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(ctx);
        title.setText("DetorGram Stories");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        hCol.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText("Merged with Home Story Bar • 24h Free");
        sub.setTextColor(0xE0FFFFFF);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.2f);
        hCol.addView(sub);
        header.addView(hCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView postBtn = new TextView(ctx);
        postBtn.setText("+ Post");
        postBtn.setTextColor(Color.WHITE);
        postBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        postBtn.setTypeface(Typeface.DEFAULT_BOLD);
        postBtn.setPadding(AndroidUtilities.dp(13), AndroidUtilities.dp(7), AndroidUtilities.dp(13), AndroidUtilities.dp(7));
        GradientDrawable pbg = new GradientDrawable();
        pbg.setCornerRadius(AndroidUtilities.dp(12));
        pbg.setColor(0x44000000);
        pbg.setStroke(AndroidUtilities.dp(1), 0x77FFFFFF);
        postBtn.setBackground(pbg);
        ScaleStateListAnimator.apply(postBtn);
        postBtn.setOnClickListener(v -> {
            sheet.dismiss();
            showMediaPickerForStory(ctx, account, () -> DetorStoriesManager.ensureFeedLoaded(account, true));
        });
        header.addView(postBtn);

        root.addView(header);

        LinearLayout loadingBox = new LinearLayout(ctx);
        loadingBox.setOrientation(LinearLayout.HORIZONTAL);
        loadingBox.setGravity(Gravity.CENTER);
        loadingBox.setPadding(0, AndroidUtilities.dp(28), 0, AndroidUtilities.dp(28));
        ProgressBar pb = new ProgressBar(ctx);
        loadingBox.addView(pb, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));
        TextView lt = new TextView(ctx);
        lt.setText("Loading DetorGram Stories...");
        lt.setTextColor(0xBBFFFFFF);
        lt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        loadingBox.addView(lt);
        root.addView(loadingBox);

        long selfId = UserConfig.getInstance(account).getClientUserId();
        DetorStoriesManager.fetchFeedAsync(selfId, (stories, error) -> {
            root.removeView(loadingBox);
            if (error != null) {
                TextView errTv = new TextView(ctx);
                errTv.setText("Could not load stories: " + error + "\nTap to retry");
                errTv.setTextColor(0xFFFF8A80);
                errTv.setGravity(Gravity.CENTER);
                errTv.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(24), AndroidUtilities.dp(16), AndroidUtilities.dp(24));
                errTv.setOnClickListener(v -> loadAndRenderHub(ctx, account, root, sheet));
                root.addView(errTv);
                return;
            }
            DetorStoriesManager.ensureFeedLoaded(account, false);

            if (stories == null || stories.isEmpty()) {
                LinearLayout empty = new LinearLayout(ctx);
                empty.setOrientation(LinearLayout.VERTICAL);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(28), AndroidUtilities.dp(20), AndroidUtilities.dp(28));
                GradientDrawable ebg = new GradientDrawable();
                ebg.setCornerRadius(AndroidUtilities.dp(16));
                ebg.setColor(0xFF171D2D);
                ebg.setStroke(AndroidUtilities.dp(1), 0x1FFFFFFF);
                empty.setBackground(ebg);

                TextView et1 = new TextView(ctx);
                et1.setText("Abhi koi active story nahi hai");
                et1.setTextColor(Color.WHITE);
                et1.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                et1.setTypeface(Typeface.DEFAULT_BOLD);
                et1.setGravity(Gravity.CENTER);
                empty.addView(et1);

                TextView et2 = new TextView(ctx);
                et2.setText("Pehli story post karein — home screen ke story bar me sabhi DetorGram users ko 24h tak dikhegi!");
                et2.setTextColor(0xAAFFFFFF);
                et2.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                et2.setGravity(Gravity.CENTER);
                et2.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(16));
                empty.addView(et2);

                TextView firstBtn = new TextView(ctx);
                firstBtn.setText("+ Post First Story");
                firstBtn.setTextColor(Color.WHITE);
                firstBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                firstBtn.setTypeface(Typeface.DEFAULT_BOLD);
                firstBtn.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(10));
                GradientDrawable fbg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFFF4081, 0xFF7C4DFF});
                fbg.setCornerRadius(AndroidUtilities.dp(14));
                firstBtn.setBackground(fbg);
                ScaleStateListAnimator.apply(firstBtn);
                firstBtn.setOnClickListener(v -> {
                    sheet.dismiss();
                    showMediaPickerForStory(ctx, account, () -> DetorStoriesManager.ensureFeedLoaded(account, true));
                });
                empty.addView(firstBtn);

                root.addView(empty);
                return;
            }

            Map<Long, List<DetorStoriesManager.StoryItem>> byUser = new LinkedHashMap<>();
            for (DetorStoriesManager.StoryItem s : stories) {
                List<DetorStoriesManager.StoryItem> uList = byUser.get(s.userId);
                if (uList == null) {
                    uList = new ArrayList<>();
                    byUser.put(s.userId, uList);
                }
                uList.add(s);
            }

            HorizontalScrollView ringScroll = new HorizontalScrollView(ctx);
            ringScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout ringRow = new LinearLayout(ctx);
            ringRow.setOrientation(LinearLayout.HORIZONTAL);
            ringRow.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(4), AndroidUtilities.dp(2), AndroidUtilities.dp(14));

            ringRow.addView(makeAddStoryRing(ctx, v -> {
                sheet.dismiss();
                showMediaPickerForStory(ctx, account, () -> DetorStoriesManager.ensureFeedLoaded(account, true));
            }));
            for (Map.Entry<Long, List<DetorStoriesManager.StoryItem>> entry : byUser.entrySet()) {
                final List<DetorStoriesManager.StoryItem> uStories = entry.getValue();
                ringRow.addView(makeUserStoryRing(ctx, uStories, v ->
                        showFullScreenViewer(ctx, account, uStories, 0, () -> loadAndRenderHub(ctx, account, root, sheet))
                ));
            }
            ringScroll.addView(ringRow);
            root.addView(ringScroll);

            TextView secTitle = new TextView(ctx);
            secTitle.setText("Active Stories (" + stories.size() + ")");
            secTitle.setTextColor(0xFF7CC6FF);
            secTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            secTitle.setTypeface(Typeface.DEFAULT_BOLD);
            secTitle.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), AndroidUtilities.dp(8));
            root.addView(secTitle);

            int gap = AndroidUtilities.dp(8);
            int cardH = AndroidUtilities.dp(195);
            for (int i = 0; i < stories.size(); i += 2) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardH);
                rlp.bottomMargin = gap;
                row.setLayoutParams(rlp);

                for (int c = 0; c < 2; c++) {
                    final int idx = i + c;
                    if (idx >= stories.size()) {
                        View sp = new View(ctx);
                        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, cardH, 1f);
                        if (c == 0) slp.rightMargin = gap;
                        row.addView(sp, slp);
                        continue;
                    }
                    final DetorStoriesManager.StoryItem st = stories.get(idx);
                    View card = makeStoryFeedCard(ctx, st, v ->
                            showFullScreenViewer(ctx, account, stories, idx, () -> loadAndRenderHub(ctx, account, root, sheet))
                    );
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, cardH, 1f);
                    if (c == 0) clp.rightMargin = gap;
                    row.addView(card, clp);
                }
                root.addView(row);
            }
        });
    }

    // ==================== PRO FULL-SCREEN STORY VIEWER ====================
    // Features: Animated auto-progress bars, Hold-to-Pause, Swipe-Down to Close, Save to Gallery, Tap Name to DM
    private static void showFullScreenViewer(final Context ctx, final int account, final List<DetorStoriesManager.StoryItem> list, final int startIndex, final Runnable onMutated) {
        if (ctx == null || list == null || list.isEmpty()) return;

        final Dialog dialog = new Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final FrameLayout root = new FrameLayout(ctx);
        root.setBackgroundColor(Color.BLACK);

        final ImageView photoView = new ImageView(ctx);
        photoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(photoView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        final VideoView videoView = new VideoView(ctx);
        root.addView(videoView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));

        final ProgressBar spinner = new ProgressBar(ctx);
        root.addView(spinner, LayoutHelper.createFrame(38, 38, Gravity.CENTER));

        // Top Overlay
        final LinearLayout topWrap = new LinearLayout(ctx);
        topWrap.setOrientation(LinearLayout.VERTICAL);
        topWrap.setPadding(AndroidUtilities.dp(12), AndroidUtilities.statusBarHeight + AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        topWrap.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xCC000000, 0x00000000}));

        final LinearLayout segRow = new LinearLayout(ctx);
        segRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(3));
        segLp.bottomMargin = AndroidUtilities.dp(10);
        topWrap.addView(segRow, segLp);

        LinearLayout userRow = new LinearLayout(ctx);
        userRow.setOrientation(LinearLayout.HORIZONTAL);
        userRow.setGravity(Gravity.CENTER_VERTICAL);

        final TextView uName = new TextView(ctx);
        uName.setTextColor(Color.WHITE);
        uName.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        uName.setTypeface(Typeface.DEFAULT_BOLD);

        final TextView uMeta = new TextView(ctx);
        uMeta.setTextColor(0xCCFFFFFF);
        uMeta.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);

        final LinearLayout uCol = new LinearLayout(ctx);
        uCol.setOrientation(LinearLayout.VERTICAL);
        uCol.addView(uName);
        uCol.addView(uMeta);
        userRow.addView(uCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final TextView saveBtn = new TextView(ctx);
        saveBtn.setText("Save");
        saveBtn.setTextColor(0xFF69F0AE);
        saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        saveBtn.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(6));
        userRow.addView(saveBtn);

        final TextView addMoreBtn = new TextView(ctx);
        addMoreBtn.setText("+ Add");
        addMoreBtn.setTextColor(0xFF4FC3F7);
        addMoreBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        addMoreBtn.setTypeface(Typeface.DEFAULT_BOLD);
        addMoreBtn.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(6));
        userRow.addView(addMoreBtn);

        final TextView delBtn = new TextView(ctx);
        delBtn.setText("Delete");
        delBtn.setTextColor(0xFFFF8A80);
        delBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        delBtn.setTypeface(Typeface.DEFAULT_BOLD);
        delBtn.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(6));
        userRow.addView(delBtn);

        TextView closeBtn = new TextView(ctx);
        closeBtn.setText("✕");
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        closeBtn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(4), AndroidUtilities.dp(6), AndroidUtilities.dp(4));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        userRow.addView(closeBtn);

        topWrap.addView(userRow);
        root.addView(topWrap, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        // Bottom Overlay
        final LinearLayout botWrap = new LinearLayout(ctx);
        botWrap.setOrientation(LinearLayout.VERTICAL);
        botWrap.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18), AndroidUtilities.dp(16), AndroidUtilities.dp(24));
        botWrap.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xCC000000, 0x00000000}));

        final TextView capTv = new TextView(ctx);
        capTv.setTextColor(Color.WHITE);
        capTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        capTv.setPadding(0, 0, 0, AndroidUtilities.dp(8));
        botWrap.addView(capTv);

        final TextView viewsTv = new TextView(ctx);
        viewsTv.setTextColor(0xCCFFFFFF);
        viewsTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        viewsTv.setTypeface(Typeface.DEFAULT_BOLD);
        botWrap.addView(viewsTv);

        root.addView(botWrap, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final int[] curIdx = {Math.max(0, Math.min(list.size() - 1, startIndex))};
        final Handler timerHandler = new Handler(Looper.getMainLooper());
        final boolean[] isPaused = {false};
        final boolean[] isClosed = {false};
        final long[] elapsedMs = {0L};
        final long[] totalDurMs = {PHOTO_DURATION_MS};
        final long[] lastTickMs = {0L};
        final ProgressBar[] segBars = new ProgressBar[list.size()];

        // Build real smooth ProgressBars for each story segment
        for (int i = 0; i < list.size(); i++) {
            ProgressBar bar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);
            bar.setProgress(0);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x55FFFFFF));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(3), 1f);
            if (i < list.size() - 1) slp.rightMargin = AndroidUtilities.dp(3);
            segRow.addView(bar, slp);
            segBars[i] = bar;
        }

        final Runnable[] showCurrent = new Runnable[1];
        final Runnable[] tickRunnable = new Runnable[1];

        tickRunnable[0] = () -> {
            if (isClosed[0]) return;
            long now = System.currentTimeMillis();
            if (!isPaused[0] && spinner.getVisibility() != View.VISIBLE) {
                DetorStoriesManager.StoryItem cur = list.get(curIdx[0]);
                if ("video".equals(cur.mediaType)) {
                    try {
                        int d = videoView.getDuration();
                        int p = videoView.getCurrentPosition();
                        if (d > 0) {
                            segBars[curIdx[0]].setProgress(Math.min(1000, (int) ((p * 1000L) / d)));
                        }
                    } catch (Throwable ignored) {}
                } else {
                    if (lastTickMs[0] > 0) {
                        elapsedMs[0] += (now - lastTickMs[0]);
                    }
                    int prog = (int) Math.min(1000L, (elapsedMs[0] * 1000L) / Math.max(1000L, totalDurMs[0]));
                    segBars[curIdx[0]].setProgress(prog);
                    if (elapsedMs[0] >= totalDurMs[0]) {
                        if (curIdx[0] < list.size() - 1) {
                            curIdx[0]++;
                            showCurrent[0].run();
                        } else {
                            dialog.dismiss();
                        }
                        return;
                    }
                }
            }
            lastTickMs[0] = now;
            timerHandler.postDelayed(tickRunnable[0], 33);
        };

        showCurrent[0] = () -> {
            if (curIdx[0] < 0 || curIdx[0] >= list.size()) {
                dialog.dismiss();
                return;
            }
            final DetorStoriesManager.StoryItem st = list.get(curIdx[0]);
            elapsedMs[0] = 0L;
            totalDurMs[0] = PHOTO_DURATION_MS;
            lastTickMs[0] = System.currentTimeMillis();

            for (int i = 0; i < segBars.length; i++) {
                segBars[i].setProgress(i < curIdx[0] ? 1000 : 0);
            }

            uName.setText(st.name);
            String unamePart = TextUtils.isEmpty(st.username) ? "" : ("@" + st.username + " • ");
            uMeta.setText(unamePart + DetorStoriesManager.formatTimeAgo(st.createdAt));

            // Tap name to open user's DM / Telegram profile
            uCol.setOnClickListener(v -> {
                if (!TextUtils.isEmpty(st.username)) {
                    dialog.dismiss();
                    Browser.openUrl(ctx, "https://t.me/" + st.username);
                } else if (st.userId > 0 && st.userId != selfId && LaunchActivity.getLastFragment() != null) {
                    dialog.dismiss();
                    LaunchActivity.getLastFragment().presentFragment(ChatActivity.of(st.userId));
                }
            });

            if (TextUtils.isEmpty(st.caption)) {
                capTv.setVisibility(View.GONE);
            } else {
                capTv.setVisibility(View.VISIBLE);
                capTv.setText(st.caption);
            }

            DetorStoriesManager.markStoryViewedAndNotify(account, st, selfId);
            viewsTv.setText("👁 " + st.viewsCount + " views  •  Hold to pause • Swipe down to close");

            saveBtn.setOnClickListener(v -> saveStoryToGalleryAsync(ctx, st));

            boolean isOwner = (st.userId == selfId);
            addMoreBtn.setVisibility(isOwner ? View.VISIBLE : View.GONE);
            addMoreBtn.setOnClickListener(v -> {
                dialog.dismiss();
                showMediaPickerForStory(ctx, account, onMutated);
            });

            delBtn.setVisibility(isOwner ? View.VISIBLE : View.GONE);
            delBtn.setOnClickListener(v -> {
                isPaused[0] = true;
                new AlertDialog.Builder(ctx)
                        .setTitle("Delete Story?")
                        .setMessage("Remove this story from DetorGram?")
                        .setPositiveButton("Delete", (d, w) -> DetorStoriesManager.deleteStoryAsync(account, st.id, selfId, (ok, msg) -> {
                            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
                            if (ok) {
                                dialog.dismiss();
                                if (onMutated != null) onMutated.run();
                            } else {
                                isPaused[0] = false;
                            }
                        }))
                        .setNegativeButton("Cancel", (d, w) -> isPaused[0] = false)
                        .setOnCancelListener(d -> isPaused[0] = false)
                        .show();
            });

            spinner.setVisibility(View.VISIBLE);
            try { videoView.stopPlayback(); } catch (Throwable ignored) {}

            if ("video".equals(st.mediaType)) {
                photoView.setVisibility(View.GONE);
                videoView.setVisibility(View.VISIBLE);
                videoView.setVideoURI(Uri.parse(st.mediaUrl));
                videoView.setOnPreparedListener(mp -> {
                    spinner.setVisibility(View.GONE);
                    mp.setLooping(false);
                    videoView.start();
                });
                videoView.setOnCompletionListener(mp -> {
                    if (isClosed[0]) return;
                    if (curIdx[0] < list.size() - 1) {
                        curIdx[0]++;
                        showCurrent[0].run();
                    } else {
                        dialog.dismiss();
                    }
                });
                videoView.setOnErrorListener((mp, what, extra) -> {
                    spinner.setVisibility(View.GONE);
                    Toast.makeText(ctx, "Video playback error", Toast.LENGTH_SHORT).show();
                    return true;
                });
            } else {
                videoView.setVisibility(View.GONE);
                photoView.setVisibility(View.VISIBLE);
                photoView.setImageDrawable(null);
                DetorStoriesManager.loadBitmapAsync(st.mediaUrl, bmp -> {
                    spinner.setVisibility(View.GONE);
                    lastTickMs[0] = System.currentTimeMillis();
                    if (bmp != null) photoView.setImageBitmap(bmp);
                });
            }
        };

        // Gestures: Tap Left/Right to navigate, Hold to Pause, Swipe Down to Close
        final float[] downX = {0f};
        final float[] downY = {0f};
        final long[] downTime = {0L};
        final boolean[] holdTriggered = {false};

        final Runnable holdRunnable = () -> {
            holdTriggered[0] = true;
            isPaused[0] = true;
            topWrap.animate().alpha(0f).setDuration(150).start();
            botWrap.animate().alpha(0f).setDuration(150).start();
            try { if (videoView.isPlaying()) videoView.pause(); } catch (Throwable ignored) {}
        };

        root.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX[0] = ev.getX();
                    downY[0] = ev.getY();
                    downTime[0] = System.currentTimeMillis();
                    holdTriggered[0] = false;
                    timerHandler.postDelayed(holdRunnable, 220);
                    return true;

                case MotionEvent.ACTION_MOVE: {
                    float dy = ev.getY() - downY[0];
                    if (dy > AndroidUtilities.dp(24)) {
                        timerHandler.removeCallbacks(holdRunnable);
                        root.setTranslationY(Math.max(0f, dy));
                    }
                    return true;
                }

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    timerHandler.removeCallbacks(holdRunnable);
                    float dy = ev.getY() - downY[0];
                    if (dy > AndroidUtilities.dp(120)) {
                        dialog.dismiss();
                        return true;
                    }
                    if (root.getTranslationY() != 0f) {
                        root.animate().translationY(0f).setDuration(150).start();
                        return true;
                    }
                    if (holdTriggered[0]) {
                        holdTriggered[0] = false;
                        isPaused[0] = false;
                        lastTickMs[0] = System.currentTimeMillis();
                        topWrap.animate().alpha(1f).setDuration(150).start();
                        botWrap.animate().alpha(1f).setDuration(150).start();
                        try {
                            if ("video".equals(list.get(curIdx[0]).mediaType)) videoView.start();
                        } catch (Throwable ignored) {}
                        return true;
                    }
                    if (ev.getActionMasked() == MotionEvent.ACTION_UP && (System.currentTimeMillis() - downTime[0] < 350)) {
                        float x = ev.getX();
                        if (x < root.getWidth() * 0.30f) {
                            if (curIdx[0] > 0) {
                                curIdx[0]--;
                                showCurrent[0].run();
                            }
                        } else {
                            if (curIdx[0] < list.size() - 1) {
                                curIdx[0]++;
                                showCurrent[0].run();
                            } else {
                                dialog.dismiss();
                            }
                        }
                    }
                    return true;
            }
            return true;
        });

        dialog.setOnDismissListener(d -> {
            isClosed[0] = true;
            timerHandler.removeCallbacksAndMessages(null);
            try { videoView.stopPlayback(); } catch (Throwable ignored) {}
        });
        dialog.setContentView(root);
        showCurrent[0].run();
        timerHandler.postDelayed(tickRunnable[0], 33);
        dialog.show();
    }

    private static void saveStoryToGalleryAsync(final Context ctx, final DetorStoriesManager.StoryItem st) {
        if (ctx == null || st == null || TextUtils.isEmpty(st.mediaUrl)) return;
        Toast.makeText(ctx, "Saving story to gallery...", Toast.LENGTH_SHORT).show();
        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                boolean isVid = "video".equals(st.mediaType);
                File baseDir = Environment.getExternalStoragePublicDirectory(
                        isVid ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES
                );
                File dir = new File(baseDir, "DetorGram_Stories");
                if (!dir.exists()) dir.mkdirs();
                File out = new File(dir, "DetorStory_" + st.id + (isVid ? ".mp4" : ".jpg"));

                conn = (HttpURLConnection) new URL(st.mediaUrl).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(25000);
                conn.setRequestProperty("User-Agent", "DetorGram/" + DetorConfig.VERSION_NAME);
                if (conn.getResponseCode() != 200) {
                    AndroidUtilities.runOnUIThread(() -> Toast.makeText(ctx, "Download failed", Toast.LENGTH_SHORT).show());
                    return;
                }
                try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
                }
                MediaScannerConnection.scanFile(ctx, new String[]{out.getAbsolutePath()}, null, null);
                AndroidUtilities.runOnUIThread(() -> Toast.makeText(ctx, "Saved to " + dir.getName() + "!", Toast.LENGTH_SHORT).show());
            } catch (Throwable t) {
                AndroidUtilities.runOnUIThread(() -> Toast.makeText(ctx, "Save failed: " + t.getMessage(), Toast.LENGTH_SHORT).show());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static View makeAddStoryRing(Context ctx, View.OnClickListener click) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(AndroidUtilities.dp(68), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = AndroidUtilities.dp(10);
        col.setLayoutParams(lp);
        ScaleStateListAnimator.apply(col);

        FrameLayout circle = new FrameLayout(ctx);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF232B3F, 0xFF1A2030});
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(AndroidUtilities.dp(2), 0xFF4FC3F7);
        circle.setBackground(bg);

        ImageView plus = new ImageView(ctx);
        plus.setImageResource(R.drawable.msg_stories_add);
        plus.setColorFilter(new PorterDuffColorFilter(0xFF4FC3F7, PorterDuff.Mode.SRC_IN));
        circle.addView(plus, LayoutHelper.createFrame(26, 26, Gravity.CENTER));
        col.addView(circle, LayoutHelper.createLinear(58, 58));

        TextView lbl = new TextView(ctx);
        lbl.setText("Add Story");
        lbl.setTextColor(0xDDFFFFFF);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        lbl.setSingleLine(true);
        lbl.setPadding(0, AndroidUtilities.dp(5), 0, 0);
        col.addView(lbl);

        col.setOnClickListener(click);
        return col;
    }

    private static View makeUserStoryRing(Context ctx, List<DetorStoriesManager.StoryItem> uStories, View.OnClickListener click) {
        DetorStoriesManager.StoryItem latest = uStories.get(0);
        boolean hasUnviewed = false;
        for (DetorStoriesManager.StoryItem s : uStories) {
            if (!s.viewed) { hasUnviewed = true; break; }
        }

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(AndroidUtilities.dp(68), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = AndroidUtilities.dp(10);
        col.setLayoutParams(lp);
        ScaleStateListAnimator.apply(col);

        FrameLayout ring = new FrameLayout(ctx);
        GradientDrawable rbg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                hasUnviewed ? new int[]{0xFFFF4081, 0xFF7C4DFF, 0xFF00E5FF} : new int[]{0xFF455A64, 0xFF37474F}
        );
        rbg.setShape(GradientDrawable.OVAL);
        ring.setBackground(rbg);
        ring.setPadding(AndroidUtilities.dp(2.5f), AndroidUtilities.dp(2.5f), AndroidUtilities.dp(2.5f), AndroidUtilities.dp(2.5f));

        FrameLayout inner = new FrameLayout(ctx);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setShape(GradientDrawable.OVAL);
        ibg.setColor(0xFF1D2740);
        inner.setBackground(ibg);
        inner.setClipToOutline(true);
        inner.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });

        String initial = TextUtils.isEmpty(latest.name) ? "D" : latest.name.substring(0, 1).toUpperCase(Locale.US);
        TextView initTv = new TextView(ctx);
        initTv.setText(initial);
        initTv.setTextColor(Color.WHITE);
        initTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        initTv.setTypeface(Typeface.DEFAULT_BOLD);
        initTv.setGravity(Gravity.CENTER);
        inner.addView(initTv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        if ("photo".equals(latest.mediaType)) {
            ImageView img = new ImageView(ctx);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            inner.addView(img, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            DetorStoriesManager.loadBitmapAsync(latest.mediaUrl, bmp -> {
                if (bmp != null) {
                    img.setImageBitmap(bmp);
                    initTv.setVisibility(View.GONE);
                }
            });
        }
        ring.addView(inner, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        if (uStories.size() > 1) {
            TextView cnt = new TextView(ctx);
            cnt.setText(String.valueOf(uStories.size()));
            cnt.setTextColor(Color.WHITE);
            cnt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 9.5f);
            cnt.setTypeface(Typeface.DEFAULT_BOLD);
            cnt.setGravity(Gravity.CENTER);
            GradientDrawable cbg = new GradientDrawable();
            cbg.setShape(GradientDrawable.OVAL);
            cbg.setColor(0xFF6C3BFF);
            cbg.setStroke(AndroidUtilities.dp(1.2f), 0xFF0E121D);
            cnt.setBackground(cbg);
            ring.addView(cnt, LayoutHelper.createFrame(18, 18, Gravity.BOTTOM | Gravity.RIGHT));
        }

        col.addView(ring, LayoutHelper.createLinear(58, 58));

        TextView name = new TextView(ctx);
        name.setText(latest.name);
        name.setTextColor(Color.WHITE);
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(0, AndroidUtilities.dp(5), 0, 0);
        col.addView(name);

        col.setOnClickListener(click);
        return col;
    }

    private static View makeStoryFeedCard(Context ctx, DetorStoriesManager.StoryItem st, View.OnClickListener click) {
        FrameLayout card = new FrameLayout(ctx);
        card.setBackgroundColor(0xFF1A2234);
        card.setClipToOutline(true);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(14));
            }
        });
        ScaleStateListAnimator.apply(card);

        ImageView preview = new ImageView(ctx);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(preview, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        if ("photo".equals(st.mediaType)) {
            DetorStoriesManager.loadBitmapAsync(st.mediaUrl, bmp -> {
                if (bmp != null) preview.setImageBitmap(bmp);
            });
        } else {
            ImageView vidIcon = new ImageView(ctx);
            vidIcon.setImageResource(R.drawable.msg_video);
            vidIcon.setColorFilter(new PorterDuffColorFilter(0xCCFFFFFF, PorterDuff.Mode.SRC_IN));
            card.addView(vidIcon, LayoutHelper.createFrame(42, 42, Gravity.CENTER));
        }

        View scrim = new View(ctx);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xCC000000}));
        card.addView(scrim, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 86, Gravity.BOTTOM));

        TextView badge = new TextView(ctx);
        badge.setText("video".equals(st.mediaType) ? "VIDEO" : DetorStoriesManager.formatTimeAgo(st.createdAt));
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 9.5f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(AndroidUtilities.dp(7), AndroidUtilities.dp(3), AndroidUtilities.dp(7), AndroidUtilities.dp(3));
        GradientDrawable bbg = new GradientDrawable();
        bbg.setCornerRadius(AndroidUtilities.dp(8));
        bbg.setColor("video".equals(st.mediaType) ? 0xCCFF4081 : 0x99000000);
        badge.setBackground(bbg);
        card.addView(badge, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.TOP | Gravity.RIGHT, 0, 8, 8, 0));

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10), AndroidUtilities.dp(8));

        TextView uname = new TextView(ctx);
        uname.setText(st.name);
        uname.setTextColor(Color.WHITE);
        uname.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        uname.setTypeface(Typeface.DEFAULT_BOLD);
        uname.setSingleLine(true);
        uname.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(uname);

        TextView meta = new TextView(ctx);
        meta.setText(st.viewsCount + " views • " + DetorStoriesManager.formatTimeAgo(st.createdAt));
        meta.setTextColor(0xCCFFFFFF);
        meta.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f);
        meta.setSingleLine(true);
        info.addView(meta);

        card.addView(info, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
        card.setOnClickListener(click);
        return card;
    }
}
