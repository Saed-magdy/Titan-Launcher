package com.dongfeng.shinecockpit;

import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Redesigned automotive cockpit card renderer for all 6 Titan Built-in Widgets:
 *   1. "fuel"          (2x2): Range hero, live fuel % status pill, precision bar, liters & L/100
 *   2. "trip"          (4x2): Segmented Trip A / B toggle + 4 elevated telemetry pods
 *   3. "health"        (4x2): Live status badge + 3 icon-topped pods (Coolant, Gear, TPMS)
 *   4. "controls"      (4x1): RAM pill + 4 tactile icon+label automotive switches
 *   5. "clock_weather" (4x2): Tabular clock + AM/PM pill + hairline divider + weather pod
 *   6. "media"         (4x2): Vinyl disc badge, source chip, track title, circular vector controls
 */
public class TitanBuiltInWidgetView extends FrameLayout {

    public interface ActionHost {
        void onWidgetOpenTrunk();
        void onWidgetOpenSunroof();
        void onWidgetOpenTpms();
        void onWidgetCleanRam();
        void onWidgetMediaCommand(String cmd);
        void onWidgetOpenTrip();
        void onWidgetOpenWeather();
    }

    public static class LiveSnapshot {
        public int fuelPct = 0;
        public float fuelLiters = 0f;
        public int rangeKm = 0;
        public float instFuel = 0f;
        public float avgFuel = 0f;
        public int coolantC = 0;
        public String gear = "P";
        public boolean tpmsWarn = false;
        public boolean anyDoorOpen = false;
        public String tripJson = "{}";
        public String weatherTemp = "--";
        public String weatherHiLo = "";
        public String weatherRain = "";
        public String weatherIcon = "\u2600";
        public String mediaTitle = "Shine Wave";
        public String mediaSource = "FM";
        public boolean mediaPlaying = false;
        public String ramSummary = "";
    }

    private final String mType;
    private final ActionHost mHost;
    private boolean mShowTripB = false;
    private String mBgMode = "auto";
    private int mBgAlpha = 100;
    private LiveSnapshot mLastSnap;
    private float mContentScale = 1f;

    private LinearLayout mCard;
    private TextView mTitle;
    private TextView mPrimary;
    private TextView mSecondary;
    private TextView mMeta1;
    private TextView mMeta2;
    private TextView mMeta3;
    private TextView mMeta4;
    private TextView mStatusPill;
    private View mFuelBarFill;
    private FrameLayout mFuelBarTrack;
    private ImageView mPlayBtn;
    private TextView mTripTabA;
    private TextView mTripTabB;
    private TextView mClockAmPm;

    public TitanBuiltInWidgetView(Context ctx, String type, ActionHost host) {
        this(ctx, type, host, "auto", 100);
    }

    public TitanBuiltInWidgetView(Context ctx, String type, ActionHost host, String bgMode, int bgAlpha) {
        super(ctx);
        mType = type == null ? "fuel" : type;
        mHost = host;
        mBgMode = GridItem.normBgMode(bgMode);
        mBgAlpha = GridItem.clampAlpha(bgAlpha);
        buildUi();
    }

    public String getWidgetType() {
        return mType;
    }

    public void applyStyle(String bgMode, int bgAlpha, LiveSnapshot snap) {
        mBgMode = GridItem.normBgMode(bgMode);
        mBgAlpha = GridItem.clampAlpha(bgAlpha);
        rebuildThemeAndData(snap != null ? snap : mLastSnap);
    }

    public void rebuildThemeAndData(LiveSnapshot snap) {
        removeAllViews();
        buildUi();
        update(snap != null ? snap : mLastSnap);
    }

    /** Scales all text inside the widget card (titles, numbers, captions). Content scale 1 = normal. */
    public void setContentScale(float scale) {
        float s = Math.max(0.5f, Math.min(3f, scale));
        if (s == mContentScale) return;
        mContentScale = s;
        rebuildThemeAndData(mLastSnap);
    }

    private float scaledSp(float sp) {
        return sp * mContentScale;
    }

    private boolean isEffectiveTransparent() {
        return "transparent".equals(mBgMode) || mBgAlpha <= 0;
    }

    private boolean isEffectiveDark() {
        if (isEffectiveTransparent()) return true;
        if ("light".equals(mBgMode)) return false;
        if ("dark".equals(mBgMode)) return true;
        return FluentTheme.isDark();
    }

