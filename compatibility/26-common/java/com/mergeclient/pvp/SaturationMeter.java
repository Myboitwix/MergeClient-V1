package com.mergeclient.pvp;

/** Converts Minecraft's 0..20 saturation value into a thin per-food-icon marker. */
public final class SaturationMeter {
    private static final String[] FOOD_MASK = {"0001100", "0011110", "0111111", "1111111", "1111110", "0111100", "0011000"};

    private SaturationMeter() {}

    /** Predicts the post-food saturation using vanilla's hunger cap. */
    public static float predictSaturation(float saturation, int foodLevel, int nutrition, float saturationModifier, boolean canAlwaysEat) {
        float current = Math.max(0.0f, Math.min(20.0f, saturation));
        int currentFood = Math.max(0, Math.min(20, foodLevel));
        if (currentFood >= 20 && !canAlwaysEat) return current;
        int gainedFood = Math.max(0, nutrition);
        int resultingFood = Math.min(20, currentFood + gainedFood);
        float gainedSaturation = Math.max(0.0f, nutrition) * Math.max(0.0f, saturationModifier) * 2.0f;
        return Math.max(0.0f, Math.min(resultingFood, current + gainedSaturation));
    }

    public static int indicatorWidth(float saturation, int iconIndex) {
        if (iconIndex < 0 || iconIndex >= 10) return 0;
        float clamped = Math.max(0.0f, Math.min(20.0f, saturation));
        // Icon zero is the rightmost food icon; each icon represents two saturation points.
        float points = Math.max(0.0f, Math.min(2.0f, clamped - iconIndex * 2.0f));
        return Math.min(7, Math.round(points * 3.5f));
    }

    /**
     * Pixel outline mask for the vanilla drumstick silhouette. The mask is clipped from the left
     * as the corresponding two saturation points are depleted, matching AppleSkin's gold overlay.
     */
    /** True for pixels belonging to the visible, saturation-filled part of a food icon. */
    public static boolean isFoodPixel(int x, int y, int visibleWidth) {
        int clippedWidth = Math.max(0, Math.min(7, visibleWidth));
        return x >= 0 && x < clippedWidth && y >= 0 && y < 7 && FOOD_MASK[y].charAt(x) == '1';
    }
    public static boolean isOutlinePixel(int x, int y, int visibleWidth) {
        if (x < 0 || x >= 7 || y < 0 || y >= 7 || x >= Math.max(0, Math.min(7, visibleWidth))) return false;
        if (FOOD_MASK[y].charAt(x) != '1') return false;
        return x == 0 || x == 6 || x == visibleWidth - 1 || y == 0 || y == 6
                || FOOD_MASK[Math.max(0, y - 1)].charAt(x) == '0'
                || FOOD_MASK[Math.min(6, y + 1)].charAt(x) == '0'
                || FOOD_MASK[y].charAt(Math.max(0, x - 1)) == '0'
                || FOOD_MASK[y].charAt(Math.min(6, x + 1)) == '0';
    }

    /** Kept for source compatibility; vanilla food icons do not use the custom HUD scale. */
    public static int indicatorWidth(float saturation, int iconIndex, int ignoredHudScalePercent) {
        return indicatorWidth(saturation, iconIndex);
    }
}
