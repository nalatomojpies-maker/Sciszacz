package pl.sciszacz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Okrągły przycisk START/STOP, świeci mocniej, gdy wykryto głos. */
public class PowerButton extends View {
    private boolean on, voice, paused;
    private float glow;

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sub = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public PowerButton(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3 * d);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        text.setTextSize(19 * d);
        text.setLetterSpacing(0.2f);
        sub.setTextAlign(Paint.Align.CENTER);
        sub.setTextSize(9.5f * d);
        sub.setLetterSpacing(0.15f);
        setClickable(true);
        setContentDescription(c.getString(R.string.cd_power));
    }

    void set(boolean on, boolean voice, boolean paused) {
        this.on = on;
        this.voice = voice;
        this.paused = paused;
        float target = !on || paused ? 0f : (voice ? 1f : 0.35f);
        glow += (target - glow) * 0.35f;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), Math.round(132 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float rad = 50 * d;

        if (glow > 0.01f) {
            int a = Math.round(glow * (Theme.light ? 90 : 150));
            halo.setShader(new RadialGradient(cx, cy, rad * 1.28f,
                    new int[]{(a << 24) | (Theme.ACCENT & 0xFFFFFF), 0x00000000},
                    null, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, rad * 1.28f, halo);
        }
        disc.setShader(new RadialGradient(cx, cy - rad * 0.4f, rad * 1.4f,
                new int[]{on ? Theme.DISC_ON : Theme.DISC_OFF, Theme.DISC_EDGE},
                null, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rad, disc);

        ring.setColor(on ? (voice ? Theme.ACCENT_HOT : Theme.ACCENT) : Theme.CTRL_STROKE);
        c.drawCircle(cx, cy, rad, ring);

        text.setColor(on ? Theme.TEXT : Theme.TEXT_DIM);
        Context x = getContext();
        c.drawText(x.getString(on ? R.string.power_stop : R.string.power_start), cx, cy + 4 * d, text);
        String s = x.getString(!on ? R.string.power_sub_off : paused ? R.string.power_sub_paused
                : voice ? R.string.power_sub_voice : R.string.power_sub_listen);
        sub.setColor(on && voice ? Theme.ACCENT_HOT : Theme.TEXT_DIM);
        c.drawText(s, cx, cy + 20 * d, sub);
    }
}
