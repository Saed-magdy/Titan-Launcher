package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Small dark toolbar used to manage cockpit pages:
 * add page, mark current page as Home, delete current widget page.
 */
public final class PageManagerBar {

    public interface Listener {
        void onAddPage();

        void onSetHome();

        void onDeletePage();
    }

    private PageManagerBar() {
    }

    public static void show(final Context ctx, String title, boolean canAdd, boolean isHome,
                            boolean canDelete, final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        final Handler ui = new Handler(Looper.getMainLooper());

        LinearLayout panel = DarkPanel.panel(ctx);
        if (title != null && title.length() > 0) {
            panel.addView(DarkPanel.title(ctx, title));
        }
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        row.addView(button(ctx, "+", "New page", canAdd,
                DarkPanel.TEXT, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onAddPage();
                    }
                }));

        row.addView(button(ctx, "\u2302", "Set home", true,
                isHome ? DarkPanel.ACCENT : DarkPanel.TEXT, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onSetHome();
                    }
                }));

        row.addView(button(ctx, "\u2715", "Delete", canDelete,
                canDelete ? DarkPanel.DANGER : DarkPanel.TEXT_DIM, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onDeletePage();
                    }
                }));

        panel.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        holder[0] = DarkPanel.show(ctx, panel, true);

        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (holder[0] != null) holder[0].dismiss();
            }
        }, 5000L);
    }

    private static View button(Context ctx, String glyph, String caption,
                               boolean enabled, int color, View.OnClickListener onClick) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(DarkPanel.rounded(ctx,
                enabled ? DarkPanel.BG_ROW : Color.parseColor("#141414"), 12,
                enabled ? DarkPanel.BORDER : Color.parseColor("#1E1E1E")));
        box.setAlpha(enabled ? 1f : 0.45f);
        box.setClickable(enabled);
        box.setEnabled(enabled);

        TextView icon = new TextView(ctx);
        icon.setText(glyph);
        icon.setTextColor(color);
        icon.setTextSize(24f);
        icon.setGravity(Gravity.CENTER);
        box.addView(icon, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 34)));

        TextView label = new TextView(ctx);
        label.setText(caption);
        label.setTextColor(DarkPanel.TEXT_DIM);
        label.setTextSize(10f);
        label.setGravity(Gravity.CENTER);
        box.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (enabled) box.setOnClickListener(onClick);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 78), CockpitLayout.dp(ctx, 64));
        lp.setMargins(CockpitLayout.dp(ctx, 4), 0, CockpitLayout.dp(ctx, 4), 0);
        box.setLayoutParams(lp);
        return box;
    }
}
