package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Shared builder for the "Blackish Minimalism" dialogs.
 *
 * Every dialog window is clipped to the area above the reserved climate bar,
 * so its content can never cover the car's native Climate Control Bar.
 */
public final class DarkPanel {

    public static final int BG_PANEL = Color.parseColor("#121212");
    public static final int BG_ROW = Color.parseColor("#1A1A1A");
    public static final int BORDER = Color.parseColor("#2A2A2A");
    public static final int TEXT = Color.parseColor("#E0E0E0");
    public static final int TEXT_DIM = Color.parseColor("#9E9E9E");
    public static final int ACCENT = Color.parseColor("#4DB6AC");
    public static final int DANGER = Color.parseColor("#E57373");

    private DarkPanel() {
    }

    public static GradientDrawable rounded(Context ctx, int color, int radiusDp, int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(CockpitLayout.dp(ctx, radiusDp));
        if (strokeColor != 0) {
            bg.setStroke(Math.max(1, CockpitLayout.dp(ctx, 1)), strokeColor);
        }
        return bg;
    }

    public static LinearLayout panel(Context ctx) {
        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(rounded(ctx, BG_PANEL, 16, BORDER));
        int pad = CockpitLayout.dp(ctx, 14);
        panel.setPadding(pad, pad, pad, pad);
        panel.setClickable(true);
        return panel;
    }

    public static TextView title(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(TEXT);
        tv.setTextSize(17f);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setPadding(CockpitLayout.dp(ctx, 6), 0, 0, CockpitLayout.dp(ctx, 8));
        return tv;
    }

    /**
     * Shows a panel in a dialog whose window stops above the climate bar.
     */
    public static Dialog show(Context ctx, View panel, final boolean cancelOutside) {
        return show(ctx, panel, cancelOutside, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static Dialog show(Context ctx, View panel, final boolean cancelOutside, int panelHeight) {
        final Dialog dialog = new Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout root = new FrameLayout(ctx);
        root.setBackgroundColor(Color.parseColor("#99000000"));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                panelHeight);
        lp.gravity = Gravity.CENTER;
        int side = CockpitLayout.dp(ctx, 18);
        lp.leftMargin = side;
        lp.rightMargin = side;
        lp.bottomMargin = CockpitLayout.dp(ctx, 10);
        lp.topMargin = CockpitLayout.dp(ctx, 10);
        root.addView(panel, lp);

        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (cancelOutside) dialog.dismiss();
            }
        });
        panel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // consume
            }
        });

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(cancelOutside);

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenH = ctx.getResources().getDisplayMetrics().heightPixels;
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    CockpitLayout.contentBottom(screenH));
            w.setGravity(Gravity.TOP);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = 0.55f;
            w.setAttributes(wlp);
        }
        dialog.show();
        return dialog;
    }
}
