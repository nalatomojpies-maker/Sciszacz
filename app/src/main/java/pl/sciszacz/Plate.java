package pl.sciszacz;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Tło w stylu metalowej płytki: ścięte rogi (lewy górny i prawy dolny),
 * delikatny gradient i cienka obwódka. Wciśnięcie lekko je podświetla.
 */
final class Plate extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float cut, sw;
    private final int top, bottom, strokeColor, accentEdge;
    private boolean pressed;

    /**
     * @param top        kolor u góry
     * @param bottom     kolor u dołu
     * @param strokeColor obwódka
     * @param accentEdge kolor krótkiej kreski na ściętym rogu (0 = brak)
     */
    Plate(float density, int top, int bottom, int strokeColor, int accentEdge, float cutDp) {
        this.top = top;
        this.bottom = bottom;
        this.strokeColor = strokeColor;
        this.accentEdge = accentEdge;
        this.cut = cutDp * density;
        this.sw = Math.max(1f, density);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(sw);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(2.5f * density);
        edge.setStrokeCap(Paint.Cap.SQUARE);
    }

    @Override
    protected void onBoundsChange(Rect b) {
        float h = sw / 2f;
        float l = b.left + h, t = b.top + h, r = b.right - h, bo = b.bottom - h;
        path.reset();
        path.moveTo(l + cut, t);
        path.lineTo(r, t);
        path.lineTo(r, bo - cut);
        path.lineTo(r - cut, bo);
        path.lineTo(l, bo);
        path.lineTo(l, t + cut);
        path.close();
        fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas c) {
        c.drawPath(path, fill);
        stroke.setColor(pressed ? Theme.ACCENT : strokeColor);
        c.drawPath(path, stroke);
        if (accentEdge != 0) {
            Rect b = getBounds();
            edge.setColor(accentEdge);
            float h = sw;
            c.drawLine(b.left + h, b.top + cut, b.left + cut, b.top + h, edge);
            c.drawLine(b.right - h, b.bottom - cut, b.right - cut, b.bottom - h, edge);
        }
        if (pressed) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor((Theme.light ? 0x14000000 : 0x22FFFFFF));
            c.drawPath(path, p);
        }
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean p = false;
        for (int s : state) if (s == android.R.attr.state_pressed) p = true;
        if (p != pressed) {
            pressed = p;
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
