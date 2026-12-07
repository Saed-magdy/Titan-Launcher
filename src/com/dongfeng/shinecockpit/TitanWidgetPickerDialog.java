package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 2-column automotive catalog picker for the 6 built-in Titan Widgets.
 * Displays crisp vector icons, footprint badges, titles, and live-data summaries.
 */
public final class TitanWidgetPickerDialog {

    public interface Listener {
        void onPicked(String widgetType, int colSpan, int rowSpan);
    }

    // { type, iconKey, labelKey, subKey, colSpan, rowSpan, sizeBadge }
    private static final String[][] WIDGETS = {
            { "fuel",          CockpitVectorIcon.W_FUEL,     "w_fuel",     "w_fuel_sub",     "10", "8", "2\u00D72" },
            { "trip",          CockpitVectorIcon.W_TRIP,     "w_trip",     "w_trip_sub",     "20", "8", "4\u00D72" },
            { "health",        CockpitVectorIcon.W_HEALTH,   "w_health",   "w_health_sub",   "20", "8", "4\u00D72" },
            { "controls",      CockpitVectorIcon.W_CONTROLS, "w_controls", "w_controls_sub", "20", "4", "4\u00D71" },
            { "clock_weather", CockpitVectorIcon.W_CLOCK,    "w_clock",    "w_clock_sub",    "20", "8", "4\u00D72" },
            { "media",         CockpitVectorIcon.W_MEDIA,    "w_media",    "w_media_sub",    "20", "8", "4\u00D72" }
    };

    private TitanWidgetPickerDialog() {
    }

    public static void show(final Context ctx, final Listener listener) {
        show(ctx, null, listener);
    }

    public static void show(final Context ctx, final Runnable onBack, final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.headerWithBack(
                ctx,
                FluentTheme.t("choose_titan_widget"),
                FluentTheme.t("titan_widget_sub"),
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

        int gap = CockpitLayout.dp(ctx, 12);
        for (int r = 0; r < WIDGETS.length; r += 2) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            FluentTheme.applyDirection(row);

            row.addView(card(ctx, WIDGETS[r], holder, listener), cardLp(ctx, gap, true));
            if (r + 1 < WIDGETS.length) {
                row.addView(card(ctx, WIDGETS[r + 1], holder, listener), cardLp(ctx, gap, false));
            } else {
                row.addView(new View(ctx), cardLp(ctx, gap, false));
            }

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (r + 2 < WIDGETS.length) rlp.bottomMargin = gap;
            panel.addView(row, rlp);
        }

        holder[0] = DarkPanel.show(ctx, panel, true,
                DarkPanel.wideDialogWidth(ctx), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams cardLp(Context ctx, int gap, boolean isStart) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isStart) lp.rightMargin = gap;
        return lp;
    }

    private static View card(Context ctx, final String[] spec,
                             final Dialog[] holder, final Listener listener) {
        final String type = spec[0];
        final String iconKey = spec[1];
        final String labelKey = spec[2];
        final String subKey = spec[3];
        final int cols = Integer.parseInt(spec[4]);
        final int rows = Integer.parseInt(spec[5]);
        final String sizeBadge = spec[6];
        boolean rtl = FluentTheme.isRtl();

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setMinimumHeight(CockpitLayout.dp(ctx, 142));
        box.setBackground(FluentTheme.interactiveSurface(
                ctx, FluentTheme.bgRow(), 15, FluentTheme.border()));
        int pad = CockpitLayout.dp(ctx, 16);
        box.setPadding(pad, pad, pad, pad);

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        ImageView ico = new ImageView(ctx);
        ico.setImageDrawable(new CockpitVectorIcon(ctx, iconKey, FluentTheme.accent(), 2.1f));
        int ip = CockpitLayout.dp(ctx, 9);
        ico.setPadding(ip, ip, ip, ip);
        ico.setBackground(DarkPanel.rounded(ctx, FluentTheme.accentSoft(), 12, 0));
        LinearLayout.LayoutParams icoLp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 42), CockpitLayout.dp(ctx, 42));

        TextView pill = new TextView(ctx);
        pill.setText(sizeBadge);
        pill.setTextColor(FluentTheme.textDim());
        pill.setTextSize(12.5f);
        pill.setIncludeFontPadding(false);
        pill.setTypeface(FluentTheme.typefaceLatin(ctx, true));
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 5),
                CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 5));
        pill.setBackground(DarkPanel.rounded(ctx, FluentTheme.bgFooter(), 8, FluentTheme.border()));

        if (rtl) {
            top.addView(pill);
            top.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            top.addView(ico, icoLp);
        } else {
            top.addView(ico, icoLp);
            top.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            top.addView(pill);
        }

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = CockpitLayout.dp(ctx, 10);
        box.addView(top, tlp);

        String titleStr = FluentTheme.t(labelKey);
        TextView title = new TextView(ctx);
        title.setText(titleStr);
        title.setTextColor(FluentTheme.text());
        title.setTextSize(18f);
        title.setIncludeFontPadding(false);
        title.setTypeface(FluentTheme.typefaceForText(ctx, titleStr, true));
        title.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String subStr = FluentTheme.t(subKey);
        TextView sub = new TextView(ctx);
        sub.setText(subStr);
        sub.setTextColor(FluentTheme.textDim());
        sub.setTextSize(13.5f);
        sub.setIncludeFontPadding(false);
        sub.setTypeface(FluentTheme.typefaceForText(ctx, subStr, false));
        sub.setGravity(Gravity.TOP | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        sub.setMaxLines(2);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = CockpitLayout.dp(ctx, 5);
        box.addView(sub, slp);

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onPicked(type, cols, rows);
            }
        });
        return box;
    }
}
