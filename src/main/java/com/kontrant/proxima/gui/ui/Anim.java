package com.kontrant.proxima.gui.ui;

import java.util.HashMap;
import java.util.Map;

/** Frame-rate independent easing used by every menu animation (same curves as Anubis). */
public final class Anim {
    private static final float SETTLE = 0.001F;

    private Anim() {
    }

    public static float smooth(float from, float to, float dt, float speed) {
        return from + (to - from) * (1.0F - (float) Math.exp(-speed * Math.max(0.0F, dt)));
    }

    public static float easeOut(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    /** Progress 0..1 of an animation that started at {@code sinceNanos} and lasts {@code durationMs}. */
    public static float elapsed(long sinceNanos, float durationMs, long nowNanos) {
        return Math.max(0.0F, Math.min(1.0F, (nowNanos - sinceNanos) / (durationMs * 1_000_000.0F)));
    }

    static float step(float from, float target, float dt, float speed) {
        if (from == target || Float.isNaN(from)) return target;
        float value = smooth(from, target, dt, speed);
        return Math.abs(value - target) < SETTLE ? target : value;
    }

    /** Per-widget animation state keyed by widget id; a new key starts at its target. */
    public static final class Store {
        private final Map<String, Float> values = new HashMap<>();

        public float ease(String key, float target, float dt, float speed) {
            Float from = values.get(key);
            float value = step(from == null ? Float.NaN : from, target, dt, speed);
            values.put(key, value);
            return value;
        }
    }
}
