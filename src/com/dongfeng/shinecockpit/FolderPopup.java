package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * Centered dark popup that shows the contents of a folder.
 * Supports renaming, adding apps, and long-press removal.
 */
public final class FolderPopup {

    public interface Listener {
        void onRename(String newName);

        void onAddApps(ArrayList<GridItem.FolderApp> apps);

        void onRemoveApp(GridItem.FolderApp app);
    }

    private final Context ctx;
    private final GridItem folder;
    private final Listener listener;

    private Dialog dialog;
    private TextView titleView;
    private LinearLayout gridWrap;

    public FolderPopup(Context ctx, GridItem folder, Listener listener) {
        this.ctx = ctx;
        this.folder = folder;
        this.listener = listener;
    }

    public void show() {
        LinearLayout panel = DarkPanel.panel(ctx);

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        titleView = new TextView(ctx);
        titleView.setText(folder.folderName == null || folder.folderName.isEmpty()
                ? "Folder" : folder.folderName);
        titleView.setTextColor(DarkPanel.TEXT);
        titleView.setTextSize(17f);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleView.setPadding(CockpitLayout.dp(ctx, 6), 0, 0, 0);
        titleView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRename();
            }
        });
        header.addView(titleView, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView addBtn = new TextView(ctx);
        addBtn.setText("+");
        addBtn.setTextColor(DarkPanel.TEXT);
        addBtn.setTextSize(22f);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setBackground(DarkPanel.rounded(ctx, DarkPanel.BG_ROW, 12, DarkPanel.BORDER));
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addApps();
            }
        });
        header.addView(addBtn, new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 48), CockpitLayout.dp(ctx, 48)));

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = CockpitLayout.dp(ctx, 10);
        panel.addView(header, hlp);

        gridWrap = new LinearLayout(ctx);
        gridWrap.setOrientation(LinearLayout.VERTICAL);
        panel.addView(gridWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rebuild();

        int maxH = CockpitLayout.dialogMaxHeight(ctx,
                ctx.getResources().getDisplayMetrics().heightPixels);
        dialog = DarkPanel.show(ctx, panel, true);
    }

    public void dismiss() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }

    private void rebuild() {
        if (gridWrap == null) return;
        gridWrap.removeAllViews();

        float scale = ctx.getResources().getDisplayMetrics().widthPixels / 960f;
        if (scale <= 0f) scale = 1f;

        LinearLayout row = null;
        for (int i = 0; i < folder.apps.size(); i++) {
            final GridItem.FolderApp app = folder.apps.get(i);

            if (i % 4 == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                gridWrap.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            LinearLayout cell = new LinearLayout(ctx);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, CockpitLayout.dp(ctx, 4), 0, CockpitLayout.dp(ctx, 4));

            ImageView iv = new ImageView(ctx);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Drawable d = AppIconCache.getIcon(ctx, app.packageName, app.activityName);
            if (d != null) iv.setImageDrawable(d);
            int iconPx = Math.max(CockpitLayout.dp(ctx, 30), Math.round(64f * scale));
            cell.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));

            TextView tv = new TextView(ctx);
            tv.setText(app.label);
            tv.setTextColor(DarkPanel.TEXT);
            tv.setTextSize(11f);
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = CockpitLayout.dp(ctx, 3);
            cell.addView(tv, tlp);

            cell.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    try {
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    } catch (Throwable ignored) {
                    }
                    folder.apps.remove(app);
                    if (listener != null) listener.onRemoveApp(app);
                    if (folder.apps.isEmpty()) {
                        dismiss();
                    } else {
                        rebuild();
                    }
                    return true;
                }
            });

            if (row != null) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                row.addView(cell, lp);
            }
        }

        if (folder.apps.isEmpty()) {
            TextView empty = new TextView(ctx);
            empty.setText("Folder is empty");
            empty.setTextColor(DarkPanel.TEXT_DIM);
            empty.setTextSize(13f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, CockpitLayout.dp(ctx, 18), 0, CockpitLayout.dp(ctx, 18));
            gridWrap.addView(empty, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void addApps() {
        Set<String> excluded = new HashSet<String>();
        for (GridItem.FolderApp a : folder.apps) {
            excluded.add(a.packageName + "/" + a.activityName);
        }
        AppPickerDialog.show(ctx, true, excluded, new AppPickerDialog.Listener() {
            @Override
            public void onPicked(ArrayList<GridItem.FolderApp> apps) {
                if (apps == null || apps.isEmpty()) return;
                for (GridItem.FolderApp a : apps) {
                    boolean exists = false;
                    for (GridItem.FolderApp b : folder.apps) {
                        if (b.packageName.equals(a.packageName)
                                && b.activityName.equals(a.activityName)) {
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) folder.apps.add(a);
                }
                if (listener != null) listener.onAddApps(apps);
                rebuild();
            }
        });
    }

    private void showRename() {
        final LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.title(ctx, "Folder name"));

        final EditText input = new EditText(ctx);
        input.setText(folder.folderName);
        input.setSingleLine(true);
        input.setTextColor(DarkPanel.TEXT);
        input.setHintTextColor(DarkPanel.TEXT_DIM);
        input.setTextSize(16f);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setBackground(DarkPanel.rounded(ctx, DarkPanel.BG_ROW, 10, DarkPanel.BORDER));
        int pad = CockpitLayout.dp(ctx, 12);
        input.setPadding(pad, pad, pad, pad);
        panel.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 52)));

        final Dialog[] holder = new Dialog[1];
        TextView ok = new TextView(ctx);
        ok.setText("Save");
        ok.setTextColor(Color.parseColor("#0A0A0A"));
        ok.setTextSize(15f);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(DarkPanel.rounded(ctx, DarkPanel.ACCENT, 12, 0));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) name = "Folder";
                folder.folderName = name;
                if (titleView != null) titleView.setText(name);
                if (listener != null) listener.onRename(name);
                if (holder[0] != null) holder[0].dismiss();
            }
        });
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 52));
        okLp.topMargin = CockpitLayout.dp(ctx, 10);
        panel.addView(ok, okLp);

        holder[0] = DarkPanel.show(ctx, panel, true);
    }
}
