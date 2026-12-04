package com.kontrant.proxima.gui.ui;

import com.kontrant.proxima.ProximaClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * White anti-aliased discs and rings rendered once per pixel size into small textures. Drawing a
 * circle or a rounded corner is then a single tinted blit instead of hundreds of 1-pixel fills.
 */
final class ShapeTextures {
    private static final int SAMPLES = 4;
    private static final Map<Long, Identifier> CACHE = new HashMap<>();

    private ShapeTextures() {
    }

    /** Filled disc, {@code diameter} pixels wide. */
    static Identifier disc(int diameter) {
        return texture(diameter, 0);
    }

    /** Ring with outer diameter {@code diameter} and a {@code thickness}-pixel band (rounded corners' stroke). */
    static Identifier ring(int diameter, int thickness) {
        return texture(diameter, Math.max(1, thickness));
    }

    private static Identifier texture(int diameter, int thickness) {
        long key = ((long) diameter << 16) | thickness;
        Identifier cached = CACHE.get(key);
        if (cached != null) return cached;
        int size = Math.max(1, diameter);
        DynamicTexture texture = new DynamicTexture("proxima-shape", size, size, false);
        float outer = size / 2.0F;
        float inner = thickness == 0 ? -1.0F : outer - thickness;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int inside = 0;
                for (int sy = 0; sy < SAMPLES; sy++) {
                    for (int sx = 0; sx < SAMPLES; sx++) {
                        float px = x + (sx + 0.5F) / SAMPLES - outer;
                        float py = y + (sy + 0.5F) / SAMPLES - outer;
                        float distSq = px * px + py * py;
                        if (distSq <= outer * outer && (inner < 0.0F || distSq >= inner * inner)) inside++;
                    }
                }
                int alpha = Math.round(255.0F * inside / (SAMPLES * SAMPLES));
                texture.getPixels().setPixel(x, y, (alpha << 24) | 0xFFFFFF);
            }
        }
        texture.upload();
        Identifier id = Identifier.fromNamespaceAndPath(ProximaClient.MOD_ID, "menu_shape/" + diameter + "_" + thickness);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        CACHE.put(key, id);
        return id;
    }
}
