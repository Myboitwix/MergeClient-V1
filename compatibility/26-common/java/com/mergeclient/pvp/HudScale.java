package com.mergeclient.pvp;

import java.util.Properties;

final class HudScale {
    private HudScale() {}

    static float forElement(String id, int hudScalePercent, int keystrokesPercent) {
        float global = Math.max(25, Math.min(200, hudScalePercent)) / 100.0f;
        if (!"keys".equals(id)) return global;
        int percent = Math.max(25, Math.min(200, keystrokesPercent));
        return global * percent / 100.0f;
    }

    static void migrate(Properties options) {
        if ("2".equals(options.getProperty("hud.scale.migration"))) return;
        try {
            int previous = Integer.parseInt(options.getProperty("hud.scale", ""));
            if (previous >= 1 && previous <= 3)
                options.setProperty("hud.scale", Integer.toString(Math.min(200, previous * 100)));
        } catch (NumberFormatException ignored) {
        }
        if ("50".equals(options.getProperty("hud.keystrokes.scale")))
            options.setProperty("hud.keystrokes.scale", "100");
        options.setProperty("hud.scale.migration", "2");
    }

    static int dimension(int size, float scale) {
        return (int) Math.ceil(size * scale);
    }

    static int[] clampPosition(int x, int y, int screenWidth, int screenHeight, int elementWidth, int elementHeight) {
        int maxX = Math.max(0, screenWidth - elementWidth);
        int maxY = Math.max(0, screenHeight - elementHeight);
        return new int[]{Math.max(0, Math.min(maxX, x)), Math.max(0, Math.min(maxY, y))};
    }

    static int[] dragPosition(int mouseX, int mouseY, int offsetX, int offsetY,
                              int screenWidth, int screenHeight, int elementWidth, int elementHeight) {
        return clampPosition(mouseX - offsetX, mouseY - offsetY,
                screenWidth, screenHeight, elementWidth, elementHeight);
    }
}