    private boolean needsTextShadow() {
        return isEffectiveTransparent() || mBgAlpha <= 35;
    }

    private static int withAlphaPct(int rgb, int pct) {
        int a = Math.round(255f * Math.max(0, Math.min(100, pct)) / 100f);
        return Color.argb(a, Color.red(rgb), Color.green(rgb), Color.blue(rgb));
    }

    private static int tintColor(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private int cardBgColor() {
        if (isEffectiveTransparent()) return Color.TRANSPARENT;
        int base = isEffectiveDark() ? 0x161B24 : 0xF8FAFC;
        return withAlphaPct(base, mBgAlpha);
    }

    private int cardBorderColor() {
        if (isEffectiveTransparent()) return 0;
        int alpha = Math.max(18, Math.round((isEffectiveDark() ? 32 : 28) * (mBgAlpha / 100f)));
        return isEffectiveDark() ? Color.argb(alpha, 255, 255, 255) : Color.argb(alpha, 15, 23, 42);
    }

    private int subCardBgColor() {
        if (isEffectiveTransparent()) return Color.argb(36, 255, 255, 255);
        int base = isEffectiveDark() ? 0x202734 : 0xFFFFFF;
        int pct = mBgAlpha <= 35 ? Math.max(12, Math.round(mBgAlpha * 0.75f)) : mBgAlpha;
        return withAlphaPct(base, pct);
    }

    private int subBorderColor() {
        if (isEffectiveTransparent()) return Color.argb(38, 255, 255, 255);
        int alpha = Math.max(16, Math.round((isEffectiveDark() ? 24 : 26) * (mBgAlpha / 100f)));
        return isEffectiveDark() ? Color.argb(alpha, 255, 255, 255) : Color.argb(alpha, 15, 23, 42);
    }

    private int actionBtnBgColor() {
        if (isEffectiveTransparent()) return Color.argb(46, 255, 255, 255);
        return subCardBgColor();
    }

    private int trackBgColor() {
        if (isEffectiveTransparent()) return Color.argb(66, 255, 255, 255);
        int base = isEffectiveDark() ? 0x334155 : 0xCBD5E1;
        return withAlphaPct(base, Math.max(40, mBgAlpha));
    }

    private int primaryTextColor() {
        return (needsTextShadow() || isEffectiveDark()) ? 0xFFF8FAFC : 0xFF0F172A;
    }

    private int dimTextColor() {
        if (needsTextShadow()) return 0xFFDCE5F2;
        return isEffectiveDark() ? 0xFF9AA8BC : 0xFF526075;
    }

    private int accentColor() {
        return FluentTheme.accent(isEffectiveDark() || needsTextShadow());
    }

    private int accentSoftColor() {
        return tintColor(accentColor(), isEffectiveDark() || needsTextShadow() ? 42 : 34);
    }

    private int accentTextColor() {
        return FluentTheme.accentText(isEffectiveDark() || needsTextShadow());
    }

    private int okColor() {
        return FluentTheme.ok(isEffectiveDark() || needsTextShadow());
    }

    private int warnColor() {
        return FluentTheme.warn(isEffectiveDark() || needsTextShadow());
    }

    private int dangerColor() {
        return FluentTheme.danger(isEffectiveDark() || needsTextShadow());
    }

    private void setTextWithFont(TextView tv, CharSequence txt, boolean bold) {
        if (tv == null) return;
        tv.setText(txt);
        tv.setTypeface(FluentTheme.typefaceForText(getContext(), txt, bold));
    }

    private void buildUi() {
        Context ctx = getContext();
        int padH = CockpitLayout.dp(ctx, 18);
        int padV = CockpitLayout.dp(ctx, 15);

        mCard = new LinearLayout(ctx);
        mCard.setOrientation(LinearLayout.VERTICAL);
        if (isEffectiveTransparent()) {
            mCard.setBackground(null);
        } else {
            mCard.setBackground(DarkPanel.rounded(ctx, cardBgColor(), 20, cardBorderColor()));
        }
        mCard.setPadding(padH, padV, padH, padV);
        addView(mCard, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if ("fuel".equals(mType)) {
            buildFuelUi(ctx);
        } else if ("trip".equals(mType)) {
            buildTripUi(ctx);
        } else if ("health".equals(mType)) {
            buildHealthUi(ctx);
        } else if ("controls".equals(mType)) {
            buildControlsUi(ctx);
        } else if ("clock_weather".equals(mType)) {
            buildClockWeatherUi(ctx);
        } else {
            buildMediaUi(ctx);
        }
    }

    private TextView makeText(Context ctx, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setTextSize(scaledSp(sp));
        tv.setTextColor(color);
        tv.setIncludeFontPadding(false);
        tv.setTypeface(FluentTheme.typeface(ctx, bold));
        if (Build.VERSION.SDK_INT >= 21) {
            tv.setFontFeatureSettings("tnum");
        }
        if (needsTextShadow()) {
            tv.setShadowLayer(4f, 0f, 1.5f, 0xB8000000);
        }
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    private ImageView makeBadgeIcon(Context ctx, String iconKey, int sizeDp, int iconColor, int bgColor) {
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(new CockpitVectorIcon(ctx, iconKey, iconColor, 2.1f));
        int pad = CockpitLayout.dp(ctx, Math.max(6, sizeDp / 4));
        iv.setPadding(pad, pad, pad, pad);
        iv.setBackground(DarkPanel.rounded(ctx, bgColor, Math.max(8, sizeDp / 3), 0));
        iv.setLayoutParams(new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, sizeDp), CockpitLayout.dp(ctx, sizeDp)));
        return iv;
    }

    private LinearLayout buildWidgetHeader(Context ctx, String iconKey, String titleText, View endView) {
        boolean rtl = FluentTheme.isRtl();
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        ImageView badge = makeBadgeIcon(ctx, iconKey, 32, accentColor(), accentSoftColor());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 32), CockpitLayout.dp(ctx, 32));

