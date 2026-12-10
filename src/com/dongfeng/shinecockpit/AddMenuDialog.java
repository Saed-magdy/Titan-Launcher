package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Windows 11 Fluent "+" menu: add a Titan built-in widget, an Android AppWidget,
 * an app shortcut, or create a folder.
 */
public final class AddMenuDialog {

    public interface Listener {
        void onAddTitanWidget();
        void onAddWidget();
        void onAddApp();
        void onNewFolder();
    }

    private AddMenuDialog() {
    }

    public static void show(final Context ctx, final Listener listener) {
        show(ctx, listener, null);
    }

    public static void show(final Context ctx, final Listener listener,
                            final android.graphics.Rect anchor) {
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.header(ctx, FluentTheme.t("add_to_page"), new Runnable() {
            @Override
            public void run() {
                if (holder[0] != null) holder[0].dismiss();
            }
        }));

        panel.addView(row(ctx, "\u2726", FluentTheme.t("titan_widget"), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onAddTitanWidget();
            }
        }));
        panel.addView(row(ctx, "\u25A6", FluentTheme.t("android_widget"), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onAddWidget();
            }
        }));
        panel.addView(row(ctx, "\u25CE", FluentTheme.t("app"), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onAddApp();
            }
        }));
        panel.addView(row(ctx, "\u25A3", FluentTheme.t("folder"), true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onNewFolder();
            }
        }));

        int menuW = DarkPanel.menuWidth(ctx, 360, 0.5f);
        if (anchor != null) {
            holder[0] = DarkPanel.showAnchored(ctx, panel, menuW,
                    ViewGroup.LayoutParams.WRAP_CONTENT, anchor, CockpitLayout.dp(ctx, 320));
        } else {
            holder[0] = DarkPanel.show(ctx, panel, true, menuW, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static View row(Context ctx, String glyph, String text, boolean isLast, View.OnClickListener onClick) {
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
        label.setText(text);
        label.setTextColor(FluentTheme.text());
        label.setTextSize(20f);
        label.setTypeface(FluentTheme.typefaceForText(ctx, text, true));
        label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.addView(label, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        TextView chevron = new TextView(ctx);
        chevron.setText(FluentTheme.isRtl() ? "\u2039" : "\u203A");
        chevron.setTextColor(FluentTheme.textDim());
        chevron.setTextSize(22f);
        chevron.setGravity(Gravity.CENTER);
        row.addView(chevron, new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 24), LinearLayout.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 70));
        if (!isLast) lp.bottomMargin = CockpitLayout.dp(ctx, 10);
        row.setLayoutParams(lp);
        row.setOnClickListener(onClick);
        return row;
    }
}
