package pl.sciszacz;

import android.content.Context;
import android.content.res.Configuration;

/** Paleta kolorów: ciemna, średnia (grafit), jasna albo automatyczna wg motywu telefonu. */
final class Theme {
    static final int MODE_AUTO = 0, MODE_DARK = 1, MODE_MEDIUM = 2, MODE_LIGHT = 3;
    static final int[] MODE_NAMES = {R.string.theme_auto, R.string.theme_dark,
            R.string.theme_medium, R.string.theme_light};

    static boolean light;
    static int BG, GRAD_TOP, CARD, CARD_TOP, CARD_STROKE;
    static int TEXT, TEXT_DIM, TEXT_FAINT;
    static int ACCENT, ACCENT_HOT, OK, OK_STROKE;
    static int CTRL, CTRL_STROKE, SEL_BG, SEL_TEXT, TRACK;
    static int METER_TRACK, METER_FILL_START, METER_FILL_MID, TICK;
    static int DISC_OFF, DISC_ON, DISC_EDGE, CHIP_BG;

    static { apply(MODE_DARK); }

    private Theme() {}

    /** Ustawia paletę dla wybranego trybu (AUTO = wg trybu nocnego telefonu). */
    static void load(Context c, int mode) {
        if (mode == MODE_AUTO) {
            int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            mode = night == Configuration.UI_MODE_NIGHT_NO ? MODE_LIGHT : MODE_DARK;
        }
        apply(mode);
    }

    private static void apply(int mode) {
        ACCENT = 0xFFE53935;
        switch (mode) {
            case MODE_LIGHT:
                light = true;
                BG = 0xFFF3F1F1; GRAD_TOP = 0xFFFBE1E1;
                CARD = 0xFFFFFFFF; CARD_TOP = 0xFFFFF6F6; CARD_STROKE = 0xFFE4DEDE;
                TEXT = 0xFF1A1A1E; TEXT_DIM = 0xFF5E636B; TEXT_FAINT = 0xFF8C9098;
                ACCENT = 0xFFD32F2F; ACCENT_HOT = 0xFFE53935; OK = 0xFF2E8B57; OK_STROKE = 0xFF9FD3B5;
                CTRL = 0xFFF6F3F3; CTRL_STROKE = 0xFFD8D1D1; SEL_BG = 0xFFFDE3E3; SEL_TEXT = 0xFFB71C1C;
                TRACK = 0xFFD3CDCD;
                METER_TRACK = 0xFFE9E5E5; METER_FILL_START = 0xFFC9C4C4; METER_FILL_MID = 0xFFE88A8A;
                TICK = 0xFFC9C4C4;
                DISC_OFF = 0xFFFFFFFF; DISC_ON = 0xFFFFE6E6; DISC_EDGE = 0xFFEDE8E8; CHIP_BG = 0xFFFFFFFF;
                break;
            case MODE_MEDIUM:
                light = false;
                BG = 0xFF24252B; GRAD_TOP = 0xFF3A1C20;
                CARD = 0xFF2E3038; CARD_TOP = 0xFF353038; CARD_STROKE = 0xFF43454E;
                TEXT = 0xFFF0F0F3; TEXT_DIM = 0xFFA6ABB3; TEXT_FAINT = 0xFF7D828B;
                ACCENT_HOT = 0xFFFF6A4C; OK = 0xFF62C48F; OK_STROKE = 0xFF2F5E45;
                CTRL = 0xFF393B44; CTRL_STROKE = 0xFF50535D; SEL_BG = 0xFF5A1E22; SEL_TEXT = 0xFFFFFFFF;
                TRACK = 0xFF585B66;
                METER_TRACK = 0xFF1F2025; METER_FILL_START = 0xFF4A4E58; METER_FILL_MID = 0xFF8A2A2A;
                TICK = 0xFF50535D;
                DISC_OFF = 0xFF3B3D45; DISC_ON = 0xFF5A1E22; DISC_EDGE = 0xFF26272D; CHIP_BG = 0xFF2A2C33;
                break;
            default: // ciemny
                light = false;
                BG = 0xFF0B0B0D; GRAD_TOP = 0xFF22070A;
                CARD = 0xFF151519; CARD_TOP = 0xFF1A1418; CARD_STROKE = 0xFF26262C;
                TEXT = 0xFFE8E8EC; TEXT_DIM = 0xFF8A8F98; TEXT_FAINT = 0xFF5C616A;
                ACCENT_HOT = 0xFFFF5A3C; OK = 0xFF4CAF7A; OK_STROKE = 0xFF24513A;
                CTRL = 0xFF17171C; CTRL_STROKE = 0xFF34343C; SEL_BG = 0xFF3A1214; SEL_TEXT = 0xFFFFFFFF;
                TRACK = 0xFF3A3A42;
                METER_TRACK = 0xFF1E1E24; METER_FILL_START = 0xFF3A3F48; METER_FILL_MID = 0xFF7A2020;
                TICK = 0xFF3A3A42;
                DISC_OFF = 0xFF24242A; DISC_ON = 0xFF3A1214; DISC_EDGE = 0xFF0F0F12; CHIP_BG = 0xFF111114;
                break;
        }
    }
}
