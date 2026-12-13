package org.telegram.ui;

import android.app.Dialog;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Size;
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
import org.telegram.messenger.DetorStoriesManager;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DetorStoriesSheet {

    public static final int HOME_STORIES_MENU_ID = 9995;

    // ==================== HOME ACTIONBAR BUTTON ====================
    public static void attachHomeButton(final DialogsActivity activity, ActionBarMenu menu) {
        if (activity == null || menu == null) return;
        final Context ctx = activity.getParentActivity();
        if (ctx == null) return;

        ActionBarMenuItem item = menu.addItemWithWidth(HOME_STORIES_MENU_ID, 0, AndroidUtilities.dp(40));
        item.setContentDescription("DetorGram Stories");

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

        item.setOnClickListener(v -> show(activity.getParentActivity(), activity.getCurrentAccount()));
    }

    // ==================== MAIN DETOR STORIES HUB SHEET ====================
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

        // Top Gradient Banner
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
        sub.setText("Free 24h Stories • Visible to DetorGram Users");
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
        postBtn.setOnClickListener(v -> showMediaPickerForStory(ctx, account, () -> loadAndRenderHub(ctx, account, root, sheet)));
        header.addView(postBtn);

        root.addView(header);

        // Loading indicator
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
                et2.setText("Pehli story post karein — sabhi DetorGram users ko 24 ghante tak dikhegi!");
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
                firstBtn.setOnClickListener(v -> showMediaPickerForStory(ctx, account, () -> loadAndRenderHub(ctx, account, root, sheet)));
                empty.addView(firstBtn);

                root.addView(empty);
                return;
            }

            // Group stories by user for top Story Rings
            Map<Long, List<DetorStoriesManager.StoryItem>> byUser = new LinkedHashMap<>();
            for (DetorStoriesManager.StoryItem s : stories) {
                List<DetorStoriesManager.StoryItem> uList = byUser.get(s.userId);
                if (uList == null) {
                    uList = new ArrayList<>();
                    byUser.put(s.userId, uList);
                }
                uList.add(s);
            }

            // Horizontal Rings Strip
            HorizontalScrollView ringScroll = new HorizontalScrollView(ctx);
            ringScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout ringRow = new LinearLayout(ctx);
            ringRow.setOrientation(LinearLayout.HORIZONTAL);
            ringRow.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(4), AndroidUtilities.dp(2), AndroidUtilities.dp(14));

            // "Your Story +" first ring
            ringRow.addView(makeAddStoryRing(ctx, v -> showMediaPickerForStory(ctx, account, () -> loadAndRenderHub(ctx, account, root, sheet))));

            for (Map.Entry<Long, List<DetorStoriesManager.StoryItem>> entry : byUser.entrySet()) {
                final List<DetorStoriesManager.StoryItem> uStories = entry.getValue();
                ringRow.addView(makeUserStoryRing(ctx, uStories, v ->
                        showFullScreenViewer(ctx, account, uStories, 0, () -> loadAndRenderHub(ctx, account, root, sheet))
                ));
            }
            ringScroll.addView(ringRow);
            root.addView(ringScroll);

            // Section Title
            TextView secTitle = new TextView(ctx);
            secTitle.setText("Active Stories (" + stories.size() + ")");
            secTitle.setTextColor(0xFF7CC6FF);
            secTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            secTitle.setTypeface(Typeface.DEFAULT_BOLD);
            secTitle.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), AndroidUtilities.dp(8));
            root.addView(secTitle);

            // 2-Column Stories Preview Grid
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

        // Bottom dark scrim
        View scrim = new View(ctx);
        GradientDrawable sbg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xCC000000}
        );
        scrim.setBackground(sbg);
        card.addView(scrim, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 86, Gravity.BOTTOM));

        // Top-right media badge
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

        // Bottom user info + views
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

    // ==================== VISUAL GALLERY PICKER FOR POSTING STORY ====================
    private static class MediaEntry {
        final long id;
        final String path;
        final boolean isVideo;
        final long durSec;
        MediaEntry(long id, String path, boolean isVideo, long durSec) {
            this.id = id;
            this.path = path;
            this.isVideo = isVideo;
            this.durSec = durSec;
        }
    }

    public static void showMediaPickerForStory(final Context ctx, final int account, final Runnable onPosted) {
        if (ctx == null) return;

        final LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(16));

        TextView title = new TextView(ctx);
        title.setText("Post to DetorGram Stories");
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        title.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), AndroidUtilities.dp(8));
        container.addView(title);

        // Photos / Videos toggle tabs
        LinearLayout tabRow = new LinearLayout(ctx);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = AndroidUtilities.dp(10);
        tabRow.setLayoutParams(tlp);

        final TextView tabPhotos = new TextView(ctx);
        final TextView tabVideos = new TextView(ctx);
        tabPhotos.setText("Photos");
        tabVideos.setText("Videos (<14 MB)");
        tabPhotos.setGravity(Gravity.CENTER);
        tabVideos.setGravity(Gravity.CENTER);
        tabPhotos.setPadding(0, AndroidUtilities.dp(9), 0, AndroidUtilities.dp(9));
        tabVideos.setPadding(0, AndroidUtilities.dp(9), 0, AndroidUtilities.dp(9));
        tabPhotos.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        tabVideos.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);

        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l1.rightMargin = AndroidUtilities.dp(6);
        tabRow.addView(tabPhotos, l1);
        tabRow.addView(tabVideos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        container.addView(tabRow);

        ScrollView scroll = new ScrollView(ctx);
        final LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(grid, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int maxH = Math.min(AndroidUtilities.dp(440), (int) (AndroidUtilities.displaySize.y * 0.60f));
        container.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, maxH));

        BottomSheet.Builder b = new BottomSheet.Builder(ctx);
        b.setCustomView(container);
        final BottomSheet pickerSheet = b.create();

        Runnable[] renderTab = new Runnable[1];
        final boolean[] showVideos = {false};

        renderTab[0] = () -> {
            styleTab(tabPhotos, !showVideos[0]);
            styleTab(tabVideos, showVideos[0]);
            grid.removeAllViews();

            List<MediaEntry> items = queryGalleryMedia(ctx, showVideos[0]);
            if (items.isEmpty()) {
                TextView empty = new TextView(ctx);
                empty.setText(showVideos[0] ? "No videos found (allow Media permission)" : "No photos found (allow Media permission)");
                empty.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, AndroidUtilities.dp(40), 0, AndroidUtilities.dp(40));
                grid.addView(empty);
                return;
            }

            int cols = 3;
            int gap = AndroidUtilities.dp(6);
            int tileSize = Math.max(AndroidUtilities.dp(90), (AndroidUtilities.displaySize.x - AndroidUtilities.dp(48) - gap * 2) / cols);

            for (int i = 0; i < items.size(); i += cols) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, tileSize);
                rlp.bottomMargin = gap;
                row.setLayoutParams(rlp);

                for (int c = 0; c < cols; c++) {
                    int idx = i + c;
                    if (idx >= items.size()) {
                        View sp = new View(ctx);
                        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, tileSize, 1f);
                        if (c < cols - 1) slp.rightMargin = gap;
                        row.addView(sp, slp);
                        continue;
                    }
                    final MediaEntry entry = items.get(idx);
                    FrameLayout tile = new FrameLayout(ctx);
                    tile.setBackgroundColor(Theme.isCurrentThemeDark() ? 0xFF1F2636 : 0xFFE8ECF2);
                    tile.setClipToOutline(true);
                    tile.setOutlineProvider(new ViewOutlineProvider() {
                        @Override
                        public void getOutline(View view, Outline outline) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(10));
                        }
                    });
                    ScaleStateListAnimator.apply(tile);

                    ImageView thumb = new ImageView(ctx);
                    thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    tile.addView(thumb, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

                    if (entry.isVideo) {
                        TextView db = new TextView(ctx);
                        db.setText(String.format(Locale.US, "%d:%02d", entry.durSec / 60L, entry.durSec % 60L));
                        db.setTextColor(Color.WHITE);
                        db.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
                        db.setTypeface(Typeface.DEFAULT_BOLD);
                        db.setPadding(AndroidUtilities.dp(5), AndroidUtilities.dp(2), AndroidUtilities.dp(5), AndroidUtilities.dp(2));
                        GradientDrawable dbg = new GradientDrawable();
                        dbg.setCornerRadius(AndroidUtilities.dp(6));
                        dbg.setColor(0xAA000000);
                        db.setBackground(dbg);
                        tile.addView(db, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                                Gravity.BOTTOM | Gravity.RIGHT, 0, 0, 5, 5));
                    }

                    Utilities.globalQueue.postRunnable(() -> {
                        Bitmap bmp = loadGalleryThumb(ctx, entry);
                        if (bmp != null) {
                            AndroidUtilities.runOnUIThread(() -> thumb.setImageBitmap(bmp));
                        }
                    });

                    tile.setOnClickListener(v -> {
                        pickerSheet.dismiss();
                        showCaptionAndConfirmUpload(ctx, account, entry, onPosted);
                    });

                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, tileSize, 1f);
                    if (c < cols - 1) ilp.rightMargin = gap;
                    row.addView(tile, ilp);
                }
                grid.addView(row);
            }
        };

        tabPhotos.setOnClickListener(v -> { showVideos[0] = false; renderTab[0].run(); });
        tabVideos.setOnClickListener(v -> { showVideos[0] = true; renderTab[0].run(); });

        renderTab[0].run();
        pickerSheet.show();
    }

    private static void showCaptionAndConfirmUpload(final Context ctx, final int account, final MediaEntry entry, final Runnable onPosted) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), 0);

        EditText etCap = new EditText(ctx);
        etCap.setHint("Add a caption (optional)...");
        etCap.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        etCap.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        box.addView(etCap);

        new AlertDialog.Builder(ctx)
                .setTitle("Post " + (entry.isVideo ? "Video" : "Photo") + " Story (24h)")
                .setView(box)
                .setPositiveButton("Post Story", (d, w) -> {
                    Toast.makeText(ctx, "Uploading story...", Toast.LENGTH_SHORT).show();
                    DetorStoriesManager.uploadStoryAsync(account, new File(entry.path), entry.isVideo,
                            etCap.getText().toString(), (ok, msg) -> {
                                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
                                if (ok && onPosted != null) onPosted.run();
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==================== FULL-SCREEN STORY VIEWER ====================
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

        // Top Bar
        LinearLayout topWrap = new LinearLayout(ctx);
        topWrap.setOrientation(LinearLayout.VERTICAL);
        topWrap.setPadding(AndroidUtilities.dp(12), AndroidUtilities.statusBarHeight + AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        GradientDrawable tScrim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xBB000000, 0x00000000});
        topWrap.setBackground(tScrim);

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

        LinearLayout uCol = new LinearLayout(ctx);
        uCol.setOrientation(LinearLayout.VERTICAL);
        uCol.addView(uName);
        uCol.addView(uMeta);
        userRow.addView(uCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final TextView delBtn = new TextView(ctx);
        delBtn.setText("Delete");
        delBtn.setTextColor(0xFFFF8A80);
        delBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        delBtn.setTypeface(Typeface.DEFAULT_BOLD);
        delBtn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6), AndroidUtilities.dp(10), AndroidUtilities.dp(6));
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

        // Bottom Bar (Caption + Views)
        LinearLayout botWrap = new LinearLayout(ctx);
        botWrap.setOrientation(LinearLayout.VERTICAL);
        botWrap.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18), AndroidUtilities.dp(16), AndroidUtilities.dp(24));
        GradientDrawable bScrim = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xCC000000, 0x00000000});
        botWrap.setBackground(bScrim);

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
        final Runnable[] showCurrent = new Runnable[1];

        showCurrent[0] = () -> {
            if (curIdx[0] < 0 || curIdx[0] >= list.size()) {
                dialog.dismiss();
                return;
            }
            final DetorStoriesManager.StoryItem st = list.get(curIdx[0]);

            // Progress segments
            segRow.removeAllViews();
            for (int i = 0; i < list.size(); i++) {
                View seg = new View(ctx);
                GradientDrawable sg = new GradientDrawable();
                sg.setCornerRadius(AndroidUtilities.dp(2));
                sg.setColor(i <= curIdx[0] ? Color.WHITE : 0x55FFFFFF);
                seg.setBackground(sg);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(3), 1f);
                if (i < list.size() - 1) slp.rightMargin = AndroidUtilities.dp(3);
                segRow.addView(seg, slp);
            }

            uName.setText(st.name);
            String unamePart = TextUtils.isEmpty(st.username) ? "" : ("@" + st.username + " • ");
            uMeta.setText(unamePart + DetorStoriesManager.formatTimeAgo(st.createdAt));

            if (TextUtils.isEmpty(st.caption)) {
                capTv.setVisibility(View.GONE);
            } else {
                capTv.setVisibility(View.VISIBLE);
                capTv.setText(st.caption);
            }

            if (!st.viewed) {
                st.viewed = true;
                st.viewsCount++;
                DetorStoriesManager.markViewedAsync(st.id, selfId);
            }
            viewsTv.setText("👁 " + st.viewsCount + " views  •  Tap left/right to navigate");

            boolean isOwner = (st.userId == selfId);
            delBtn.setVisibility(isOwner ? View.VISIBLE : View.GONE);
            delBtn.setOnClickListener(v -> new AlertDialog.Builder(ctx)
                    .setTitle("Delete Story?")
                    .setMessage("Remove this story from DetorGram?")
                    .setPositiveButton("Delete", (d, w) -> DetorStoriesManager.deleteStoryAsync(st.id, selfId, (ok, msg) -> {
                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
                        if (ok) {
                            dialog.dismiss();
                            if (onMutated != null) onMutated.run();
                        }
                    }))
                    .setNegativeButton("Cancel", null)
                    .show());

            spinner.setVisibility(View.VISIBLE);
            try { videoView.stopPlayback(); } catch (Throwable ignored) {}

            if ("video".equals(st.mediaType)) {
                photoView.setVisibility(View.GONE);
                videoView.setVisibility(View.VISIBLE);
                videoView.setVideoURI(Uri.parse(st.mediaUrl));
                videoView.setOnPreparedListener(mp -> {
                    spinner.setVisibility(View.GONE);
                    mp.setLooping(true);
                    videoView.start();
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
                    if (bmp != null) photoView.setImageBitmap(bmp);
                });
            }
        };

        // Tap left 30% -> previous, right 70% -> next
        root.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_UP) {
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
                return true;
            }
            return true;
        });

        dialog.setOnDismissListener(d -> {
            try { videoView.stopPlayback(); } catch (Throwable ignored) {}
        });
        dialog.setContentView(root);
        showCurrent[0].run();
        dialog.show();
    }

    private static void styleTab(TextView tv, boolean selected) {
        tv.setTextColor(selected ? Color.WHITE : Theme.getColor(Theme.key_dialogTextBlack));
        tv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(12));
        bg.setColor(selected ? 0xFF6C3BFF : (Theme.isCurrentThemeDark() ? 0x1EFFFFFF : 0x12000000));
        tv.setBackground(bg);
    }

    private static List<MediaEntry> queryGalleryMedia(Context ctx, boolean videos) {
        List<MediaEntry> out = new ArrayList<>();
        Cursor cur = null;
        try {
            if (videos) {
                String[] proj = {MediaStore.Video.Media._ID, MediaStore.Video.Media.DATA, MediaStore.Video.Media.DURATION, MediaStore.Video.Media.SIZE};
                cur = ctx.getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, null, null, MediaStore.Video.Media.DATE_MODIFIED + " DESC");
                while (cur != null && cur.moveToNext() && out.size() < 48) {
                    long id = cur.getLong(0);
                    String p = cur.getString(1);
                    long dur = Math.max(0L, cur.getLong(2) / 1000L);
                    long sz = cur.getLong(3);
                    if (TextUtils.isEmpty(p) || !new File(p).exists()) continue;
                    if (sz > 14L * 1024L * 1024L) continue;
                    out.add(new MediaEntry(id, p, true, dur));
                }
            } else {
                String[] proj = {MediaStore.Images.Media._ID, MediaStore.Images.Media.DATA};
                cur = ctx.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj, null, null, MediaStore.Images.Media.DATE_MODIFIED + " DESC");
                while (cur != null && cur.moveToNext() && out.size() < 60) {
                    long id = cur.getLong(0);
                    String p = cur.getString(1);
                    if (TextUtils.isEmpty(p) || !new File(p).exists()) continue;
                    out.add(new MediaEntry(id, p, false, 0L));
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) try { cur.close(); } catch (Throwable ignored) {}
        }
        return out;
    }

    private static Bitmap loadGalleryThumb(Context ctx, MediaEntry entry) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Uri base = entry.isVideo ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                Uri uri = ContentUris.withAppendedId(base, entry.id);
                Bitmap b = ctx.getContentResolver().loadThumbnail(uri, new Size(240, 240), null);
                if (b != null) return b;
            } catch (Throwable ignored) {}
        }
        try {
            if (entry.isVideo) {
                @SuppressWarnings("deprecation")
                Bitmap b = ThumbnailUtils.createVideoThumbnail(entry.path, MediaStore.Images.Thumbnails.MINI_KIND);
                if (b != null) return b;
            } else {
                @SuppressWarnings("deprecation")
                Bitmap b = MediaStore.Images.Thumbnails.getThumbnail(ctx.getContentResolver(), entry.id, MediaStore.Images.Thumbnails.MINI_KIND, null);
                if (b != null) return b;
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
