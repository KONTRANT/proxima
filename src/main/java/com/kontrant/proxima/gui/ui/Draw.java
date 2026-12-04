package com.kontrant.proxima.gui.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Arrays;

/**
 * Anti-aliased shapes on top of {@link GuiGraphics#fill}. Callers pass virtual units; every shape is
 * rasterised on the real screen-pixel grid ({@link #pixelScale} pixels per virtual unit) so edges stay
 * crisp at any resolution. Fully covered runs become one fill, edge pixels get alpha × coverage.
 */
public final class Draw {
    private static final int SAMPLES = 4;
    private static float pixels = 1.0F;
    private static float[] grid = new float[4096];

    private Draw() {
    }

    /** Physical pixels per virtual unit for this frame (UiScale.physical). */
    public static void pixelScale(float pixelsPerUnit) {
        pixels = Math.max(0.1F, pixelsPerUnit);
    }

    public static float pixelScale() {
        return pixels;
    }

    /** Rounds a virtual coordinate to the nearest physical pixel. */
    public static float snap(float value) {
        return Math.round(value * pixels) / pixels;
    }

    private static void beginPixels(GuiGraphics g) {
        g.pose().pushMatrix();
        g.pose().scale(1.0F / pixels, 1.0F / pixels);
    }

    private static void endPixels(GuiGraphics g) {
        g.pose().popMatrix();
    }

    private static int px(float value) {
        return Math.round(value * pixels);
    }

    public static void rect(GuiGraphics g, float x, float y, float w, float h, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        beginPixels(g);
        int x0 = px(x), y0 = px(y);
        g.fill(x0, y0, Math.max(x0 + 1, px(x + w)), Math.max(y0 + 1, px(y + h)), color);
        endPixels(g);
    }

    public static void roundRect(GuiGraphics g, float x, float y, float w, float h, float radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        beginPixels(g);
        roundRectPixels(g, px(x), px(y), px(x + w) - px(x), px(y + h) - px(y), Math.round(radius * pixels), color);
        endPixels(g);
    }

