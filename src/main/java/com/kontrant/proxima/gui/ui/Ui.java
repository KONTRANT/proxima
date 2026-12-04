package com.kontrant.proxima.gui.ui;

import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Small immediate-mode UI over GuiGraphics, mirroring the ImGui calls the Anubis menu uses.
 * Z-order: every interactive rect is registered while drawing; at the end of the frame the topmost
 * one under the mouse (overlay layer first, then the last registered) becomes next frame's hover
 * target, so later-drawn panels and popups win. One frame of latency, like ImGui.
 */
public final class Ui {
    private static final long TOOLTIP_DELAY_NANOS = 500_000_000L;

    private final Anim.Store anim = new Anim.Store();
    private final List<Hit> hits = new ArrayList<>();
    private final List<Hit> scrollRegions = new ArrayList<>();
    private final Deque<float[]> clips = new ArrayDeque<>();
    private final List<Runnable> overlays = new ArrayList<>();
    private final Map<String, Object> state = new HashMap<>();
    private final Map<String, Runnable> openPopups = new HashMap<>();
    private GuiGraphics g;
    private UiInput in;
    private float dt;
    private float screenW;
    private float screenH;
    private int layer;
    private String hoverTarget;
    private String scrollTarget;
    private String activeId;
    private String pressedThisFrame;
    private boolean clickTaken;
    private String focusId;
    private final Map<String, Long> commits = new HashMap<>();
    private long frame;
    private boolean focusClaimed;
    private String tooltipId;
    private String tooltipText;
    private String hoverSinceId;
    private long hoverSince;

    public void begin(GuiGraphics graphics, UiInput input, float deltaSeconds, float screenWidth, float screenHeight) {
        g = graphics;
        in = input;
        screenW = screenWidth;
        screenH = screenHeight;
        dt = Math.max(0.0F, Math.min(0.1F, deltaSeconds));
        hits.clear();
        scrollRegions.clear();
        clips.clear();
        overlays.clear();
        openPopups.clear();
        layer = 0;
        pressedThisFrame = null;
        clickTaken = false;
        frame++;
        commits.values().removeIf(at -> frame - at > 1);
        focusClaimed = false;
        tooltipText = null;
        tooltipId = null;
        if (activeId != null && !in.down(0) && !in.released(0)) activeId = null;
    }

    public void end() {
        if (!overlays.isEmpty()) {
            g.nextStratum();
            layer = 1;
            for (int i = 0; i < overlays.size(); i++) overlays.get(i).run();
            layer = 0;
        }
        if (tooltipText != null && tooltipId != null && tooltipId.equals(hoverSinceId)
                && System.nanoTime() - hoverSince >= TOOLTIP_DELAY_NANOS) {
            g.nextStratum();
            drawTooltip(tooltipText);
        }
        hoverTarget = topmost(hits);
        scrollTarget = topmost(scrollRegions);
        if (hoverTarget == null || !hoverTarget.equals(hoverSinceId)) {
            hoverSinceId = hoverTarget;
            hoverSince = System.nanoTime();
        }
        if (in.clicked(0) && !focusClaimed && focusId != null) {
            commits.put(focusId, frame);
            focusId = null;
        }
        if (in.released(0)) activeId = null;
    }

    private String topmost(List<Hit> list) {
        Hit best = null;
        for (Hit hit : list) {
            if (!hit.contains(in.mouseX(), in.mouseY())) continue;
            if (best == null || hit.layer >= best.layer) best = hit;
        }
        return best == null ? null : best.id;
    }

    // ---- accessors -------------------------------------------------------------------------

    public GuiGraphics g() { return g; }
    public UiInput input() { return in; }
    public float dt() { return dt; }
    public float screenW() { return screenW; }
    public float screenH() { return screenH; }
    public float mouseX() { return in.mouseX(); }
    public float mouseY() { return in.mouseY(); }
    public boolean inOverlay() { return layer > 0; }

    @SuppressWarnings("unchecked")
    public <T> T state(String key, java.util.function.Supplier<T> initial) {
        return (T) state.computeIfAbsent(key, ignored -> initial.get());
    }

    public void dropState(String key) {
        state.remove(key);
    }

    // ---- interaction -------------------------------------------------------------------------

    /** Registers a rect that takes hover/clicks away from anything drawn earlier beneath it. */
    public void region(String id, float x, float y, float w, float h) {
        hits.add(new Hit(id, x, y, w, h, currentClip(), layer));
        if (in.clicked(0) && id.equals(hoverTarget)) clickTaken = true;
    }

    /** Invisible button; returns true on release over the button after pressing on it. */
    public boolean button(String id, float x, float y, float w, float h) {
        hits.add(new Hit(id, x, y, w, h, currentClip(), layer));
        boolean over = id.equals(hoverTarget) && mouseIn(x, y, w, h) && insideClip(currentClip());
        if (over && in.clicked(0) && activeId == null) {
            activeId = id;
            pressedThisFrame = id;
            clickTaken = true;
        }
        if (id.equals(activeId) && in.released(0)) {
            activeId = null;
            return over;
        }
        return false;
    }

    public boolean hovered(String id) {
        return id.equals(hoverTarget);
    }

    public boolean active(String id) {
        return id.equals(activeId);
    }

    public boolean pressed(String id) {
        return id.equals(pressedThisFrame);
    }

