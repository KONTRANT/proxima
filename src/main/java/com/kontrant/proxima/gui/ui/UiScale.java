package com.kontrant.proxima.gui.ui;

/**
 * The menu is laid out in "virtual" units where the window is 1080 tall (like Anubis' ImGui
 * reference size), so every Anubis measurement can be used unchanged.
 */
public final class UiScale {
    private static final float REFERENCE_HEIGHT = 1080.0F;

    private UiScale() {
    }

    /** Physical pixels per virtual unit, clamped like Anubis and rounded to 0.05. */
    public static float physical(int framebufferHeight) {
        float raw = Math.max(0.6F, Math.min(3.5F, framebufferHeight / REFERENCE_HEIGHT));
        return Math.round(raw * 20.0F) / 20.0F;
    }

    /** Scale to push on the GuiGraphics pose so one drawn unit is one virtual unit. */
    public static float poseScale(int framebufferHeight, double guiScale) {
        return (float) (physical(framebufferHeight) / guiScale);
    }

    public static float virtualWidth(int framebufferWidth, int framebufferHeight) {
        return framebufferWidth / physical(framebufferHeight);
    }

    public static float virtualHeight(int framebufferHeight) {
        return framebufferHeight / physical(framebufferHeight);
    }
}
