package com.kontrant.proxima.gui.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Predicate;

/** Anubis widgets (AnubisWidgets) re-drawn with {@link Draw}; sizes are virtual units. */
public final class Widgets {
    private static final float POPUP_MAX_H = 280.0F;
    private static final float POPUP_ITEM_H = 30.0F;
    private static final int[] COLOR_PRESETS = {
            0xFFFFFFFF, 0xFFB0B4BE, 0xFF3478F6, 0xFF6EA8FE, 0xFFC792EA, 0xFF2ECC71,
            0xFFFFD166, 0xFFFF8800, 0xFFFF5A5A, 0xFFE11919, 0xFF00D1FF, 0xFF000000};

    private Widgets() {
    }

    // ---- switch -----------------------------------------------------------------------------

    public static void drawSwitch(GuiGraphics g, float x, float y, float w, float h, float t) {
        float r = h * 0.5F;
        Draw.roundRect(g, x, y, w, h, r, Palette.lerp(Palette.SWITCH_OFF, Palette.ACCENT, t));
        float knobR = r - 2.5F;
        float cx = x + r + (w - 2.0F * r) * t;
        Draw.circle(g, cx, y + r + 1.0F, knobR, Palette.KNOB_SHADOW);
        Draw.circle(g, cx, y + r, knobR, Palette.KNOB);
    }

    public static boolean switchToggle(Ui ui, String id, float x, float y, float w, float h, boolean on) {
        boolean clicked = ui.button(id, x, y, w, h);
        drawSwitch(ui.g(), x, y, w, h, ui.animate(id + "#on", on, 16.0F));
        return clicked;
    }

    // ---- slider -----------------------------------------------------------------------------

    public static float slider(Ui ui, String id, float x, float y, float w, float value, float min, float max, float step) {
        float hitH = 18.0F;
        float cy = y + hitH * 0.5F;
        ui.button(id, x, y, w, hitH);
        boolean held = ui.active(id);
        float focus = ui.animate(id + "#focus", ui.hovered(id) || held, 16.0F);
        if (held) value = SliderMath.valueAt(ui.mouseX(), x, w, min, max, step);
        GuiGraphics g = ui.g();
        float x0 = x + SliderMath.INSET, x1 = x + w - SliderMath.INSET;
        // Only the drawn knob eases (a track click glides there); the returned value updates at once.
        float fillX = x0 + ui.ease(id + "#x", SliderMath.fraction(value, min, max), 24.0F) * (x1 - x0);
        float trackH = 4.0F;
        Draw.roundRect(g, x0, cy - trackH * 0.5F, x1 - x0, trackH, 2.0F, Palette.SURFACE_HOVER);
        if (fillX > x0 + 0.5F) Draw.roundRect(g, x0, cy - trackH * 0.5F, fillX - x0, trackH, 2.0F, Palette.ACCENT);
        float knobR = 6.5F + 1.5F * focus;
        if (focus > 0.01F) Draw.circle(g, fillX, cy, knobR + 4.0F, Palette.withAlpha(Palette.ACCENT, 0.25F * focus));
        Draw.circle(g, fillX, cy + 1.0F, knobR, 0x40000000);
        Draw.circle(g, fillX, cy, knobR, Palette.KNOB);
        return value;
    }

    // ---- buttons ----------------------------------------------------------------------------

    public static boolean chip(Ui ui, String id, String label, float x, float y, float w, float h, boolean active) {
        return chip(ui, id, label, x, y, w, h, active, Fonts.Role.BODY);
    }

    public static boolean chip(Ui ui, String id, String label, float x, float y, float w, float h, boolean active, Fonts.Role role) {
        boolean clicked = ui.button(id, x, y, w, h);
        float hover = ui.animate(id + "#hover", ui.hovered(id), 18.0F);
        int bg = active ? Palette.lerp(Palette.ACCENT, Palette.ACCENT_HOVER, hover * 0.35F)
                : Palette.lerp(Palette.SURFACE, Palette.SURFACE_HOVER, hover);
        if (ui.active(id)) bg = Palette.lerp(bg, 0xFF000000, 0.12F);
        Draw.roundRect(ui.g(), x, y, w, h, 7.0F, bg);
        int tw = Fonts.width(role, label);
        Fonts.draw(ui.g(), role, label, x + (w - tw) * 0.5F, y + (h - Fonts.lineHeight(role)) * 0.5F,
                active ? Palette.WHITE : Palette.TEXT);
        return clicked;
    }

    public static boolean iconButton(Ui ui, String id, float x, float y, float size) {
        boolean clicked = ui.button(id, x, y, size, size);
        float hover = ui.animate(id + "#hover", ui.hovered(id), 18.0F);
        Draw.circle(ui.g(), x + size * 0.5F, y + size * 0.5F, size * 0.5F, Palette.lerp(Palette.SURFACE, Palette.SURFACE_HOVER, hover));
        return clicked;
    }

