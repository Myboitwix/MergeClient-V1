package com.mergeclient.pvp;

public final class SaturationMeterHarness {
    public static void main(String[] args) {
        check(SaturationMeter.indicatorWidth(0.0f, 0) == 0, "Empty saturation");
        check(SaturationMeter.indicatorWidth(-1.0f, 0) == 0, "Negative saturation clamps to zero");
        check(SaturationMeter.indicatorWidth(0.5f, 0) == 2, "Partial saturation rounds to visible pixels");
        check(SaturationMeter.indicatorWidth(1.0f, 0) == 4, "One saturation point");
        check(SaturationMeter.indicatorWidth(2.0f, 0) == 7, "One full food icon");
        check(SaturationMeter.indicatorWidth(2.0f, 0, 65) == 7, "Vanilla food marker ignores custom HUD scaling");
        check(SaturationMeter.indicatorWidth(2.0f, 0, 200) == 7, "Marker stays within native food icon bounds");
        check(SaturationMeter.indicatorWidth(2.5f, 1) == 2, "Fractional saturation advances to the next icon");
        check(SaturationMeter.indicatorWidth(2.0f, 1) == 0, "Saturation is assigned to the rightmost icon first");
        check(SaturationMeter.indicatorWidth(20.0f, 9) == 7, "Maximum saturation fills all ten indicators");
        check(SaturationMeter.indicatorWidth(21.0f, 9) == 7, "Saturation is clamped to the Minecraft maximum");
        check(SaturationMeter.indicatorWidth(20.0f, -1) == 0, "Negative icon index is ignored");
        check(SaturationMeter.indicatorWidth(20.0f, 10) == 0, "Out-of-range icon index is ignored");
        check(SaturationMeter.predictSaturation(5.0f, 8, 2, 0.5f, false) == 7.0f,
                "Food preview includes the held food saturation gain");
        check(Math.abs(SaturationMeter.predictSaturation(15.0f, 18, 4, 0.6f, false) - 19.8f) < 0.001f,
                "Food preview is capped by the resulting hunger level");
        check(SaturationMeter.predictSaturation(4.0f, 20, 4, 0.8f, false) == 4.0f,
                "Full hunger does not preview uneatable food");
        check(SaturationMeter.isOutlinePixel(3, 0, 7), "Full saturation draws the food-icon outline");
        check(!SaturationMeter.isOutlinePixel(3, 0, 0), "Empty saturation draws no gold outline");
        check(!SaturationMeter.isOutlinePixel(6, 3, 3), "Partial saturation clips the outline to its visible width");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
