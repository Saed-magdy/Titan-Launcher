package com.dongfeng.shinecockpit;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Live Windows 11 Fluent card renderer for all 6 Titan Built-in Widgets:
 *   1. "fuel"          (2x2): Range, Fuel %, Liters, Progress bar, Inst/Avg L/100
 *   2. "trip"          (4x2): Trip A/B Distance, Time, Avg, Avg/Max Speed, Cost
 *   3. "health"        (4x2): Coolant temp, Gear, TPMS 4/4 status, Doors
 *   4. "controls"      (4x1): Trunk (0 km/h safe), Sunroof, TPMS, Clean RAM + Free/Total GB
 *   5. "clock_weather" (4x2): Large Clock + Date + Cached Weather Temp / Hi-Lo / Rain %
 *   6. "media"         (4x2): Mini Shine Wave Player (Source, Title, Prev/Play/Next)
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
    // Size-adaptive fit: content is designed at the type's default span size;
    // when the actual bounds are smaller/larger, all text (and card padding)
    // scales by mFitScale so the card shrinks gracefully instead of clipping.
    private int mDesignW = 0;
    private int mDesignH = 0;
    private float mFitScale = 1f;
    private float mBuiltFit = 1f;
    private boolean mFitRebuildPosted = false;

    private LinearLayout mCard;
    private TextView mTitle;
    private TextView mPrimary;
    private TextView mSecondary;
    private TextView mMeta1;
    private TextView mMeta2;
    private TextView mMeta3;
    private TextView mMeta4;
    private View mFuelBarFill;
    private FrameLayout mFuelBarTrack;
    private TextView mPlayBtn;
    private TextView mTripToggle;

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

    public String getBgMode() {
        return mBgMode;
    }

    public int getBgAlpha() {
        return mBgAlpha;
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

    /** Reference (design) pixel size at the type's default span, for fit scaling. */
    public void setDesignSize(int w, int h) {
        if (w <= 0 || h <= 0) return;
        mDesignW = w;
        mDesignH = h;
        if (getWidth() > 0 && getHeight() > 0) {
            mFitScale = computeFit(getWidth(), getHeight());
        }
    }

    private float computeFit(int w, int h) {
        if (mDesignW <= 0 || mDesignH <= 0 || w <= 0 || h <= 0) return 1f;
        float f = Math.min(w / (float) mDesignW, h / (float) mDesignH);
        return Math.max(0.5f, Math.min(1.6f, f));
    }

    private float scaledSp(float sp) {
        return Math.max(6f, sp * mContentScale * mFitScale);
    }

    private int scaledDp(Context ctx, float dpValue) {
        return CockpitLayout.dp(ctx, dpValue * mFitScale);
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

    private int cardBgColor() {
        if (isEffectiveTransparent()) return Color.TRANSPARENT;
        int base = isEffectiveDark() ? 0x242424 : 0xF7F7F7;
        return withAlphaPct(base, mBgAlpha);
    }

    private int subCardBgColor() {
        if (isEffectiveTransparent()) return Color.TRANSPARENT;
        int base = isEffectiveDark() ? 0x2B2B2B : 0xFFFFFF;
        int pct = mBgAlpha <= 35 ? Math.max(8, Math.round(mBgAlpha * 0.7f)) : mBgAlpha;
        return withAlphaPct(base, pct);
    }

    private int actionBtnBgColor() {
        if (isEffectiveTransparent()) return Color.argb(46, 255, 255, 255);
        return subCardBgColor();
    }

    private int trackBgColor() {
        if (isEffectiveTransparent()) return Color.argb(72, 255, 255, 255);
        int base = isEffectiveDark() ? 0x484848 : 0xD0D0D0;
        return withAlphaPct(base, Math.max(35, mBgAlpha));
    }

    private int primaryTextColor() {
        return (needsTextShadow() || isEffectiveDark()) ? Color.WHITE : 0xFF1A1A1A;
    }

    private int dimTextColor() {
        if (needsTextShadow()) return 0xFFE2E8F0;
        return isEffectiveDark() ? 0xFFB8C0CC : 0xFF525252;
    }

    private int accentColor() {
        return FluentTheme.accent(isEffectiveDark() || needsTextShadow());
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
        FluentTheme.applyDirection(this);
        int padH = scaledDp(ctx, 16);
        int padV = scaledDp(ctx, 14);

        mCard = new LinearLayout(ctx);
        mCard.setOrientation(LinearLayout.VERTICAL);
        FluentTheme.applyDirection(mCard);
        // Borderless Windows 11 Solid Mica card (respects per-widget Light/Dark/Transparent/Opacity)
        if (isEffectiveTransparent()) {
            mCard.setBackground(null);
        } else {
            mCard.setBackground(DarkPanel.rounded(ctx, cardBgColor(),
                    FluentTheme.RADIUS_DIALOG, 0));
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

    private LinearLayout makeSubCard(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        if (isEffectiveTransparent()) {
            box.setBackground(null);
        } else {
            box.setBackground(DarkPanel.rounded(ctx, subCardBgColor(),
                    FluentTheme.RADIUS_CARD, 0));
        }
        int pH = scaledDp(ctx, 8);
        int pV = scaledDp(ctx, 8);
        box.setPadding(pH, pV, pH, pV);
        return box;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (mDesignW > 0 && mDesignH > 0) {
            mFitScale = computeFit(w, h);
            if (Math.abs(mFitScale - mBuiltFit) >= 0.07f && !mFitRebuildPosted) {
                mFitRebuildPosted = true;
                postDelayed(new Runnable() {
                    @Override public void run() {
                        mFitRebuildPosted = false;
                        mBuiltFit = mFitScale;
                        rebuildThemeAndData(mLastSnap);
                    }
                }, 160L);
                return;
            }
        }
        if (mLastSnap != null) {
            post(new Runnable() {
                @Override public void run() { update(mLastSnap); }
            });
        }
    }

    private void buildFuelUi(Context ctx) {
        boolean ar = FluentTheme.isRtl();
        mCard.setGravity(Gravity.CENTER_VERTICAL);
        mTitle = makeText(ctx, 18f, dimTextColor(), true);
        setTextWithFont(mTitle, ar ? "\u26FD الوقود والمدى" : "\u26FD Fuel & Range", true);
        mCard.addView(mTitle);

        mPrimary = makeText(ctx, 46f, primaryTextColor(), true);
        setTextWithFont(mPrimary, "-- km", true);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = scaledDp(ctx, 4);
        mCard.addView(mPrimary, plp);

        mSecondary = makeText(ctx, 20f, okColor(), true);
        setTextWithFont(mSecondary, "--%  \u2022  -- L", true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = scaledDp(ctx, 2);
        mCard.addView(mSecondary, slp);

        mFuelBarTrack = new FrameLayout(ctx);
        mFuelBarTrack.setBackground(DarkPanel.rounded(ctx, trackBgColor(), 6, 0));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, scaledDp(ctx, 12));
        tlp.topMargin = scaledDp(ctx, 12);
        tlp.bottomMargin = scaledDp(ctx, 8);
        mCard.addView(mFuelBarTrack, tlp);

        mFuelBarFill = new View(ctx);
        mFuelBarFill.setBackground(DarkPanel.rounded(ctx, accentColor(), 6, 0));
        mFuelBarTrack.addView(mFuelBarFill, new FrameLayout.LayoutParams(
                scaledDp(ctx, 40), ViewGroup.LayoutParams.MATCH_PARENT));

        mMeta1 = makeText(ctx, 16f, dimTextColor(), false);
        setTextWithFont(mMeta1, "L/100: --", false);
        mCard.addView(mMeta1);
    }

    private void buildTripUi(Context ctx) {
        boolean ar = FluentTheme.isRtl();
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(hdr);

        mTitle = makeText(ctx, 20f, primaryTextColor(), true);
        setTextWithFont(mTitle, ar ? "كمبيوتر الرحلة" : "Trip Computer", true);
        hdr.addView(mTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mTripToggle = makeText(ctx, 16f, accentTextColor(), true);
        setTextWithFont(mTripToggle, mShowTripB ? "Trip B" : "Trip A", true);
        mTripToggle.setGravity(Gravity.CENTER);
        mTripToggle.setShadowLayer(0f, 0f, 0f, 0);
        mTripToggle.setBackground(DarkPanel.rounded(ctx, accentColor(),
                FluentTheme.RADIUS_PILL, 0));
        int hp = scaledDp(ctx, 16);
        int vp = scaledDp(ctx, 7);
        mTripToggle.setPadding(hp, vp, hp, vp);
        mTripToggle.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                mShowTripB = !mShowTripB;
                setTextWithFont(mTripToggle, mShowTripB ? "Trip B" : "Trip A", true);
                if (mLastSnap != null) update(mLastSnap);
            }
        });
        hdr.addView(mTripToggle);
        mCard.addView(hdr);

        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        FluentTheme.applyDirection(grid);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        glp.topMargin = scaledDp(ctx, 10);
        mCard.addView(grid, glp);

        mMeta1 = addMetricCell(ctx, grid, ar ? "المسافة" : "Dist");
        mMeta2 = addMetricCell(ctx, grid, ar ? "الوقت" : "Time");
        mMeta3 = addMetricCell(ctx, grid, ar ? "الاستهلاك" : "Avg");
        mMeta4 = addMetricCell(ctx, grid, ar ? "السرعة" : "Avg/Max");

        mCard.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mHost != null) mHost.onWidgetOpenTrip();
            }
        });
    }

    private TextView addMetricCell(Context ctx, LinearLayout row, String caption) {
        LinearLayout cell = makeSubCard(ctx);
        TextView cap = makeText(ctx, 15f, dimTextColor(), false);
        setTextWithFont(cap, caption, false);
        cap.setGravity(Gravity.CENTER);
        cell.addView(cap);
        TextView val = makeText(ctx, 26f, primaryTextColor(), true);
        setTextWithFont(val, "--", true);
        val.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = scaledDp(ctx, 4);
        cell.addView(val, vlp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        int gap = scaledDp(ctx, 4);
        lp.setMargins(gap, 0, gap, 0);
        row.addView(cell, lp);
        return val;
    }

    private void buildHealthUi(Context ctx) {
        boolean ar = FluentTheme.isRtl();
        mTitle = makeText(ctx, 20f, primaryTextColor(), true);
        setTextWithFont(mTitle, ar ? "صحة وحالة السيارة" : "Vehicle Health & TPMS", true);
        mCard.addView(mTitle);

        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        FluentTheme.applyDirection(grid);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        glp.topMargin = scaledDp(ctx, 10);
        mCard.addView(grid, glp);

        mMeta1 = addMetricCell(ctx, grid, ar ? "المحرك" : "Coolant");
        mMeta2 = addMetricCell(ctx, grid, ar ? "الفتيس" : "Gear");
        mMeta3 = addMetricCell(ctx, grid, "TPMS");
        // "Doors Closed" cell removed per user request; remaining cells keep the bigger content scale.
        mMeta4 = null;

        mCard.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mHost != null) mHost.onWidgetOpenTpms();
            }
        });
    }

    private void buildControlsUi(Context ctx) {
        boolean ar = FluentTheme.isRtl();
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(hdr);
        mTitle = makeText(ctx, 17f, dimTextColor(), true);
        setTextWithFont(mTitle, ar ? "تحكم سريع" : "Quick Controls", true);
        hdr.addView(mTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mSecondary = makeText(ctx, 16f, accentColor(), true);
        mSecondary.setText("");
        hdr.addView(mSecondary);
        mCard.addView(hdr);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        FluentTheme.applyDirection(row);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        rlp.topMargin = scaledDp(ctx, 8);
        mCard.addView(row, rlp);

        addActionBtn(ctx, row, ar ? "الشنطة" : "Trunk", new OnClickListener() {
            @Override public void onClick(View v) { if (mHost != null) mHost.onWidgetOpenTrunk(); }
        });
        addActionBtn(ctx, row, ar ? "السقف" : "Roof", new OnClickListener() {
            @Override public void onClick(View v) { if (mHost != null) mHost.onWidgetOpenSunroof(); }
        });
        addActionBtn(ctx, row, "TPMS", new OnClickListener() {
            @Override public void onClick(View v) { if (mHost != null) mHost.onWidgetOpenTpms(); }
        });
        addActionBtn(ctx, row, ar ? "تنظيف RAM" : "Clean RAM", new OnClickListener() {
            @Override public void onClick(View v) { if (mHost != null) mHost.onWidgetCleanRam(); }
        });
    }

    private void addActionBtn(Context ctx, LinearLayout row, String label, OnClickListener listener) {
        TextView btn = makeText(ctx, 19f, primaryTextColor(), true);
        setTextWithFont(btn, label, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(DarkPanel.rounded(ctx, actionBtnBgColor(),
                FluentTheme.RADIUS_CONTROL, 0));
        btn.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        int gap = scaledDp(ctx, 4);
        lp.setMargins(gap, 0, gap, 0);
        row.addView(btn, lp);
    }

    private void buildClockWeatherUi(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(row);
        mCard.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_VERTICAL);
        mPrimary = makeText(ctx, 50f, primaryTextColor(), true);
        setTextWithFont(mPrimary, "12:00", true);
        left.addView(mPrimary);
        mSecondary = makeText(ctx, 19f, dimTextColor(), false);
        mSecondary.setText("");
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = scaledDp(ctx, 4);
        left.addView(mSecondary, slp);
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f));

        LinearLayout right = makeSubCard(ctx);
        mMeta1 = makeText(ctx, 34f, primaryTextColor(), true);
        setTextWithFont(mMeta1, "\u2600 --\u00B0", true);
        right.addView(mMeta1);
        mMeta2 = makeText(ctx, 16f, dimTextColor(), false);
        mMeta2.setText("");
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = scaledDp(ctx, 4);
        right.addView(mMeta2, mlp);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        rlp.setMarginStart(scaledDp(ctx, 10));
        row.addView(right, rlp);

        mCard.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mHost != null) mHost.onWidgetOpenWeather();
            }
        });
    }

    private void buildMediaUi(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FluentTheme.applyDirection(row);
        mCard.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        mSecondary = makeText(ctx, 15f, accentColor(), true);
        setTextWithFont(mSecondary, "SHINE WAVE", true);
        info.addView(mSecondary);
        mPrimary = makeText(ctx, 24f, primaryTextColor(), true);
        setTextWithFont(mPrimary, "Shine Wave", true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = scaledDp(ctx, 4);
        info.addView(mPrimary, tlp);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        ilp.setMarginEnd(scaledDp(ctx, 10));
        row.addView(info, ilp);

        LinearLayout ctrls = new LinearLayout(ctx);
        ctrls.setOrientation(LinearLayout.HORIZONTAL);
        ctrls.setGravity(Gravity.CENTER_VERTICAL);
        ctrls.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        TextView prev = makeMediaBtn(ctx, "\u23EE", false, "prev");
        mPlayBtn = makeMediaBtn(ctx, "\u25B6", true, "play_pause");
        TextView next = makeMediaBtn(ctx, "\u23ED", false, "next");
        ctrls.addView(prev);
        ctrls.addView(mPlayBtn);
        ctrls.addView(next);
        row.addView(ctrls);
    }

    private TextView makeMediaBtn(Context ctx, String glyph, boolean primary, final String cmd) {
        TextView b = makeText(ctx, primary ? 26f : 22f,
                primary ? accentTextColor() : primaryTextColor(), true);
        b.setText(glyph);
        if (primary) b.setShadowLayer(0f, 0f, 0f, 0);
        b.setGravity(Gravity.CENTER);
        b.setBackground(DarkPanel.rounded(ctx,
                primary ? accentColor() : actionBtnBgColor(),
                FluentTheme.RADIUS_CONTROL, 0));
        int sz = scaledDp(ctx, primary ? 64 : 56);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        int gap = scaledDp(ctx, 4);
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
            if (mSecondary != null) {
                setTextWithFont(mSecondary, s.fuelPct + "%  \u2022  " + String.format(Locale.US, "%.1f L", s.fuelLiters), true);
                mSecondary.setTextColor(s.fuelPct <= 15 ? dangerColor()
                        : (s.fuelPct <= 25 ? warnColor() : okColor()));
            }
            setTextWithFont(mMeta1, String.format(Locale.US, "%.1f / %.1f L/100", s.instFuel, s.avgFuel), false);
            if (mFuelBarFill != null && mFuelBarTrack != null) {
                int trackW = mFuelBarTrack.getWidth();
                if (trackW > 0) {
                    int pct = Math.max(4, Math.min(100, s.fuelPct));
                    ViewGroup.LayoutParams lp = mFuelBarFill.getLayoutParams();
                    lp.width = Math.max(CockpitLayout.dp(getContext(), 8), (trackW * pct) / 100);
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
            if (mMeta4 != null) {
                setTextWithFont(mMeta4, s.anyDoorOpen ? (ar ? "مفتوح" : "Open") : (ar ? "مغلقة" : "Closed"), true);
                mMeta4.setTextColor(s.anyDoorOpen ? warnColor() : primaryTextColor());
            }
        } else if ("controls".equals(mType)) {
            setTextWithFont(mSecondary, s.ramSummary == null ? "" : s.ramSummary, true);
        } else if ("clock_weather".equals(mType)) {
            Locale loc = ar ? new Locale("ar") : Locale.ENGLISH;
            Date now = new Date();
            setTextWithFont(mPrimary, new SimpleDateFormat("hh:mm a", Locale.US).format(now), true);
            setTextWithFont(mSecondary, new SimpleDateFormat("EEE, d MMM", loc).format(now), false);
            setTextWithFont(mMeta1, (s.weatherIcon == null ? "\u2600" : s.weatherIcon) + " " + s.weatherTemp, true);
            setTextWithFont(mMeta2, s.weatherHiLo + (s.weatherRain != null && !s.weatherRain.isEmpty() ? " \u2022 " + s.weatherRain : ""), false);
        } else if ("media".equals(mType)) {
            setTextWithFont(mSecondary, s.mediaSource == null ? "SHINE WAVE" : s.mediaSource, true);
            setTextWithFont(mPrimary, s.mediaTitle == null ? "Shine Wave" : s.mediaTitle, true);
            if (mPlayBtn != null) mPlayBtn.setText(s.mediaPlaying ? "\u23F8" : "\u25B6");
        }
    }
}