    public static boolean keyChip(Ui ui, String id, float x, float y, float w, float h, String label, boolean listening) {
        return chip(ui, id, label, x, y, w, h, listening);
    }

    // ---- dropdown ---------------------------------------------------------------------------

    /** Returns the picked option index once, or -1. The list opens as an overlay popup. */
    public static int dropdown(Ui ui, String id, float x, float y, float w, float h, String current, List<String> options) {
        DropdownState state = ui.state(id + "#dropdown", DropdownState::new);
        int picked = state.picked;
        state.picked = -1;
        if (ui.button(id, x, y, w, h)) state.open = !state.open;
        float hover = ui.animate(id + "#hover", ui.hovered(id) || state.open, 18.0F);
        GuiGraphics g = ui.g();
        Draw.roundRect(g, x, y, w, h, 7.0F, Palette.lerp(Palette.SURFACE, Palette.SURFACE_HOVER, hover));
        if (state.open) Draw.roundStroke(g, x, y, w, h, 7.0F, 1.2F, Palette.withAlpha(Palette.ACCENT, 0.8F));
        Fonts.draw(g, Fonts.Role.BODY, Fonts.ellipsize(Fonts.Role.BODY, current, (int) (w - 34)), x + 10,
                y + (h - Fonts.lineHeight(Fonts.Role.BODY)) * 0.5F, current.isEmpty() ? Palette.TEXT_MUTED : Palette.TEXT);
        Icons.chevron(g, x + w - 14, y + h * 0.5F, 4.0F, Palette.TEXT_MUTED, state.open);
        if (state.open) ui.popupOpen(id, () -> state.open = false);
        float popupAnim = ui.animate(id + "#popup", state.open, 22.0F);
        if (!state.open && popupAnim < 0.02F) return picked;
        ui.overlay(() -> {
            float listH = Math.min(POPUP_MAX_H, options.size() * (POPUP_ITEM_H + 2.0F) + 8.0F);
            float slide = 6.0F * (1.0F - popupAnim);
            boolean below = ui.screenH() - (y + h) >= listH + 10.0F || y < listH;
            float py = below ? y + h + 4.0F - slide : y - 4.0F - listH + slide;
            Draw.shadow(g, x, py, w, listH, 8.0F, 3);
            Draw.roundRect(g, x, py, w, listH, 8.0F, Palette.withAlpha(Palette.CARD_BG, Math.max(0.05F, popupAnim)));
            ui.region(id + "#popup", x, py, w, listH);
            float[] scroll = ui.state(id + "#scroll", () -> new float[2]);
            float contentH = options.size() * (POPUP_ITEM_H + 2.0F) + 8.0F;
            float offset = scrollbar(ui, id + "#scrollbar", scroll, x, py, w, listH, contentH);
            ui.pushClip(x, py + 4.0F, w, listH - 8.0F);
            float rowW = w - 8.0F;
            for (int i = 0; i < options.size(); i++) {
                float ry = py + 4.0F + i * (POPUP_ITEM_H + 2.0F) - offset;
                String optionId = id + "#opt" + i;
                if (ui.button(optionId, x + 4.0F, ry, rowW, POPUP_ITEM_H) && state.open) {
                    state.picked = i;
                    state.open = false;
                }
                float rowHover = ui.animate(optionId + "#hover", ui.hovered(optionId), 20.0F);
                if (rowHover > 0.01F) Draw.roundRect(g, x + 4.0F, ry, rowW, POPUP_ITEM_H, 6.0F, Palette.withAlpha(Palette.SURFACE_HOVER, rowHover));
                boolean selected = options.get(i).equals(current);
                Fonts.draw(g, Fonts.Role.BODY, Fonts.ellipsize(Fonts.Role.BODY, options.get(i), (int) (rowW - 34)), x + 14,
                        ry + (POPUP_ITEM_H - Fonts.lineHeight(Fonts.Role.BODY)) * 0.5F, selected ? Palette.ACCENT : Palette.TEXT);
                if (selected) Icons.check(g, x + 4.0F + rowW - 14, ry + POPUP_ITEM_H * 0.5F, 5.0F, Palette.ACCENT);
            }
            ui.popClip();
            boolean outside = !ui.mouseIn(x, py, w, listH) && !ui.mouseIn(x, y, w, h);
            if (state.open && ui.input().clicked(0) && outside) state.open = false;
        });
        return picked;
    }

    private static final class DropdownState {
        boolean open;
        int picked = -1;
    }

    // ---- text field -------------------------------------------------------------------------

    /** Single-line text input; returns true when the text changed this frame. */
    public static boolean textField(Ui ui, String id, float x, float y, float w, float h, StringBuilder value,
                                    int maxLength, Predicate<Character> filter, String hint) {
        return textField(ui, id, x, y, w, h, value, maxLength, filter, hint, false);
    }

