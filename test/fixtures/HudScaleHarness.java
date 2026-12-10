package com.mergeclient.pvp;

public final class HudScaleHarness {
    public static void main(String[] args) {
        float defaultScale = HudScale.forElement("keys", 1, 50);
        check(defaultScale == 0.5f, "Keystrokes default must be 50%");
        check(HudScale.dimension(148, defaultScale) == 74, "Keystrokes width must halve");
        check(HudScale.dimension(68, defaultScale) == 34, "Keystrokes height must halve");
        check(HudScale.forElement("keys", 3, 50) == 0.5f, "Global HUD scale must not change Keystrokes");
        check(HudScale.forElement("fps", 1, 50) == 1.0f, "Keystrokes scale must not affect other HUD elements");
        check(HudScale.forElement("keys", 1, 25) == 0.25f, "Minimum Keystrokes scale must be clamped");
        check(HudScale.forElement("keys", 1, 200) == 2.0f, "Maximum Keystrokes scale must be clamped");
        check(HudScale.forElement("fps", 0, 50) == 1.0f, "Global HUD scale must be clamped");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
