package com.dongfeng.shinecockpit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Crisp, automotive-grade Canvas vector icons for native Titan dialogs.
 * Replaces mismatched Unicode symbols and emoji with uniform-stroke geometry.
 */
public final class CockpitVectorIcon extends Drawable {

    public static final String ADD_TITAN   = "add_titan";
    public static final String ADD_WIDGET  = "add_widget";
    public static final String ADD_APP     = "add_app";
    public static final String ADD_FOLDER  = "add_folder";

    public static final String W_FUEL      = "w_fuel";
    public static final String W_TRIP      = "w_trip";
    public static final String W_HEALTH    = "w_health";
    public static final String W_CONTROLS  = "w_controls";
    public static final String W_CLOCK     = "w_clock";
    public static final String W_MEDIA     = "w_media";

    public static final String CLOSE       = "close";
    public static final String BACK        = "back";
    public static final String CHEVRON     = "chevron";
    public static final String SEARCH      = "search";
    public static final String CHECK       = "check";

    public static final String PLAY        = "play";
    public static final String PAUSE       = "pause";
    public static final String PREV        = "prev";
    public static final String NEXT        = "next";

    public static final String TRUNK       = "trunk";
    public static final String SUNROOF     = "sunroof";
    public static final String TPMS        = "tpms";
    public static final String RAM         = "ram";
    public static final String COOLANT     = "coolant";
    public static final String GEAR        = "gear";

    public static final String PLUS        = "plus";
    public static final String HOME        = "home";
    public static final String TRASH       = "trash";

    private final String type;
    private final Paint stroke;
    private final Paint fill;
    private final boolean rtl;

    public CockpitVectorIcon(Context ctx, String type, int color, float strokeDp) {
        this.type = type;
        this.rtl = FluentTheme.isRtl();
        float sw = Math.max(1.5f, CockpitLayout.dp(ctx, Math.round(strokeDp * 10f)) / 10f);

        stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setColor(color);
        stroke.setStrokeWidth(sw);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);

        fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
    }

    public static CockpitVectorIcon create(Context ctx, String type, int color) {
        return new CockpitVectorIcon(ctx, type, color, 2.0f);
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        float w = b.width();
        float h = b.height();
        float s = Math.min(w, h);
        float ox = b.left + (w - s) * 0.5f;
        float oy = b.top + (h - s) * 0.5f;

        c.save();
        c.translate(ox, oy);
        float u = s / 24f;

        if (CLOSE.equals(type)) {
            c.drawLine(6.5f * u, 6.5f * u, 17.5f * u, 17.5f * u, stroke);
            c.drawLine(17.5f * u, 6.5f * u, 6.5f * u, 17.5f * u, stroke);
        } else if (BACK.equals(type)) {
            if (rtl) {
                c.drawLine(5f * u, 12f * u, 19f * u, 12f * u, stroke);
                Path p = new Path();
                p.moveTo(13f * u, 6.5f * u);
                p.lineTo(19f * u, 12f * u);
                p.lineTo(13f * u, 17.5f * u);
                c.drawPath(p, stroke);
            } else {
                c.drawLine(19f * u, 12f * u, 5f * u, 12f * u, stroke);
                Path p = new Path();
                p.moveTo(11f * u, 6.5f * u);
                p.lineTo(5f * u, 12f * u);
                p.lineTo(11f * u, 17.5f * u);
                c.drawPath(p, stroke);
            }
        } else if (CHEVRON.equals(type)) {
            Path p = new Path();
            if (rtl) {
                p.moveTo(14.5f * u, 6.5f * u);
                p.lineTo(9f * u, 12f * u);
                p.lineTo(14.5f * u, 17.5f * u);
            } else {
                p.moveTo(9.5f * u, 6.5f * u);
                p.lineTo(15f * u, 12f * u);
                p.lineTo(9.5f * u, 17.5f * u);
            }
            c.drawPath(p, stroke);
        } else if (SEARCH.equals(type)) {
            c.drawCircle(10.8f * u, 10.8f * u, 6.2f * u, stroke);
            c.drawLine(15.5f * u, 15.5f * u, 20f * u, 20f * u, stroke);
        } else if (CHECK.equals(type)) {
            Path p = new Path();
            p.moveTo(5.5f * u, 12.5f * u);
            p.lineTo(10f * u, 17f * u);
            p.lineTo(18.5f * u, 7.5f * u);
            c.drawPath(p, stroke);
        } else if (ADD_TITAN.equals(type)) {
            // Precision cockpit gauge + spark
            RectF arc = new RectF(3.5f * u, 4.5f * u, 20.5f * u, 21.5f * u);
            c.drawArc(arc, 150f, 240f, false, stroke);
            c.drawLine(12f * u, 13f * u, 16.5f * u, 9f * u, stroke);
            c.drawCircle(12f * u, 13f * u, 1.6f * u, fill);
        } else if (ADD_WIDGET.equals(type)) {
            // Bento widget grid (2x1 top + 2 bottom tiles)
            c.drawRoundRect(new RectF(3.5f * u, 3.5f * u, 20.5f * u, 10.5f * u), 2.2f * u, 2.2f * u, stroke);
            c.drawRoundRect(new RectF(3.5f * u, 13.5f * u, 10.8f * u, 20.5f * u), 2.2f * u, 2.2f * u, stroke);
            c.drawRoundRect(new RectF(13.2f * u, 13.5f * u, 20.5f * u, 20.5f * u), 2.2f * u, 2.2f * u, stroke);
        } else if (ADD_APP.equals(type)) {
            // 4-tile app launcher grid
            c.drawRoundRect(new RectF(4f * u, 4f * u, 10.5f * u, 10.5f * u), 2.2f * u, 2.2f * u, stroke);
            c.drawRoundRect(new RectF(13.5f * u, 4f * u, 20f * u, 10.5f * u), 2.2f * u, 2.2f * u, stroke);
            c.drawRoundRect(new RectF(4f * u, 13.5f * u, 10.5f * u, 20f * u), 2.2f * u, 2.2f * u, stroke);
            c.drawRoundRect(new RectF(13.5f * u, 13.5f * u, 20f * u, 20f * u), 2.2f * u, 2.2f * u, stroke);
        } else if (ADD_FOLDER.equals(type)) {
            Path p = new Path();
            p.moveTo(3.5f * u, 7f * u);
            p.lineTo(3.5f * u, 18.5f * u);
            p.quadTo(3.5f * u, 20f * u, 5f * u, 20f * u);
            p.lineTo(19f * u, 20f * u);
            p.quadTo(20.5f * u, 20f * u, 20.5f * u, 18.5f * u);
            p.lineTo(20.5f * u, 9.5f * u);
            p.quadTo(20.5f * u, 8f * u, 19f * u, 8f * u);
            p.lineTo(11.5f * u, 8f * u);
            p.lineTo(9.5f * u, 5.5f * u);
            p.lineTo(5f * u, 5.5f * u);
            p.quadTo(3.5f * u, 5.5f * u, 3.5f * u, 7f * u);
            p.close();
            c.drawPath(p, stroke);
        } else if (W_FUEL.equals(type)) {
            c.drawRoundRect(new RectF(4.5f * u, 3.5f * u, 14f * u, 20.5f * u), 1.8f * u, 1.8f * u, stroke);
            c.drawLine(4.5f * u, 10f * u, 14f * u, 10f * u, stroke);
            c.drawLine(3.2f * u, 20.5f * u, 15.3f * u, 20.5f * u, stroke);
            Path hose = new Path();
            hose.moveTo(14f * u, 12.5f * u);
            hose.lineTo(16.5f * u, 12.5f * u);
            hose.lineTo(16.5f * u, 17.5f * u);
            hose.quadTo(16.5f * u, 19.5f * u, 18.5f * u, 19.5f * u);
            hose.quadTo(20.5f * u, 19.5f * u, 20.5f * u, 17.5f * u);
            hose.lineTo(20.5f * u, 9.5f * u);
            hose.lineTo(18f * u, 7f * u);
            c.drawPath(hose, stroke);
        } else if (W_TRIP.equals(type)) {
            // Highway / route lines
            c.drawLine(5f * u, 19.5f * u, 9f * u, 4.5f * u, stroke);
            c.drawLine(19f * u, 19.5f * u, 15f * u, 4.5f * u, stroke);
            c.drawLine(12f * u, 6.5f * u, 12f * u, 9.5f * u, stroke);
            c.drawLine(12f * u, 12.5f * u, 12f * u, 15.5f * u, stroke);
            c.drawLine(12f * u, 18f * u, 12f * u, 19.5f * u, stroke);
        } else if (W_HEALTH.equals(type)) {
            // Shield + pulse
            Path sh = new Path();
            sh.moveTo(12f * u, 3f * u);
            sh.lineTo(19.5f * u, 6.2f * u);
            sh.lineTo(19.5f * u, 12.2f * u);
            sh.quadTo(19.5f * u, 17.8f * u, 12f * u, 21f * u);
            sh.quadTo(4.5f * u, 17.8f * u, 4.5f * u, 12.2f * u);
            sh.lineTo(4.5f * u, 6.2f * u);
            sh.close();
            c.drawPath(sh, stroke);
            Path pulse = new Path();
            pulse.moveTo(7.5f * u, 12.5f * u);
            pulse.lineTo(10f * u, 12.5f * u);
            pulse.lineTo(11.3f * u, 9.5f * u);
            pulse.lineTo(13.2f * u, 15f * u);
            pulse.lineTo(14.5f * u, 12.5f * u);
            pulse.lineTo(16.5f * u, 12.5f * u);
            c.drawPath(pulse, stroke);
        } else if (W_CONTROLS.equals(type)) {
            // Sliders / toggles
            c.drawLine(4f * u, 7.5f * u, 20f * u, 7.5f * u, stroke);
            c.drawCircle(9.5f * u, 7.5f * u, 2.2f * u, fill);
            c.drawLine(4f * u, 16.5f * u, 20f * u, 16.5f * u, stroke);
            c.drawCircle(15f * u, 16.5f * u, 2.2f * u, fill);
        } else if (W_CLOCK.equals(type)) {
            c.drawCircle(12f * u, 12f * u, 8.2f * u, stroke);
            c.drawLine(12f * u, 7.5f * u, 12f * u, 12f * u, stroke);
            c.drawLine(12f * u, 12f * u, 15.5f * u, 14f * u, stroke);
        } else if (W_MEDIA.equals(type)) {
            Path p = new Path();
            p.moveTo(9f * u, 17f * u);
            p.lineTo(9f * u, 6.2f * u);
            p.lineTo(19f * u, 4.5f * u);
            p.lineTo(19f * u, 15.2f * u);
            c.drawPath(p, stroke);
            c.drawCircle(7f * u, 17.5f * u, 2.3f * u, stroke);
            c.drawCircle(17f * u, 15.8f * u, 2.3f * u, stroke);
        } else if (PLAY.equals(type)) {
            Path p = new Path();
            p.moveTo(8f * u, 5.5f * u);
            p.lineTo(19f * u, 12f * u);
            p.lineTo(8f * u, 18.5f * u);
            p.close();
            c.drawPath(p, fill);
        } else if (PAUSE.equals(type)) {
            c.drawRoundRect(new RectF(6.5f * u, 5.5f * u, 10.3f * u, 18.5f * u), 1.2f * u, 1.2f * u, fill);
            c.drawRoundRect(new RectF(13.7f * u, 5.5f * u, 17.5f * u, 18.5f * u), 1.2f * u, 1.2f * u, fill);
        } else if (PREV.equals(type)) {
            c.drawRoundRect(new RectF(5.5f * u, 6f * u, 7.8f * u, 18f * u), 1f * u, 1f * u, fill);
            Path p = new Path();
            p.moveTo(18f * u, 6f * u);
            p.lineTo(9.2f * u, 12f * u);
            p.lineTo(18f * u, 18f * u);
            p.close();
            c.drawPath(p, fill);
        } else if (NEXT.equals(type)) {
            Path p = new Path();
            p.moveTo(6f * u, 6f * u);
            p.lineTo(14.8f * u, 12f * u);
            p.lineTo(6f * u, 18f * u);
            p.close();
            c.drawPath(p, fill);
            c.drawRoundRect(new RectF(16.2f * u, 6f * u, 18.5f * u, 18f * u), 1f * u, 1f * u, fill);
        } else if (TRUNK.equals(type)) {
            Path car = new Path();
            car.moveTo(3.5f * u, 15.5f * u);
            car.lineTo(3.5f * u, 11.5f * u);
            car.lineTo(7.5f * u, 8.5f * u);
            car.lineTo(13.5f * u, 8.5f * u);
            car.lineTo(16.5f * u, 12f * u);
            car.lineTo(20f * u, 12.5f * u);
            car.lineTo(20f * u, 16.5f * u);
            car.lineTo(17.5f * u, 16.5f * u);
            c.drawPath(car, stroke);
            c.drawLine(3.5f * u, 16.5f * u, 12.5f * u, 16.5f * u, stroke);
            c.drawCircle(15f * u, 16.5f * u, 2.3f * u, stroke);
            // Open trunk lid angled up
            c.drawLine(15.5f * u, 11f * u, 19.5f * u, 6.2f * u, stroke);
        } else if (SUNROOF.equals(type)) {
            c.drawLine(3.5f * u, 16.5f * u, 20.5f * u, 16.5f * u, stroke);
            Path roof = new Path();
            roof.moveTo(3.5f * u, 16.5f * u);
            roof.lineTo(7.5f * u, 10.5f * u);
            roof.lineTo(17.5f * u, 10.5f * u);
            roof.lineTo(20.5f * u, 14f * u);
            roof.lineTo(20.5f * u, 16.5f * u);
            c.drawPath(roof, stroke);
            // Tilted sunroof panel
            c.drawLine(10f * u, 9.5f * u, 16.5f * u, 6f * u, stroke);
        } else if (TPMS.equals(type)) {
            Path tire = new Path();
            tire.moveTo(6.2f * u, 5.2f * u);
            tire.quadTo(3.2f * u, 8.5f * u, 3.5f * u, 13.5f * u);
            tire.quadTo(4.0f * u, 17.5f * u, 7f * u, 19.5f * u);
            tire.lineTo(17f * u, 19.5f * u);
            tire.quadTo(20.0f * u, 17.5f * u, 20.5f * u, 13.5f * u);
            tire.quadTo(20.8f * u, 8.5f * u, 17.8f * u, 5.2f * u);
            c.drawPath(tire, stroke);
            c.drawLine(12f * u, 8.2f * u, 12f * u, 13.4f * u, stroke);
            c.drawCircle(12f * u, 16.4f * u, 1.15f * u, fill);
        } else if (RAM.equals(type)) {
            c.drawRoundRect(new RectF(6.5f * u, 6.5f * u, 17.5f * u, 17.5f * u), 2f * u, 2f * u, stroke);
            c.drawRect(new RectF(9.8f * u, 9.8f * u, 14.2f * u, 14.2f * u), stroke);
            c.drawLine(9.5f * u, 3.5f * u, 9.5f * u, 6.5f * u, stroke);
            c.drawLine(14.5f * u, 3.5f * u, 14.5f * u, 6.5f * u, stroke);
            c.drawLine(9.5f * u, 17.5f * u, 9.5f * u, 20.5f * u, stroke);
            c.drawLine(14.5f * u, 17.5f * u, 14.5f * u, 20.5f * u, stroke);
            c.drawLine(3.5f * u, 9.5f * u, 6.5f * u, 9.5f * u, stroke);
            c.drawLine(3.5f * u, 14.5f * u, 6.5f * u, 14.5f * u, stroke);
            c.drawLine(17.5f * u, 9.5f * u, 20.5f * u, 9.5f * u, stroke);
            c.drawLine(17.5f * u, 14.5f * u, 20.5f * u, 14.5f * u, stroke);
        } else if (COOLANT.equals(type)) {
            c.drawRoundRect(new RectF(10f * u, 3.5f * u, 14f * u, 14.5f * u), 2f * u, 2f * u, stroke);
            c.drawCircle(12f * u, 17f * u, 3.3f * u, stroke);
            c.drawCircle(12f * u, 17f * u, 1.3f * u, fill);
        } else if (GEAR.equals(type)) {
            // H-pattern shifter icon
            c.drawLine(7f * u, 5.5f * u, 7f * u, 18.5f * u, stroke);
            c.drawLine(12f * u, 5.5f * u, 12f * u, 18.5f * u, stroke);
            c.drawLine(17f * u, 5.5f * u, 17f * u, 13.5f * u, stroke);
            c.drawLine(7f * u, 12f * u, 17f * u, 12f * u, stroke);
        } else if (PLUS.equals(type)) {
            c.drawLine(12f * u, 5.5f * u, 12f * u, 18.5f * u, stroke);
            c.drawLine(5.5f * u, 12f * u, 18.5f * u, 12f * u, stroke);
        } else if (HOME.equals(type)) {
            Path roof = new Path();
            roof.moveTo(3.5f * u, 11.2f * u);
            roof.lineTo(12f * u, 4.2f * u);
            roof.lineTo(20.5f * u, 11.2f * u);
            c.drawPath(roof, stroke);
            Path body = new Path();
            body.moveTo(6f * u, 10.5f * u);
            body.lineTo(6f * u, 19.5f * u);
            body.lineTo(18f * u, 19.5f * u);
            body.lineTo(18f * u, 10.5f * u);
            c.drawPath(body, stroke);
            c.drawLine(10f * u, 19.5f * u, 10f * u, 14.5f * u, stroke);
            c.drawLine(10f * u, 14.5f * u, 14f * u, 14.5f * u, stroke);
            c.drawLine(14f * u, 14.5f * u, 14f * u, 19.5f * u, stroke);
        } else if (TRASH.equals(type)) {
            c.drawLine(4.5f * u, 7f * u, 19.5f * u, 7f * u, stroke);
            c.drawLine(9f * u, 7f * u, 9.8f * u, 4.5f * u, stroke);
            c.drawLine(9.8f * u, 4.5f * u, 14.2f * u, 4.5f * u, stroke);
            c.drawLine(14.2f * u, 4.5f * u, 15f * u, 7f * u, stroke);
            Path bin = new Path();
            bin.moveTo(6.5f * u, 7f * u);
            bin.lineTo(7.5f * u, 19.5f * u);
            bin.lineTo(16.5f * u, 19.5f * u);
            bin.lineTo(17.5f * u, 7f * u);
            c.drawPath(bin, stroke);
            c.drawLine(10.2f * u, 10.8f * u, 10.2f * u, 16.2f * u, stroke);
            c.drawLine(13.8f * u, 10.8f * u, 13.8f * u, 16.2f * u, stroke);
        }

        c.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        stroke.setAlpha(alpha);
        fill.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        stroke.setColorFilter(colorFilter);
        fill.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
