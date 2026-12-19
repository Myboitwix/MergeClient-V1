package com.mergeclient.pvp;

/** Converts Minecraft's 0..20 saturation value into a thin per-food-icon marker. */
public final class SaturationMeter {
    private SaturationMeter() {}

    public static int indicatorWidth(float saturation, int iconIndex) {
        if (iconIndex < 0 || iconIndex >= 10) return 0;
        float clamped = Math.max(0.0f, Math.min(20.0f, saturation));
        // Icon zero is the rightmost food icon; each icon represents two saturation points.
        float points = Math.max(0.0f, Math.min(2.0f, clamped - iconIndex * 2.0f));
        return Math.min(7, Math.round(points * 3.5f));
    }

    /** Kept for source compatibility; vanilla food icons do not use the custom HUD scale. */
    public static int indicatorWidth(float saturation, int iconIndex, int ignoredHudScalePercent) {
        return indicatorWidth(saturation, iconIndex);
    }
}
