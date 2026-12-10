package com.dongfeng.shinecockpit;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Shared Windows 11 Fluent 2 theme state & AR/EN/RU string table for all native
 * Android panels, dialogs, page controls, and Titan Built-in Widgets.
 */
public final class FluentTheme {

    private static final String PREFS = "ShineHubPrefs";
    private static final String KEY_MODE = "ui_theme_mode";
    private static final String KEY_ACCENT = "ui_accent_id";
    private static final String KEY_LANG = "ui_lang";
    private static final String KEY_BG_3D_MODE = "bg_3d_mode";
    private static final String KEY_BG_3D_TINT = "bg_3d_tint";
    private static final String KEY_BG_WP_MODE = "bg_wp_mode";
    private static final String KEY_BG_WP_TINT = "bg_wp_tint";

    private static volatile String sMode = "dark";     // "light" | "dark" | "auto"
    private static volatile String sAccent = "winblue"; // "winblue"|"cyan"|"emerald"|"violet"|"amber"|"rose"
    private static volatile String sLang = "en";       // "ar" | "en" | "ru"
    private static volatile boolean sHeadlightsOn = false;

    private static volatile String sBg3dMode = "dark";    // "light" | "dark" | "auto"
    private static volatile String sBg3dTint = "petrol";  // 11 palettes
    private static volatile String sBgWpMode = "same";    // "same" | "light" | "dark" | "auto" | "image"
    private static volatile String sBgWpTint = "petrol";

    private static volatile Typeface sFontLatinBold;
    private static volatile Typeface sFontLatinMed;
    private static volatile Typeface sFontArabicBold;
    private static volatile Typeface sFontArabicMed;

    private FluentTheme() {
    }

    public static void init(Context ctx) {
        if (ctx == null) return;
        try {
            SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sMode = normMode(p.getString(KEY_MODE, "dark"));
            sAccent = normAccent(p.getString(KEY_ACCENT, "winblue"));
            sLang = normLang(p.getString(KEY_LANG, "en"));
            sBg3dMode = normMode(p.getString(KEY_BG_3D_MODE, "dark"));
            sBg3dTint = normBackdropTint(p.getString(KEY_BG_3D_TINT, "petrol"));
            sBgWpMode = normWpMode(p.getString(KEY_BG_WP_MODE, "same"));
            sBgWpTint = normBackdropTint(p.getString(KEY_BG_WP_TINT, "petrol"));
        } catch (Throwable ignored) {
        }
    }

    public static void updateBackdrop(Context ctx, String bg3dMode, String bg3dTint, String wpMode, String wpTint) {
        sBg3dMode = normMode(bg3dMode);
        sBg3dTint = normBackdropTint(bg3dTint);
        sBgWpMode = normWpMode(wpMode);
        sBgWpTint = normBackdropTint(wpTint);
        if (ctx != null) {
            try {
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putString(KEY_BG_3D_MODE, sBg3dMode)
                        .putString(KEY_BG_3D_TINT, sBg3dTint)
                        .putString(KEY_BG_WP_MODE, sBgWpMode)
                        .putString(KEY_BG_WP_TINT, sBgWpTint)
                        .apply();
            } catch (Throwable ignored) {
            }
        }
    }

