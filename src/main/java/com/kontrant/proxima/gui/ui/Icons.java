package com.kontrant.proxima.gui.ui;

import net.minecraft.client.gui.GuiGraphics;

/** Line icons with the same geometry as Anubis' AnubisWidgets (r = icon radius). */
public final class Icons {
    private static final float STROKE = 1.5F;

    private Icons() {
    }

    public static void crosshair(GuiGraphics g, float cx, float cy, float r, int color) {
        new Draw.Coverage()
                .arc(cx, cy, r * 0.62F, 0.0, Math.PI * 2.0, STROKE)
                .segment(cx, cy - r, cx, cy - r * 0.35F, STROKE)
                .segment(cx, cy + r * 0.35F, cx, cy + r, STROKE)
                .segment(cx - r, cy, cx - r * 0.35F, cy, STROKE)
                .segment(cx + r * 0.35F, cy, cx + r, cy, STROKE)
                .fill(g, color);
    }

    public static void grid(GuiGraphics g, float cx, float cy, float r, int color) {
        float gap = r * 0.18F, c = r * 0.8F;
        new Draw.Coverage()
                .box(cx - c, cy - c, cx - gap, cy - gap)
                .box(cx + gap, cy - c, cx + c, cy - gap)
                .box(cx - c, cy + gap, cx - gap, cy + c)
                .box(cx + gap, cy + gap, cx + c, cy + c)
                .fill(g, color);
    }

    public static void ring(GuiGraphics g, float cx, float cy, float r, int color) {
        Draw.ring(g, cx, cy, r * 0.62F, r * 0.42F, color);
    }

    public static void eye(GuiGraphics g, float cx, float cy, float r, int color) {
        Draw.Coverage coverage = new Draw.Coverage();
        quadratic(coverage, cx - r, cy, cx, cy - r * 1.15F, cx + r, cy);
        quadratic(coverage, cx - r, cy, cx, cy + r * 1.15F, cx + r, cy);
        coverage.disc(cx, cy, r * 0.3F).fill(g, color);
    }

    public static void monitor(GuiGraphics g, float cx, float cy, float r, int color) {
        Draw.roundStroke(g, cx - r, cy - r * 0.8F, r * 2.0F, r * 1.2F, 2.0F, STROKE, color);
        new Draw.Coverage()
                .segment(cx, cy + r * 0.4F, cx, cy + r * 0.8F, STROKE)
                .segment(cx - r * 0.5F, cy + r * 0.85F, cx + r * 0.5F, cy + r * 0.85F, STROKE)
                .fill(g, color);
    }

    public static void magnifier(GuiGraphics g, float cx, float cy, float r, int color) {
        new Draw.Coverage()
                .arc(cx - r * 0.15F, cy - r * 0.15F, r * 0.62F, 0.0, Math.PI * 2.0, 1.6F)
                .segment(cx + r * 0.3F, cy + r * 0.3F, cx + r, cy + r, 1.8F)
                .fill(g, color);
    }

    public static void check(GuiGraphics g, float cx, float cy, float r, int color) {
        new Draw.Coverage()
                .segment(cx - r, cy, cx - r * 0.3F, cy + r * 0.7F, 1.8F)
                .segment(cx - r * 0.3F, cy + r * 0.7F, cx + r, cy - r * 0.7F, 1.8F)
                .fill(g, color);
    }

    public static void chevron(GuiGraphics g, float cx, float cy, float r, int color, boolean up) {
        float dy = up ? -r * 0.5F : r * 0.5F;
        new Draw.Coverage()
                .segment(cx - r, cy - dy, cx, cy + dy, 1.6F)
                .segment(cx, cy + dy, cx + r, cy - dy, 1.6F)
                .fill(g, color);
    }

    public static void chevronLeft(GuiGraphics g, float cx, float cy, float r, int color) {
        new Draw.Coverage()
                .segment(cx + r * 0.5F, cy - r, cx - r * 0.5F, cy, 2.0F)
                .segment(cx - r * 0.5F, cy, cx + r * 0.5F, cy + r, 2.0F)
                .fill(g, color);
    }

    public static void chevronRight(GuiGraphics g, float cx, float cy, float r, int color) {
        new Draw.Coverage()
                .segment(cx - r * 0.5F, cy - r, cx + r * 0.5F, cy, 2.0F)
                .segment(cx + r * 0.5F, cy, cx - r * 0.5F, cy + r, 2.0F)
                .fill(g, color);
    }

    /** Chevron pointing along {@code angle} (0 = right, PI/2 = down); used by the fold control. */
    public static void chevronRotated(GuiGraphics g, float cx, float cy, float r, int color, float angle) {
        float dx = (float) Math.cos(angle), dy = (float) Math.sin(angle);
        float tipX = cx + dx * r * 0.5F, tipY = cy + dy * r * 0.5F;
        float backX = cx - dx * r * 0.5F, backY = cy - dy * r * 0.5F;
        new Draw.Coverage()
                .segment(backX - dy * r, backY + dx * r, tipX, tipY, 1.6F)
                .segment(tipX, tipY, backX + dy * r, backY - dx * r, 1.6F)
                .fill(g, color);
    }

    private static void quadratic(Draw.Coverage coverage, float x0, float y0, float cx, float cy, float x1, float y1) {
        float px = x0, py = y0;
        for (int i = 1; i <= 16; i++) {
            float t = i / 16.0F, u = 1.0F - t;
            float nx = u * u * x0 + 2 * u * t * cx + t * t * x1;
            float ny = u * u * y0 + 2 * u * t * cy + t * t * y1;
            coverage.segment(px, py, nx, ny, STROKE);
            px = nx;
            py = ny;
        }
    }
}
