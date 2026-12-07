package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Windows 11 Fluent page-action flyout: add page (max 2 extra), set current page
 * as Default Home, delete current widget page (disabled on 3D screen).
 *
 * Phase B: converted from a centered action dialog with a 6s auto-dismiss timer
 * into a compact bottom-anchored flyout (just above the reserved climate bar).
 * Dismissal is manual: scrim tap / CancelOutside via the flyout surface.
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

        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(DarkPanel.rounded(ctx, FluentTheme.flyout(),
                FluentTheme.RADIUS_FLYOUT, FluentTheme.border()));
        panel.setPadding(CockpitLayout.dp(ctx, 14), CockpitLayout.dp(ctx, 12),
                CockpitLayout.dp(ctx, 14), CockpitLayout.dp(ctx, 12));

        TextView titleView = new TextView(ctx);
        titleView.setText(title);
        titleView.setTextColor(FluentTheme.text());
        titleView.setTextSize(20f);
        titleView.setTypeface(FluentTheme.typefaceForText(ctx, title, true));
        titleView.setGravity(Gravity.START);
        titleView.setPadding(0, 0, 0, CockpitLayout.dp(ctx, 10));
        panel.addView(titleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addFlyoutRow(ctx, panel, "+", FluentTheme.accent(), FluentTheme.t("new_page"),
                canAdd, new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onAddPage();
                    }
                });

        addFlyoutRow(ctx, panel, "\u2310", FluentTheme.text(), FluentTheme.t("set_default"),
                true, new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onSetHome();
                    }
                });

        addFlyoutRow(ctx, panel, "\u2715", canDelete ? FluentTheme.danger() : FluentTheme.textDim(),
                FluentTheme.t("delete"), canDelete, new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onDeletePage();
                    }
                });

        holder[0] = DarkPanel.showFlyout(ctx, panel, CockpitLayout.dp(ctx, 300),
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static void addFlyoutRow(Context ctx, LinearLayout panel, String glyph, int color,
                                    String caption, boolean enabled, final Runnable action) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, CockpitLayout.dp(ctx, 6), 0, CockpitLayout.dp(ctx, 6));
        row.setMinimumHeight(CockpitLayout.dp(ctx, 64));
        row.setBackgroundColor(DarkPanel.bgRow());
        row.setClickable(enabled);
        row.setEnabled(enabled);

        TextView icon = new TextView(ctx);
        icon.setText(glyph);
        icon.setTextColor(color);
        icon.setTextSize(20f);
        icon.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 28), CockpitLayout.dp(ctx, 24));
        row.addView(icon, iconLp);

        TextView label = new TextView(ctx);
        label.setText(caption);
        label.setTextColor(color);
        label.setTextSize(18f);
        label.setTypeface(FluentTheme.typefaceForText(ctx, caption, false));
        label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.addView(label, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (enabled) action.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        panel.addView(row, lp);
    }
}