    private static void roundRectPixels(GuiGraphics g, int ix, int iy, int iw, int ih, int radius, int color) {
        if (iw <= 0 || ih <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(iw, ih) / 2));
        if (r == 0) {
            g.fill(ix, iy, ix + iw, iy + ih, color);
            return;
        }
        g.fill(ix, iy + r, ix + iw, iy + ih - r, color);
        g.fill(ix + r, iy, ix + iw - r, iy + r, color);
        g.fill(ix + r, iy + ih - r, ix + iw - r, iy + ih, color);
        corners(g, ShapeTextures.disc(r * 2), ix, iy, iw, ih, r, color);
    }

    // The four quadrants of a 2r x 2r disc/ring texture, one blit per corner.
    private static void corners(GuiGraphics g, Identifier texture, int ix, int iy, int iw, int ih, int r, int color) {
        int d = r * 2;
        g.blit(RenderPipelines.GUI_TEXTURED, texture, ix, iy, 0.0F, 0.0F, r, r, d, d, color);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, ix + iw - r, iy, r, 0.0F, r, r, d, d, color);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, ix, iy + ih - r, 0.0F, r, r, r, d, d, color);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, ix + iw - r, iy + ih - r, r, r, r, r, d, d, color);
    }

    /** Outline inside the rounded rect: straight edges are fills, corners are ring-texture blits. */
    public static void roundStroke(GuiGraphics g, float x, float y, float w, float h, float radius, float thickness, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        beginPixels(g);
        int ix = px(x), iy = px(y), iw = px(x + w) - ix, ih = px(y + h) - iy;
        int t = Math.max(1, Math.round(thickness * pixels));
        int r = Math.max(0, Math.min(Math.round(radius * pixels), Math.min(iw, ih) / 2));
        int edge = Math.max(r, t);
        g.fill(ix + edge, iy, ix + iw - edge, iy + t, color);
        g.fill(ix + edge, iy + ih - t, ix + iw - edge, iy + ih, color);
        g.fill(ix, iy + edge, ix + t, iy + ih - edge, color);
        g.fill(ix + iw - t, iy + edge, ix + iw, iy + ih - edge, color);
        if (r > 0) {
            corners(g, ShapeTextures.ring(r * 2, t), ix, iy, iw, ih, r, color);
        } else {
            g.fill(ix, iy, ix + iw, iy + t, color);
            g.fill(ix, iy + ih - t, ix + iw, iy + ih, color);
        }
        endPixels(g);
    }

    /** Filled circle as one blit of a cached disc texture, snapped to the pixel grid. */
    public static void circle(GuiGraphics g, float cx, float cy, float r, int color) {
        if (r <= 0 || (color >>> 24) == 0) return;
        int d = Math.max(1, Math.round(r * 2.0F * pixels));
        beginPixels(g);
        int x0 = Math.round(cx * pixels - d / 2.0F), y0 = Math.round(cy * pixels - d / 2.0F);
        g.blit(RenderPipelines.GUI_TEXTURED, ShapeTextures.disc(d), x0, y0, 0.0F, 0.0F, d, d, d, d, color);
        endPixels(g);
    }

    public static void ring(GuiGraphics g, float cx, float cy, float r, float thickness, int color) {
        new Coverage().arc(cx, cy, r, 0.0, Math.PI * 2.0, thickness).fill(g, color);
    }

    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float thickness, int color) {
        new Coverage().segment(x0, y0, x1, y1, thickness).fill(g, color);
    }

    /** Soft drop shadow: stacked translucent rounded rects, offset 4 units down (Anubis drawShadow). */
    public static void shadow(GuiGraphics g, float x, float y, float w, float h, float radius, int layers) {
        beginPixels(g);
        for (int i = 1; i <= layers; i++) {
            float e = 2.5F * i;
            int ix = px(x - e), iy = px(y - e + 4.0F);
            int iw = px(x + w + e) - ix, ih = px(y + h + e + 4.0F) - iy;
            roundRectFast(g, ix, iy, iw, ih, Math.round((radius + e) * pixels), Palette.SHADOW);
        }
        endPixels(g);
    }

    /** One fill per corner row, no edge smoothing (enough for 8% shadows). */
    private static void roundRectFast(GuiGraphics g, int ix, int iy, int iw, int ih, int radius, int color) {
        int r = Math.max(0, Math.min(radius, Math.min(iw, ih) / 2));
        g.fill(ix, iy + r, ix + iw, iy + ih - r, color);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            g.fill(ix + inset, iy + row, ix + iw - inset, iy + row + 1, color);
            g.fill(ix + inset, iy + ih - row - 1, ix + iw - inset, iy + ih - row, color);
        }
    }

    public static void text(GuiGraphics g, Fonts.Role role, String text, float x, float top, int color) {
        Fonts.draw(g, role, text, x, top, color);
    }

    /**
     * Collects strokes, discs and boxes (converted to pixels as they are added), then rasterises them
     * once into a shared coverage grid so overlaps blend once. No per-pixel allocation.
     */
    public static final class Coverage {
        private static final int SEGMENT = 0, DISC = 1, BOX = 2;
        private float[] ops = new float[48];
        private int count;
        private float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

        private void op(int type, float a, float b, float c, float d, float e, float x0, float y0, float x1, float y1) {
            if (count + 6 > ops.length) ops = Arrays.copyOf(ops, ops.length * 2);
            ops[count++] = type;
            ops[count++] = a;
            ops[count++] = b;
            ops[count++] = c;
            ops[count++] = d;
            ops[count++] = e;
            minX = Math.min(minX, x0);
            minY = Math.min(minY, y0);
            maxX = Math.max(maxX, x1);
            maxY = Math.max(maxY, y1);
        }

        public Coverage segment(float x0, float y0, float x1, float y1, float thickness) {
            float ax = x0 * pixels, ay = y0 * pixels, bx = x1 * pixels, by = y1 * pixels;
            float half = Math.max(0.5F, thickness * pixels * 0.5F);
            op(SEGMENT, ax, ay, bx, by, half, Math.min(ax, bx) - half - 1, Math.min(ay, by) - half - 1,
                    Math.max(ax, bx) + half + 1, Math.max(ay, by) + half + 1);
            return this;
        }

        public Coverage arc(float cx, float cy, float r, double from, double to, float thickness) {
            int steps = Math.max(6, (int) Math.ceil(Math.abs(to - from) * Math.max(r * pixels, 1.0F) / 2.0));
            float px = (float) (cx + Math.cos(from) * r), py = (float) (cy + Math.sin(from) * r);
            for (int i = 1; i <= steps; i++) {
                double a = from + (to - from) * i / steps;
                float nx = (float) (cx + Math.cos(a) * r), ny = (float) (cy + Math.sin(a) * r);
                segment(px, py, nx, ny, thickness);
                px = nx;
                py = ny;
            }
            return this;
        }

        public Coverage disc(float cx, float cy, float r) {
            float x = cx * pixels, y = cy * pixels, rr = r * pixels;
            op(DISC, x, y, rr, 0, 0, x - rr - 1, y - rr - 1, x + rr + 1, y + rr + 1);
            return this;
        }

        public Coverage box(float x0, float y0, float x1, float y1) {
            float ax = x0 * pixels, ay = y0 * pixels, bx = x1 * pixels, by = y1 * pixels;
            op(BOX, ax, ay, bx, by, 0, ax, ay, bx, by);
            return this;
        }

        public void fill(GuiGraphics g, int color) {
            fill(g, color, true);
        }

        /** Like {@link #fill} but never bakes a texture: for shapes that change every frame. */
        public void fillUncached(GuiGraphics g, int color) {
            fill(g, color, false);
        }

        private void fill(GuiGraphics g, int color, boolean cache) {
            if (count == 0 || (color >>> 24) == 0) return;
            // Snap the whole shape to whole pixels, so the same shape anywhere on screen (e.g. while scrolling)
            // reuses one baked texture. The shift is at most half a pixel.
            float shiftX = Math.round(minX) - minX, shiftY = Math.round(minY) - minY;
            for (int i = 0; i < count; i += 6) {
                ops[i + 1] += shiftX;
                ops[i + 2] += shiftY;
                if ((int) ops[i] != DISC) {
                    ops[i + 3] += shiftX;
                    ops[i + 4] += shiftY;
                }
            }
            minX += shiftX;
            maxX += shiftX;
            minY += shiftY;
            maxY += shiftY;
            int gx0 = Math.round(minX), gy0 = Math.round(minY);
            int gw = (int) Math.ceil(maxX) - gx0 + 1, gh = (int) Math.ceil(maxY) - gy0 + 1;
            if (gw <= 0 || gh <= 0 || (long) gw * gh > 1_000_000L) return;
            Identifier texture = cache ? CoverageTextures.get(shapeKey(gx0, gy0, gw, gh), () -> raster(gx0, gy0, gw, gh), gw, gh) : null;
            beginPixels(g);
            if (texture != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, texture, gx0, gy0, 0.0F, 0.0F, gw, gh, gw, gh, color);
            } else {
                // Uncached, or cache full of shapes in use: draw the grid as 1-pixel fills instead of baking another texture.
                float[] cover = raster(gx0, gy0, gw, gh);
                for (int row = 0; row < gh; row++) {
                    int base = row * gw;
                    int y = gy0 + row;
                    int col = 0;
                    while (col < gw) {
                        float coverage = cover[base + col];
                        if (coverage <= 0.01F) {
                            col++;
                        } else if (coverage >= 0.99F) {
                            int end = col;
                            while (end + 1 < gw && cover[base + end + 1] >= 0.99F) end++;
                            g.fill(gx0 + col, y, gx0 + end + 1, y + 1, color);
                            col = end + 1;
                        } else {
                            g.fill(gx0 + col, y, gx0 + col + 1, y + 1, Palette.withAlpha(color, coverage));
                            col++;
                        }
                    }
                }
            }
            endPixels(g);
        }

        /** The shape relative to its top-left pixel, in 1/16 pixels: shapes within 1/32 px share a key (and texture). */
        private CoverageTextures.Key shapeKey(int gx0, int gy0, int gw, int gh) {
            int[] q = new int[count + 2];
            q[0] = gw;
            q[1] = gh;
            for (int i = 0; i < count; i += 6) {
                int type = (int) ops[i];
                q[i + 2] = type;
                q[i + 3] = Math.round((ops[i + 1] - gx0) * 16.0F);
                q[i + 4] = Math.round((ops[i + 2] - gy0) * 16.0F);
                if (type == DISC) {
                    q[i + 5] = Math.round(ops[i + 3] * 16.0F);
                } else {
                    q[i + 5] = Math.round((ops[i + 3] - gx0) * 16.0F);
                    q[i + 6] = Math.round((ops[i + 4] - gy0) * 16.0F);
                    q[i + 7] = Math.round(ops[i + 5] * 16.0F);
                }
            }
            return new CoverageTextures.Key(q);
        }

        /** Coverage of every pixel in the box, 0..1, row by row. */
        private float[] raster(int gx0, int gy0, int gw, int gh) {
            int size = gw * gh;
            if (grid.length < size) grid = new float[Math.max(size, grid.length * 2)];
            Arrays.fill(grid, 0, size, 0.0F);
            for (int i = 0; i < count; i += 6) {
                int type = (int) ops[i];
                if (type == SEGMENT) rasterSegment(gx0, gy0, gw, gh, ops[i + 1], ops[i + 2], ops[i + 3], ops[i + 4], ops[i + 5]);
                else if (type == DISC) rasterDisc(gx0, gy0, gw, gh, ops[i + 1], ops[i + 2], ops[i + 3]);
                else rasterBox(gx0, gy0, gw, gh, ops[i + 1], ops[i + 2], ops[i + 3], ops[i + 4]);
            }
            return grid;
        }

        private static void put(int index, float coverage) {
            if (coverage > grid[index]) grid[index] = coverage;
        }

        private static void rasterSegment(int gx0, int gy0, int gw, int gh, float x0, float y0, float x1, float y1, float half) {
            int cx0 = Math.max(gx0, (int) Math.floor(Math.min(x0, x1) - half - 1)), cx1 = Math.min(gx0 + gw - 1, (int) Math.ceil(Math.max(x0, x1) + half + 1));
            int cy0 = Math.max(gy0, (int) Math.floor(Math.min(y0, y1) - half - 1)), cy1 = Math.min(gy0 + gh - 1, (int) Math.ceil(Math.max(y0, y1) + half + 1));
            float dx = x1 - x0, dy = y1 - y0;
            float lengthSq = dx * dx + dy * dy;
            for (int cy = cy0; cy <= cy1; cy++) {
                for (int cx = cx0; cx <= cx1; cx++) {
                    float px = cx + 0.5F, py = cy + 0.5F;
                    float t = lengthSq <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, ((px - x0) * dx + (py - y0) * dy) / lengthSq));
                    float ex = x0 + dx * t - px, ey = y0 + dy * t - py;
                    float coverage = Math.max(0.0F, Math.min(1.0F, half + 0.5F - (float) Math.sqrt(ex * ex + ey * ey)));
                    if (coverage > 0.0F) put((cy - gy0) * gw + (cx - gx0), coverage);
                }
            }
        }

        private static void rasterDisc(int gx0, int gy0, int gw, int gh, float cx, float cy, float r) {
            int x0 = Math.max(gx0, (int) Math.floor(cx - r - 1)), x1 = Math.min(gx0 + gw - 1, (int) Math.ceil(cx + r + 1));
            int y0 = Math.max(gy0, (int) Math.floor(cy - r - 1)), y1 = Math.min(gy0 + gh - 1, (int) Math.ceil(cy + r + 1));
            float inner = Math.max(0.0F, r - 0.75F), outer = r + 0.75F;
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    float dx = x + 0.5F - cx, dy = y + 0.5F - cy;
                    float distSq = dx * dx + dy * dy;
                    float coverage;
                    if (distSq <= inner * inner) {
                        coverage = 1.0F;
                    } else if (distSq >= outer * outer) {
                        continue;
                    } else {
                        int inside = 0;
                        for (int sy = 0; sy < SAMPLES; sy++) {
                            for (int sx = 0; sx < SAMPLES; sx++) {
                                float px = x + (sx + 0.5F) / SAMPLES - cx, py = y + (sy + 0.5F) / SAMPLES - cy;
                                if (px * px + py * py <= r * r) inside++;
                            }
                        }
                        coverage = inside / (float) (SAMPLES * SAMPLES);
                    }
                    put((y - gy0) * gw + (x - gx0), coverage);
                }
            }
        }

        private static void rasterBox(int gx0, int gy0, int gw, int gh, float x0, float y0, float x1, float y1) {
            for (int y = Math.max(gy0, (int) Math.floor(y0)); y < Math.min(gy0 + gh, (int) Math.ceil(y1)); y++) {
                for (int x = Math.max(gx0, (int) Math.floor(x0)); x < Math.min(gx0 + gw, (int) Math.ceil(x1)); x++) {
                    float coverage = Math.max(0.0F, Math.min(x + 1, x1) - Math.max(x, x0))
                            * Math.max(0.0F, Math.min(y + 1, y1) - Math.max(y, y0));
                    put((y - gy0) * gw + (x - gx0), coverage);
                }
            }
        }
    }
}
