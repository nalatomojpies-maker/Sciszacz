package pl.sciszacz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Prostokątny, zaokrąglony przycisk START/STOP nasłuchu; rozmiar dopasowuje się do miejsca na ekranie. */
public class PowerButton extends View {
    private boolean on, voice, paused;
    /** Płynne animacje (pulsowanie poświaty) — wyłączane opcją „Proste animacje”. */
    static boolean pulse = true;
    private float glow;
    private int heightDp = 82;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sub = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint press = new Paint(Paint.ANTI_ALIAS_FLAG);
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
        text.setLetterSpacing(0.3f);
        sub.setTextAlign(Paint.Align.CENTER);
        sub.setLetterSpacing(0.2f);
        icon.setStyle(Paint.Style.STROKE);
        icon.setStrokeCap(Paint.Cap.SQUARE);
        setClickable(true);
        setContentDescription(c.getString(R.string.cd_power));
    }

    /** Wysokość przycisku w dp — tekst i ikona skalują się razem z nią. */
    void setHeightDp(int h) {
        if (h == heightDp) return;
        heightDp = h;
        requestLayout();
        invalidate();
    }

    void set(boolean on, boolean voice, boolean paused) {
        this.on = on;
        this.voice = voice;
        this.paused = paused;
        // nasłuch: delikatny „oddech” poświaty; wykryty dźwięk: pełny błysk
        float breathe = pulse ? 0.22f + 0.14f * (float) Math.sin(android.os.SystemClock.uptimeMillis() / 2400.0 * 2 * Math.PI) : 0.3f;
        float target = !on || paused ? 0f : (voice ? 1f : breathe);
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
        setMeasuredDimension(MeasureSpec.getSize(wSpec), Math.round(heightDp * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float k = heightDp / 82f;                 // skala przycisku
        float kt = 1f + (k - 1f) * 0.3f;          // napis i ikona rosną dużo wolniej niż przycisk
        float pad = 5 * d, rad = 18 * d * Math.min(1.6f, k);
        r.set(pad, pad, w - pad, h - pad);

        if (glow > 0.02f) {
            int a = Math.round(glow * (Theme.light ? 110 : 170));
            halo.setColor((a << 24) | (Theme.ACCENT & 0xFFFFFF));
            halo.setStrokeWidth(10 * d * glow + 2 * d);
            c.drawRoundRect(r, rad, rad, halo);
        }
        int top = on ? Theme.DISC_ON : Theme.DISC_OFF;
        fill.setShader(new LinearGradient(0, r.top, 0, r.bottom, top, Theme.DISC_EDGE, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, fill);
        if (pressed) {
            press.setColor(Theme.light ? 0x18000000 : 0x26FFFFFF);
            c.drawRoundRect(r, rad, rad, press);
        }
        ring.setStrokeWidth((voice ? 4 : 3) * d);
        ring.setColor(on ? (voice ? Theme.ACCENT_HOT : Theme.ACCENT) : Theme.CTRL_STROKE);
        c.drawRoundRect(r, rad, rad, ring);

        float cy = r.centerY(), ir = 13 * d * kt;
        float cx = r.left + 42 * d * kt;
        icon.setStrokeWidth(3f * d * kt);
        icon.setColor(on ? Theme.ACCENT_HOT : Theme.TEXT_DIM);
        c.drawArc(cx - ir, cy - ir, cx + ir, cy + ir, -60, 300, false, icon);
        c.drawLine(cx, cy - ir - 3 * d * kt, cx, cy - 2 * d * kt, icon);

        Context x = getContext();
        float tx = r.centerX() + 18 * d;
        text.setTextSize(26 * d * kt);
        sub.setTextSize(9 * d * kt);
        text.setColor(on ? Theme.TEXT : Theme.TEXT_DIM);
        c.drawText(x.getString(on ? R.string.power_stop : R.string.power_start), tx, cy + 4 * d * kt, text);
        String s = x.getString(!on ? R.string.power_sub_off : paused ? R.string.power_sub_paused
                : voice ? R.string.power_sub_voice : R.string.power_sub_listen);
        sub.setColor(on && voice ? Theme.ACCENT_HOT : Theme.TEXT_DIM);
        c.drawText(s, tx, cy + 20 * d * kt, sub);
    }
}
