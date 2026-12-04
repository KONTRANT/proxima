package com.kontrant.proxima.gui.ui;

import net.minecraft.client.input.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/** Input snapshot for one menu frame, fed by the Screen's event methods in virtual coordinates. */
public final class UiInput {
    private static final int BUTTONS = 8;

    private final boolean[] down = new boolean[BUTTONS];
    private final boolean[] clicked = new boolean[BUTTONS];
    private final boolean[] released = new boolean[BUTTONS];
    private final List<String> typed = new ArrayList<>();
    private final List<KeyEvent> keys = new ArrayList<>();
    private float mouseX;
    private float mouseY;
    private double wheel;

    public void moveTo(float x, float y) {
        mouseX = x;
        mouseY = y;
    }

    public void press(int button) {
        if (button < 0 || button >= BUTTONS) return;
        down[button] = true;
        clicked[button] = true;
    }

    public void release(int button) {
        if (button < 0 || button >= BUTTONS) return;
        down[button] = false;
        released[button] = true;
    }

    public void scroll(double amount) {
        wheel += amount;
    }

    public void type(String text) {
        typed.add(text);
    }

    public void key(KeyEvent event) {
        keys.add(event);
    }

    public float mouseX() { return mouseX; }
    public float mouseY() { return mouseY; }
    public boolean down(int button) { return button >= 0 && button < BUTTONS && down[button]; }
    public boolean clicked(int button) { return button >= 0 && button < BUTTONS && clicked[button]; }
    public boolean released(int button) { return button >= 0 && button < BUTTONS && released[button]; }
    public double wheel() { return wheel; }
    public List<String> typed() { return typed; }
    public List<KeyEvent> keys() { return keys; }

    public void consumeWheel() {
        wheel = 0.0D;
    }

    /** Forgets held buttons, e.g. when the screen comes back after another screen had the mouse. */
    public void releaseAll() {
        java.util.Arrays.fill(down, false);
        endFrame();
    }

    /** Clears one-frame flags; held buttons stay down. */
    public void endFrame() {
        java.util.Arrays.fill(clicked, false);
        java.util.Arrays.fill(released, false);
        typed.clear();
        keys.clear();
        wheel = 0.0D;
    }
}
