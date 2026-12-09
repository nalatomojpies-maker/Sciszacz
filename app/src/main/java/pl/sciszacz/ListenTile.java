package pl.sciszacz;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Kafelek w szybkich ustawieniach: włącz / wyłącz nasłuch bez otwierania aplikacji. */
public class ListenTile extends TileService {

    @Override
    public void onStartListening() {
        refresh();
    }

    @Override
    public void onClick() {
        if (ListenService.running) {
            // działający nasłuch można zatrzymać bez otwierania aplikacji
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_STOP));
            Tile t = getQsTile();
            if (t != null) { t.setState(Tile.STATE_INACTIVE); t.updateTile(); }
            return;
        }
        // start mikrofonu wymaga aplikacji na wierzchu (Android 14) — otwórz ją na moment
        Intent i = new Intent(this, MainActivity.class).setAction(BreakdownWidget.ACTION_TOGGLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 13, i,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }

    private void refresh() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = ListenService.running;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Breakdown");
        if (Build.VERSION.SDK_INT >= 29) {
            t.setSubtitle(Lang.s(this, on ? R.string.power_sub_listen : R.string.power_sub_off));
        }
        t.updateTile();
    }

    /** Poproś system o odświeżenie kafelka (po starcie / zatrzymaniu nasłuchu). */
    static void update(Context c) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, ListenTile.class));
        } catch (Exception ignored) { }
    }
}
