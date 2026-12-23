package com.mergeclient.pvp;

import java.util.Properties;

public final class HudScaleHarness {
    public static void main(String[] args) {
        float defaultScale = HudScale.forElement("keys", 65, 100);
        check(defaultScale == 0.65f, "Keystrokes must use the 65% global default");
        check(HudScale.dimension(148, defaultScale) == 97, "Keystrokes width must use global scaling");
        check(HudScale.dimension(68, defaultScale) == 45, "Keystrokes height must use global scaling");
        check(HudScale.forElement("fps", 65, 100) == 0.65f, "Other HUD elements must use the global scale");
        check(HudScale.forElement("keys", 65, 50) == 0.325f, "Keystrokes local scale must multiply the global scale");
        check(HudScale.forElement("keys", 65, 25) == 0.1625f, "Minimum Keystrokes scale must be clamped");
        check(HudScale.forElement("keys", 65, 200) == 1.3f, "Maximum Keystrokes scale must be clamped");
        check(HudScale.forElement("fps", 0, 100) == 0.25f, "Global HUD scale must be clamped");
        for (int width : new int[]{854, 1920}) {
            for (float scale : new float[]{0.5f, 0.65f, 1.0f}) {
                for (double offset : new double[]{0.0, 16.0}) {
                    for (double logical : new double[]{12.0, width * 0.5, width - 18.0}) {
                        double rendered = width * 0.5 + scale * (logical - width * 0.5) + offset;
                        double converted = GuiCoordinates.toUi(rendered, width, scale, offset);
                        check(Math.abs(converted - logical) < 0.0001, "Mouse coordinates must invert rendered UI transforms");
                    }
                }
            }
        }
        Properties previous = new Properties();
        previous.setProperty("hud.scale", "1");
        previous.setProperty("hud.keystrokes.scale", "50");
        HudScale.migrate(previous);
        check("100".equals(previous.getProperty("hud.scale")), "Legacy global scale must preserve its 1x setting");
        check("100".equals(previous.getProperty("hud.keystrokes.scale")), "Legacy 50% Keys setting must migrate to the 100% multiplier");
        previous.setProperty("hud.keystrokes.scale", "50");
        HudScale.migrate(previous);
        check("50".equals(previous.getProperty("hud.keystrokes.scale")), "Migration must not overwrite future user changes");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
