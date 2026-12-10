package com.dongfeng.shinecockpit;

import android.app.ActivityManager;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Method;

/**
 * Windows 11-style context menu for app shortcuts on widget pages and inside folders.
 *
 * Deliberately does not include "Set as default launcher": that action belongs to the
 * SystemUI app drawer, not to Titan Launcher widget pages.
 */
public final class AppContextMenu {

    public interface Callbacks {
        /** Called after the user saves a new label for the shortcut. */
        void onRenamed(String newLabel);

        /** Called when the user chooses to remove the shortcut from its page/folder. */
        void onRemoved();
    }

    private AppContextMenu() {
    }

    public static void show(final Context ctx, final String pkg, final String act,
                            final String label, final String removeLabel,
                            final boolean allowEdit, final Callbacks callbacks) {
        show(ctx, pkg, act, label, removeLabel, allowEdit, callbacks, null);
    }

    public static void show(final Context ctx, final String pkg, final String act,
                            final String label, final String removeLabel,
                            final boolean allowEdit, final Callbacks callbacks,
                            final android.graphics.Rect anchor) {
        if (ctx == null || pkg == null || pkg.isEmpty()) return;

        final String title = !TextUtils.isEmpty(label)
                ? label
                : AppIconCache.getLabel(ctx, pkg, act);
        final boolean isSystem = isSystemApp(ctx, pkg);
        final boolean isSelf = pkg.equals(ctx.getPackageName());
        final Dialog[] holder = new Dialog[1];

        // Windows 11 floating card: measured flyout surface (#2B2B2B / #F5F5F5),
        // 8dp corner radius. Row height stays 52dp for safe in-car touch targets.
        final LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        FluentTheme.applyDirection(panel);
        panel.setBackground(DarkPanel.rounded(ctx, FluentTheme.flyout(),
                FluentTheme.RADIUS_FLYOUT, FluentTheme.border()));
        panel.setPadding(CockpitLayout.dp(ctx, 14), CockpitLayout.dp(ctx, 12),
                CockpitLayout.dp(ctx, 14), CockpitLayout.dp(ctx, 12));
        if (Build.VERSION.SDK_INT >= 21) {
            panel.setElevation(CockpitLayout.dp(ctx, 16));
        }
        panel.setClickable(true);
        panel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // consume taps on the card background
            }
        });

        // Header: app icon + current shortcut name
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(CockpitLayout.dp(ctx, 12), CockpitLayout.dp(ctx, 8),
                CockpitLayout.dp(ctx, 12), CockpitLayout.dp(ctx, 12));
        FluentTheme.applyDirection(header);

        ImageView icon = new ImageView(ctx);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable iconDrawable = AppIconCache.getIcon(ctx, pkg, act);
        if (iconDrawable != null) icon.setImageDrawable(iconDrawable);
        int iconSize = CockpitLayout.dp(ctx, 48);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd(CockpitLayout.dp(ctx, 16));
        header.addView(icon, iconLp);

        TextView titleView = new TextView(ctx);
        titleView.setText(title);
        titleView.setTextColor(FluentTheme.text());
        titleView.setTextSize(22f);
        titleView.setTypeface(FluentTheme.typefaceForText(ctx, title, true));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        header.addView(titleView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        panel.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(ctx);
        divider.setBackgroundColor(FluentTheme.border());
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, CockpitLayout.dp(ctx, 1)));
        dividerLp.bottomMargin = CockpitLayout.dp(ctx, 6);
        panel.addView(divider, dividerLp);

        addRow(ctx, panel, FluentTheme.t("open_app"), FluentTheme.accent(), new Runnable() {
            @Override
            public void run() {
                dismiss(holder);
                openApp(ctx, pkg, act);
            }
        });

        addRow(ctx, panel, FluentTheme.t("app_info"), FluentTheme.text(), new Runnable() {
            @Override
            public void run() {
                dismiss(holder);
                openAppInfo(ctx, pkg);
            }
        });

        if (!isSelf) {
            addRow(ctx, panel, FluentTheme.t("force_stop"), FluentTheme.text(), new Runnable() {
                @Override
                public void run() {
                    dismiss(holder);
                    forceStop(ctx, pkg, title);
                }
            });
        }

        if (allowEdit && callbacks != null) {
            addRow(ctx, panel, FluentTheme.t("rename_app"), FluentTheme.text(), new Runnable() {
                @Override
                public void run() {
                    dismiss(holder);
                    final Handler ui = new Handler(Looper.getMainLooper());
                    ui.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            showRenameDialog(ctx, title, pkg, act, callbacks, anchor);
                        }
                    }, 80L);
                }
            });

            final String removeText = TextUtils.isEmpty(removeLabel)
                    ? FluentTheme.t("remove")
                    : removeLabel;
            addRow(ctx, panel, removeText, FluentTheme.text(), new Runnable() {
                @Override
                public void run() {
                    dismiss(holder);
                    callbacks.onRemoved();
                }
            });
        }

        // System apps (and Titan Launcher itself) are not uninstallable.
        if (!isSystem && !isSelf) {
            addRow(ctx, panel, FluentTheme.t("uninstall_app"), FluentTheme.danger(), new Runnable() {
                @Override
                public void run() {
                    dismiss(holder);
                    uninstall(ctx, pkg);
                }
            });
        }

        final int estRows = 2 + (isSelf ? 0 : 1)
                + ((allowEdit && callbacks != null) ? 2 : 0)
                + ((!isSystem && !isSelf) ? 1 : 0);
        final int estH = CockpitLayout.dp(ctx, 12 + 12 + 76 + 7 + estRows * 56);
        holder[0] = DarkPanel.showAnchored(ctx, panel, DarkPanel.menuWidth(ctx, 300, 0.42f),
                ViewGroup.LayoutParams.WRAP_CONTENT, anchor, estH);
    }

    private static void addRow(Context ctx, LinearLayout panel, String label,
                               int color, final Runnable action) {
        TextView row = new TextView(ctx);
        row.setText(label);
        row.setTextColor(color);
        row.setTextSize(22f);
        row.setTypeface(FluentTheme.typefaceForText(ctx, label, false));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setPadding(CockpitLayout.dp(ctx, 16), 0,
                CockpitLayout.dp(ctx, 16), 0);
        row.setMinHeight(CockpitLayout.dp(ctx, 56));
        row.setBackground(rowBackground(ctx));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        panel.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static Drawable rowBackground(Context ctx) {
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(FluentTheme.isDark() ? 0x24FFFFFF : 0x16000000);
        pressed.setCornerRadius(CockpitLayout.dp(ctx, FluentTheme.RADIUS_CONTROL));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed}, pressed);
        bg.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return bg;
    }

    private static void dismiss(Dialog[] holder) {
        try {
            if (holder != null && holder[0] != null) holder[0].dismiss();
        } catch (Throwable ignored) {
        }
    }

    private static boolean isSystemApp(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    || (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void openApp(Context ctx, String pkg, String act) {
        Intent intent = null;
        try {
            intent = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        } catch (Throwable ignored) {
        }
        if (intent == null && act != null && !act.isEmpty()) {
            intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(new ComponentName(pkg, act));
        }
        if (intent == null) {
            toast(ctx, FluentTheme.t("app_not_found"));
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(intent);
        } catch (Throwable t) {
            toast(ctx, FluentTheme.t("app_not_found"));
        }
    }

    private static void openAppInfo(Context ctx, String pkg) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + pkg));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Throwable t) {
            toast(ctx, FluentTheme.t("app_info_failed"));
        }
    }

    private static void forceStop(Context ctx, String pkg, String label) {
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                try {
                    Method m = ActivityManager.class.getMethod("forceStopPackage", String.class);
                    m.invoke(am, pkg);
                } catch (Throwable t) {
                    am.killBackgroundProcesses(pkg);
                }
            }
            toast(ctx, FluentTheme.t("app_stopped") + " " + label);
        } catch (Throwable t) {
            toast(ctx, FluentTheme.t("app_stop_failed"));
        }
    }

    private static void uninstall(Context ctx, String pkg) {
        try {
            Intent intent = new Intent(Intent.ACTION_UNINSTALL_PACKAGE);
            intent.setData(Uri.parse("package:" + pkg));
            intent.putExtra(Intent.EXTRA_RETURN_RESULT, true);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent(Intent.ACTION_DELETE);
                fallback.setData(Uri.parse("package:" + pkg));
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(fallback);
            } catch (Throwable t2) {
                toast(ctx, FluentTheme.t("uninstall_failed"));
            }
        }
    }

    private static void showRenameDialog(final Context ctx, final String current,
                                         final String pkg, final String act,
                                         final Callbacks callbacks,
                                         final android.graphics.Rect anchor) {
        if (callbacks == null) return;
        final Dialog[] holder = new Dialog[1];
        final LinearLayout panel = DarkPanel.panel(ctx);
        FluentTheme.applyDirection(panel);
        panel.addView(DarkPanel.header(ctx, FluentTheme.t("rename_app_title"), new Runnable() {
            @Override
            public void run() {
                dismiss(holder);
            }
        }));

        final EditText input = FluentTheme.textInput(ctx, "");
        input.setText(current);
        input.setSelection(input.getText().length());
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 58));
        inputLp.bottomMargin = CockpitLayout.dp(ctx, 12);
        panel.addView(input, inputLp);

        final Runnable doSave = new Runnable() {
            @Override
            public void run() {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) name = AppIconCache.getLabel(ctx, pkg, act);
                callbacks.onRenamed(name);
                dismiss(holder);
            }
        };

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(buttons);

        TextView reset = FluentTheme.secondaryButton(ctx, FluentTheme.t("reset_name"));
        reset.setTextSize(16f);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                callbacks.onRenamed(AppIconCache.getLabel(ctx, pkg, act));
                dismiss(holder);
            }
        });
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                0, CockpitLayout.dp(ctx, 52), 1f);
        resetLp.setMarginEnd(CockpitLayout.dp(ctx, 10));
        buttons.addView(reset, resetLp);

        TextView save = FluentTheme.primaryButton(ctx, FluentTheme.t("save"));
        save.setTextSize(16f);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doSave.run();
            }
        });
        buttons.addView(save, new LinearLayout.LayoutParams(
                0, CockpitLayout.dp(ctx, 52), 1f));

        panel.addView(buttons, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    doSave.run();
                    return true;
                }
                return false;
            }
        });

        int renameW = DarkPanel.menuWidth(ctx, 360, 0.5f);
        if (anchor != null) {
            holder[0] = DarkPanel.showAnchored(ctx, panel, renameW,
                    ViewGroup.LayoutParams.WRAP_CONTENT, anchor, CockpitLayout.dp(ctx, 210));
        } else {
            holder[0] = DarkPanel.show(ctx, panel, true, renameW, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static void toast(Context ctx, String text) {
        try {
            Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }
}
