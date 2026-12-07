package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * Compact Windows 11 folder popup that auto-sizes to its apps up to a 2x2 grid.
 * Supports renaming, adding apps, launching apps on tap, and long-press removal.
 */
public final class FolderPopup {

    public interface Listener {
        void onRename(String newName);

        void onAddApps(ArrayList<GridItem.FolderApp> apps);

        void onRemoveApp(GridItem.FolderApp app);

        void onRenameApp(GridItem.FolderApp app);
    }

    private final Context ctx;
    private final GridItem folder;
    private final boolean allowEdit;
    private final Listener listener;

    private Dialog dialog;
    private LinearLayout panel;
    private ScrollView scrollView;
    private TextView titleView;
    private LinearLayout gridWrap;

    public FolderPopup(Context ctx, GridItem folder, Listener listener) {
        this(ctx, folder, true, listener);
    }

    public FolderPopup(Context ctx, GridItem folder, boolean allowEdit, Listener listener) {
        this.ctx = ctx;
        this.folder = folder;
        this.allowEdit = allowEdit;
        this.listener = listener;
    }

    public void show() {
        panel = DarkPanel.panel(ctx);

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(header);

        LinearLayout titleWrap = new LinearLayout(ctx);
        titleWrap.setOrientation(LinearLayout.HORIZONTAL);
        titleWrap.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(titleWrap);
        if (allowEdit) {
            titleWrap.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showRename();
                }
            });
        }

        titleView = new TextView(ctx);
        titleView.setText(folder.folderName == null || folder.folderName.isEmpty()
                ? FluentTheme.t("folder") : folder.folderName);
        titleView.setTextColor(FluentTheme.text());
        titleView.setTextSize(22f);
        titleView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleView.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        titleWrap.addView(titleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView editGlyph = new TextView(ctx);
        editGlyph.setText("\u270E");
        editGlyph.setTextColor(FluentTheme.textDim());
        editGlyph.setTextSize(16f);
        editGlyph.setGravity(Gravity.CENTER);
        if (!allowEdit) editGlyph.setVisibility(View.GONE);
        LinearLayout.LayoutParams egLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        egLp.setMarginStart(CockpitLayout.dp(ctx, 8));
        titleWrap.addView(editGlyph, egLp);

        LinearLayout.LayoutParams twLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        twLp.setMarginEnd(CockpitLayout.dp(ctx, 10));
        header.addView(titleWrap, twLp);

        TextView addBtn = new TextView(ctx);
        addBtn.setText("+");
        addBtn.setTextColor(FluentTheme.accent());
        addBtn.setTextSize(22f);
        addBtn.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        addBtn.setIncludeFontPadding(false);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setBackground(DarkPanel.rounded(ctx, FluentTheme.bgRow(),
                FluentTheme.RADIUS_CONTROL, 0));
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addApps();
            }
        });
        int btnSz = CockpitLayout.dp(ctx, 42);
        if (allowEdit) {
            header.addView(addBtn, new LinearLayout.LayoutParams(btnSz, btnSz));
        }

        TextView closeBtn = new TextView(ctx);
        closeBtn.setText("\u2715");
        closeBtn.setTextColor(FluentTheme.text());
        closeBtn.setTextSize(19f);
        closeBtn.setIncludeFontPadding(false);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(DarkPanel.rounded(ctx, FluentTheme.bgRow(),
                FluentTheme.RADIUS_CONTROL, 0));
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(btnSz, btnSz);
        cLp.setMarginStart(CockpitLayout.dp(ctx, 8));
        header.addView(closeBtn, cLp);

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = CockpitLayout.dp(ctx, 14);
        panel.addView(header, hlp);

        scrollView = new ScrollView(ctx);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        gridWrap = new LinearLayout(ctx);
        gridWrap.setOrientation(LinearLayout.VERTICAL);
        FluentTheme.applyDirection(gridWrap);
        scrollView.addView(gridWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int initialW = computeFolderWidthPx();
        rebuild();
        dialog = DarkPanel.show(ctx, panel, true, initialW, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public void dismiss() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }

    private int computeFolderWidthPx() {
        int count = folder.apps.size();
        return CockpitLayout.dp(ctx, count <= 1 ? 290 : 396);
    }

    private void rebuild() {
        if (gridWrap == null) return;
        gridWrap.removeAllViews();

        int count = folder.apps.size();
        int cols = (count <= 1) ? 1 : 2;
        int cellGap = CockpitLayout.dp(ctx, 12);
        int halfGap = cellGap / 2;

        if (scrollView != null && scrollView.getLayoutParams() != null) {
            ViewGroup.LayoutParams slp = scrollView.getLayoutParams();
            slp.height = (count > 4)
                    ? CockpitLayout.dp(ctx, 286)
                    : ViewGroup.LayoutParams.WRAP_CONTENT;
            scrollView.setLayoutParams(slp);
        }
        if (panel != null && panel.getLayoutParams() != null) {
            ViewGroup.LayoutParams plp = panel.getLayoutParams();
            int targetW = computeFolderWidthPx();
            if (plp.width != targetW) {
                plp.width = targetW;
                panel.setLayoutParams(plp);
            }
        }

        LinearLayout row = null;
        int totalRows = (count + cols - 1) / cols;
        for (int i = 0; i < count; i++) {
            final GridItem.FolderApp app = folder.apps.get(i);
            int rowIdx = i / cols;

            if (i % cols == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                FluentTheme.applyDirection(row);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (rowIdx < totalRows - 1) rlp.bottomMargin = cellGap;
                gridWrap.addView(row, rlp);
            }

            LinearLayout cell = new LinearLayout(ctx);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(DarkPanel.rounded(ctx, FluentTheme.bgRow(),
                    FluentTheme.RADIUS_DIALOG, 0));
            int cPad = CockpitLayout.dp(ctx, 12);
            cell.setPadding(cPad, cPad, cPad, cPad);

            ImageView iv = new ImageView(ctx);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Drawable d = AppIconCache.getIcon(ctx, app.packageName, app.activityName);
            if (d != null) iv.setImageDrawable(d);
            int iconPx = CockpitLayout.dp(ctx, 72);
            cell.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));

            TextView tv = new TextView(ctx);
            tv.setText(app.label);
            tv.setTextColor(FluentTheme.text());
            tv.setTextSize(16f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = CockpitLayout.dp(ctx, 8);
            cell.addView(tv, tlp);

            cell.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchApp(app.packageName, app.activityName);
                    dismiss();
                }
            });

            cell.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    try {
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    } catch (Throwable ignored) {
                    }
                    AppContextMenu.show(ctx, app.packageName, app.activityName, app.label,
                            FluentTheme.t("remove_from_folder"), allowEdit,
                            new AppContextMenu.Callbacks() {
                                @Override
                                public void onRenamed(String newLabel) {
                                    app.label = newLabel == null ? "" : newLabel;
                                    if (listener != null) listener.onRenameApp(app);
                                    rebuild();
                                }

                                @Override
                                public void onRemoved() {
                                    folder.apps.remove(app);
                                    if (listener != null) listener.onRemoveApp(app);
                                    if (folder.apps.isEmpty()) {
                                        dismiss();
                                    } else {
                                        rebuild();
                                    }
                                }
                            });
                    return true;
                }
            });

            if (row != null) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (cols == 2) {
                    if (i % 2 == 0) lp.setMarginEnd(halfGap);
                    else lp.setMarginStart(halfGap);
                }
                row.addView(cell, lp);
            }
        }

        // Keep an odd trailing app aligned in the 2-column grid instead of stretching full row width
        if (cols == 2 && (count % 2 == 1) && row != null) {
            View spacer = new View(ctx);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, 1, 1f);
            slp.setMarginStart(halfGap);
            row.addView(spacer, slp);
        }

        if (count == 0) {
            TextView empty = new TextView(ctx);
            empty.setText(FluentTheme.t("folder_empty"));
            empty.setTextColor(FluentTheme.textDim());
            empty.setTextSize(16f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, CockpitLayout.dp(ctx, 20), 0, CockpitLayout.dp(ctx, 20));
            gridWrap.addView(empty, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void launchApp(String pkg, String act) {
        if (pkg == null || pkg.isEmpty()) return;
        Intent intent = null;
        try {
            intent = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        } catch (Throwable ignored) {
        }
        if (intent == null && act != null && !act.isEmpty()) {
            intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(new ComponentName(pkg, act));
        }
        if (intent == null) return;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(intent);
        } catch (Throwable ignored) {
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
        final Dialog[] holder = new Dialog[1];
        final LinearLayout rPanel = DarkPanel.panel(ctx);
        rPanel.addView(DarkPanel.header(ctx, FluentTheme.t("folder_name"), new Runnable() {
            @Override
            public void run() {
                if (holder[0] != null) holder[0].dismiss();
            }
        }));

        final EditText input = FluentTheme.textInput(ctx, "");
        input.setText(folder.folderName);
        input.setSelection(input.getText().length());
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        rPanel.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 58)));

        TextView ok = FluentTheme.primaryButton(ctx, FluentTheme.t("save"));
        ok.setTextSize(18f);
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
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 56));
        okLp.topMargin = CockpitLayout.dp(ctx, 12);
        rPanel.addView(ok, okLp);

        holder[0] = DarkPanel.show(ctx, rPanel, true,
                CockpitLayout.dp(ctx, 420), ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
