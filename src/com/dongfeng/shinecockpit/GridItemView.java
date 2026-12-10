package com.dongfeng.shinecockpit;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Builds the visual content for an app shortcut or a folder cell:
 * icon (or 2x2 folder preview) above a single-line label.
 *
 * Sizes are expressed in base pixels of the 960 x 1080 design canvas and
 * multiplied by the current viewport scale.
 */
public final class GridItemView {

    /** Icon box on the widget grid, in base canvas px (the 5 quick apps use 68). */
    public static final float ICON_BASE = 68f;

    private GridItemView() {
    }

    public static View build(Context ctx, GridItem item, float scale) {
        if (ctx == null || item == null) return new View(ctx);
        if (scale <= 0f) scale = 1f;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);

        int iconSize = Math.round(ICON_BASE * scale);
        int labelHeight = Math.round(26f * scale);

        if (item.isFolder()) {
            root.addView(buildFolderIcon(ctx, item, iconSize, scale),
                    new LinearLayout.LayoutParams(iconSize, iconSize));
        } else {
            ImageView iv = new ImageView(ctx);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Drawable d = AppIconCache.getIcon(ctx, item.packageName, item.activityName);
            if (d != null) iv.setImageDrawable(d);
            root.addView(iv, new LinearLayout.LayoutParams(iconSize, iconSize));
        }

        TextView label = new TextView(ctx);
        String text = item.isFolder()
                ? (TextUtils.isEmpty(item.folderName) || "Folder".equalsIgnoreCase(item.folderName)
                    ? FluentTheme.t("folder") : item.folderName)
                : (TextUtils.isEmpty(item.label)
                    ? AppIconCache.getLabel(ctx, item.packageName, item.activityName)
                    : item.label);
        label.setText(text);
        label.setTextColor(Color.parseColor("#FFFFFF"));
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, 20f * scale);
        label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        label.setShadowLayer(Math.max(1f, 5f * scale), 0f, Math.max(1f, 2f * scale), 0xCC000000);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, labelHeight);
        labelLp.topMargin = Math.round(8f * scale);
        root.addView(label, labelLp);

        return root;
    }

    private static View buildFolderIcon(Context ctx, GridItem item, int size, float scale) {
        FrameLayout frame = new FrameLayout(ctx);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1A1A1A"));
        bg.setCornerRadius(16f * scale);
        bg.setStroke(Math.max(1, Math.round(scale)), Color.parseColor("#2A2A2A"));
        frame.setBackground(bg);

        int pad = Math.max(2, Math.round(6f * scale));
        int cell = (size - pad * 3) / 2;
        for (int i = 0; i < 4; i++) {
            ImageView mini = new ImageView(ctx);
            mini.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (i < item.apps.size()) {
                GridItem.FolderApp a = item.apps.get(i);
                Drawable d = AppIconCache.getIcon(ctx, a.packageName, a.activityName);
                if (d != null) mini.setImageDrawable(d);
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(cell, cell);
            lp.leftMargin = pad + (i % 2) * (cell + pad);
            lp.topMargin = pad + (i / 2) * (cell + pad);
            frame.addView(mini, lp);
        }
        return frame;
    }
}
