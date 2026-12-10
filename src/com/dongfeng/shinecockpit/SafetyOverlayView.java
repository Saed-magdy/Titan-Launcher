package com.dongfeng.shinecockpit;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Windows 11 style safety alert banner rendered over other apps (Maps, music, ...)
 * through a system overlay window. Non-modal top banner with explicit safety
 * actions, auto-dismissing after the provided duration. One banner at a time;
 * fuel / tyre warnings take priority over the speed warning.
 */
public class SafetyOverlayView {

    public static final class SafetyAction {
        public final String label;
        public final Runnable onClick;
        public final boolean primary;

        public SafetyAction(String label, Runnable onClick) {
            this(label, onClick, false);
        }

        public SafetyAction(String label, Runnable onClick, boolean primary) {
            this.label = label;
            this.onClick = onClick;
            this.primary = primary;
        }
    }

    private static final int BORDER_WIDTH = 1;
    private static final int RADIUS_DP = 8;
    private static final int ACCENT_DP = 4;
    private static final long ANIM_MS = 200;
    private static final long EXIT_MS = 150;

    private final Context ctx;
    private final WindowManager windowManager;
    private final FrameLayout root;
    private final LayoutParams lp = new LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoDismissRunnable = new Runnable() {
        @Override
        public void run() {
            if (onAutoDismiss != null) onAutoDismiss.run();
            dismiss();
        }
    };
    private volatile boolean dismissed = true;
    private Runnable onAutoDismiss;
    private Runnable onUserDismiss;

    private TextView titleView;
    private TextView bodyView;
    private LinearLayout actionsRow;
    private View progressView;
    private View dimView;
    private SafetyAction action1;
    private SafetyAction action2;
    private SafetyAction action3;

