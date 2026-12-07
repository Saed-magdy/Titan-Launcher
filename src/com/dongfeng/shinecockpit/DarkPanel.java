package com.dongfeng.shinecockpit;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Windows 11 Fluent 2 dialog builder (Light & Dark + Accent Color + RTL).
 * Keeps legacy method names so all widget-pages dialogs adopt Fluent styling
 * seamlessly while staying completely above the native Climate Control Bar.
 */
public final class DarkPanel {

    public static int bgPanel()      { return FluentTheme.bgPanel(); }
    public static int bgRow()        { return FluentTheme.bgRow(); }
    public static int bgFooter()     { return FluentTheme.bgFooter(); }
    public static int border()       { return FluentTheme.border(); }
    public static int borderStrong() { return FluentTheme.borderStrong(); }
    public static int text()         { return FluentTheme.text(); }
    public static int textDim()      { return FluentTheme.textDim(); }
    public static int accent()       { return FluentTheme.accent(); }
    public static int accentText()   { return FluentTheme.accentText(); }
    public static int danger()       { return FluentTheme.danger(); }

    // Legacy static constants retained only as fallback references
    public static final int BG_PANEL = Color.parseColor("#2B2B2B");
    public static final int BG_ROW   = Color.parseColor("#333333");
    public static final int BORDER   = Color.parseColor("#3A3A3A");
    public static final int TEXT     = Color.parseColor("#FFFFFF");
    public static final int TEXT_DIM = Color.parseColor("#B5B5B5");
    public static final int ACCENT   = Color.parseColor("#4CC2FF");
    public static final int DANGER   = Color.parseColor("#FF7B89");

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
        FluentTheme.applyDirection(panel);
        panel.setBackground(rounded(ctx, FluentTheme.dialogSurface(),
                FluentTheme.RADIUS_DIALOG, FluentTheme.border()));
        int padH = CockpitLayout.dp(ctx, 20);
        int padV = CockpitLayout.dp(ctx, 18);
        panel.setPadding(padH, padV, padH, padV);
        if (Build.VERSION.SDK_INT >= 21) {
            panel.setElevation(CockpitLayout.dp(ctx, 12));
        }
        panel.setClickable(true);
        return panel;
    }

    public static TextView title(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(FluentTheme.text());
        tv.setTextSize(23f);
        tv.setTypeface(FluentTheme.typefaceForText(ctx, text, true));
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tv.setPadding(CockpitLayout.dp(ctx, 2), 0, CockpitLayout.dp(ctx, 2), CockpitLayout.dp(ctx, 14));
        return tv;
    }

    public static LinearLayout header(Context ctx, String titleText, final Runnable onClose) {
        return headerWithBack(ctx, titleText, null, null, onClose);
    }

    public static LinearLayout headerWithBack(Context ctx, String titleText, String subtitleText,
                                              final Runnable onBack, final Runnable onClose) {
        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        FluentTheme.applyDirection(wrap);

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(hdr);

        boolean rtl = FluentTheme.isRtl();
        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView tv = new TextView(ctx);
        tv.setText(titleText);
        tv.setTextColor(FluentTheme.text());
        tv.setTextSize(23f);
        tv.setIncludeFontPadding(false);
        tv.setTypeface(FluentTheme.typefaceForText(ctx, titleText, true));
        tv.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleCol.addView(tv);

        if (subtitleText != null && !subtitleText.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setText(subtitleText);
            sub.setTextColor(FluentTheme.textDim());
            sub.setTextSize(14f);
            sub.setIncludeFontPadding(false);
            sub.setTypeface(FluentTheme.typefaceForText(ctx, subtitleText, false));
            sub.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = CockpitLayout.dp(ctx, 5);
            titleCol.addView(sub, slp);
        }

        ImageView backBtn = onBack != null
                ? iconButton(ctx, CockpitVectorIcon.BACK, FluentTheme.text(), onBack) : null;
        ImageView closeBtn = onClose != null
                ? iconButton(ctx, CockpitVectorIcon.CLOSE, FluentTheme.text(), onClose) : null;

        int btnSz = CockpitLayout.dp(ctx, 44);
        int gap = CockpitLayout.dp(ctx, 12);
        if (rtl) {
            if (closeBtn != null) {
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(btnSz, btnSz);
                clp.rightMargin = gap;
                hdr.addView(closeBtn, clp);
            }
            hdr.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (backBtn != null) {
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(btnSz, btnSz);
                blp.leftMargin = gap;
                hdr.addView(backBtn, blp);
            }
        } else {
            if (backBtn != null) {
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(btnSz, btnSz);
                blp.rightMargin = gap;
                hdr.addView(backBtn, blp);
            }
            hdr.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (closeBtn != null) {
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(btnSz, btnSz);
                clp.leftMargin = gap;
                hdr.addView(closeBtn, clp);
            }
        }

        wrap.addView(hdr, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(ctx);
        divider.setBackgroundColor(FluentTheme.border());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, CockpitLayout.dp(ctx, 1)));
        dlp.topMargin = CockpitLayout.dp(ctx, 14);
        dlp.bottomMargin = CockpitLayout.dp(ctx, 16);
        wrap.addView(divider, dlp);

        return wrap;
    }

    public static ImageView iconButton(Context ctx, String iconType, int iconColor, final Runnable onClick) {
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(new CockpitVectorIcon(ctx, iconType, iconColor, 2.1f));
        int pad = CockpitLayout.dp(ctx, 11);
        iv.setPadding(pad, pad, pad, pad);
        iv.setBackground(FluentTheme.interactiveSurface(ctx, FluentTheme.bgRow(), 12, FluentTheme.border()));
        iv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (onClick != null) onClick.run();
            }
        });
        return iv;
    }

    public interface SearchListener {
        void onQueryChanged(String query);
    }

    public static LinearLayout searchBar(final Context ctx, String hint, final SearchListener listener) {
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(box);
        box.setBackground(rounded(ctx, FluentTheme.bgRow(), 14, FluentTheme.border()));
        int padH = CockpitLayout.dp(ctx, 14);
        box.setPadding(padH, 0, padH, 0);

        ImageView ico = new ImageView(ctx);
        ico.setImageDrawable(new CockpitVectorIcon(ctx, CockpitVectorIcon.SEARCH, FluentTheme.textDim(), 2.0f));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 22), CockpitLayout.dp(ctx, 22));
        ilp.setMarginEnd(CockpitLayout.dp(ctx, 10));
        box.addView(ico, ilp);

        final EditText input = new EditText(ctx);
        input.setHint(hint);
        input.setHintTextColor(FluentTheme.textDim());
        input.setTextColor(FluentTheme.text());
        input.setTextSize(17f);
        input.setTypeface(FluentTheme.typefaceForText(ctx, hint, false));
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setSingleLine(true);
        input.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        input.setPadding(0, CockpitLayout.dp(ctx, 10), 0, CockpitLayout.dp(ctx, 10));
        box.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final ImageView clear = new ImageView(ctx);
        clear.setImageDrawable(new CockpitVectorIcon(ctx, CockpitVectorIcon.CLOSE, FluentTheme.textDim(), 2.0f));
        int cpad = CockpitLayout.dp(ctx, 6);
        clear.setPadding(cpad, cpad, cpad, cpad);
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                input.setText("");
            }
        });
        box.addView(clear, new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 32), CockpitLayout.dp(ctx, 32)));

        input.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                box.setBackground(rounded(ctx, FluentTheme.bgRow(), 14,
                        hasFocus ? FluentTheme.accent() : FluentTheme.border()));
            }
        });

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String q = s == null ? "" : s.toString().trim();
                clear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                if (listener != null) listener.onQueryChanged(q);
            }
        });

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 50));
        blp.bottomMargin = CockpitLayout.dp(ctx, 14);
        box.setLayoutParams(blp);
        return box;
    }

    public static int wideDialogWidth(Context ctx) {
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int targetW = Math.round(screenW * 0.78f);
        return Math.min(Math.max(CockpitLayout.dp(ctx, 540), targetW), CockpitLayout.dp(ctx, 720));
    }

    public static Dialog show(Context ctx, View panel, final boolean cancelOutside) {
        return show(ctx, panel, cancelOutside, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static Dialog show(Context ctx, View panel, final boolean cancelOutside, int panelHeight) {
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int sideMin = CockpitLayout.dp(ctx, 48);
        int targetW = Math.round(screenW * 0.62f);
        int panelW = Math.max(CockpitLayout.dp(ctx, 460), Math.min(targetW, CockpitLayout.dp(ctx, 600)));
        panelW = Math.min(panelW, Math.max(CockpitLayout.dp(ctx, 300), screenW - sideMin));
        return show(ctx, panel, cancelOutside, panelW, panelHeight);
    }

    public static Dialog show(Context ctx, View panel, final boolean cancelOutside, int panelWidth, int panelHeight) {
        return showInternal(ctx, panel, cancelOutside, panelWidth, panelHeight,
                FluentTheme.ANIM_DIALOG_OPEN_MS, FluentTheme.ANIM_DIALOG_CLOSE_MS,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, CockpitLayout.dp(ctx, 28), CockpitLayout.dp(ctx, 16));
    }

    /** Windows 11 flyout anchored near the bottom of the content area (above the climate bar). */
    public static Dialog showFlyout(Context ctx, View panel, int panelWidth, int panelHeight) {
        return showFlyout(ctx, panel, panelWidth, panelHeight, true);
    }

    public static Dialog showFlyout(Context ctx, View panel, int panelWidth, int panelHeight, boolean cancelOutside) {
        return showInternal(ctx, panel, cancelOutside, panelWidth, panelHeight,
                FluentTheme.ANIM_MENU_OPEN_MS, FluentTheme.ANIM_MENU_CLOSE_MS,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, CockpitLayout.dp(ctx, 12));
    }

    private static Dialog showInternal(Context ctx, final View panel, final boolean cancelOutside,
                                       int panelWidth, int panelHeight,
                                       final int openMs, final int closeMs,
                                       int gravity, int topMarginDp, int bottomMarginDp) {
        final FrameLayout root = new FrameLayout(ctx);
        FluentTheme.applyDirection(root);

        final View scrim = new View(ctx);
        scrim.setBackgroundColor(FluentTheme.scrim());
        scrim.setAlpha(0f);
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final Dialog dialog = new Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar) {
            private boolean mDismissing = false;

            private void finishDismiss() {
                super.dismiss();
            }

            @Override
            public void dismiss() {
                if (mDismissing) return;
                if (!isShowing()) {
                    finishDismiss();
                    return;
                }
                mDismissing = true;
                panel.animate().cancel();
                panel.animate()
                        .alpha(0f)
                        .scaleX(0.98f)
                        .scaleY(0.98f)
                        .setDuration(closeMs)
                        .setInterpolator(new AccelerateInterpolator(1.5f))
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                finishDismiss();
                            }
                        })
                        .start();
                scrim.animate().cancel();
                scrim.animate().alpha(0f).setDuration(closeMs).start();
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int maxW = Math.max(CockpitLayout.dp(ctx, 240), screenW - CockpitLayout.dp(ctx, 48));
        int finalW = (panelWidth > 0) ? Math.min(panelWidth, maxW) : panelWidth;

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(finalW, panelHeight);
        lp.gravity = gravity;
        if (topMarginDp > 0) lp.topMargin = topMarginDp;
        if (bottomMarginDp > 0) lp.bottomMargin = bottomMarginDp;
        root.addView(panel, lp);

        if (finalW > 0) panel.setPivotX(finalW / 2f);
        if (panelHeight > 0) panel.setPivotY(panelHeight / 2f);
        panel.setAlpha(0f);
        panel.setScaleX(0.96f);
        panel.setScaleY(0.96f);
        panel.setTranslationY(CockpitLayout.dp(ctx, 8));

        scrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (cancelOutside) dialog.dismiss();
            }
        });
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
            w.setGravity(gravity);
            // No FLAG_DIM_BEHIND: the scrim View above is the single 30% source.
        }
        dialog.show();

        scrim.animate()
                .alpha(1f)
                .setDuration(openMs)
                .setInterpolator(new DecelerateInterpolator(1.8f))
                .start();
        panel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(openMs)
                .setInterpolator(new DecelerateInterpolator(1.8f))
                .start();
        return dialog;
    }

    /** Context menus / flyouts use the measured 300 ms open and 220 ms close timing. */
    public static Dialog showMenu(Context ctx, View panel, final boolean cancelOutside,
                                  int panelWidth, int panelHeight) {
        return showInternal(ctx, panel, cancelOutside, panelWidth, panelHeight,
                FluentTheme.ANIM_MENU_OPEN_MS, FluentTheme.ANIM_MENU_CLOSE_MS,
                Gravity.TOP, CockpitLayout.dp(ctx, 16), CockpitLayout.dp(ctx, 16));
    }
}