    public boolean rightClicked(String id) {
        return in.clicked(1) && id.equals(hoverTarget);
    }

    /** True when the left click of this frame landed on no registered rect at all. */
    public boolean clickedNothing() {
        return in.clicked(0) && hoverTarget == null;
    }

    public boolean clickTaken() {
        return clickTaken;
    }

    public float animate(String id, boolean on, float speed) {
        return anim.ease(id, on ? 1.0F : 0.0F, dt, speed);
    }

    public float ease(String id, float target, float speed) {
        return anim.ease(id, target, dt, speed);
    }

    /** Wheel delta for this scroll region if it is the topmost one under the mouse, else 0. */
    public float wheel(String id, float x, float y, float w, float h) {
        scrollRegions.add(new Hit(id, x, y, w, h, currentClip(), layer));
        if (!id.equals(scrollTarget) || in.wheel() == 0.0D) return 0.0F;
        float amount = (float) in.wheel();
        in.consumeWheel();
        return amount;
    }

    public void tooltip(String id, String text) {
        if (id.equals(hoverTarget)) {
            tooltipId = id;
            tooltipText = text;
        }
    }

    // ---- focus (text fields, key capture) ---------------------------------------------------

    public void focus(String id) {
        if (focusId != null && !focusId.equals(id)) commits.put(focusId, frame);
        focusId = id;
        focusClaimed = true;
    }

    /** Keeps focus on this id for the current frame's click (the field itself was clicked). */
    public void claimFocusClick() {
        focusClaimed = true;
    }

    public boolean focused(String id) {
        return id.equals(focusId);
    }

    public boolean anyTextFocused() {
        return focusId != null;
    }

    public void clearFocus() {
        if (focusId != null) commits.put(focusId, frame);
        focusId = null;
    }

    /**
     * True on the frame a focused field lost focus (Enter, click elsewhere, ESC) and the frame after,
     * because a click-away is only noticed at the end of the frame the field was drawn in.
     */
    public boolean committed(String id) {
        return commits.containsKey(id);
    }

    // ---- clipping & overlays ----------------------------------------------------------------

    public void pushClip(float x, float y, float w, float h) {
        float[] clip = {x, y, x + w, y + h};
        float[] parent = currentClip();
        if (parent != null) {
            clip = new float[]{Math.max(clip[0], parent[0]), Math.max(clip[1], parent[1]),
                    Math.min(clip[2], parent[2]), Math.min(clip[3], parent[3])};
        }
        clips.push(clip);
        g.enableScissor(Math.round(clip[0]), Math.round(clip[1]),
                Math.round(Math.max(clip[0], clip[2])), Math.round(Math.max(clip[1], clip[3])));
    }

    public void popClip() {
        clips.pop();
        g.disableScissor();
    }

    private float[] currentClip() {
        return clips.peek();
    }

    private boolean insideClip(float[] clip) {
        return clip == null || (in.mouseX() >= clip[0] && in.mouseX() < clip[2]
                && in.mouseY() >= clip[1] && in.mouseY() < clip[3]);
    }

    /** Runs after the main pass on a higher stratum (popups, pickers); its rects win hover. */
    public void overlay(Runnable draw) {
        overlays.add(draw);
    }

    /** Popups register a closer every frame they are open, so ESC can close them first. */
    public void popupOpen(String id, Runnable close) {
        openPopups.put(id, close);
    }

    public boolean anyPopupOpen() {
        return !openPopups.isEmpty();
    }

    /** Closes every open popup; returns true if there was one. */
    public boolean closePopups() {
        if (openPopups.isEmpty()) return false;
        openPopups.values().forEach(Runnable::run);
        openPopups.clear();
        return true;
    }

    public boolean mouseIn(float x, float y, float w, float h) {
        return in.mouseX() >= x && in.mouseX() < x + w && in.mouseY() >= y && in.mouseY() < y + h;
    }

    private void drawTooltip(String text) {
        String[] lines = text.split("\n");
        int width = 0;
        for (String line : lines) width = Math.max(width, Fonts.width(Fonts.Role.BODY, line));
        width = Math.min(width, 280);
        float lineH = Fonts.lineHeight(Fonts.Role.BODY) + 2;
        float w = width + 20, h = lines.length * lineH + 14;
        float x = Math.min(in.mouseX() + 14, screenW - w - 4);
        float y = Math.min(in.mouseY() + 18, screenH - h - 4);
        Draw.shadow(g, x, y, w, h, 8, 3);
        Draw.roundRect(g, x, y, w, h, 8, Palette.CARD_BG);
        Draw.roundStroke(g, x, y, w, h, 8, 1.0F, Palette.BORDER);
        for (int i = 0; i < lines.length; i++) {
            Fonts.draw(g, Fonts.Role.BODY, lines[i], x + 10, y + 7 + i * lineH, i == 0 ? Palette.TEXT : Palette.TEXT_MUTED);
        }
    }

    private record Hit(String id, float x, float y, float w, float h, float[] clip, int layer) {
        boolean contains(float mx, float my) {
            boolean inside = mx >= x && mx < x + w && my >= y && my < y + h;
            if (!inside) return false;
            return clip == null || (mx >= clip[0] && mx < clip[2] && my >= clip[1] && my < clip[3]);
        }
    }
}
