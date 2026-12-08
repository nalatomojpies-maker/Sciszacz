package pl.sciszacz;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;

/** Pełnoekranowy monit: wykryto dźwięk. Pokazuje się także na ekranie blokady. */
public class AlarmActivity extends Activity {

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float d = getResources().getDisplayMetrics().density;
        Typeface cond = Typeface.create("sans-serif-condensed", Typeface.BOLD);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding((int) (28 * d), (int) (40 * d), (int) (28 * d), (int) (40 * d));
        root.setBackgroundColor(0xFF1A0204);

        TextView icon = new TextView(this);
        icon.setText("!");
        icon.setTextColor(0xFFFF3B3B);
        icon.setTypeface(cond);
        icon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 96);
        icon.setGravity(Gravity.CENTER);
        root.addView(icon);

        TextView title = new TextView(this);
        title.setText(getString(R.string.alarm_screen_title));
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(cond);
        title.setLetterSpacing(0.2f);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView time = new TextView(this);
        time.setText(DateFormat.getTimeInstance(DateFormat.MEDIUM).format(new Date()));
        time.setTextColor(0xFFFF8A80);
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        time.setGravity(Gravity.CENTER);
        time.setPadding(0, (int) (8 * d), 0, (int) (6 * d));
        root.addView(time);

        TextView text = new TextView(this);
        text.setText(getString(R.string.alarm_screen_text));
        text.setTextColor(0xFFDDDDDD);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        text.setGravity(Gravity.CENTER);
        root.addView(text);

        TextView ok = button(getString(R.string.alarm_screen_ok), 0xFFE53935, 0xFFFFFFFF, cond, d);
        ok.setOnClickListener(v -> dismiss(false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, (int) (72 * d));
        lp.topMargin = (int) (40 * d);
        root.addView(ok, lp);

        TextView stop = button(getString(R.string.alarm_screen_stop), 0xFF2A2A2A, 0xFFFFB4AB, cond, d);
        stop.setOnClickListener(v -> dismiss(true));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, (int) (54 * d));
        lp2.topMargin = (int) (14 * d);
        root.addView(stop, lp2);

        setContentView(root);
    }

    private TextView button(String s, int bg, int fg, Typeface tf, float d) {
        TextView b = new TextView(this);
        b.setText(s);
        b.setTextColor(fg);
        b.setTypeface(tf);
        b.setLetterSpacing(0.15f);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        b.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(12 * d);
        b.setBackground(g);
        return b;
    }

    private void dismiss(boolean stopListening) {
        ListenService.stopRing();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ListenService.ALARM_NOTIF_ID);
        if (stopListening && ListenService.running) {
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_STOP));
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        dismiss(false);
    }
}
