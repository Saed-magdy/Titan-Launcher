package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Searchable 2-column automotive application picker used both for adding app
 * shortcuts and for creating an app folder.
 */
public final class AppPickerDialog {

    public interface Listener {
        void onPicked(ArrayList<GridItem.FolderApp> apps);
    }

    private AppPickerDialog() {
    }

    public static void show(final Context ctx, final boolean multi,
                            final Set<String> excluded, final Listener listener) {
        show(ctx, multi, "choose_apps", "add_selected", excluded, null, listener);
    }

    public static void show(final Context ctx, final boolean multi,
                            final String titleKey, final String confirmKey,
                            final Set<String> excluded, final Runnable onBack,
                            final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.headerWithBack(
                ctx,
                FluentTheme.t(titleKey),
                null,
                onBack == null ? null : new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                        onBack.run();
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                    }
                }));

        final Set<String> selected = new HashSet<String>();
        final List<AppIconCache.AppEntry> allApps = new ArrayList<AppIconCache.AppEntry>();
        final List<AppIconCache.AppEntry> visible = new ArrayList<AppIconCache.AppEntry>();
        final Adapter adapter = new Adapter(ctx, visible, selected, multi);
        final String[] currentQuery = new String[] { "" };

        final TextView statusMsg = new TextView(ctx);
        statusMsg.setText(FluentTheme.t("loading_apps"));
        statusMsg.setTextColor(FluentTheme.textDim());
        statusMsg.setTextSize(16f);
        statusMsg.setTypeface(FluentTheme.typefaceForText(ctx, statusMsg.getText(), false));
        statusMsg.setGravity(Gravity.CENTER);
        statusMsg.setPadding(0, CockpitLayout.dp(ctx, 36), 0, CockpitLayout.dp(ctx, 36));

        final Runnable applyFilter = new Runnable() {
            @Override
            public void run() {
                String q = currentQuery[0].toLowerCase(Locale.ROOT);
                visible.clear();
                for (int i = 0; i < allApps.size(); i++) {
                    AppIconCache.AppEntry e = allApps.get(i);
                    String lbl = e.label == null ? "" : e.label.toLowerCase(Locale.ROOT);
                    if (q.isEmpty() || lbl.contains(q)) visible.add(e);
                }
                adapter.notifyDataSetChanged();
                statusMsg.setText(FluentTheme.t("no_results"));
                statusMsg.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
            }
        };

        panel.addView(DarkPanel.searchBar(ctx, FluentTheme.t("search_apps"), new DarkPanel.SearchListener() {
            @Override
            public void onQueryChanged(String query) {
                currentQuery[0] = query;
                applyFilter.run();
            }
        }));

        panel.addView(statusMsg, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final GridView grid = new GridView(ctx);
        grid.setNumColumns(2);
        grid.setHorizontalSpacing(CockpitLayout.dp(ctx, 10));
        grid.setVerticalSpacing(CockpitLayout.dp(ctx, 10));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setBackgroundColor(Color.TRANSPARENT);
        grid.setVerticalScrollBarEnabled(false);
        grid.setAdapter(adapter);
        panel.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final TextView countBadge = new TextView(ctx);
        final TextView confirmBtn = multi ? FluentTheme.primaryButton(ctx, FluentTheme.t(confirmKey)) : null;

        final Runnable updateFooter = new Runnable() {
            @Override
            public void run() {
                if (!multi) return;
                int n = selected.size();
                countBadge.setText(n + " " + FluentTheme.t("selected_count"));
                countBadge.setTextColor(n > 0 ? FluentTheme.accent() : FluentTheme.textDim());
                countBadge.setBackground(DarkPanel.rounded(ctx,
                        n > 0 ? FluentTheme.accentSoft() : FluentTheme.bgRow(),
                        10, n > 0 ? FluentTheme.accent() : FluentTheme.border()));
                if (confirmBtn != null) {
                    String base = FluentTheme.t(confirmKey);
                    confirmBtn.setText(n > 0 ? (base + " (" + n + ")") : base);
                    confirmBtn.setAlpha(n > 0 ? 1f : 0.45f);
                    confirmBtn.setEnabled(n > 0);
                }
            }
        };

        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= visible.size()) return;
                AppIconCache.AppEntry e = visible.get(position);
                String key = e.packageName + "/" + e.activityName;
                if (multi) {
                    if (selected.contains(key)) selected.remove(key);
                    else selected.add(key);
                    adapter.notifyDataSetChanged();
                    updateFooter.run();
                } else {
                    ArrayList<GridItem.FolderApp> out = new ArrayList<GridItem.FolderApp>();
                    out.add(new GridItem.FolderApp(e.packageName, e.activityName, e.label));
                    if (holder[0] != null) holder[0].dismiss();
                    if (listener != null) listener.onPicked(out);
                }
            }
        });

        if (multi) {
            View footDivider = new View(ctx);
            footDivider.setBackgroundColor(FluentTheme.border());
            LinearLayout.LayoutParams fdlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, CockpitLayout.dp(ctx, 1)));
            fdlp.topMargin = CockpitLayout.dp(ctx, 12);
            panel.addView(footDivider, fdlp);

            LinearLayout footer = new LinearLayout(ctx);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            FluentTheme.applyDirection(footer);
            footer.setPadding(0, CockpitLayout.dp(ctx, 14), 0, 0);

            countBadge.setTextSize(15f);
            countBadge.setTypeface(FluentTheme.typefaceForText(ctx, FluentTheme.t("selected_count"), true));
            countBadge.setGravity(Gravity.CENTER);
            countBadge.setPadding(CockpitLayout.dp(ctx, 14), CockpitLayout.dp(ctx, 8),
                    CockpitLayout.dp(ctx, 14), CockpitLayout.dp(ctx, 8));
            footer.addView(countBadge);

            footer.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));

            TextView cancelBtn = FluentTheme.secondaryButton(ctx, FluentTheme.t("cancel"));
            cancelBtn.setTextSize(16.5f);
            cancelBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (holder[0] != null) holder[0].dismiss();
                }
            });
            LinearLayout.LayoutParams calp = new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 118), CockpitLayout.dp(ctx, 52));
            calp.setMarginEnd(CockpitLayout.dp(ctx, 10));
            footer.addView(cancelBtn, calp);

            confirmBtn.setTextSize(17f);
            confirmBtn.setPadding(CockpitLayout.dp(ctx, 20), 0, CockpitLayout.dp(ctx, 20), 0);
            confirmBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (selected.isEmpty()) return;
                    ArrayList<GridItem.FolderApp> out = new ArrayList<GridItem.FolderApp>();
                    for (AppIconCache.AppEntry e : allApps) {
                        String key = e.packageName + "/" + e.activityName;
                        if (selected.contains(key)) {
                            out.add(new GridItem.FolderApp(e.packageName, e.activityName, e.label));
                        }
                    }
                    if (holder[0] != null) holder[0].dismiss();
                    if (listener != null) listener.onPicked(out);
                }
            });
            footer.addView(confirmBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, CockpitLayout.dp(ctx, 52)));

            panel.addView(footer, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            updateFooter.run();
        }

        final int maxH = CockpitLayout.dialogMaxHeight(ctx,
                ctx.getResources().getDisplayMetrics().heightPixels);
        holder[0] = DarkPanel.show(ctx, panel, true,
                DarkPanel.wideDialogWidth(ctx),
                Math.max(CockpitLayout.dp(ctx, 340), maxH));

        final Handler ui = new Handler(Looper.getMainLooper());
        final Set<String> skip = excluded == null ? new HashSet<String>() : excluded;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<AppIconCache.AppEntry> loaded = AppIconCache.getInstalledApps(ctx);
                final List<AppIconCache.AppEntry> filtered = new ArrayList<AppIconCache.AppEntry>();
                for (AppIconCache.AppEntry e : loaded) {
                    String key = e.packageName + "/" + e.activityName;
                    if (skip.contains(key) || skip.contains(e.packageName)) continue;
                    filtered.add(e);
                }
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        allApps.clear();
                        allApps.addAll(filtered);
                        applyFilter.run();
                    }
                });
            }
        }, "app-picker-load").start();
    }

    private static final class Adapter extends BaseAdapter {
        private final Context ctx;
        private final List<AppIconCache.AppEntry> data;
        private final Set<String> selected;
        private final boolean multi;

        Adapter(Context ctx, List<AppIconCache.AppEntry> data, Set<String> selected, boolean multi) {
            this.ctx = ctx;
            this.data = data;
            this.selected = selected;
            this.multi = multi;
        }

        @Override public int getCount() { return data.size(); }
        @Override public Object getItem(int position) { return data.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = (convertView instanceof Row) ? (Row) convertView : new Row(ctx, multi);
            AppIconCache.AppEntry e = data.get(position);
            row.bind(e, multi && selected.contains(e.packageName + "/" + e.activityName));
            return row;
        }
    }

    private static final class Row extends LinearLayout {
        private final ImageView icon;
        private final TextView label;
        private final ImageView checkBadge;
        private final boolean multi;

        Row(Context ctx, boolean multi) {
            super(ctx);
            this.multi = multi;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            FluentTheme.applyDirection(this);
            int padH = CockpitLayout.dp(ctx, 13);
            int padV = CockpitLayout.dp(ctx, 12);
            setPadding(padH, padV, padH, padV);
            setMinimumHeight(CockpitLayout.dp(ctx, 72));

            icon = new ImageView(ctx);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(icon, new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 44), CockpitLayout.dp(ctx, 44)));

            label = new TextView(ctx);
            label.setTextColor(FluentTheme.text());
            label.setTextSize(16.5f);
            label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginStart(CockpitLayout.dp(ctx, 12));
            lp.setMarginEnd(CockpitLayout.dp(ctx, 8));
            addView(label, lp);

            checkBadge = new ImageView(ctx);
            int cPad = CockpitLayout.dp(ctx, 5);
            checkBadge.setPadding(cPad, cPad, cPad, cPad);
            checkBadge.setVisibility(multi ? View.VISIBLE : View.GONE);
            addView(checkBadge, new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 26), CockpitLayout.dp(ctx, 26)));
        }

        void bind(AppIconCache.AppEntry e, boolean selected) {
            label.setText(e.label);
            label.setTypeface(FluentTheme.typefaceForText(getContext(), e.label, true));
            Drawable d = AppIconCache.getIcon(getContext(), e.packageName, e.activityName);
            icon.setImageDrawable(d);

            setBackground(DarkPanel.rounded(getContext(),
                    selected ? FluentTheme.accentSoft() : FluentTheme.bgRow(),
                    14,
                    selected ? FluentTheme.accent() : FluentTheme.border()));

            if (multi) {
                if (selected) {
                    checkBadge.setBackground(DarkPanel.rounded(getContext(), FluentTheme.accent(), 99, 0));
                    checkBadge.setImageDrawable(new CockpitVectorIcon(
                            getContext(), CockpitVectorIcon.CHECK, FluentTheme.accentText(), 2.4f));
                } else {
                    checkBadge.setBackground(DarkPanel.rounded(getContext(), Color.TRANSPARENT, 99, FluentTheme.borderStrong()));
                    checkBadge.setImageDrawable(null);
                }
            }
        }
    }
}