    /** {@code masked}: shows * instead of the characters (passwords). */
    public static boolean textField(Ui ui, String id, float x, float y, float w, float h, StringBuilder value,
                                    int maxLength, Predicate<Character> filter, String hint, boolean masked) {
        if (ui.button(id, x, y, w, h) || ui.pressed(id)) {
            ui.focus(id);
        }
        if (ui.hovered(id) && ui.input().clicked(0)) ui.claimFocusClick();
        boolean focused = ui.focused(id);
        boolean changed = false;
        if (focused) {
            for (String typed : ui.input().typed()) {
                for (char c : typed.toCharArray()) {
                    if (value.length() < maxLength && (filter == null || filter.test(c))) {
                        value.append(c);
                        changed = true;
                    }
                }
            }
            for (KeyEvent key : ui.input().keys()) {
                if (key.key() == GLFW.GLFW_KEY_BACKSPACE && !value.isEmpty()) {
                    if ((key.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) value.setLength(0);
                    else value.setLength(value.length() - 1);
                    changed = true;
                } else if (key.key() == GLFW.GLFW_KEY_V && (key.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
                    String clipboard = net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
                    for (char c : (clipboard == null ? "" : clipboard.strip()).toCharArray()) {
                        if (c < ' ' || value.length() >= maxLength || (filter != null && !filter.test(c))) continue;
                        value.append(c);
                        changed = true;
                    }
                } else if (key.key() == GLFW.GLFW_KEY_ENTER || key.key() == GLFW.GLFW_KEY_KP_ENTER) {
                    ui.clearFocus();
                }
            }
        }
        float hover = ui.animate(id + "#hover", ui.hovered(id) || focused, 18.0F);
        GuiGraphics g = ui.g();
        Draw.roundRect(g, x, y, w, h, 7.0F, Palette.lerp(Palette.SURFACE, Palette.SURFACE_HOVER, hover * 0.6F));
        if (focused) Draw.roundStroke(g, x, y, w, h, 7.0F, 1.2F, Palette.withAlpha(Palette.ACCENT, 0.8F));
        String text = value.toString();
        float textY = y + (h - Fonts.lineHeight(Fonts.Role.BODY)) * 0.5F;
        int maxW = (int) (w - 24);
        // Only as many * as can fit, so a long secret (a 2k session token) is not trimmed char by char each frame.
        if (masked) text = "*".repeat(Math.min(value.length(), Math.max(0, maxW) / Math.max(1, Fonts.width(Fonts.Role.BODY, "*")) + 1));
        if (text.isEmpty() && !focused && hint != null) {
            Fonts.draw(g, Fonts.Role.BODY, Fonts.ellipsize(Fonts.Role.BODY, hint, maxW), x + 12, textY, Palette.TEXT_MUTED);
        } else {
            String shown = text;
            while (!shown.isEmpty() && Fonts.width(Fonts.Role.BODY, shown) > maxW) shown = shown.substring(1);
            Fonts.draw(g, Fonts.Role.BODY, shown, x + 12, textY, Palette.TEXT);
            if (focused && (System.currentTimeMillis() / 530L) % 2L == 0L) {
                float caretX = x + 12 + Fonts.width(Fonts.Role.BODY, shown) + 1;
                Draw.rect(g, caretX, textY + 2, 1.0F, Fonts.lineHeight(Fonts.Role.BODY) - 3, Palette.TEXT);
            }
        }
        return changed;
    }

    // ---- colour -----------------------------------------------------------------------------

    public static boolean colorSwatch(Ui ui, String id, float x, float y, float w, float h, int argb) {
        boolean clicked = ui.button(id, x, y, w, h);
        GuiGraphics g = ui.g();
        Draw.roundRect(g, x, y, w, h, 7.0F, Palette.SURFACE);
        Draw.roundRect(g, x, y, w, h, 7.0F, argb);
        Draw.roundStroke(g, x, y, w, h, 7.0F, 1.0F, ui.hovered(id) ? 0x66FFFFFF : 0x26FFFFFF);
        ui.tooltip(id, String.format("#%06X", argb & 0xFFFFFF));
        return clicked;
    }

    /**
     * Colour popup below (or above) the swatch: preset chips, opacity slider and a hex field.
     * Returns the new ARGB value, or {@code current} when nothing changed.
     */
    public static int colorPopup(Ui ui, String id, float anchorX, float anchorY, int current, Runnable close) {
        int[] result = {current};
        ColorState state = ui.state(id + "#color", ColorState::new);
        if (state.hex == null) state.hex = new StringBuilder(String.format("%06X", current & 0xFFFFFF));
        float w = 248.0F, h = 150.0F;
        float x = Math.max(8.0F, Math.min(anchorX, ui.screenW() - w - 8.0F));
        float y = anchorY + h + 8.0F > ui.screenH() ? anchorY - h - 40.0F : anchorY;
        GuiGraphics g = ui.g();
        Draw.shadow(g, x, y, w, h, 12.0F, 4);
        Draw.roundRect(g, x, y, w, h, 12.0F, Palette.CARD_BG);
        Draw.roundStroke(g, x, y, w, h, 12.0F, 1.0F, Palette.BORDER);
        ui.region(id + "#colorbg", x, y, w, h);
        for (int i = 0; i < COLOR_PRESETS.length; i++) {
            float cx = x + 14 + (i % 6) * 38, cy = y + 14 + (i / 6) * 30;
            String presetId = id + "#preset" + i;
            if (ui.button(presetId, cx, cy, 30, 22)) {
                result[0] = (current & 0xFF000000) | (COLOR_PRESETS[i] & 0xFFFFFF);
                state.hex = new StringBuilder(String.format("%06X", COLOR_PRESETS[i] & 0xFFFFFF));
            }
            Draw.roundRect(g, cx, cy, 30, 22, 6.0F, COLOR_PRESETS[i]);
            Draw.roundStroke(g, cx, cy, 30, 22, 6.0F, 1.0F, ui.hovered(presetId) ? 0x66FFFFFF : 0x26FFFFFF);
        }
        Fonts.draw(g, Fonts.Role.SMALL, "Opacity", x + 14, y + 80, Palette.TEXT_MUTED);
        float alpha = slider(ui, id + "#alpha", x + 70, y + 79, w - 84, (current >>> 24) / 255.0F, 0.0F, 1.0F, 0.01F);
        int alphaInt = Math.round(alpha * 255.0F);
        if (alphaInt != current >>> 24) result[0] = (alphaInt << 24) | (result[0] & 0xFFFFFF);
        Fonts.draw(g, Fonts.Role.SMALL, "Hex  #", x + 14, y + 115, Palette.TEXT_MUTED);
        if (textField(ui, id + "#hex", x + 64, y + 106, w - 78, 30, state.hex, 6,
                c -> Character.digit(c, 16) >= 0, "RRGGBB") && state.hex.length() == 6) {
            result[0] = (result[0] & 0xFF000000) | Integer.parseInt(state.hex.toString(), 16);
        }
        if (ui.input().clicked(0) && !ui.mouseIn(x, y, w, h)) {
            ui.dropState(id + "#color");
            close.run();
        }
        return result[0];
    }

    private static final class ColorState {
        StringBuilder hex;
    }

    // ---- scrolling --------------------------------------------------------------------------

    /**
     * Smooth scrolling for a view (Anubis smoothScroll): wheel 56 units, ease speed 16, draggable bar.
     * {@code state} = {current, target}. Returns the current offset.
     */
    public static float scrollbar(Ui ui, String id, float[] state, float viewX, float viewY, float viewW, float viewH, float contentH) {
        float max = Math.max(0.0F, contentH - viewH);
        float wheel = ui.wheel(id, viewX, viewY, viewW, viewH);
        if (wheel != 0.0F) state[1] -= wheel * 56.0F;
        float barH = Math.max(24.0F, viewH * viewH / (viewH + max));
        float travel = Math.max(1.0F, viewH - barH);
        String barId = id + "#bar";
        boolean held = false;
        if (max > 0.5F) {
            ui.button(barId, viewX + viewW - 8.0F, viewY, 8.0F, viewH);
            held = ui.active(barId);
            float[] drag = ui.state(barId + "#drag", () -> new float[2]);
            if (ui.pressed(barId)) {
                float barY = viewY + travel * (state[0] / max);
                boolean onBar = ui.mouseY() >= barY && ui.mouseY() <= barY + barH;
                drag[0] = onBar ? state[0] : (ui.mouseY() - viewY - barH * 0.5F) / travel * max;
                drag[1] = ui.mouseY();
            }
            if (held) state[1] = drag[0] + (ui.mouseY() - drag[1]) * max / travel;
        }
        state[1] = Math.max(0.0F, Math.min(max, state[1]));
        state[0] = held ? state[1] : Anim.smooth(state[0], state[1], ui.dt(), 16.0F);
        if (Math.abs(state[0] - state[1]) < 0.3F) state[0] = state[1];
        if (max > 0.5F) {
            boolean hot = held || ui.hovered(barId);
            float barY = viewY + travel * (state[0] / max);
            float barW = hot ? 6.0F : 4.0F;
            Draw.roundRect(ui.g(), viewX + viewW - 1.5F - barW, barY, barW, barH, 2.0F, hot ? Palette.SCROLLBAR_HOT : Palette.SCROLLBAR);
        }
        return state[0];
    }
}
