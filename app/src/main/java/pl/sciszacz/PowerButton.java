package pl.sciszacz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Okrągły przycisk włącz/wyłącz, świeci mocniej, gdy wykryto głos. */
public class PowerButton extends View {
    private boolean on, voice;
    private float glow; // 0..1, animowane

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
        text.setTextSize(20 * d);
        text.setLetterSpacing(0.2f);
        sub.setTextAlign(Paint.Align.CENTER);
        sub.setTextSize(10 * d);
        sub.setLetterSpacing(0.15f);
        sub.setColor(0xFF8A8F98);
        setClickable(true);
    }

    void set(boolean on, boolean voice) {
        this.on = on;
        this.voice = voice;
        float target = !on ? 0f : (voice ? 1f : 0.35f);
        glow += (target - glow) * 0.35f;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int s = Math.round(150 * d);
        setMeasuredDimension(MeasureSpec.getSize(wSpec), s);
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float rad = 58 * d;

        if (glow > 0.01f) {
            int a = Math.round(glow * 150);
            halo.setShader(new RadialGradient(cx, cy, rad * 1.25f,
                    new int[]{(a << 24) | (Theme.ACCENT & 0xFFFFFF), 0x00000000},
                    null, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, rad * 1.25f, halo);
        }

        disc.setShader(new RadialGradient(cx, cy - rad * 0.4f, rad * 1.4f,
                new int[]{on ? 0xFF3A1214 : 0xFF24242A, 0xFF0F0F12},
                null, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rad, disc);

        ring.setColor(on ? (voice ? Theme.ACCENT_HOT : Theme.ACCENT) : 0xFF3A3A42);
        c.drawCircle(cx, cy, rad, ring);

        text.setColor(on ? 0xFFFFFFFF : 0xFFB0B4BC);
        c.drawText(on ? "STOP" : "START", cx, cy + 4 * d, text);
        sub.setColor(on ? (voice ? Theme.ACCENT_HOT : 0xFF8A8F98) : 0xFF6E737C);
        c.drawText(on ? (voice ? "GŁOS!" : "NASŁUCH") : "WYŁĄCZONY", cx, cy + 22 * d, sub);
    }
}
