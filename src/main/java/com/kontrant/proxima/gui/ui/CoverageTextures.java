package com.kontrant.proxima.gui.ui;

import com.kontrant.proxima.ProximaClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Anti-aliased lines and curves ({@link Draw.Coverage}) baked once into white textures and then drawn as one tinted
 * blit, instead of rasterising them and issuing hundreds of 1-pixel fills every frame.
 */
final class CoverageTextures {
    /** Keep at most this many pixels of baked shapes (about 32 MB on the GPU, plus the same CPU copy). */
    private static final long PIXEL_BUDGET = 8L * 1024 * 1024;
    /** A texture is only released after it has not been drawn for this long, so it is never freed mid-frame. */
    private static final long IDLE_NANOS = 2_000_000_000L;

    record Key(int[] shape) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Arrays.equals(shape, key.shape);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(shape);
        }
    }

    private static final class Entry {
        final Identifier id;
        final long pixels;
        long lastUsed;

        Entry(Identifier id, long pixels) {
            this.id = id;
            this.pixels = pixels;
        }
    }

    /** Access order: least recently drawn first. */
    private static final LinkedHashMap<Key, Entry> CACHE = new LinkedHashMap<>(64, 0.75F, true);
    private static long pixelsInUse;
    private static long nextId;

    private CoverageTextures() {
    }

    /**
     * Texture for this shape; {@code coverage} fills a {@code width} x {@code height} grid (0..1) only on a miss.
     * Null on a miss that would not fit the budget (everything cached is still in use): draw it uncached.
     */
    static Identifier get(Key key, Supplier<float[]> coverage, int width, int height) {
        long now = System.nanoTime();
        Entry entry = CACHE.get(key);
        if (entry == null) {
            evictIdle(now, (long) width * height);
            if (pixelsInUse + (long) width * height > PIXEL_BUDGET) return null;
            entry = bake(coverage.get(), width, height);
            CACHE.put(key, entry);
            pixelsInUse += entry.pixels;
        }
        entry.lastUsed = now;
        return entry.id;
    }

    private static Entry bake(float[] grid, int width, int height) {
        DynamicTexture texture = new DynamicTexture("proxima-coverage", width, height, false);
        for (int y = 0; y < height; y++) {
            int base = y * width;
            for (int x = 0; x < width; x++) {
                int alpha = Math.round(255.0F * Math.min(1.0F, Math.max(0.0F, grid[base + x])));
                texture.getPixels().setPixel(x, y, (alpha << 24) | 0xFFFFFF);
            }
        }
        texture.upload();
        Identifier id = Identifier.fromNamespaceAndPath(ProximaClient.MOD_ID, "menu_coverage/" + nextId++);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return new Entry(id, (long) width * height);
    }

    private static void evictIdle(long now, long incoming) {
        Iterator<Map.Entry<Key, Entry>> it = CACHE.entrySet().iterator();
        while (pixelsInUse + incoming > PIXEL_BUDGET && it.hasNext()) {
            Entry oldest = it.next().getValue();
            if (now - oldest.lastUsed < IDLE_NANOS) {
                return;
            }
            it.remove();
            pixelsInUse -= oldest.pixels;
            Minecraft.getInstance().getTextureManager().release(oldest.id);
        }
    }
}
