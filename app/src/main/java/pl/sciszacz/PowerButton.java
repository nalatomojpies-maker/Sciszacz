package pl.sciszacz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Duży prostokątny, zaokrąglony przycisk START/STOP nasłuchu; świeci mocniej, gdy wykryto głos. */
public class PowerButton extends View {
    private boolean on, voice, paused;
    private float glow;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sub = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float d;
    private boolean pressed;

    public PowerButton(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        halo.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        text.setTextSize(24 * d);
        text.setLetterSpacing(0.3f);
        sub.setTextAlign(Paint.Align.CENTER);
        sub.setTextSize(9 * d);
        sub.setLetterSpacing(0.2f);
        icon.setStyle(Paint.Style.STROKE);
        icon.setStrokeWidth(2.5f * d);
        icon.setStrokeCap(Paint.Cap.SQUARE);
        setClickable(true);
        setContentDescription(c.getString(R.string.cd_power));
    }

    void set(boolean on, boolean voice, boolean paused) {
        this.on = on;
        this.voice = voice;
        this.paused = paused;
        float target = !on || paused ? 0f : (voice ? 1f : 0.3f);
        glow += (target - glow) * 0.35f;
        invalidate();
    }

    @Override
    public void setPressed(boolean p) {
        super.setPressed(p);
        pressed = p;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), Math.round(74 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float pad = 5 * d, rad = 18 * d;
        r.set(pad, pad, w - pad, h - pad);

        // poświata
        if (glow > 0.02f) {
            int a = Math.round(glow * (Theme.light ? 110 : 170));
            halo.setColor((a << 24) | (Theme.ACCENT & 0xFFFFFF));
            halo.setStrokeWidth(10 * d * glow + 2 * d);
            c.drawRoundRect(r, rad, rad, halo);
        }
        // tło
        int top = on ? Theme.DISC_ON : Theme.DISC_OFF;
        fill.setShader(new LinearGradient(0, r.top, 0, r.bottom, top, Theme.DISC_EDGE, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, fill);
        if (pressed) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Theme.light ? 0x18000000 : 0x26FFFFFF);
            c.drawRoundRect(r, rad, rad, p);
        }
        // obwódka
        ring.setStrokeWidth((voice ? 4 : 3) * d);
        ring.setColor(on ? (voice ? Theme.ACCENT_HOT : Theme.ACCENT) : Theme.CTRL_STROKE);
        c.drawRoundRect(r, rad, rad, ring);

        // ikona zasilania z lewej
        float cx = r.left + 38 * d, cy = r.centerY(), ir = 12 * d;
        icon.setColor(on ? Theme.ACCENT_HOT : Theme.TEXT_DIM);
        c.drawArc(cx - ir, cy - ir, cx + ir, cy + ir, -60, 300, false, icon);
        c.drawLine(cx, cy - ir - 3 * d, cx, cy - 2 * d, icon);

        // napisy
        Context x = getContext();
        float tx = r.centerX() + 18 * d;
        text.setColor(on ? Theme.TEXT : Theme.TEXT_DIM);
        c.drawText(x.getString(on ? R.string.power_stop : R.string.power_start), tx, cy + 3 * d, text);
        String s = x.getString(!on ? R.string.power_sub_off : paused ? R.string.power_sub_paused
                : voice ? R.string.power_sub_voice : R.string.power_sub_listen);
        sub.setColor(on && voice ? Theme.ACCENT_HOT : Theme.TEXT_DIM);
        c.drawText(s, tx, cy + 18 * d, sub);
    }
}
