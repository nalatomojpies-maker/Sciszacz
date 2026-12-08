package pl.sciszacz;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;

/**
 * Przypomnienie po podłączeniu słuchawek (USB-C / Bluetooth). Działa bez aplikacji w tle —
 * system budzi ją tylko na to zdarzenie. Mikrofonu nie da się włączyć w tle, więc pokazujemy
 * powiadomienie z przyciskiem „Włącz nasłuch”.
 */
public class PlugReceiver extends BroadcastReceiver {
    static final String CHANNEL = "remind";
    static final int NOTIF_ID = 3;
    static final String EXTRA_AUTOSTART = "autostart";

    @Override
    public void onReceive(Context c, Intent intent) {
        if (!Prefs.get(c).getBoolean(Prefs.PLUG_REMIND, true) || ListenService.running) return;
        if (!isAudio(intent)) return;

        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                    Lang.s(c, R.string.notif_plug_channel), NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent start = new Intent(c, MainActivity.class).putExtra(EXTRA_AUTOSTART, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 11, start,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(NOTIF_ID, new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setColor(0xFFE53935)
                .setContentTitle(Lang.s(c, R.string.notif_plug_title))
                .setContentText(Lang.s(c, R.string.notif_plug_text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setTimeoutAfter(10 * 60_000L)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif),
                        Lang.s(c, R.string.act_start), pi).build())
                .build());
    }

    private static boolean isAudio(Intent intent) {
        try {
            String a = intent.getAction();
            if ("android.hardware.usb.action.USB_DEVICE_ATTACHED".equals(a)) {
                @SuppressWarnings("deprecation")
                UsbDevice d = intent.getParcelableExtra("device");
                if (d == null) return false;
                for (int i = 0; i < d.getInterfaceCount(); i++) {
                    if (d.getInterface(i).getInterfaceClass() == UsbConstants.USB_CLASS_AUDIO) return true;
                }
                return false;
            }
            if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(a)) {
                @SuppressWarnings("deprecation")
                BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d == null) return false;
                BluetoothClass bc = d.getBluetoothClass();
                return bc != null && bc.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO;
            }
        } catch (SecurityException ignored) {
            // brak zgody na Bluetooth — pomijamy
        }
        return false;
    }
}
