package com.mergeclient.pvp;

final class HudScale {
    private HudScale() {}

    static float forElement(String id, int hudScale, int keystrokesPercent) {
        float global = Math.max(1, Math.min(3, hudScale));
        if (!"keys".equals(id)) return global;
        int percent = Math.max(25, Math.min(200, keystrokesPercent));
        return percent / 100.0f;
    }

    static int dimension(int size, float scale) {
        return (int) Math.ceil(size * scale);
    }
}
