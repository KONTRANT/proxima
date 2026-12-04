package com.kontrant.proxima.gui.ui;

/** Anubis menu colours converted from ImGui ABGR to Minecraft ARGB. */
public final class Palette {
    public static final int ACCENT = 0xFF3478F6;
    public static final int ACCENT_HOVER = lerp(ACCENT, 0xFFFFFFFF, 0.2F);
    public static final int TEXT = 0xFFF2F4F8;
    public static final int TEXT_ROW = 0xFFD0D5E0;
    public static final int TEXT_MUTED = 0xFFA8AEBA;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int SURFACE = 0xFF2A2E36;
    public static final int SURFACE_HOVER = 0xFF343945;
    public static final int DIVIDER = 0x0FFFFFFF;
    public static final int BORDER = 0x12FFFFFF;
    public static final int ROW_HOVER = 0x12FFFFFF;
    public static final int SETTING_HOVER = 0x0AFFFFFF;
    public static final int SWITCH_OFF = 0xFF3A3F4A;
    public static final int KNOB = 0xFFF5F6F8;
    public static final int KNOB_SHADOW = 0x33000000;
    public static final int SHADOW = 0x14000000;
    public static final int PANEL_BG = 0xEB1F2228;
    public static final int CARD_BG = 0xF717191E;
    public static final int CARD_DIM = 0x55000000;
    public static final int SCROLLBAR = 0x33FFFFFF;
    public static final int SCROLLBAR_HOT = 0x66FFFFFF;
    public static final int ERROR = 0xFFF2555A;
    public static final int TRAIL_ON = 0xE6FFFFFF;

    private Palette() {
    }

    public static int lerp(int a, int b, float t) {
        int aa = a >>> 24, ar = a >> 16 & 0xFF, ag = a >> 8 & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = b >> 16 & 0xFF, bg = b >> 8 & 0xFF, bb = b & 0xFF;
        return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16
                | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
    }

    public static int withAlpha(int color, float alpha) {
        int a = Math.round((color >>> 24) * Math.max(0.0F, Math.min(1.0F, alpha)));
        return a << 24 | color & 0xFFFFFF;
    }
}
