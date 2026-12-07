package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Searchable automotive picker for installed Android AppWidget providers.
 * Shows human-readable app names, grid-size badges, and clean empty states.
 */
public final class WidgetPickerDialog {

    public interface Listener {
        void onPicked(String provider);
    }

    private WidgetPickerDialog() {
    }

    private static final class Entry {
        final AppWidgetProviderInfo info;
        final String label;
        final String appName;
        final String sizeBadge;
        final String searchKey;

        Entry(AppWidgetProviderInfo info, String label, String appName, String sizeBadge) {
            this.info = info;
            this.label = label;
            this.appName = appName;
            this.sizeBadge = sizeBadge;
            this.searchKey = (label + " " + appName).toLowerCase(Locale.ROOT);
        }
    }

    public static void show(final Context ctx, final AppWidgetManager awm,
                            final Listener listener) {
        show(ctx, awm, null, listener);
    }

    public static void show(final Context ctx, final AppWidgetManager awm,
                            final Runnable onBack, final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.headerWithBack(
                ctx,
                FluentTheme.t("choose_widget"),
                FluentTheme.t("android_widget_sub"),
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

        final List<Entry> allEntries = new ArrayList<Entry>();
        final List<Entry> visible = new ArrayList<Entry>();
        PackageManager pm = ctx.getPackageManager();
        try {
            List<AppWidgetProviderInfo> raw = awm.getInstalledProviders();
            if (raw != null) {
                for (int i = 0; i < raw.size(); i++) {
                    AppWidgetProviderInfo info = raw.get(i);
                    if (info == null || info.provider == null) continue;
                    CharSequence lblCs = info.loadLabel(pm);
                    String lbl = lblCs != null ? lblCs.toString() : info.provider.getShortClassName();
                    String pkg = info.provider.getPackageName();
                    String appName = pkg;
                    try {
                        ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                        CharSequence an = pm.getApplicationLabel(ai);
                        if (an != null && an.length() > 0) appName = an.toString();
                    } catch (Throwable ignored) {
                    }
                    int cols = Math.max(1, Math.min(4, Math.round((info.minWidth + 30f) / 70f)));
                    int rows = Math.max(1, Math.min(4, Math.round((info.minHeight + 30f) / 70f)));
                    String badge = cols + "\u00D7" + rows;
                    allEntries.add(new Entry(info, lbl, appName, badge));
                }
            }
        } catch (Throwable ignored) {
        }

        Collections.sort(allEntries, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int c = a.appName.compareToIgnoreCase(b.appName);
                return c != 0 ? c : a.label.compareToIgnoreCase(b.label);
            }
        });
        visible.addAll(allEntries);

