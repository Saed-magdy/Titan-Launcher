package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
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
import java.util.List;

/**
 * Dark list of installed AppWidget providers.
 */
public final class WidgetPickerDialog {

    public interface Listener {
        void onPicked(String provider);
    }

    private WidgetPickerDialog() {
    }

    public static void show(final Context ctx, final AppWidgetManager awm,
                            final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.title(ctx, "Add widget"));

        final ListView list = new ListView(ctx);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setBackgroundColor(0x00000000);
        panel.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final List<AppWidgetProviderInfo> providers = new ArrayList<AppWidgetProviderInfo>();
        try {
            List<AppWidgetProviderInfo> all = awm.getInstalledProviders();
            if (all != null) providers.addAll(all);
        } catch (Throwable ignored) {
        }

        final Adapter adapter = new Adapter(ctx, providers);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view,
                                    int position, long id) {
                if (position < 0 || position >= providers.size()) return;
                AppWidgetProviderInfo info = providers.get(position);
                if (info == null || info.provider == null) return;
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onPicked(info.provider.flattenToString());
            }
        });

        int maxH = CockpitLayout.dialogMaxHeight(ctx,
                ctx.getResources().getDisplayMetrics().heightPixels);
        holder[0] = DarkPanel.show(ctx, panel, true,
                Math.max(CockpitLayout.dp(ctx, 260), maxH));
    }

    private static final class Adapter extends BaseAdapter {
        private final Context ctx;
        private final List<AppWidgetProviderInfo> data;

        Adapter(Context ctx, List<AppWidgetProviderInfo> data) {
            this.ctx = ctx;
            this.data = data;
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
            row.bind(data.get(position));
            return row;
        }
    }

    private static final class Row extends LinearLayout {
        private final ImageView icon;
        private final TextView label;
        private final TextView sub;

        Row(Context ctx) {
            super(ctx);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setBackground(DarkPanel.rounded(ctx, DarkPanel.BG_ROW, 10, DarkPanel.BORDER));
            int pad = CockpitLayout.dp(ctx, 10);
            setPadding(pad, pad, pad, pad);

            icon = new ImageView(ctx);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(icon, new LinearLayout.LayoutParams(CockpitLayout.dp(ctx, 40),
                    CockpitLayout.dp(ctx, 40)));

            LinearLayout texts = new LinearLayout(ctx);
            texts.setOrientation(VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = CockpitLayout.dp(ctx, 12);
            addView(texts, tlp);

            label = new TextView(ctx);
            label.setTextColor(DarkPanel.TEXT);
            label.setTextSize(15f);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(label);

            sub = new TextView(ctx);
            sub.setTextColor(DarkPanel.TEXT_DIM);
            sub.setTextSize(11f);
            sub.setSingleLine(true);
            texts.addView(sub);
        }

        void bind(AppWidgetProviderInfo info) {
            if (info == null) return;
            label.setText(info.loadLabel(getContext().getPackageManager()));
            sub.setText(info.provider != null ? info.provider.getPackageName() : "");
            Drawable d = null;
            try {
                d = info.loadIcon(getContext(), 0);
            } catch (Throwable ignored) {
            }
            if (d != null) icon.setImageDrawable(d);
        }
    }
}
