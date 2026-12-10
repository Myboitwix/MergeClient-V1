package com.mergeclient.pvp;

public final class SaturationMeter {
    private SaturationMeter() {}

    public static int indicatorWidth(float saturation, int iconIndex) {
        if (iconIndex < 0 || iconIndex >= 10) return 0;
        float clamped = Math.max(0.0f, Math.min(20.0f, saturation));
        float points = Math.max(0.0f, Math.min(2.0f, clamped - iconIndex * 2.0f));
        return Math.round(points * 3.5f);
    }
}
