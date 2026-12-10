package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Windows 11 Fluent picker for the 6 built-in Titan Widgets.
 */
public final class TitanWidgetPickerDialog {

    public interface Listener {
        void onPicked(String widgetType, int colSpan, int rowSpan);
    }

    private static final String[][] WIDGETS = {
            { "fuel",          "\u26FD", "w_fuel",     "30", "24" },
            { "trip",          "\u23F1", "w_trip",     "60", "24" },
            { "health",        "\u2699", "w_health",   "60", "24" },
            { "controls",      "\u26A1", "w_controls", "60", "12" },
            { "clock_weather", "\u2600", "w_clock",    "60", "24" },
            { "media",         "\u266B", "w_media",    "60", "24" }
    };

    private TitanWidgetPickerDialog() {
    }

    public static void show(final Context ctx, final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.header(ctx, FluentTheme.t("choose_titan_widget"), new Runnable() {
            @Override
            public void run() {
                if (holder[0] != null) holder[0].dismiss();
            }
        }));

        for (int i = 0; i < WIDGETS.length; i++) {
            final String type = WIDGETS[i][0];
            final String glyph = WIDGETS[i][1];
            final String labelKey = WIDGETS[i][2];
            final int cols = Integer.parseInt(WIDGETS[i][3]);
            final int rows = Integer.parseInt(WIDGETS[i][4]);

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            FluentTheme.applyDirection(row);
            row.setBackground(FluentTheme.interactiveSurface(ctx, FluentTheme.bgRow(),
                    FluentTheme.RADIUS_CARD, 0));
            int pad = CockpitLayout.dp(ctx, 18);
            row.setPadding(pad, 0, pad, 0);

            TextView icon = new TextView(ctx);
            icon.setText(glyph);
            icon.setTextColor(FluentTheme.accent());
            icon.setTextSize(24f);
            icon.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 44), LinearLayout.LayoutParams.MATCH_PARENT);
            ilp.setMarginEnd(CockpitLayout.dp(ctx, 12));
            row.addView(icon, ilp);

            TextView label = new TextView(ctx);
            label.setText(FluentTheme.t(labelKey));
            label.setTextColor(FluentTheme.text());
            label.setTextSize(19f);
            label.setTypeface(FluentTheme.typefaceForText(ctx, label.getText(), true));
            label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            row.addView(label, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

            TextView chevron = new TextView(ctx);
            chevron.setText(FluentTheme.isRtl() ? "\u2039" : "\u203A");
            chevron.setTextColor(FluentTheme.textDim());
            chevron.setTextSize(22f);
            chevron.setGravity(Gravity.CENTER);
            row.addView(chevron, new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 24), LinearLayout.LayoutParams.MATCH_PARENT));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 66));
            if (i < WIDGETS.length - 1) lp.bottomMargin = CockpitLayout.dp(ctx, 10);
            row.setLayoutParams(lp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (holder[0] != null) holder[0].dismiss();
                    if (listener != null) listener.onPicked(type, cols, rows);
                }
            });
            panel.addView(row);
        }

        holder[0] = DarkPanel.show(ctx, panel, true);
    }
}