        final TextView emptyView = new TextView(ctx);
        emptyView.setText(allEntries.isEmpty() ? FluentTheme.t("no_widgets") : FluentTheme.t("no_results"));
        emptyView.setTextColor(FluentTheme.textDim());
        emptyView.setTextSize(16f);
        emptyView.setTypeface(FluentTheme.typefaceForText(ctx, emptyView.getText(), false));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(0, CockpitLayout.dp(ctx, 40), 0, CockpitLayout.dp(ctx, 40));
        emptyView.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);

        final Adapter adapter = new Adapter(ctx, visible);

        panel.addView(DarkPanel.searchBar(ctx, FluentTheme.t("search_widgets"), new DarkPanel.SearchListener() {
            @Override
            public void onQueryChanged(String query) {
                String q = query.toLowerCase(Locale.ROOT);
                visible.clear();
                for (int i = 0; i < allEntries.size(); i++) {
                    Entry e = allEntries.get(i);
                    if (q.isEmpty() || e.searchKey.contains(q)) visible.add(e);
                }
                adapter.notifyDataSetChanged();
                emptyView.setText(allEntries.isEmpty() ? FluentTheme.t("no_widgets") : FluentTheme.t("no_results"));
                emptyView.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
            }
        }));

        panel.addView(emptyView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final ListView list = new ListView(ctx);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(CockpitLayout.dp(ctx, 10));
        list.setBackgroundColor(Color.TRANSPARENT);
        list.setVerticalScrollBarEnabled(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view,
                                    int position, long id) {
                if (position < 0 || position >= visible.size()) return;
                Entry entry = visible.get(position);
                if (entry == null || entry.info == null || entry.info.provider == null) return;
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onPicked(entry.info.provider.flattenToString());
            }
        });
        panel.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        int maxH = CockpitLayout.dialogMaxHeight(ctx,
                ctx.getResources().getDisplayMetrics().heightPixels);
        holder[0] = DarkPanel.show(ctx, panel, true,
                DarkPanel.wideDialogWidth(ctx),
                Math.max(CockpitLayout.dp(ctx, 320), maxH));
    }

    private static final class Adapter extends BaseAdapter {
        private final Context ctx;
        private final List<Entry> data;

        Adapter(Context ctx, List<Entry> data) {
            this.ctx = ctx;
            this.data = data;
        }

        @Override public int getCount() { return data.size(); }
        @Override public Object getItem(int position) { return data.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = (convertView instanceof Row) ? (Row) convertView : new Row(ctx);
            row.bind(data.get(position));
            return row;
        }
    }

    private static final class Row extends LinearLayout {
        private final ImageView icon;
        private final TextView label;
        private final TextView sub;
        private final TextView sizePill;

        Row(Context ctx) {
            super(ctx);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            FluentTheme.applyDirection(this);
            setBackground(FluentTheme.interactiveSurface(
                    ctx, FluentTheme.bgRow(), 14, FluentTheme.border()));
            int padH = CockpitLayout.dp(ctx, 16);
            int padV = CockpitLayout.dp(ctx, 13);
            setPadding(padH, padV, padH, padV);

            icon = new ImageView(ctx);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int iPad = CockpitLayout.dp(ctx, 6);
            icon.setPadding(iPad, iPad, iPad, iPad);
            icon.setBackground(DarkPanel.rounded(ctx, FluentTheme.bgFooter(), 12, FluentTheme.border()));
            addView(icon, new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 50), CockpitLayout.dp(ctx, 50)));

            LinearLayout texts = new LinearLayout(ctx);
            texts.setOrientation(VERTICAL);
            FluentTheme.applyDirection(texts);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(CockpitLayout.dp(ctx, 14));
            tlp.setMarginEnd(CockpitLayout.dp(ctx, 10));
            addView(texts, tlp);

            label = new TextView(ctx);
            label.setTextColor(FluentTheme.text());
            label.setTextSize(18.5f);
            label.setTypeface(FluentTheme.typefaceLatin(ctx, true));
            label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(label);

            sub = new TextView(ctx);
            sub.setTextColor(FluentTheme.textDim());
            sub.setTextSize(13.5f);
            sub.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = CockpitLayout.dp(ctx, 2);
            texts.addView(sub, slp);

            sizePill = new TextView(ctx);
            sizePill.setTextColor(FluentTheme.textDim());
            sizePill.setTextSize(12.5f);
            sizePill.setTypeface(FluentTheme.typefaceLatin(ctx, true));
            sizePill.setGravity(Gravity.CENTER);
            sizePill.setPadding(CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 4),
                    CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 4));
            sizePill.setBackground(DarkPanel.rounded(ctx, FluentTheme.bgFooter(), 8, FluentTheme.border()));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.setMarginEnd(CockpitLayout.dp(ctx, 10));
            addView(sizePill, plp);

            ImageView chev = new ImageView(ctx);
            chev.setImageDrawable(new CockpitVectorIcon(ctx, CockpitVectorIcon.CHEVRON, FluentTheme.textDim(), 2.0f));
            addView(chev, new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 18), CockpitLayout.dp(ctx, 18)));
        }

        void bind(Entry entry) {
            if (entry == null) return;
            label.setText(entry.label);
            label.setTypeface(FluentTheme.typefaceForText(getContext(), entry.label, true));
            sub.setText(entry.appName);
            sizePill.setText(entry.sizeBadge);
            Drawable d = null;
            try {
                d = entry.info.loadIcon(getContext(), 0);
            } catch (Throwable ignored) {
            }
            icon.setImageDrawable(d);
        }
    }
}
