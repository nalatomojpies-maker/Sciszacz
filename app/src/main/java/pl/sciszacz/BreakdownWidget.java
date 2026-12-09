package pl.sciszacz;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Widżet: nazwa profilu + przycisk START/STOP. Aktualizowany tylko przy zmianie stanu. */
public class BreakdownWidget extends AppWidgetProvider {
    static final String ACTION_TOGGLE = "pl.sciszacz.WIDGET_TOGGLE";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        update(c);
    }

    static void update(Context c) {
        AmbientWidget.update(c);      // drugi widżet (OTOCZENIE) odświeżany razem z tym
        ListenTile.update(c);         // kafelek w szybkich ustawieniach
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, BreakdownWidget.class));
            if (ids == null || ids.length == 0) return;
            boolean on = ListenService.running;
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
            v.setTextViewText(R.id.w_profile, Prefs.activeName(c));
            v.setTextViewText(R.id.w_button, Lang.s(c, on ? R.string.power_stop : R.string.power_start));
            v.setInt(R.id.w_button, "setBackgroundResource", on ? R.drawable.widget_btn_on : R.drawable.widget_btn_off);
            v.setTextViewText(R.id.w_state, Lang.s(c, on ? R.string.power_sub_listen : R.string.power_sub_off));
            Intent i = new Intent(c, MainActivity.class).setAction(ACTION_TOGGLE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, 9, i,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            v.setOnClickPendingIntent(R.id.w_button, pi);
            Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 10, open,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            m.updateAppWidget(ids, v);
        } catch (Exception ignored) { }
    }
}