        mTitle = makeText(ctx, 17.5f, primaryTextColor(), true);
        setTextWithFont(mTitle, titleText, true);
        mTitle.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        int gap = CockpitLayout.dp(ctx, 10);
        if (rtl) {
            if (endView != null) {
                LinearLayout.LayoutParams elp = endView.getLayoutParams() instanceof LinearLayout.LayoutParams
                        ? (LinearLayout.LayoutParams) endView.getLayoutParams()
                        : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                elp.rightMargin = gap;
                hdr.addView(endView, elp);
            }
            hdr.addView(mTitle, tlp);
            blp.leftMargin = gap;
            hdr.addView(badge, blp);
        } else {
            blp.rightMargin = gap;
            hdr.addView(badge, blp);
            hdr.addView(mTitle, tlp);
            if (endView != null) {
                LinearLayout.LayoutParams elp = endView.getLayoutParams() instanceof LinearLayout.LayoutParams
                        ? (LinearLayout.LayoutParams) endView.getLayoutParams()
                        : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                elp.leftMargin = gap;
                hdr.addView(endView, elp);
            }
        }
        return hdr;
    }

    private LinearLayout makeSubCard(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(DarkPanel.rounded(ctx, subCardBgColor(), 14, subBorderColor()));
        int pH = CockpitLayout.dp(ctx, 10);
        int pV = CockpitLayout.dp(ctx, 10);
        box.setPadding(pH, pV, pH, pV);
        return box;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (mLastSnap != null) {
            post(new Runnable() {
                @Override public void run() { update(mLastSnap); }
            });
        }
    }

    // ---- 1. FUEL & RANGE (2x2) ----
    private void buildFuelUi(Context ctx) {
        boolean ar = FluentTheme.isRtl();
        mCard.setGravity(Gravity.CENTER_VERTICAL);

        // Top Zone: [Start: Header + Range km] | [End: Large Vivid Fuel % directly on card surface]
        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout infoCol = new LinearLayout(ctx);
        infoCol.setOrientation(LinearLayout.VERTICAL);

        infoCol.addView(buildWidgetHeader(ctx, CockpitVectorIcon.W_FUEL,
                ar ? "الوقود والمدى" : "Fuel & Range", null));

        mPrimary = makeText(ctx, 44f, primaryTextColor(), true);
        setTextWithFont(mPrimary, "-- km", true);
        mPrimary.setGravity(ar ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = CockpitLayout.dp(ctx, 8);
        infoCol.addView(mPrimary, plp);

        mStatusPill = makeText(ctx, 50f, okColor(), true);
        mStatusPill.setText("--%");
        mStatusPill.setGravity(Gravity.CENTER);
        if (Build.VERSION.SDK_INT >= 21) {
            mStatusPill.setLetterSpacing(-0.03f);
        }

        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams pctLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int gap = CockpitLayout.dp(ctx, 10);
        if (ar) {
            pctLp.rightMargin = gap;
            topRow.addView(mStatusPill, pctLp);
            topRow.addView(infoCol, ilp);
        } else {
            pctLp.leftMargin = gap;
            topRow.addView(infoCol, ilp);
            topRow.addView(mStatusPill, pctLp);
        }
        mCard.addView(topRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mFuelBarTrack = new FrameLayout(ctx);
        mFuelBarTrack.setBackground(DarkPanel.rounded(ctx, trackBgColor(), 99, 0));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CockpitLayout.dp(ctx, 10));
        tlp.topMargin = CockpitLayout.dp(ctx, 14);
        tlp.bottomMargin = CockpitLayout.dp(ctx, 12);
        mCard.addView(mFuelBarTrack, tlp);

        mFuelBarFill = new View(ctx);
        mFuelBarFill.setBackground(DarkPanel.rounded(ctx, accentColor(), 99, 0));
        mFuelBarTrack.addView(mFuelBarFill, new FrameLayout.LayoutParams(
                CockpitLayout.dp(ctx, 40), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);

        mSecondary = makeText(ctx, 17f, primaryTextColor(), true);
        setTextWithFont(mSecondary, "-- L", true);

        mMeta1 = makeText(ctx, 15.5f, dimTextColor(), false);
        setTextWithFont(mMeta1, "-- L/100", false);

        if (ar) {
            bottom.addView(mMeta1);
            bottom.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            bottom.addView(mSecondary);
        } else {
            bottom.addView(mSecondary);
            bottom.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            bottom.addView(mMeta1);
        }
        mCard.addView(bottom, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ---- 2. TRIP COMPUTER (4x2) ----
    private void buildTripUi(Context ctx) {
        boolean ar = FluentTheme.isRtl();
        LinearLayout seg = new LinearLayout(ctx);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setGravity(Gravity.CENTER_VERTICAL);
        seg.setBackground(DarkPanel.rounded(ctx, subCardBgColor(), 99, subBorderColor()));
        int sp = CockpitLayout.dp(ctx, 3);
        seg.setPadding(sp, sp, sp, sp);

        mTripTabA = makeTripSegTab(ctx, ar ? "رحلة A" : "Trip A", false);
        mTripTabB = makeTripSegTab(ctx, ar ? "رحلة B" : "Trip B", true);
        seg.addView(mTripTabA);
        seg.addView(mTripTabB);
        updateTripTabs();

        mCard.addView(buildWidgetHeader(ctx, CockpitVectorIcon.W_TRIP,
                ar ? "كمبيوتر الرحلة" : "Trip Computer", seg));

        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        glp.topMargin = CockpitLayout.dp(ctx, 12);
        mCard.addView(grid, glp);

        mMeta1 = addMetricCell(ctx, grid, ar ? "المسافة" : "Dist", null, false);
        mMeta2 = addMetricCell(ctx, grid, ar ? "الوقت" : "Time", null, false);
        mMeta3 = addMetricCell(ctx, grid, ar ? "الاستهلاك" : "Avg L/100", null, true);
        mMeta4 = addMetricCell(ctx, grid, ar ? "السرعة" : "Avg/Max", null, false);

        mCard.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mHost != null) mHost.onWidgetOpenTrip();
            }
        });
    }

    private TextView makeTripSegTab(Context ctx, String label, final boolean isB) {
        TextView tv = makeText(ctx, 14f, primaryTextColor(), true);
        setTextWithFont(tv, label, true);
        tv.setGravity(Gravity.CENTER);
        tv.setShadowLayer(0f, 0f, 0f, 0);
        int hp = CockpitLayout.dp(ctx, 13);
        int vp = CockpitLayout.dp(ctx, 6);
        tv.setPadding(hp, vp, hp, vp);
        tv.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mShowTripB != isB) {
                    mShowTripB = isB;
                    updateTripTabs();
                    if (mLastSnap != null) update(mLastSnap);
                }
            }
        });
        return tv;
    }

    private void updateTripTabs() {
        if (mTripTabA == null || mTripTabB == null) return;
        Context ctx = getContext();
        mTripTabA.setBackground(!mShowTripB ? DarkPanel.rounded(ctx, accentColor(), 99, 0) : null);
        mTripTabA.setTextColor(!mShowTripB ? accentTextColor() : dimTextColor());
        mTripTabB.setBackground(mShowTripB ? DarkPanel.rounded(ctx, accentColor(), 99, 0) : null);
        mTripTabB.setTextColor(mShowTripB ? accentTextColor() : dimTextColor());
    }

    private TextView addMetricCell(Context ctx, LinearLayout row, String caption, String iconKey, boolean highlight) {
        LinearLayout cell = makeSubCard(ctx);
        if (iconKey != null) {
            ImageView ico = new ImageView(ctx);
            ico.setImageDrawable(new CockpitVectorIcon(ctx, iconKey,
                    highlight ? accentColor() : dimTextColor(), 2.0f));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    CockpitLayout.dp(ctx, 22), CockpitLayout.dp(ctx, 22));
            ilp.bottomMargin = CockpitLayout.dp(ctx, 5);
            cell.addView(ico, ilp);
        }
        TextView cap = makeText(ctx, 14f, dimTextColor(), false);
        setTextWithFont(cap, caption, false);
        cap.setGravity(Gravity.CENTER);
        cell.addView(cap);

        TextView val = makeText(ctx, 25f, highlight ? accentColor() : primaryTextColor(), true);
        setTextWithFont(val, "--", true);
        val.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = CockpitLayout.dp(ctx, 5);
        cell.addView(val, vlp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        int gap = CockpitLayout.dp(ctx, 5);
        lp.setMargins(gap, 0, gap, 0);
        row.addView(cell, lp);
        return val;
    }

    // ---- 3. VEHICLE HEALTH & TPMS (4x2) ----
    private void buildHealthUi(Context ctx) {
        boolean ar = FluentTheme.isRtl();
        mStatusPill = makeText(ctx, 13.5f, okColor(), true);
        setTextWithFont(mStatusPill, ar ? "سليمة" : "NORMAL", true);
        mStatusPill.setShadowLayer(0f, 0f, 0f, 0);
        mStatusPill.setPadding(CockpitLayout.dp(ctx, 12), CockpitLayout.dp(ctx, 5),
                CockpitLayout.dp(ctx, 12), CockpitLayout.dp(ctx, 5));
        mStatusPill.setBackground(DarkPanel.rounded(ctx, tintColor(okColor(), 36), 99, 0));

        mCard.addView(buildWidgetHeader(ctx, CockpitVectorIcon.W_HEALTH,
                ar ? "صحة وحالة السيارة" : "Vehicle Health & TPMS", mStatusPill));

        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        glp.topMargin = CockpitLayout.dp(ctx, 12);
        mCard.addView(grid, glp);

        mMeta1 = addMetricCell(ctx, grid, ar ? "حرارة المحرك" : "Coolant", CockpitVectorIcon.COOLANT, false);
        mMeta2 = addMetricCell(ctx, grid, ar ? "الفتيس" : "Gear", CockpitVectorIcon.GEAR, true);
        mMeta3 = addMetricCell(ctx, grid, "TPMS", CockpitVectorIcon.TPMS, false);
        mMeta4 = null;

        mCard.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mHost != null) mHost.onWidgetOpenTpms();
            }
        });
    }

    // ---- 4. QUICK CONTROLS & RAM (4x1) ----
    private void buildControlsUi(Context ctx) {
        boolean ar = FluentTheme.isRtl();
        mSecondary = makeText(ctx, 13.5f, accentColor(), true);
        mSecondary.setText("");
        mSecondary.setShadowLayer(0f, 0f, 0f, 0);
        mSecondary.setPadding(CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 4),
                CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 4));
        mSecondary.setBackground(DarkPanel.rounded(ctx, accentSoftColor(), 99, 0));

        mCard.addView(buildWidgetHeader(ctx, CockpitVectorIcon.W_CONTROLS,
                ar ? "تحكم سريع" : "Quick Controls", mSecondary));

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        rlp.topMargin = CockpitLayout.dp(ctx, 10);
        mCard.addView(row, rlp);

        addActionBtn(ctx, row, CockpitVectorIcon.TRUNK, ar ? "الشنطة" : "Trunk", false, new OnClickListener() {
            @Override public void onClick(View v) { if (mHost != null) mHost.onWidgetOpenTrunk(); }
        });
        addActionBtn(ctx, row, CockpitVectorIcon.SUNROOF, ar ? "السقف" : "Roof", false, new OnClickListener() {
            @Override public void onClick(View v) { if (mHost != null) mHost.onWidgetOpenSunroof(); }
        });
        addActionBtn(ctx, row, CockpitVectorIcon.TPMS, "TPMS", true, new OnClickListener() {
            @Override public void onClick(View v) { if (mHost != null) mHost.onWidgetOpenTpms(); }
        });
        addActionBtn(ctx, row, CockpitVectorIcon.RAM, ar ? "تنظيف RAM" : "Clean RAM", false, new OnClickListener() {
            @Override public void onClick(View v) { if (mHost != null) mHost.onWidgetCleanRam(); }
        });
    }

    private void addActionBtn(Context ctx, LinearLayout row, String iconKey, String label,
                              boolean okTint, OnClickListener listener) {
        LinearLayout btn = new LinearLayout(ctx);
        btn.setOrientation(LinearLayout.VERTICAL);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(FluentTheme.interactiveSurface(
                ctx, actionBtnBgColor(), 14, subBorderColor()));
        int pad = CockpitLayout.dp(ctx, 6);
        btn.setPadding(pad, pad, pad, pad);

        ImageView ico = new ImageView(ctx);
        ico.setImageDrawable(new CockpitVectorIcon(ctx, iconKey,
                okTint ? okColor() : accentColor(), 2.0f));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 24), CockpitLayout.dp(ctx, 24));
        ilp.bottomMargin = CockpitLayout.dp(ctx, 4);
        btn.addView(ico, ilp);

        TextView tv = makeText(ctx, 14.5f, primaryTextColor(), true);
        setTextWithFont(tv, label, true);
        tv.setGravity(Gravity.CENTER);
        btn.addView(tv);

        btn.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        int gap = CockpitLayout.dp(ctx, 5);
        lp.setMargins(gap, 0, gap, 0);
        row.addView(btn, lp);
    }

    // ---- 5. CLOCK & WEATHER (4x2) ----
    private void buildClockWeatherUi(Context ctx) {
        boolean rtl = FluentTheme.isRtl();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        mCard.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout clockCol = new LinearLayout(ctx);
        clockCol.setOrientation(LinearLayout.VERTICAL);
        clockCol.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout timeLine = new LinearLayout(ctx);
        timeLine.setOrientation(LinearLayout.HORIZONTAL);
        timeLine.setGravity(Gravity.BOTTOM | (rtl ? Gravity.RIGHT : Gravity.LEFT));

        mPrimary = makeText(ctx, 50f, primaryTextColor(), true);
        setTextWithFont(mPrimary, "12:00", true);

        mClockAmPm = makeText(ctx, 15f, accentColor(), true);
        mClockAmPm.setText("PM");
        mClockAmPm.setShadowLayer(0f, 0f, 0f, 0);
        mClockAmPm.setPadding(CockpitLayout.dp(ctx, 9), CockpitLayout.dp(ctx, 4),
                CockpitLayout.dp(ctx, 9), CockpitLayout.dp(ctx, 4));
        mClockAmPm.setBackground(DarkPanel.rounded(ctx, accentSoftColor(), 99, 0));
        LinearLayout.LayoutParams amlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        amlp.bottomMargin = CockpitLayout.dp(ctx, 8);
        if (rtl) {
            amlp.rightMargin = CockpitLayout.dp(ctx, 8);
            timeLine.addView(mClockAmPm, amlp);
            timeLine.addView(mPrimary);
        } else {
            amlp.leftMargin = CockpitLayout.dp(ctx, 8);
            timeLine.addView(mPrimary);
            timeLine.addView(mClockAmPm, amlp);
        }
        clockCol.addView(timeLine, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mSecondary = makeText(ctx, 17f, dimTextColor(), false);
        mSecondary.setText("");
        mSecondary.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = CockpitLayout.dp(ctx, 6);
        clockCol.addView(mSecondary, slp);

        LinearLayout weatherPod = makeSubCard(ctx);
        mMeta1 = makeText(ctx, 34f, primaryTextColor(), true);
        setTextWithFont(mMeta1, "--\u00B0", true);
        weatherPod.addView(mMeta1);

        mMeta2 = makeText(ctx, 15f, dimTextColor(), false);
        mMeta2.setText("");
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = CockpitLayout.dp(ctx, 5);
        weatherPod.addView(mMeta2, mlp);

        int gap = CockpitLayout.dp(ctx, 12);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.3f);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (rtl) {
            wlp.rightMargin = gap;
            row.addView(weatherPod, wlp);
            row.addView(clockCol, clp);
        } else {
            wlp.leftMargin = gap;
            row.addView(clockCol, clp);
            row.addView(weatherPod, wlp);
        }

        mCard.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mHost != null) mHost.onWidgetOpenWeather();
            }
        });
    }

    // ---- 6. MINI SHINE WAVE PLAYER (4x2) ----
    private void buildMediaUi(Context ctx) {
        boolean rtl = FluentTheme.isRtl();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        mCard.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView disc = makeBadgeIcon(ctx, CockpitVectorIcon.W_MEDIA, 54, accentColor(), accentSoftColor());
        disc.setBackground(DarkPanel.rounded(ctx, accentSoftColor(), 99, tintColor(accentColor(), 90)));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                CockpitLayout.dp(ctx, 54), CockpitLayout.dp(ctx, 54));

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));

        mSecondary = makeText(ctx, 13f, accentColor(), true);
        setTextWithFont(mSecondary, "SHINE WAVE", true);
        mSecondary.setShadowLayer(0f, 0f, 0f, 0);
        mSecondary.setPadding(CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 3),
                CockpitLayout.dp(ctx, 10), CockpitLayout.dp(ctx, 3));
        mSecondary.setBackground(DarkPanel.rounded(ctx, accentSoftColor(), 99, 0));
        info.addView(mSecondary, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mPrimary = makeText(ctx, 21f, primaryTextColor(), true);
        setTextWithFont(mPrimary, "Shine Wave", true);
        mPrimary.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = CockpitLayout.dp(ctx, 6);
        info.addView(mPrimary, tlp);

        LinearLayout ctrls = new LinearLayout(ctx);
        ctrls.setOrientation(LinearLayout.HORIZONTAL);
        ctrls.setGravity(Gravity.CENTER_VERTICAL);

        ImageView prev = makeMediaBtn(ctx, CockpitVectorIcon.PREV, false, "prev");
        mPlayBtn = makeMediaBtn(ctx, CockpitVectorIcon.PLAY, true, "play_pause");
        ImageView next = makeMediaBtn(ctx, CockpitVectorIcon.NEXT, false, "next");
        ctrls.addView(prev);
        ctrls.addView(mPlayBtn);
        ctrls.addView(next);

        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        int gap = CockpitLayout.dp(ctx, 12);
        if (rtl) {
            ilp.leftMargin = gap;
            ilp.rightMargin = gap;
            row.addView(ctrls);
            row.addView(info, ilp);
            row.addView(disc, dlp);
        } else {
            ilp.leftMargin = gap;
            ilp.rightMargin = gap;
            row.addView(disc, dlp);
            row.addView(info, ilp);
            row.addView(ctrls);
        }
    }

    private ImageView makeMediaBtn(Context ctx, String iconKey, boolean primary, final String cmd) {
        ImageView b = new ImageView(ctx);
        b.setImageDrawable(new CockpitVectorIcon(ctx, iconKey,
                primary ? accentTextColor() : primaryTextColor(), 2.1f));
        int sz = CockpitLayout.dp(ctx, primary ? 60 : 48);
        int pad = CockpitLayout.dp(ctx, primary ? 16 : 13);
        b.setPadding(pad, pad, pad, pad);
        b.setBackground(FluentTheme.interactiveSurface(
                ctx,
                primary ? accentColor() : actionBtnBgColor(),
                99,
                primary ? 0 : subBorderColor()));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        int gap = CockpitLayout.dp(ctx, 5);
        lp.setMargins(gap, 0, gap, 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mHost != null) mHost.onWidgetMediaCommand(cmd);
            }
        });
        return b;
    }

    public void update(LiveSnapshot s) {
        if (s == null) return;
        mLastSnap = s;
        boolean ar = FluentTheme.isRtl();
        if ("fuel".equals(mType)) {
            setTextWithFont(mPrimary, s.rangeKm + (ar ? " كم" : " km"), true);
            int fuelCol = s.fuelPct <= 15 ? dangerColor()
                    : (s.fuelPct <= 25 ? warnColor() : okColor());
            if (mStatusPill != null) {
                mStatusPill.setText(s.fuelPct + "%");
                mStatusPill.setTextColor(fuelCol);
                mStatusPill.setBackground(null);
            }
            setTextWithFont(mSecondary, String.format(Locale.US, "%.1f L", s.fuelLiters), true);
            setTextWithFont(mMeta1, String.format(Locale.US, "%.1f / %.1f L/100", s.instFuel, s.avgFuel), false);
            if (mFuelBarFill != null && mFuelBarTrack != null) {
                mFuelBarFill.setBackground(DarkPanel.rounded(getContext(),
                        s.fuelPct <= 15 ? dangerColor() : accentColor(), 99, 0));
                int trackW = mFuelBarTrack.getWidth();
                if (trackW > 0) {
                    int pct = Math.max(5, Math.min(100, s.fuelPct));
                    ViewGroup.LayoutParams lp = mFuelBarFill.getLayoutParams();
                    lp.width = Math.max(CockpitLayout.dp(getContext(), 10), (trackW * pct) / 100);
                    mFuelBarFill.setLayoutParams(lp);
                }
            }
        } else if ("trip".equals(mType)) {
            try {
                JSONObject root = new JSONObject(s.tripJson == null ? "{}" : s.tripJson);
                JSONObject t = root.optJSONObject(mShowTripB ? "b" : "a");
                if (t != null) {
                    setTextWithFont(mMeta1, t.optInt("km", 0) + (ar ? " كم" : " km"), true);
                    int mins = t.optInt("minutes", 0);
                    setTextWithFont(mMeta2, (mins >= 60 ? (mins / 60) + "h " : "") + (mins % 60) + "m", true);
                    double avg = t.optDouble("avg", -1);
                    setTextWithFont(mMeta3, avg > 0 ? String.format(Locale.US, "%.1f", avg) : "--", true);
                    setTextWithFont(mMeta4, t.optInt("avgSpeed", 0) + "/" + t.optInt("maxSpeed", 0), true);
                }
            } catch (Throwable ignored) {
            }
        } else if ("health".equals(mType)) {
            setTextWithFont(mMeta1, s.coolantC + "\u00B0C", true);
            if (mMeta2 != null) {
                setTextWithFont(mMeta2, s.gear == null ? "P" : s.gear, true);
                mMeta2.setTextColor(accentColor());
            }
            if (mMeta3 != null) {
                setTextWithFont(mMeta3, s.tpmsWarn ? (ar ? "تحذير!" : "WARN!") : (ar ? "سليمة" : "OK 4/4"), true);
                mMeta3.setTextColor(s.tpmsWarn ? dangerColor() : okColor());
            }
            if (mStatusPill != null) {
                int stCol = s.tpmsWarn ? dangerColor() : okColor();
                setTextWithFont(mStatusPill, s.tpmsWarn ? (ar ? "تنبيه" : "ALERT") : (ar ? "سليمة" : "NORMAL"), true);
                mStatusPill.setTextColor(stCol);
                mStatusPill.setBackground(DarkPanel.rounded(getContext(), tintColor(stCol, 38), 99, 0));
            }
        } else if ("controls".equals(mType)) {
            String ram = s.ramSummary == null ? "" : s.ramSummary;
            if (mSecondary != null) {
                setTextWithFont(mSecondary, ram, true);
                mSecondary.setVisibility(ram.isEmpty() ? View.GONE : View.VISIBLE);
            }
        } else if ("clock_weather".equals(mType)) {
            Locale loc = ar ? new Locale("ar") : Locale.ENGLISH;
            Date now = new Date();
            setTextWithFont(mPrimary, new SimpleDateFormat("hh:mm", Locale.US).format(now), true);
            if (mClockAmPm != null) {
                String ampm = new SimpleDateFormat("a", Locale.US).format(now);
                setTextWithFont(mClockAmPm, ar ? ("AM".equals(ampm) ? "ص" : "م") : ampm, true);
            }
            setTextWithFont(mSecondary, new SimpleDateFormat("EEE, d MMM", loc).format(now), false);
            setTextWithFont(mMeta1, (s.weatherIcon == null ? "\u2600" : s.weatherIcon) + " " + s.weatherTemp, true);
            setTextWithFont(mMeta2, s.weatherHiLo + (s.weatherRain != null && !s.weatherRain.isEmpty() ? " \u2022 " + s.weatherRain : ""), false);
        } else if ("media".equals(mType)) {
            setTextWithFont(mSecondary, s.mediaSource == null ? "SHINE WAVE" : s.mediaSource, true);
            setTextWithFont(mPrimary, s.mediaTitle == null ? "Shine Wave" : s.mediaTitle, true);
            if (mPlayBtn != null) {
                mPlayBtn.setImageDrawable(new CockpitVectorIcon(getContext(),
                        s.mediaPlaying ? CockpitVectorIcon.PAUSE : CockpitVectorIcon.PLAY,
                        accentTextColor(), 2.1f));
            }
        }
    }
}