    private SafetyOverlayView(Context context, String title, String body,
                              SafetyAction action1, SafetyAction action2, SafetyAction action3) {
        ctx = context.getApplicationContext();
        windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        root = new FrameLayout(context);
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        lp.width = (int) (dm.widthPixels * 0.90f);
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            lp.type = WindowManager.LayoutParams.TYPE_PHONE;
        }
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = 100;
        lp.format = PixelFormat.TRANSLUCENT;
        this.action1 = action1;
        this.action2 = action2;
        this.action3 = action3;
        buildViews(title, body);
    }

    private int dp(int value) {
        return Math.max(1, (int) (ctx.getResources().getDisplayMetrics().density * value));
    }

    private GradientDrawable bannerBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(FluentTheme.dialogSurface());
        bg.setCornerRadius(ctx.getResources().getDisplayMetrics().density * RADIUS_DP);
        bg.setStroke(BORDER_WIDTH, FluentTheme.border());
        return bg;
    }

    private void buildViews(String title, String body) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(bannerBackground());

        View strip = new View(ctx);
        strip.setBackgroundColor(FluentTheme.danger());
        box.addView(strip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ACCENT_DP)));

        LinearLayout inner = new LinearLayout(ctx);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(12), dp(16), dp(16));

        if (title != null) {
            titleView = new TextView(ctx);
            titleView.setText(title);
            titleView.setTextColor(FluentTheme.text());
            titleView.setTextSize(20f);
            titleView.setPadding(0, dp(4), 0, dp(8));
            inner.addView(titleView);
        }
        if (body != null) {
            bodyView = new TextView(ctx);
            bodyView.setText(body);
            bodyView.setTextColor(FluentTheme.textDim());
            bodyView.setTextSize(16f);
            bodyView.setLineSpacing(1.2f, 1f);
            inner.addView(bodyView);
        }
        actionsRow = new LinearLayout(ctx);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setVisibility(View.GONE);
        inner.addView(actionsRow);
        applyActions();
        box.addView(inner, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Thin remaining-time bar for the auto-dismiss (fuel / tyre 20s, speed 10s).
        progressView = new View(ctx);
        progressView.setBackgroundColor(FluentTheme.danger());
        progressView.setAlpha(0.65f);
        LinearLayout.LayoutParams lpProgress = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        box.addView(progressView, lpProgress);

        // Full-size transparent layer behind the banner: any press outside the
        // banner dismisses the alert (outside-press dismiss).
        dimView = new View(ctx);
        dimView.setBackgroundColor(0);
        dimView.setClickable(true);
        dimView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (onUserDismiss != null) onUserDismiss.run();
                dismiss();
            }
        });
        root.addView(dimView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void applyActions() {
        if (actionsRow == null) return;
        actionsRow.removeAllViews();
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        int padTop = Math.max(10, (int) (dm.density * 10));
        addAction(actionsRow, action1);
        addAction(actionsRow, action2);
        addAction(actionsRow, action3);
        actionsRow.setPadding(0, actionsRow.getChildCount() > 1 ? padTop : 0, 0, 0);
    }

    private void addAction(LinearLayout row, final SafetyAction action) {
        if (action == null || action.label == null) return;
        TextView btn = new TextView(ctx);
        btn.setText(action.label);
        btn.setTextColor(action.primary ? FluentTheme.accentText() : FluentTheme.text());
        btn.setTextSize(16f);
        btn.setMaxLines(1);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpBtn = new LinearLayout.LayoutParams(0, Math.max(48, dp(48)), 1f);
        if (row.getChildCount() > 0) lpBtn.setMarginStart(dp(8));
        lpBtn.setMargins(0, 0, 0, 0);
        btn.setLayoutParams(lpBtn);
        GradientDrawable bgBtn = new GradientDrawable();
        bgBtn.setColor(action.primary ? FluentTheme.accent() : FluentTheme.flyout());
        if (!action.primary) bgBtn.setStroke(BORDER_WIDTH, FluentTheme.border());
        bgBtn.setCornerRadius(ctx.getResources().getDisplayMetrics().density * FluentTheme.RADIUS_CONTROL);
        btn.setBackground(bgBtn);
        btn.setPadding((int)(ctx.getResources().getDisplayMetrics().density * 16), (int)(ctx.getResources().getDisplayMetrics().density * 12), (int)(ctx.getResources().getDisplayMetrics().density * 16), (int)(ctx.getResources().getDisplayMetrics().density * 12));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (action.onClick != null) action.onClick.run();
                dismiss();
            }
        });
        row.addView(btn);
    }

    public SafetyOverlayView show(long durationMs) {
        try {
            windowManager.addView(root, lp);
            dismissed = false;
            root.setVisibility(View.VISIBLE);
            DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
            root.setTranslationY(-Math.max(40, (int) (dm.density * 40)));
            root.setAlpha(0f);
            root.animate().alpha(1f).translationY(0f).setDuration(ANIM_MS).start();
            long holdMs = Math.max(1500L, durationMs);
            if (progressView != null) {
                progressView.setPivotX(0f);
                progressView.setScaleX(1f);
                progressView.animate().scaleX(0f).setDuration(holdMs)
                        .setInterpolator(new LinearInterpolator()).start();
            }
            handler.postDelayed(autoDismissRunnable, holdMs);
            return this;
        } catch (Exception e) {
            Log.e("SafetyOverlay", "Could not add safety overlay window", e);
            try { windowManager.removeViewImmediate(root); } catch (Exception ignored) {}
            return null;
        }
    }

    public void setOnAutoDismiss(Runnable r) {
        this.onAutoDismiss = r;
    }

    public void setOnUserDismiss(Runnable r) {
        this.onUserDismiss = r;
    }

    public void dismiss() {
        if (dismissed) return;
        dismissed = true;
        handler.removeCallbacks(autoDismissRunnable);
        try {
            root.animate().alpha(0f).translationY(-20f).setDuration(EXIT_MS).withEndAction(new Runnable() {
                @Override
                public void run() {
                    try { windowManager.removeViewImmediate(root); } catch (Exception ignored) {}
                }
            }).start();
        } catch (Exception ignored) {}
    }

    public boolean isShowing() {
        return !dismissed;
    }

    public static SafetyOverlayView show(Context context, String title, String body,
                                        SafetyAction action1, SafetyAction action2, SafetyAction action3,
                                        long durationMs) {
        SafetyOverlayView v = new SafetyOverlayView(context, title, body, action1, action2, action3);
        return v.show(durationMs);
    }
}
