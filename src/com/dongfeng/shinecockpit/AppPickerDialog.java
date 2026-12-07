package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Dark application picker used both for adding a single shortcut and for
 * selecting several apps when creating a folder.
 */
public final class AppPickerDialog {

    public interface Listener {
        void onPicked(ArrayList<GridItem.FolderApp> apps);
    }

    private AppPickerDialog() {
    }

    public static void show(final Context ctx, final boolean multi,
                            final Set<String> excluded, final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.header(ctx, FluentTheme.t("choose_apps"), new Runnable() {
            @Override
            public void run() {
                if (holder[0] != null) holder[0].dismiss();
            }
        }));

        final ListView list = new ListView(ctx);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(CockpitLayout.dp(ctx, 10));
        list.setBackgroundColor(Color.TRANSPARENT);
        panel.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.setPadding(0, CockpitLayout.dp(ctx, 8), 0, 0);
        panel.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Set<String> selected = new HashSet<String>();
        final List<AppIconCache.AppEntry> apps = new ArrayList<AppIconCache.AppEntry>();
        final Adapter adapter = new Adapter(ctx, apps, selected, multi);

        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= apps.size()) return;
                AppIconCache.AppEntry e = apps.get(position);
                String key = e.packageName + "/" + e.activityName;
                if (multi) {
                    if (selected.contains(key)) selected.remove(key);
                    else selected.add(key);
                    adapter.notifyDataSetChanged();
                } else {
                    ArrayList<GridItem.FolderApp> out = new ArrayList<GridItem.FolderApp>();
                    out.add(new GridItem.FolderApp(e.packageName, e.activityName, e.label));
                    if (holder[0] != null) holder[0].dismiss();
                    if (listener != null) listener.onPicked(out);
                }
            }
        });

        if (multi) {
            TextView confirm = FluentTheme.primaryButton(ctx, FluentTheme.t("add_selected"));
            confirm.setTextSize(18f);
            confirm.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ArrayList<GridItem.FolderApp> out = new ArrayList<GridItem.FolderApp>();
                    for (AppIconCache.AppEntry e : apps) {
                        String key = e.packageName + "/" + e.activityName;
                        if (selected.contains(key)) {
                            out.add(new GridItem.FolderApp(e.packageName, e.activityName, e.label));
                        }
                    }
                    if (holder[0] != null) holder[0].dismiss();
                    if (listener != null) listener.onPicked(out);
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 180), CockpitLayout.dp(ctx, 56));
            footer.addView(confirm, clp);
        }

        final int maxH = CockpitLayout.dialogMaxHeight(ctx,
                ctx.getResources().getDisplayMetrics().heightPixels);
        holder[0] = DarkPanel.show(ctx, panel, true, Math.max(CockpitLayout.dp(ctx, 260), maxH));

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
                        apps.clear();
                        apps.addAll(filtered);
                        adapter.notifyDataSetChanged();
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

        @Override
        public int getCount() {
            return data.size();
        }

        @Override
        public Object getItem(int position) {
            return data.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row;
            if (convertView instanceof Row) {
                row = (Row) convertView;
            } else {
                row = new Row(ctx);
            }
            AppIconCache.AppEntry e = data.get(position);
            row.bind(e, multi && selected.contains(e.packageName + "/" + e.activityName));
            return row;
        }
    }

    private static final class Row extends LinearLayout {
        private final ImageView icon;
        private final TextView label;
        private final TextView check;

        Row(Context ctx) {
            super(ctx);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            FluentTheme.applyDirection(this);
            setBackground(DarkPanel.rounded(ctx, FluentTheme.bgRow(),
                    FluentTheme.RADIUS_CARD, 0));
            int pad = CockpitLayout.dp(ctx, 14);
            setPadding(pad, pad, pad, pad);

            icon = new ImageView(ctx);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(icon, new LinearLayout.LayoutParams(CockpitLayout.dp(ctx, 46),
                    CockpitLayout.dp(ctx, 46)));

            label = new TextView(ctx);
            label.setTextColor(FluentTheme.text());
            label.setTextSize(19f);
            label.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginStart(CockpitLayout.dp(ctx, 14));
            addView(label, lp);

            check = new TextView(ctx);
            check.setText("\u2713");
            check.setTextColor(FluentTheme.accent());
            check.setTextSize(20f);
            addView(check, new LinearLayout.LayoutParams(CockpitLayout.dp(ctx, 28),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        void bind(AppIconCache.AppEntry e, boolean selected) {
            label.setText(e.label);
            Drawable d = AppIconCache.getIcon(getContext(), e.packageName, e.activityName);
            if (d != null) icon.setImageDrawable(d);
            check.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            setBackground(DarkPanel.rounded(getContext(),
                    selected ? FluentTheme.accentSoft() : FluentTheme.bgRow(),
                    FluentTheme.RADIUS_CARD,
                    selected ? FluentTheme.accent() : 0));
        }
    }
}
