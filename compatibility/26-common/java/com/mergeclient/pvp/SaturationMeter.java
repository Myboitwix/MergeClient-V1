package com.mergeclient.pvp;

public final class SaturationMeter {
    private SaturationMeter() {}

    public static int indicatorWidth(float saturation, int iconIndex) {
        return indicatorWidth(saturation, iconIndex, 100);
    }

    public static int indicatorWidth(float saturation, int iconIndex, int hudScalePercent) {
        if (iconIndex < 0 || iconIndex >= 10) return 0;
        float clamped = Math.max(0.0f, Math.min(20.0f, saturation));
        float points = Math.max(0.0f, Math.min(2.0f, clamped - iconIndex * 2.0f));
        float scale = Math.max(25, Math.min(200, hudScalePercent)) / 100.0f;
        return Math.min(7, Math.round(points * 3.5f * scale));
    }
}
