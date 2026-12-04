package com.kontrant.proxima.gui.ui;

/** Maps mouse positions on a slider track to values; the track sits 7 units inside the hit box. */
public final class SliderMath {
    public static final float INSET = 7.0F;

    private SliderMath() {
    }

    public static float valueAt(float mouseX, float trackX, float trackW, float min, float max, float step) {
        float x0 = trackX + INSET;
        float span = Math.max(1.0F, trackW - INSET * 2.0F);
        float t = Math.max(0.0F, Math.min(1.0F, (mouseX - x0) / span));
        float value = min + t * (max - min);
        if (step > 0.0F) {
            value = min + Math.round((value - min) / step) * step;
        }
        return Math.max(min, Math.min(max, value));
    }

    public static float fraction(float value, float min, float max) {
        float range = max - min;
        return range < 1.0E-6F ? 0.0F : Math.max(0.0F, Math.min(1.0F, (value - min) / range));
    }
}
