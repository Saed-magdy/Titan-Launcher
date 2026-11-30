package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The unified "+" menu: add a widget, add an app shortcut, or create a folder.
 */
public final class AddMenuDialog {

    public interface Listener {
        void onAddWidget();
        void onAddApp();
        void onNewFolder();
    }

    private AddMenuDialog() {
    }

    public static void show(final Context ctx, final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.title(ctx, "Add to page"));

        panel.addView(row(ctx, "\u25A6", "Widget", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onAddWidget();
            }
        }));
        panel.addView(row(ctx, "\u25CE", "App", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onAddApp();
            }
        }));
        panel.addView(row(ctx, "\u25A3", "Folder", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                if (listener != null) listener.onNewFolder();
            }
        }));

        holder[0] = DarkPanel.show(ctx, panel, true);
    }

    private static View row(Context ctx, String glyph, String text, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(DarkPanel.rounded(ctx, DarkPanel.BG_ROW, 12, DarkPanel.BORDER));
        int pad = CockpitLayout.dp(ctx, 14);
        row.setPadding(pad, 0, pad, 0);

        TextView icon = new TextView(ctx);
        icon.setText(glyph);
        icon.setTextColor(DarkPanel.ACCENT);
        icon.setTextSize(20f);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(CockpitLayout.dp(ctx, 36),
                LinearLayout.LayoutParams.MATCH_PARENT));

        TextView label = new TextView(ctx);
        label.setText(text);
        label.setTextColor(DarkPanel.TEXT);
        label.setTextSize(16f);
        label.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(label, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 56));
        lp.bottomMargin = CockpitLayout.dp(ctx, 8);
        row.setLayoutParams(lp);
        row.setOnClickListener(onClick);
        return row;
    }
}
