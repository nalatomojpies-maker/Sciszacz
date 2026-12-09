package pl.sciszacz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Poziomy wskaźnik głośności: poziom, tło (szara kreska) i próg reakcji (czerwona). */
public class LevelMeter extends View {
    static final float MIN = -90f, MAX = -10f;

    private float level = MIN, floor = MIN, trigger = MIN;
    private boolean voice, active;
    /** Uproszczona podziałka (ŁATWY): bez liczb dB, tylko opisy na końcach. */
    private String lowText, midText, highText;

    void setSimpleScale(String low, String mid, String high) {
        lowText = low; midText = mid; highText = high;
        invalidate();
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint floorP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trigP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float d;

    public LevelMeter(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        track.setColor(Theme.METER_TRACK);
        floorP.setColor(Theme.TEXT_DIM);
        floorP.setStrokeWidth(2 * d);
        trigP.setColor(Theme.ACCENT);
        trigP.setStrokeWidth(3 * d);
        tick.setColor(Theme.TICK);
        tick.setStrokeWidth(1 * d);
        label.setColor(Theme.TEXT_FAINT);
        label.setTextSize(9 * d);
        label.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL));
    }

    /** Wartość dB w miejscu stuknięcia (do ustawiania progu z monitora). */
    float dbAt(float px) {
        float f = Math.max(0f, Math.min(1f, px / Math.max(1, getWidth())));
        return MIN + f * (MAX - MIN);
    }

    void set(boolean active, float level, float floor, float trigger, boolean voice) {
        this.active = active;
        this.level = this.level + (level - this.level) * 0.6f;
        this.floor = floor;
        this.trigger = trigger;
        this.voice = voice;
        invalidate();
    }

    private float x(float db, float w) {
        float f = (db - MIN) / (MAX - MIN);
        return Math.max(0f, Math.min(1f, f)) * w;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), Math.round(36 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float barTop = 5 * d, barH = 14 * d, rad = 7 * d;
        r.set(0, barTop, w, barTop + barH);
        c.drawRoundRect(r, rad, rad, track);

        for (int db = -80; db <= -20; db += 10) {
            float xx = x(db, w);
            c.drawLine(xx, barTop + barH + 2 * d, xx, barTop + barH + 5 * d, tick);
            if (lowText == null) c.drawText(String.valueOf(db), xx - 7 * d, barTop + barH + 14 * d, label);
        }
        if (lowText != null) {
            float ty = barTop + barH + 14 * d;
            c.drawText(lowText, 0, ty, label);
            if (midText != null) c.drawText(midText, (w - label.measureText(midText)) / 2f, ty, label);
            c.drawText(highText, w - label.measureText(highText), ty, label);
        }
        if (!active) {
            // nasłuch wyłączony: pokaż, gdzie leży próg (po wybraniu poziomu czułości)
            if (trigger > MIN + 1) {
                float tx = x(trigger, w);
                c.drawLine(tx, barTop - 4 * d, tx, barTop + barH + 4 * d, trigP);
            }
            return;
        }

        float lx = x(level, w);
        if (lx > 1) {
            int end = voice ? Theme.ACCENT_HOT : Theme.ACCENT;
            fill.setShader(new LinearGradient(0, 0, w, 0,
                    new int[]{Theme.METER_FILL_START, Theme.METER_FILL_MID, end},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            r.set(0, barTop, lx, barTop + barH);
            c.drawRoundRect(r, rad, rad, fill);
        }
        float fx = x(floor, w);
        c.drawLine(fx, barTop - 3 * d, fx, barTop + barH + 3 * d, floorP);
        float tx = x(trigger, w);
        c.drawLine(tx, barTop - 4 * d, tx, barTop + barH + 4 * d, trigP);
    }
}
