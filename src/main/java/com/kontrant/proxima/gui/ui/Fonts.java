package com.kontrant.proxima.gui.ui;

import com.kontrant.proxima.visual.ModFont;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.Map;

/**
 * Menu fonts (Geist). Sizes are ImGui pixel sizes: the line box is {@code size} tall and the baseline
 * sits at {@code size * ascent/(ascent-descent)} like ImGui.
 * <p>
 * Minecraft font textures are nearest-filtered, so text is only sharp when one glyph texel lands on one
 * screen pixel. The variant whose oversample is closest to the current pixels-per-unit is picked, the
 * text is scaled by {@code oversample / pixels} to make texels exactly 1:1, and its origin is snapped to
 * a whole pixel.
 */
public final class Fonts {
    private static final float ASCENT_RATIO = 1005.0F / 1300.0F;
    private static final float MINECRAFT_BASELINE = 7.0F;
    private static final int[] OVERSAMPLES = {60, 75, 100, 125, 150, 175, 200, 250, 300, 350};

    public enum Role {
        BODY("menu_body", 16),
        SMALL("menu_small", 13),
        CATEGORY("menu_category", 17),
        TITLE("menu_title", 24),
        /** Account manager: account names and its title. */
        ACC_HERO("acc_hero", 34),
        ACC_BODY("acc_body", 19),
        ACC_SMALL("acc_small", 16);

        final String file;
        final int size;

        Role(String file, int size) {
            this.file = file;
            this.size = size;
        }
    }

    private static final Map<String, Integer> WIDTHS = new HashMap<>();
    private static int cachedBucket = -1;

    private Fonts() {
    }

    private static int bucket() {
        float pixels = Draw.pixelScale();
        int best = OVERSAMPLES[0];
        for (int oversample : OVERSAMPLES) {
            if (Math.abs(oversample / 100.0F - pixels) < Math.abs(best / 100.0F - pixels)) best = oversample;
        }
        if (best != cachedBucket) {
            cachedBucket = best;
            WIDTHS.clear();
        }
        return best;
    }

    public static Font font(Role role) {
        return ModFont.get(role.file + "_" + bucket());
    }

    public static int width(Role role, String text) {
        int bucket = bucket();
        String key = role.ordinal() + "\u0000" + text;
        Integer cached = WIDTHS.get(key);
        if (cached != null) return cached;
        Font font = ModFont.get(role.file + "_" + bucket);
        float pixelsPerFontUnit = bucket / 100.0F;
        float advancePx = 0.0F;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            int next = i + Character.charCount(codePoint);
            advancePx += font.getSplitter().stringWidth(text.substring(i, next)) * pixelsPerFontUnit;
            i = next;
        }
        int width = Math.round(Math.round(advancePx) / Draw.pixelScale());
        if (WIDTHS.size() > 4096) WIDTHS.clear();
        WIDTHS.put(key, width);
        return width;
    }

    public static int lineHeight(Role role) {
        return role.size;
    }

    public static String ellipsize(Role role, String text, int maxWidth) {
        if (width(role, text) <= maxWidth) return text;
        int end = text.length();
        while (end > 0 && width(role, text.substring(0, end) + "...") > maxWidth) end--;
        return text.substring(0, end).stripTrailing() + "...";
    }

    /**
     * Draws with {@code top} as the top of the line box. Every glyph starts on a whole screen pixel
     * (like ImGui's PixelSnapH in Anubis), so stems never straddle two pixels.
     */
    public static void draw(GuiGraphics g, Role role, String text, float x, float top, int color) {
        if (text == null || text.isEmpty()) return;
        int bucket = bucket();
        float pixels = Draw.pixelScale();
        float pixelsPerFontUnit = bucket / 100.0F;
        Font font = ModFont.get(role.file + "_" + bucket);
        int originX = Math.round(x * pixels);
        int originY = Math.round((top + role.size * ASCENT_RATIO) * pixels - MINECRAFT_BASELINE * pixelsPerFontUnit);
        g.pose().pushMatrix();
        g.pose().scale(1.0F / pixels, 1.0F / pixels);
        float advancePx = 0.0F;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            int next = i + Character.charCount(codePoint);
            String glyph = text.substring(i, next);
            if (codePoint != ' ') {
                g.pose().pushMatrix();
                g.pose().translate(originX + Math.round(advancePx), originY);
                g.pose().scale(pixelsPerFontUnit, pixelsPerFontUnit);
                g.drawString(font, glyph, 0, 0, color, false);
                g.pose().popMatrix();
            }
            advancePx += font.getSplitter().stringWidth(glyph) * pixelsPerFontUnit;
            i = next;
        }
        g.pose().popMatrix();
    }
}
