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
 * Automotive 2x2 Cockpit Tile Menu for adding elements to a widget page:
 * Titan Built-in Widget, Android AppWidget, App Shortcut, or App Folder.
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
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(ctx);
        panel.addView(DarkPanel.headerWithBack(
                ctx,
                FluentTheme.t("add_to_page"),
                FluentTheme.t("add_to_page_sub"),
                null,
                new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                    }
                }));

        int gap = CockpitLayout.dp(ctx, 14);

        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        FluentTheme.applyDirection(row1);
        row1.addView(tile(ctx, CockpitVectorIcon.ADD_TITAN,
                FluentTheme.t("titan_widget"), FluentTheme.t("titan_widget_sub"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onAddTitanWidget();
                    }
                }), tileLp(ctx, gap, true));
        row1.addView(tile(ctx, CockpitVectorIcon.ADD_WIDGET,
                FluentTheme.t("android_widget"), FluentTheme.t("android_widget_sub"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onAddWidget();
                    }
                }), tileLp(ctx, gap, false));
        LinearLayout.LayoutParams r1lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1lp.bottomMargin = gap;
        panel.addView(row1, r1lp);

        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        FluentTheme.applyDirection(row2);
        row2.addView(tile(ctx, CockpitVectorIcon.ADD_APP,
                FluentTheme.t("app"), FluentTheme.t("app_sub"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onAddApp();
                    }
                }), tileLp(ctx, gap, true));
        row2.addView(tile(ctx, CockpitVectorIcon.ADD_FOLDER,
                FluentTheme.t("folder"), FluentTheme.t("folder_sub"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onNewFolder();
                    }
                }), tileLp(ctx, gap, false));
        panel.addView(row2, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        holder[0] = DarkPanel.show(ctx, panel, true,
                DarkPanel.wideDialogWidth(ctx), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams tileLp(Context ctx, int gap, boolean isStart) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isStart) lp.rightMargin = gap;
        return lp;
    }

    private static View tile(Context ctx, String iconType, String titleText, String subText,
                             View.OnClickListener onClick) {
        boolean rtl = FluentTheme.isRtl();
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setMinimumHeight(CockpitLayout.dp(ctx, 152));
        card.setBackground(FluentTheme.interactiveSurface(
                ctx, FluentTheme.bgRow(), 16, FluentTheme.border()));
        int pad = CockpitLayout.dp(ctx, 18);
        card.setPadding(pad, pad, pad, pad);

        // Top row: tinted icon badge + subtle directional chevron (RTL-aware order)
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        ImageView badge = new ImageView(ctx);
        badge.setImageDrawable(new CockpitVectorIcon(ctx, iconType, FluentTheme.accent(), 2.1f));
        int bPad = CockpitLayout.dp(ctx, 11);
        badge.setPadding(bPad, bPad, bPad, bPad);
        badge.setBackground(DarkPanel.rounded(ctx, FluentTheme.accentSoft(), 13, 0));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 48), CockpitLayout.dp(ctx, 48));

        ImageView chev = new ImageView(ctx);
        chev.setImageDrawable(new CockpitVectorIcon(ctx, CockpitVectorIcon.CHEVRON, FluentTheme.textDim(), 2.0f));
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 20), CockpitLayout.dp(ctx, 20));

        if (rtl) {
            top.addView(chev, chevLp);
            top.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            top.addView(badge, badgeLp);
        } else {
            top.addView(badge, badgeLp);
            top.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            top.addView(chev, chevLp);
        }

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = CockpitLayout.dp(ctx, 12);
        card.addView(top, tlp);

        TextView title = new TextView(ctx);
        title.setText(titleText);
        title.setTextColor(FluentTheme.text());
        title.setTextSize(19.5f);
        title.setIncludeFontPadding(false);
        title.setTypeface(FluentTheme.typefaceForText(ctx, titleText, true));
        title.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView sub = new TextView(ctx);
        sub.setText(subText);
        sub.setTextColor(FluentTheme.textDim());
        sub.setTextSize(14f);
        sub.setIncludeFontPadding(false);
        sub.setTypeface(FluentTheme.typefaceForText(ctx, subText, false));
        sub.setGravity(Gravity.TOP | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        sub.setMaxLines(2);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = CockpitLayout.dp(ctx, 6);
        card.addView(sub, slp);

        card.setOnClickListener(onClick);
        return card;
    }
}
