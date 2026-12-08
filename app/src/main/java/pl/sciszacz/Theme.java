package pl.sciszacz;

import android.content.Context;
import android.content.res.Configuration;

/**
 * Motywy kolorów. Każdy motyw opisują podstawowe kolory, a reszta jest z nich wyliczana.
 * Numery motywów są zapisane w ustawieniach — nie zmieniać istniejących.
 */
final class Theme {
    static final int MODE_AUTO = 0, MODE_DARK = 1, MODE_MEDIUM = 2, MODE_LIGHT = 3, MODE_SOFT = 4,
            MODE_GRAPHITE = 5, MODE_NIGHT = 6, MODE_BLOOD = 7, MODE_TOXIC = 8, MODE_VIOLET = 9,
            MODE_STEEL = 10, MODE_ASH = 11, MODE_RUST = 12;

    /** Kolejność na ekranie: od najciemniejszych do najjaśniejszych. */
    static final int[] DISPLAY_ORDER = {MODE_AUTO, MODE_DARK, MODE_BLOOD, MODE_TOXIC, MODE_VIOLET,
            MODE_NIGHT, MODE_RUST, MODE_GRAPHITE, MODE_MEDIUM, MODE_STEEL, MODE_ASH, MODE_SOFT, MODE_LIGHT};

    static final int[] MODE_NAMES = new int[13];
    static {
        MODE_NAMES[MODE_AUTO] = R.string.theme_auto;
        MODE_NAMES[MODE_DARK] = R.string.theme_dark;
        MODE_NAMES[MODE_MEDIUM] = R.string.theme_medium;
        MODE_NAMES[MODE_LIGHT] = R.string.theme_light;
        MODE_NAMES[MODE_SOFT] = R.string.theme_soft;
        MODE_NAMES[MODE_GRAPHITE] = R.string.theme_graphite;
        MODE_NAMES[MODE_NIGHT] = R.string.theme_night;
        MODE_NAMES[MODE_BLOOD] = R.string.theme_blood;
        MODE_NAMES[MODE_TOXIC] = R.string.theme_toxic;
        MODE_NAMES[MODE_VIOLET] = R.string.theme_violet;
        MODE_NAMES[MODE_STEEL] = R.string.theme_steel;
        MODE_NAMES[MODE_ASH] = R.string.theme_ash;
        MODE_NAMES[MODE_RUST] = R.string.theme_rust;
    }

    static boolean light;
    static int BG, GRAD_TOP, CARD, CARD_TOP, CARD_STROKE;
    static int TEXT, TEXT_DIM, TEXT_FAINT;
    static int ACCENT, ACCENT_HOT, OK, OK_STROKE;
    static int CTRL, CTRL_STROKE, SEL_BG, SEL_TEXT, TRACK;
    static int METER_TRACK, METER_FILL_START, METER_FILL_MID, TICK;
    static int DISC_OFF, DISC_ON, DISC_EDGE, CHIP_BG;

    static { apply(MODE_DARK); }

    private Theme() {}

    static void load(Context c, int mode) {
        if (mode == MODE_AUTO) {
            int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            mode = night == Configuration.UI_MODE_NIGHT_NO ? MODE_LIGHT : MODE_DARK;
        }
        apply(mode);
    }

    /** {tło, karta, akcent} — do próbek na liście motywów. AUTO: połówka jasnego i ciemnego. */
    static int[] preview(int mode) {
        int[] p = palette(mode == MODE_AUTO ? MODE_DARK : mode);
        return new int[]{p[0], p[1], p[6]};
    }

