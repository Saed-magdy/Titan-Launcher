package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Redesigned automotive page-action flyout: add page (max 2 extra), set current
 * page as Default Home, or delete current widget page (disabled on 3D screen).
 */
public final class PageManagerBar {

    public interface Listener {
        void onAddPage();
        void onSetHome();
        void onDeletePage();
    }

    private PageManagerBar() {
    }

    private static int tint(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static void show(final Context ctx, String title, boolean canAdd, boolean isHome,
                            boolean canDelete, final Listener listener) {
        final Dialog[] holder = new Dialog[1];
        boolean rtl = FluentTheme.isRtl();

        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(DarkPanel.rounded(ctx, FluentTheme.dialogSurface(), 20, FluentTheme.border()));
        int padH = CockpitLayout.dp(ctx, 18);
        int padV = CockpitLayout.dp(ctx, 16);
        panel.setPadding(padH, padV, padH, padV);
        if (Build.VERSION.SDK_INT >= 21) {
            panel.setElevation(CockpitLayout.dp(ctx, 12));
        }
        panel.setClickable(true);

        // Header: Page Title + Active Home badge (if current page is default)
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(ctx);
        titleView.setText(title);
        titleView.setTextColor(FluentTheme.text());
        titleView.setTextSize(20f);
        titleView.setIncludeFontPadding(false);
        titleView.setTypeface(FluentTheme.typefaceForText(ctx, title, true));
        titleView.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        TextView homePill = null;
        if (isHome) {
            String pillTxt = rtl ? "افتراضية" : ("ru".equals(FluentTheme.getLang()) ? "Главная" : "Default");
            homePill = new TextView(ctx);
            homePill.setText(pillTxt);
            homePill.setTextColor(FluentTheme.accent());
            homePill.setTextSize(12.5f);
            homePill.setIncludeFontPadding(false);
            homePill.setTypeface(FluentTheme.typefaceForText(ctx, pillTxt, true));
            homePill.setPadding(CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 4),
                    CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 4));
            homePill.setBackground(DarkPanel.rounded(ctx, FluentTheme.accentSoft(), 99, 0));
        }

        int hGap = CockpitLayout.dp(ctx, 10);
        if (rtl) {
            if (homePill != null) {
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                plp.rightMargin = hGap;
                hdr.addView(homePill, plp);
            }
            hdr.addView(titleView, tlp);
        } else {
            hdr.addView(titleView, tlp);
            if (homePill != null) {
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                plp.leftMargin = hGap;
                hdr.addView(homePill, plp);
            }
        }
        panel.addView(hdr, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(ctx);
        divider.setBackgroundColor(FluentTheme.border());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, CockpitLayout.dp(ctx, 1)));
        dlp.topMargin = CockpitLayout.dp(ctx, 12);
        dlp.bottomMargin = CockpitLayout.dp(ctx, 12);
        panel.addView(divider, dlp);

        // Action 1: New Page
        addActionRow(ctx, panel, CockpitVectorIcon.PLUS,
                canAdd ? FluentTheme.accent() : FluentTheme.textDim(),
                canAdd ? FluentTheme.accentSoft() : FluentTheme.bgFooter(),
                FluentTheme.t("new_page"), canAdd, false, false, new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onAddPage();
                    }
                });

        // Action 2: Set Default Home
        addActionRow(ctx, panel, CockpitVectorIcon.HOME,
                isHome ? FluentTheme.accent() : FluentTheme.text(),
                isHome ? FluentTheme.accentSoft() : FluentTheme.bgFooter(),
                FluentTheme.t("set_default"), true, isHome, false, new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onSetHome();
                    }
                });

        // Action 3: Delete Page
        int dangerCol = FluentTheme.danger();
        addActionRow(ctx, panel, CockpitVectorIcon.TRASH,
                canDelete ? dangerCol : FluentTheme.textDim(),
                canDelete ? tint(dangerCol, 34) : FluentTheme.bgFooter(),
                FluentTheme.t("delete"), canDelete, false, true, new Runnable() {
                    @Override
                    public void run() {
                        if (holder[0] != null) holder[0].dismiss();
                        if (listener != null) listener.onDeletePage();
                    }
                });

        holder[0] = DarkPanel.showFlyout(ctx, panel, CockpitLayout.dp(ctx, 360),
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static void addActionRow(Context ctx, LinearLayout panel, String iconType,
                                     int tintColor, int badgeBg, String caption,
                                     boolean enabled, boolean checked, boolean isLast,
                                     final Runnable action) {
        boolean rtl = FluentTheme.isRtl();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = CockpitLayout.dp(ctx, 14);
        int padV = CockpitLayout.dp(ctx, 10);
        row.setPadding(padH, padV, padH, padV);
        row.setMinimumHeight(CockpitLayout.dp(ctx, 60));
        row.setBackground(enabled
                ? FluentTheme.interactiveSurface(ctx, FluentTheme.bgRow(), 14, FluentTheme.border())
                : DarkPanel.rounded(ctx, FluentTheme.bgRow(), 14, FluentTheme.border()));
        row.setAlpha(enabled ? 1f : 0.42f);
        row.setClickable(enabled);
        row.setEnabled(enabled);

        ImageView badge = new ImageView(ctx);
        badge.setImageDrawable(new CockpitVectorIcon(ctx, iconType, tintColor, 2.1f));
        int bPad = CockpitLayout.dp(ctx, 9);
        badge.setPadding(bPad, bPad, bPad, bPad);
        badge.setBackground(DarkPanel.rounded(ctx, badgeBg, 11, 0));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 38), CockpitLayout.dp(ctx, 38));

        TextView label = new TextView(ctx);
        label.setText(caption);
        label.setTextColor(enabled ? (tintColor == FluentTheme.danger() ? tintColor : FluentTheme.text()) : FluentTheme.textDim());
        label.setTextSize(17.5f);
        label.setIncludeFontPadding(false);
        label.setTypeface(FluentTheme.typefaceForText(ctx, caption, true));
        label.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        ImageView endIcon = null;
        if (checked) {
            endIcon = new ImageView(ctx);
            endIcon.setImageDrawable(new CockpitVectorIcon(ctx, CockpitVectorIcon.CHECK, FluentTheme.accent(), 2.3f));
        }

        int gap = CockpitLayout.dp(ctx, 12);
        if (rtl) {
            if (endIcon != null) {
                LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                        CockpitLayout.dp(ctx, 20), CockpitLayout.dp(ctx, 20));
                elp.rightMargin = gap;
                row.addView(endIcon, elp);
            }
            row.addView(label, llp);
            blp.leftMargin = gap;
            row.addView(badge, blp);
        } else {
            blp.rightMargin = gap;
            row.addView(badge, blp);
            row.addView(label, llp);
            if (endIcon != null) {
                LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                        CockpitLayout.dp(ctx, 20), CockpitLayout.dp(ctx, 20));
                elp.leftMargin = gap;
                row.addView(endIcon, elp);
            }
        }

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (enabled) action.run();
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!isLast) lp.bottomMargin = CockpitLayout.dp(ctx, 9);
        panel.addView(row, lp);
    }
}