    public static void update(Context ctx, String mode, String accent, String lang) {
        sMode = normMode(mode);
        sAccent = normAccent(accent);
        if (lang != null && !lang.isEmpty()) sLang = normLang(lang);
        if (ctx != null) {
            try {
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putString(KEY_MODE, sMode)
                        .putString(KEY_ACCENT, sAccent)
                        .putString(KEY_LANG, sLang)
                        .apply();
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean setHeadlightsOn(boolean on) {
        boolean prevDark = isDark();
        sHeadlightsOn = on;
        return prevDark != isDark();
    }

    public static boolean isHeadlightsOn() { return sHeadlightsOn; }
    public static String getBg3dMode() { return sBg3dMode; }
    public static String getBg3dTint() { return sBg3dTint; }
    public static String getBgWpMode() { return sBgWpMode; }
    public static String getBgWpTint() { return sBgWpTint; }

    public static boolean isEffectiveDark3D() {
        if ("light".equals(sBg3dMode)) return false;
        if ("auto".equals(sBg3dMode)) return sHeadlightsOn;
        return true;
    }

    public static boolean isWidgetPageImageMode() {
        return "image".equals(sBgWpMode);
    }

    public static boolean isEffectiveDarkWidgetPage() {
        if ("same".equals(sBgWpMode)) return isEffectiveDark3D();
        if ("image".equals(sBgWpMode) || "dark".equals(sBgWpMode)) return true;
        if ("auto".equals(sBgWpMode)) return sHeadlightsOn;
        return false;
    }

    public static String effectiveWidgetPageTint() {
        return "same".equals(sBgWpMode) ? sBg3dTint : sBgWpTint;
    }

    public static String getMode() { return sMode; }
    public static String getAccentId() { return sAccent; }
    public static String getLang() { return sLang; }
    public static boolean isRtl() { return "ar".equals(sLang); }
    public static boolean isDark() {
        if ("light".equals(sMode)) return false;
        if ("auto".equals(sMode)) return sHeadlightsOn;
        return true;
    }

    public static void applyDirection(View v) {
        if (v != null) {
            v.setLayoutDirection(isRtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        }
    }

    private static Typeface loadAssetFont(Context ctx, String path, boolean bold) {
        if (ctx != null) {
            try {
                return Typeface.createFromAsset(ctx.getAssets(), path);
            } catch (Throwable ignored) {
            }
        }
        return Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    public static Typeface typefaceLatin(Context ctx, boolean bold) {
        if (bold) {
            if (sFontLatinBold == null) sFontLatinBold = loadAssetFont(ctx, "fonts/PlusJakartaSans-Bold.ttf", true);
            return sFontLatinBold;
        }
        if (sFontLatinMed == null) sFontLatinMed = loadAssetFont(ctx, "fonts/PlusJakartaSans-SemiBold.ttf", false);
        return sFontLatinMed;
    }

    public static Typeface typefaceArabic(Context ctx, boolean bold) {
        if (bold) {
            if (sFontArabicBold == null) sFontArabicBold = loadAssetFont(ctx, "fonts/NotoSansArabic-Bold.ttf", true);
            return sFontArabicBold;
        }
        if (sFontArabicMed == null) sFontArabicMed = loadAssetFont(ctx, "fonts/NotoSansArabic-Medium.ttf", false);
        return sFontArabicMed;
    }

    public static boolean containsArabic(CharSequence text) {
        if (text == null) return false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if ((ch >= 0x0600 && ch <= 0x06FF) || (ch >= 0x0750 && ch <= 0x077F)
                    || (ch >= 0xFB50 && ch <= 0xFDFF) || (ch >= 0xFE70 && ch <= 0xFEFF)) {
                return true;
            }
        }
        return false;
    }

    public static Typeface typefaceForText(Context ctx, CharSequence text, boolean bold) {
        return containsArabic(text) ? typefaceArabic(ctx, bold) : typefaceLatin(ctx, bold);
    }

    public static Typeface typeface(Context ctx, boolean bold) {
        return isRtl() ? typefaceArabic(ctx, bold) : typefaceLatin(ctx, bold);
    }

    private static String normMode(String m) {
        if ("light".equals(m) || "auto".equals(m)) return m;
        return "dark";
    }

    private static String normAccent(String a) {
        if ("electric_blue".equals(a) || "mango".equals(a) || "teal".equals(a)
                || "forest_green".equals(a) || "sport_orange".equals(a) || "crimson".equals(a)
                || "deep_indigo".equals(a) || "steel_grey".equals(a) || "obsidian".equals(a)
                || "snow_white".equals(a)) return a;
        if ("cyan".equals(a) || "petrol".equals(a)) return "teal";
        if ("emerald".equals(a) || "green".equals(a)) return "forest_green";
        if ("amber".equals(a) || "yellow".equals(a)) return "mango";
        if ("copper".equals(a) || "orange".equals(a)) return "sport_orange";
        if ("rose".equals(a) || "red".equals(a) || "pink".equals(a)) return "crimson";
        if ("violet".equals(a) || "indigo".equals(a)) return "deep_indigo";
        if ("silver".equals(a)) return "steel_grey";
        if ("black".equals(a)) return "obsidian";
        if ("white".equals(a)) return "snow_white";
        return "electric_blue";
    }

    private static String normLang(String l) {
        if ("ar".equals(l) || "ru".equals(l)) return l;
        return "en";
    }

    public static String normWpMode(String m) {
        if ("light".equals(m) || "dark".equals(m) || "auto".equals(m) || "image".equals(m)) return m;
        return "same";
    }

    public static String normBackdropTint(String t) {
        if ("electric_blue".equals(t) || "mango".equals(t) || "teal".equals(t)
                || "forest_green".equals(t) || "sport_orange".equals(t) || "crimson".equals(t)
                || "deep_indigo".equals(t) || "steel_grey".equals(t) || "obsidian".equals(t)
                || "snow_white".equals(t)) return t;
        if ("ocean".equals(t) || "winblue".equals(t) || "blue".equals(t)) return "electric_blue";
        if ("amber".equals(t) || "yellow".equals(t)) return "mango";
        if ("emerald".equals(t) || "green".equals(t)) return "forest_green";
        if ("copper".equals(t) || "orange".equals(t)) return "sport_orange";
        if ("rose".equals(t) || "red".equals(t)) return "crimson";
        if ("violet".equals(t) || "indigo".equals(t)) return "deep_indigo";
        if ("silver".equals(t)) return "steel_grey";
        if ("black".equals(t)) return "obsidian";
        if ("white".equals(t)) return "snow_white";
        return "teal";
    }

    // ---- Windows 11 Fluent 2 Solid Mica Color Tokens (NO glass blur/transparency) ----
    // Measured from the 150%-scaled Windows 11 references and mapped 1:1 to dp.
    public static final int RADIUS_DIALOG  = 8;
    public static final int RADIUS_FLYOUT  = 8;
    public static final int RADIUS_CARD    = 4;
    public static final int RADIUS_CONTROL = 4;
    public static final int RADIUS_PILL    = 999;

    public static final int ANIM_DIALOG_OPEN_MS = 200;
    public static final int ANIM_DIALOG_CLOSE_MS = 150;
    public static final int ANIM_MENU_OPEN_MS = 300;
    public static final int ANIM_MENU_CLOSE_MS = 220;
    public static final int ANIM_THEME_MS = 200;

    public static int bgPanel()      { return isDark() ? Color.parseColor("#FF202020") : Color.parseColor("#FFF3F3F3"); }
    /** Separate surface for dialogs: measured #2B2B2B dark / #F9F9F9 light. */
    public static int dialogSurface(){ return isDark() ? Color.parseColor("#FF2B2B2B") : Color.parseColor("#FFF9F9F9"); }
    /** Separate surface for menus/flyouts: measured #2B2B2B dark / #F5F5F5 light. */
    public static int flyout()       { return isDark() ? Color.parseColor("#FF2B2B2B") : Color.parseColor("#FFF5F5F5"); }
    public static int bgRow()        { return isDark() ? Color.parseColor("#FF333333") : Color.parseColor("#FFFFFFFF"); }
    public static int bgFooter()     { return isDark() ? Color.parseColor("#FF1E1E1E") : Color.parseColor("#FFEAEAEA"); }
    public static int bgWidget()     { return isDark() ? Color.parseColor("#FF242424") : Color.parseColor("#FFF7F7F7"); }
    public static int border()       { return isDark() ? Color.parseColor("#FF3A3A3A") : Color.parseColor("#FFE5E5E5"); }
    public static int borderStrong() { return isDark() ? Color.parseColor("#FF4A4A4A") : Color.parseColor("#FFD1D1D1"); }
    public static int text()         { return isDark() ? Color.parseColor("#FFFFFF")   : Color.parseColor("#1A1A1A"); }
    public static int textDim()      { return isDark() ? Color.parseColor("#B5B5B5")   : Color.parseColor("#5E5E5E"); }
    public static int accentText()   { return accentText(isDark()); }
    public static int accentText(boolean dark) { return dark ? Color.parseColor("#0A0A0A") : Color.parseColor("#FFFFFF"); }
    public static int danger()       { return danger(isDark()); }
    public static int danger(boolean dark) { return dark ? Color.parseColor("#FF7B89") : Color.parseColor("#C42B1C"); }
    public static int ok()           { return ok(isDark()); }
    public static int ok(boolean dark) { return dark ? Color.parseColor("#6CCB5F") : Color.parseColor("#0F7B0F"); }
    public static int warn()         { return warn(isDark()); }
    public static int warn(boolean dark) { return dark ? Color.parseColor("#FCD34D") : Color.parseColor("#B45309"); }
    /** Single 30% scrim (measured 0.31); window dimming is no longer added on top. */
    public static int scrim()        { return Color.parseColor("#4D000000"); }

    public static int accent() {
        return accent(isDark());
    }

    public static int accent(boolean dark) {
        if ("mango".equals(sAccent))         return Color.parseColor(dark ? "#F5B700" : "#B45309");
        if ("teal".equals(sAccent))          return Color.parseColor(dark ? "#00D4FF" : "#0891B2");
        if ("forest_green".equals(sAccent))  return Color.parseColor(dark ? "#8ED8A8" : "#6FA182");
        if ("sport_orange".equals(sAccent))  return Color.parseColor(dark ? "#FF6B1A" : "#C2410C");
        if ("crimson".equals(sAccent))       return Color.parseColor(dark ? "#F29CB0" : "#B77787");
        if ("deep_indigo".equals(sAccent))   return Color.parseColor(dark ? "#B7A6F6" : "#8C7EB9");
        if ("steel_grey".equals(sAccent))    return Color.parseColor(dark ? "#A6B8CC" : "#808B9B");
        if ("obsidian".equals(sAccent))      return Color.parseColor(dark ? "#D9C5A7" : "#A59480");
        if ("snow_white".equals(sAccent))    return Color.parseColor(dark ? "#E8EDF3" : "#475569");
        return Color.parseColor(dark ? "#38BDF8" : "#0284C7"); // Sky Blue default
    }

    public static int accentSoft() {
        int c = accent();
        return Color.argb(isDark() ? 42 : 34, Color.red(c), Color.green(c), Color.blue(c));
    }

    // ---- Fluent 2 native controls -----------------------------------------

    /** Rounded panel background used by dialogs and flyouts. */
    public static Drawable surface(Context ctx, int color, int radiusDp, int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(CockpitLayout.dp(ctx, radiusDp));
        if (strokeColor != 0) {
            bg.setStroke(Math.max(1, CockpitLayout.dp(ctx, 1)), strokeColor);
        }
        return bg;
    }

    /** Rounded background with a Windows 11 pressed-state overlay. */
    public static Drawable interactiveSurface(Context ctx, int color, int radiusDp, int strokeColor) {
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(color);
        normal.setCornerRadius(CockpitLayout.dp(ctx, radiusDp));
        if (strokeColor != 0) {
            normal.setStroke(Math.max(1, CockpitLayout.dp(ctx, 1)), strokeColor);
        }
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(isDark() ? 0x22FFFFFF : 0x16000000);
        pressed.setCornerRadius(CockpitLayout.dp(ctx, radiusDp));
        if (strokeColor != 0) {
            pressed.setStroke(Math.max(1, CockpitLayout.dp(ctx, 1)), strokeColor);
        }
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{}, normal);
        return states;
    }

    public static Drawable inputBackground(Context ctx) {
        return new FluentInputDrawable(
                CockpitLayout.dp(ctx, RADIUS_CONTROL),
                Math.max(1, CockpitLayout.dp(ctx, 1)),
                Math.max(2, CockpitLayout.dp(ctx, 2)),
                bgRow(), borderStrong(), accent());
    }

    public static EditText textInput(Context ctx, String hint) {
        EditText input = new EditText(ctx);
        input.setHint(hint == null ? "" : hint);
        input.setSingleLine(true);
        input.setTextColor(text());
        input.setHintTextColor(textDim());
        input.setTextSize(19f);
        input.setTypeface(typeface(ctx, false));
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setBackground(inputBackground(ctx));
        input.setPadding(CockpitLayout.dp(ctx, 14), CockpitLayout.dp(ctx, 12),
                CockpitLayout.dp(ctx, 14), CockpitLayout.dp(ctx, 12));
        input.setMinHeight(CockpitLayout.dp(ctx, 56));
        return input;
    }

    public static TextView primaryButton(Context ctx, String label) {
        return button(ctx, label, accent(), accentText(), true, 0);
    }

    public static TextView secondaryButton(Context ctx, String label) {
        return button(ctx, label, bgRow(), text(), false, border());
    }

    public static TextView dangerButton(Context ctx, String label) {
        return button(ctx, label, danger(), Color.WHITE, true, 0);
    }

    private static TextView button(Context ctx, String label, int bgColor,
                                    int fgColor, boolean bold, int strokeColor) {
        TextView b = new TextView(ctx);
        b.setText(label == null ? "" : label);
        b.setTextColor(fgColor);
        b.setTextSize(17f);
        b.setTypeface(typefaceForText(ctx, label, bold));
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setBackground(interactiveSurface(ctx, bgColor, RADIUS_CONTROL, strokeColor));
        b.setPadding(CockpitLayout.dp(ctx, 14), 0, CockpitLayout.dp(ctx, 14), 0);
        b.setMinHeight(CockpitLayout.dp(ctx, 52));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** Two-layer Windows 11 slider: white 20dp ring + 10dp accent centre dot. */
    public static void styleSeekBar(Context ctx, SeekBar seek) {
        if (seek == null) return;
        int trackH = Math.max(2, CockpitLayout.dp(ctx, 4));
        int vInset = CockpitLayout.dp(ctx, 10);

        GradientDrawable track = new GradientDrawable();
        track.setColor(borderStrong());
        track.setCornerRadius(trackH / 2f);

        GradientDrawable fill = new GradientDrawable();
        fill.setColor(accent());
        fill.setCornerRadius(trackH / 2f);

        Drawable trackInset = new InsetDrawable(track, 0, vInset, 0, vInset);
        Drawable fillClip = new ClipDrawable(fill, Gravity.LEFT, ClipDrawable.HORIZONTAL);
        Drawable fillInset = new InsetDrawable(fillClip, 0, vInset, 0, vInset);

        LayerDrawable layers = new LayerDrawable(new Drawable[]{trackInset, fillInset});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);

        seek.setProgressDrawable(layers);
        seek.setThumb(new FluentSliderThumbDrawable(
                CockpitLayout.dp(ctx, 20), CockpitLayout.dp(ctx, 10), accent()));
        seek.setThumbOffset(0);
        seek.setSplitTrack(false);
        seek.setMinimumHeight(CockpitLayout.dp(ctx, 48));
        seek.setPadding(CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 8),
                CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 8));
    }

    // ---- Multilingual Native UI Strings (AR / EN / RU) ----
    public static String t(String key) {
        boolean ar = "ar".equals(sLang);
        boolean ru = "ru".equals(sLang);
        if ("add_to_page".equals(key))       return ar ? "إضافة إلى الصفحة" : (ru ? "Добавить на страницу" : "Add to page");
        if ("titan_widget".equals(key))      return ar ? "ويدجت Titan مدمج" : (ru ? "Виджет Titan" : "Titan Widget");
        if ("android_widget".equals(key))    return ar ? "ويدجت أندرويد" : (ru ? "Виджет Android" : "Android Widget");
        if ("app".equals(key))               return ar ? "تطبيق" : (ru ? "Приложение" : "App");
        if ("folder".equals(key))            return ar ? "مجلد" : (ru ? "Папка" : "Folder");
        if ("choose_titan_widget".equals(key)) return ar ? "اختر ويدجت Titan" : (ru ? "Выберите виджет Titan" : "Choose Titan Widget");
        if ("choose_widget".equals(key))     return ar ? "اختر ويدجت أندرويد" : (ru ? "Выберите виджет" : "Choose widget");
        if ("choose_apps".equals(key))       return ar ? "اختر التطبيقات" : (ru ? "Выберите приложения" : "Choose apps");
        if ("add_selected".equals(key))      return ar ? "إضافة المحدد" : (ru ? "Добавить выбранные" : "Add selected");
        if ("new_page".equals(key))          return ar ? "صفحة جديدة" : (ru ? "Новая стр." : "New page");
        if ("set_default".equals(key))       return ar ? "تعيين كافتراضية" : (ru ? "По умолч." : "Set default");
        if ("delete".equals(key))            return ar ? "حذف" : (ru ? "Удалить" : "Delete");
        if ("cancel".equals(key))            return ar ? "إلغاء" : (ru ? "Отмена" : "Cancel");
        if ("remove".equals(key))            return ar ? "إزالة" : (ru ? "Убрать" : "Remove");
        if ("ok".equals(key))                return ar ? "تم" : (ru ? "Готово" : "OK");
        if ("save".equals(key))              return ar ? "حفظ" : (ru ? "Сохранить" : "Save");
        if ("folder_empty".equals(key))      return ar ? "المجلد فارغ" : (ru ? "Папка пуста" : "Folder is empty");
        if ("folder_name".equals(key))       return ar ? "اسم المجلد" : (ru ? "Имя папки" : "Folder name");
        if ("delete_page_title".equals(key)) return ar ? "تأكيد حذف الصفحة" : (ru ? "Удалить страницу?" : "Delete this page?");
        if ("delete_page_msg".equals(key))   return ar ? "سيتم حذف هذه الصفحة وكل ما بداخلها من Widgets واختصارات." : (ru ? "Страница и все элементы на ней будут удалены." : "This page and its widgets and shortcuts will be removed.");
        if ("page_deleted".equals(key))      return ar ? "تم حذف الصفحة" : (ru ? "Страница удалена" : "Page deleted");
        if ("default_updated".equals(key))   return ar ? "✓ تم تعيين الصفحة الافتراضية" : (ru ? "✓ Страница по умолчанию сохранена" : "✓ Default page updated");
        if ("max_pages".equals(key))         return ar ? "الحد الأقصى صفحتان إضافيتان" : (ru ? "Максимум 2 доп. страницы" : "Maximum 2 widget pages");
        if ("layout_locked".equals(key))     return ar ? "التعديل مقفول من الإعدادات" : (ru ? "Редактирование заблокировано" : "Layout is locked in Settings");
        if ("page_3d_title".equals(key))     return ar ? "شاشة السيارة 3D" : (ru ? "Экран авто 3D" : "3D Car Screen");
        if ("page_widget_n".equals(key))     return ar ? "صفحة Widgets " : (ru ? "Страница " : "Widget Page ");
        if ("w_fuel".equals(key))            return ar ? "الوقود والمدى" : (ru ? "Топливо и запас" : "Fuel & Range");
        if ("w_trip".equals(key))            return ar ? "ملخص كمبيوتر الرحلة" : (ru ? "Поездка A/B" : "Trip Summary");
        if ("w_health".equals(key))          return ar ? "صحة السيارة و TPMS" : (ru ? "Состояние авто и TPMS" : "Vehicle Health & TPMS");
        if ("w_controls".equals(key))        return ar ? "التحكم السريع والرام" : (ru ? "Быстрые команды и ОЗУ" : "Quick Controls & RAM");
        if ("w_clock".equals(key))           return ar ? "الساعة والطقس" : (ru ? "Часы и погода" : "Clock & Weather");
        if ("w_media".equals(key))           return ar ? "مشغّل Shine Wave المصغّر" : (ru ? "Плеер Shine Wave" : "Mini Shine Wave Player");
        if ("style".equals(key))             return ar ? "المظهر" : (ru ? "Стиль" : "Style");
        if ("widget_style".equals(key))      return ar ? "مظهر الويدجت" : (ru ? "Стиль виджета" : "Widget Style");
        if ("bg_mode".equals(key))           return ar ? "خلفية الويدجت" : (ru ? "Фон" : "Background");
        if ("bg_auto".equals(key))           return ar ? "تلقائي" : (ru ? "Авто" : "Auto");
        if ("bg_light".equals(key))          return ar ? "فاتح" : (ru ? "Светлый" : "Light");
        if ("bg_dark".equals(key))           return ar ? "داكن" : (ru ? "Тёмный" : "Dark");
        if ("bg_transparent".equals(key))    return ar ? "شفاف" : (ru ? "Прозрачный" : "Clear");
        if ("bg_opacity".equals(key))        return ar ? "درجة الشفافية" : (ru ? "Прозрачность" : "Background Opacity");
        if ("choose_wallpaper".equals(key))  return ar ? "اختر صورة للخلفية" : (ru ? "Выберите фото" : "Choose Wallpaper");
        if ("no_images_found".equals(key))   return ar ? "لم يتم العثور على صور في الذاكرة" : (ru ? "Изображения не найдены" : "No images found on storage");
        if ("open_app".equals(key))          return ar ? "فتح التطبيق" : (ru ? "Открыть приложение" : "Open app");
        if ("app_info".equals(key))          return ar ? "معلومات التطبيق" : (ru ? "О приложении" : "App info");
        if ("force_stop".equals(key))        return ar ? "إيقاف إجباري" : (ru ? "Принудительно остановить" : "Force stop");
        if ("rename_app".equals(key))        return ar ? "إعادة التسمية" : (ru ? "Переименовать" : "Rename");
        if ("rename_app_title".equals(key))  return ar ? "إعادة تسمية التطبيق" : (ru ? "Переименовать приложение" : "Rename app");
        if ("reset_name".equals(key))        return ar ? "استعادة الاسم الأصلي" : (ru ? "Сбросить имя" : "Reset name");
        if ("remove_from_page".equals(key))  return ar ? "إزالة من الصفحة" : (ru ? "Убрать со страницы" : "Remove from page");
        if ("remove_from_folder".equals(key)) return ar ? "إزالة من المجلد" : (ru ? "Убрать из папки" : "Remove from folder");
        if ("uninstall_app".equals(key))     return ar ? "إلغاء التثبيت" : (ru ? "Удалить" : "Uninstall");
        if ("app_stopped".equals(key))       return ar ? "تم إيقاف" : (ru ? "Остановлено" : "Stopped");
        if ("app_stop_failed".equals(key))   return ar ? "تعذر إيقاف التطبيق" : (ru ? "Не удалось остановить приложение" : "Could not stop app");
        if ("app_info_failed".equals(key))   return ar ? "تعذر فتح معلومات التطبيق" : (ru ? "Не удалось открыть сведения" : "Could not open app info");
        if ("app_not_found".equals(key))     return ar ? "التطبيق غير مثبت" : (ru ? "Приложение не установлено" : "App not installed");
        if ("uninstall_failed".equals(key))  return ar ? "تعذر إلغاء تثبيت التطبيق" : (ru ? "Не удалось удалить приложение" : "Could not uninstall app");
        if ("updater_unavailable".equals(key))      return ar ? "تعذر معرفة إصدار اللانشر الحالي." : (ru ? "Не удалось определить текущее издание лаунчера." : "Could not determine the current launcher version.");
        if ("updater_up_to_date".equals(key))      return ar ? "اللانشر على أحدث إصدار بالفعل" : (ru ? "Лаунчер уже на последней версии" : "Titan Launcher is already up to date");
        if ("updater_new_available".equals(key))    return ar ? "يتوفر إصدار جديد على GitHub" : (ru ? "Доступна новая версия на GitHub" : "A new version is available on GitHub");
        if ("updater_install_file_missing".equals(key)) return ar ? "ملف التثبيت غير مرفق بعد." : (ru ? "Установочный файл не прикреплён." : "The installer file is not attached yet.");
        if ("updater_new_available_title".equals(key)) return ar ? "🚀 تحديث جديد متاح" : (ru ? "🚀 Доступна новая версия" : "🚀 New version available");
        if ("updater_new_available_body".equals(key)) return ar ? "الإصدار الحالي: v{0}  •  الجديد: v{1}\n\nملاحظات الإصدار:\n\n{2}\n\nهل تريد تنزيل التحديث وتثبيته الآن؟" : (ru ? "Текущая версия: v{0}  •  Новая: v{1}\n\nЗаметки релиза:\n\n{2}\n\nЗагрузить и установить обновление сейчас?" : "Current version: v{0}  •  New: v{1}\n\nRelease notes:\n\n{2}\n\nDo you want to download and install the update now?");
        if ("updater_update_now".equals(key))       return ar ? "تحديث الآن" : (ru ? "Обновить" : "Update now");
        if ("updater_later".equals(key))           return ar ? "لاحقاً" : (ru ? "Позже" : "Later");
        if ("updater_check_failed".equals(key))    return ar ? "تعذر الاتصال بـ GitHub للتحقق من التحديثات." : (ru ? "Не удалось подключиться к GitHub для проверки обновлений." : "Could not reach GitHub to check for updates.");
        if ("updater_check_error".equals(key))     return ar ? "خطأ في فحص التحديثات، تأكد من الاتصال بالإنترنت." : (ru ? "Ошибка проверки обновлений, проверьте подключение к интернету." : "Update check error, make sure you are online.");
        if ("updater_download_started".equals(key)) return ar ? "بدأ تنزيل التحديث في الخلفية..." : (ru ? "Началась загрузка обновления в фоне..." : "Update download started in background...");
        if ("updater_downloading".equals(key))     return ar ? "جاري تنزيل التحديث الجديد..." : (ru ? "Загрузка нового обновления..." : "Downloading new update...");
        if ("updater_download_failed".equals(key)) return ar ? "فشل تنزيل التحديث، حاول مرة أخرى." : (ru ? "Не удалось загрузить обновление, попробуйте ещё раз." : "Update download failed, please try again.");
        if ("updater_download_not_found".equals(key)) return ar ? "تعذر العثور على ملف التحديث بعد التنزيل." : (ru ? "Не удалось найти файл обновления после загрузки." : "Could not find the update file after download.");
        if ("updater_install_permission".equals(key)) return ar ? "اسمح للانشر بتثبيت التطبيقات ثم اضغط تحديث مرة أخرى." : (ru ? "Разрешите установку неизвестных приложений, затем нажмите «Обновить» ещё раз." : "Allow Titan Launcher to install unknown apps, then press Update again.");
        if ("updater_download_complete".equals(key)) return ar ? "اكتمل التنزيل! جاري فتح التثبيت..." : (ru ? "Загрузка завершена! Запускаем установку..." : "Download complete! Starting install...");
        if ("updater_download_start_failed".equals(key)) return ar ? "فشل بدء التنزيل." : (ru ? "Не удалось начать загрузку." : "Failed to start download.");
        if ("updater_download_progress_title".equals(key)) return ar ? "جاري تنزيل Titan Launcher" : (ru ? "Загрузка Titan Launcher" : "Downloading Titan Launcher");
        if ("updater_download_service_missing".equals(key)) return ar ? "خدمة DownloadManager غير متاحة في النظام" : (ru ? "Сервис DownloadManager недоступен в системе" : "DownloadManager service is not available on this device");
        if ("trunk_refused_moving".equals(key)) return ar ? "لا يمكن فتح الشنطة أثناء سير السيارة" : (ru ? "Багажник можно открыть только при остановленной машине" : "Trunk can only be opened when the car is stopped");
        if ("trunk_refused_speed_unknown".equals(key)) return ar ? "تعذر قراءة سرعة السيارة الآن، حاول مرة أخرى بعد لحظات" : (ru ? "Не удалось прочитать скорость автомобиля. Попробуйте ещё раз через несколько секунд." : "Can't read the car's speed right now. Please try again in a moment");
        if ("grid_no_space".equals(key)) return ar ? "لا توجد مساحة فارغة كافية في هذه الصفحة" : (ru ? "На этой странице недостаточно свободного места" : "Not enough empty space on this page");
        if ("widget_unavailable".equals(key)) return ar ? "الويدجت غير متاح" : (ru ? "Виджет недоступен" : "Widget unavailable");
        if ("source_local".equals(key)) return ar ? "USB" : (ru ? "USB" : "USB");
        if ("source_bluetooth".equals(key)) return ar ? "بلوتوث" : (ru ? "Bluetooth" : "Bluetooth");
        if ("source_car_radio".equals(key)) return ar ? "راديو السيارة" : (ru ? "Радио авто" : "Car Radio");
        if ("source_internet".equals(key)) return ar ? "راديو إنترنت" : (ru ? "Интернет-радио" : "Internet Radio");
        if ("source_external".equals(key)) return ar ? "تطبيقات الوسائط" : (ru ? "Медиа приложения" : "Media Apps");
        if ("source_sub_local".equals(key)) return ar ? "وسائط محلية" : (ru ? "Локальные медиа" : "Local media");
        if ("source_sub_bluetooth".equals(key)) return ar ? "صوت الهاتف" : (ru ? "Аудио телефона" : "Phone audio");
        if ("source_sub_car_radio".equals(key)) return ar ? "FM / AM" : (ru ? "FM / AM" : "FM / AM");
        if ("source_sub_internet".equals(key)) return ar ? "بث عبر الإنترنت" : (ru ? "Онлайн-поток" : "Online streaming");
        if ("source_sub_external".equals(key)) return ar ? "التطبيقات و AUX" : (ru ? "Приложения и AUX" : "Apps & AUX");
        if ("dial_active".equals(key)) return ar ? "نشط" : (ru ? "АКТИВЕН" : "ACTIVE");
        // MODE source switcher card chrome.
        if ("dial_title".equals(key)) return ar ? "المصدر الصوتي" : (ru ? "Аудиоисточник" : "Audio source");
        if ("dial_sources_count".equals(key)) return ar ? "5 مصادر صوتية" : (ru ? "5 аудиоисточников" : "5 audio sources");
        if ("dial_confirm_hint".equals(key)) return ar ? "سيتم التبديل بعد التوقف" : (ru ? "Переключение после остановки" : "Switches when you stop");
        if ("dial_preview".equals(key)) return ar ? "معاينة" : (ru ? "Просмотр" : "Preview");
        return key;
    }
}