    /**
     * Podstawowe kolory motywu:
     * 0 tło, 1 karta, 2 obwódka, 3 tekst, 4 tekst przygaszony, 5 tekst blady, 6 akcent, 7 akcent jasny,
     * 8 kontrolka, 9 obwódka kontrolki, 10 tło zaznaczenia, 11 tor suwaka, 12 tor wskaźnika, 13 jasny (0/1)
     */
    private static int[] palette(int mode) {
        switch (mode) {
            case MODE_LIGHT: return new int[]{0xFFF3F1F1, 0xFFFFFFFF, 0xFFE4DEDE, 0xFF1A1A1E, 0xFF5E636B, 0xFF8C9098,
                    0xFFD32F2F, 0xFFE53935, 0xFFF6F3F3, 0xFFD8D1D1, 0xFFFDE3E3, 0xFFD3CDCD, 0xFFE9E5E5, 1};
            case MODE_SOFT: return new int[]{0xFFDFE1E6, 0xFFECEEF1, 0xFFC9CCD3, 0xFF1C1D22, 0xFF4A4F58, 0xFF737882,
                    0xFFC62828, 0xFFE53935, 0xFFE4E6EA, 0xFFBFC3CA, 0xFFF4D5D6, 0xFFBABEC6, 0xFFD2D5DB, 1};
            case MODE_ASH: return new int[]{0xFFB4B7BD, 0xFFC3C6CC, 0xFF979BA2, 0xFF141519, 0xFF33363C, 0xFF52565D,
                    0xFFB71C1C, 0xFFD32F2F, 0xFFBDC0C6, 0xFF8E9299, 0xFFDDB0B2, 0xFF8F939A, 0xFFA6A9AF, 1};
            case MODE_STEEL: return new int[]{0xFF39404D, 0xFF444C5B, 0xFF5A6476, 0xFFF2F5FA, 0xFFC3CAD6, 0xFF98A1B0,
                    0xFFFF5252, 0xFFFF8A80, 0xFF4A5366, 0xFF66718A, 0xFF6A2E38, 0xFF6C7689, 0xFF2A303A, 0};
            case MODE_MEDIUM: return new int[]{0xFF24252B, 0xFF2E3038, 0xFF43454E, 0xFFF0F0F3, 0xFFA6ABB3, 0xFF7D828B,
                    0xFFE53935, 0xFFFF6A4C, 0xFF393B44, 0xFF50535D, 0xFF5A1E22, 0xFF585B66, 0xFF1F2025, 0};
            case MODE_GRAPHITE: return new int[]{0xFF18191C, 0xFF222428, 0xFF33353B, 0xFFECECEF, 0xFF9A9EA6, 0xFF6C7079,
                    0xFFE53935, 0xFFFF6A4C, 0xFF1E2024, 0xFF3E4148, 0xFF45191C, 0xFF484B53, 0xFF141518, 0};
            case MODE_RUST: return new int[]{0xFF17110D, 0xFF221914, 0xFF3A2A20, 0xFFF2E9E1, 0xFFAE9C8E, 0xFF7C6C60,
                    0xFFFF7A1A, 0xFFFFA24C, 0xFF1C1510, 0xFF4A3626, 0xFF4A2610, 0xFF4A3A2E, 0xFF1F1712, 0};
            case MODE_NIGHT: return new int[]{0xFF080C14, 0xFF101826, 0xFF1E2A3E, 0xFFE6EEF8, 0xFF8C9BB0, 0xFF5E6C80,
                    0xFF22C3E6, 0xFF6EE0FF, 0xFF0E1522, 0xFF2A3A52, 0xFF0E2E3E, 0xFF2E3B50, 0xFF141C2A, 0};
            case MODE_VIOLET: return new int[]{0xFF0D0A12, 0xFF17121F, 0xFF2A2236, 0xFFEDE8F5, 0xFF9A90AB, 0xFF675E78,
                    0xFFB04BFF, 0xFFD084FF, 0xFF15101C, 0xFF372C47, 0xFF2E1745, 0xFF3A3048, 0xFF1E1828, 0};
            case MODE_TOXIC: return new int[]{0xFF0A0D0A, 0xFF131813, 0xFF233023, 0xFFE6F0E6, 0xFF8FA08F, 0xFF5F6F5F,
                    0xFF7CE63A, 0xFFB4FF6B, 0xFF121712, 0xFF2E3D2E, 0xFF1E3A12, 0xFF334233, 0xFF182018, 0};
            case MODE_BLOOD: return new int[]{0xFF120607, 0xFF1E0B0D, 0xFF3A1518, 0xFFF2E6E6, 0xFFB39598, 0xFF7E6264,
                    0xFFFF2E2E, 0xFFFF6B5A, 0xFF1A0809, 0xFF4A1C20, 0xFF4F1215, 0xFF4A2226, 0xFF24100F, 0};
            default: return new int[]{0xFF0B0B0D, 0xFF151519, 0xFF26262C, 0xFFE8E8EC, 0xFF8A8F98, 0xFF5C616A,
                    0xFFE53935, 0xFFFF5A3C, 0xFF17171C, 0xFF34343C, 0xFF3A1214, 0xFF3A3A42, 0xFF1E1E24, 0};
        }
    }

    private static void apply(int mode) {
        int[] p = palette(mode);
        light = p[13] == 1;
        BG = p[0]; CARD = p[1]; CARD_STROKE = p[2];
        TEXT = p[3]; TEXT_DIM = p[4]; TEXT_FAINT = p[5];
        ACCENT = p[6]; ACCENT_HOT = p[7];
        CTRL = p[8]; CTRL_STROKE = p[9]; SEL_BG = p[10]; TRACK = p[11]; METER_TRACK = p[12];

        GRAD_TOP = blend(BG, ACCENT, light ? 0.10f : 0.13f);
        CARD_TOP = blend(CARD, ACCENT, light ? 0.03f : 0.05f);
        SEL_TEXT = light ? blend(ACCENT, 0xFF000000, 0.25f) : 0xFFFFFFFF;
        OK = light ? 0xFF2E7D4F : 0xFF5CC08A;
        OK_STROKE = light ? 0xFF96C4A8 : 0xFF2B5A40;
        METER_FILL_START = TRACK;
        METER_FILL_MID = blend(TRACK, ACCENT, 0.55f);
        TICK = CTRL_STROKE;
        DISC_OFF = light ? blend(CARD, 0xFFFFFFFF, 0.4f) : CTRL;
        DISC_ON = SEL_BG;
        DISC_EDGE = light ? blend(CARD, 0xFF000000, 0.08f) : BG;
        CHIP_BG = light ? CARD : BG;
    }

    /** Akcent z przezroczystością (0..255). */
    static int accentAlpha(int a) {
        return (a << 24) | (ACCENT & 0xFFFFFF);
    }

    static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t), g = Math.round(ag + (bg - ag) * t), bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
