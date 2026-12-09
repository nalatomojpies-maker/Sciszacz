package pl.sciszacz;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Drugi widżet: włącz / wyłącz nasłuch OTOCZENIA jednym stuknięciem. */
public class AmbientWidget extends AppWidgetProvider {
    static final String ACTION_TOGGLE_AMB = "pl.sciszacz.WIDGET_TOGGLE_AMBIENT";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        update(c);
    }

    static void update(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, AmbientWidget.class));
            if (ids == null || ids.length == 0) return;
            boolean on = ListenService.running && Prefs.get(c).getInt(Prefs.APP_MODE, 0) == 1;
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
            v.setTextViewText(R.id.w_profile, Lang.s(c, R.string.app_mode_ambient));
            v.setTextViewText(R.id.w_button, Lang.s(c, on ? R.string.power_stop : R.string.power_start));
            v.setInt(R.id.w_button, "setBackgroundResource", on ? R.drawable.widget_btn_on : R.drawable.widget_btn_off);
            v.setTextViewText(R.id.w_state, Lang.s(c, on ? R.string.status_ambient : R.string.power_sub_off));
            Intent i = new Intent(c, MainActivity.class).setAction(ACTION_TOGGLE_AMB)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            v.setOnClickPendingIntent(R.id.w_button, PendingIntent.getActivity(c, 11, i,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 12, open,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            m.updateAppWidget(ids, v);
        } catch (Exception ignored) { }
    }
}
